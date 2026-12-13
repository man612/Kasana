import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { ApiErrorResponseError } from '@/js/errors';
import { useStatementParserStore } from '@/stores/statement-parser';
import {
  API_ERROR_CODES,
  type AccountModel,
  type RecordId,
  SSE_EVENT_TYPES,
  type StatementCostEstimate,
  type StatementExtractionResult,
  type StatementImportProgress,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';

const transport = vi.hoisted(() => ({
  estimate: vi.fn(),
  extract: vi.fn(),
  duplicates: vi.fn(),
  enqueue: vi.fn(),
  status: vi.fn(),
  loadTransactions: vi.fn(),
  sseConnect: vi.fn(),
  sseOn: vi.fn(),
  sseUnsubscribe: vi.fn(),
  completed: vi.fn(),
  analytics: vi.fn(),
}));

vi.mock('@/api/import-export', () => ({
  estimateStatementCost: transport.estimate,
  extractStatementTransactions: transport.extract,
  detectStatementDuplicates: transport.duplicates,
  executeStatementImport: transport.enqueue,
  getStatementImportStatus: transport.status,
}));
vi.mock('@/api/transactions', () => ({ loadTransactions: transport.loadTransactions }));
vi.mock('@/composable/use-sse', () => ({
  useSSE: () => ({ connect: transport.sseConnect, on: transport.sseOn }),
}));
vi.mock('@/stores/onboarding', () => ({ useOnboardingStore: () => ({ completeTask: transport.completed }) }));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => key } } }));
vi.mock('@/lib/posthog', () => ({ trackAnalyticsEvent: transport.analytics }));
vi.mock('@/lib/sentry', () => ({ captureException: vi.fn() }));

const estimate: StatementCostEstimate = {
  estimatedInputTokens: 40,
  estimatedOutputTokens: 20,
  estimatedCostUsd: 0.01,
  modelId: 'synthetic-model',
  modelName: 'Synthetic',
  usingUserKey: false,
  textExtraction: { success: true, characterCount: 30, pageCount: 1 },
  fileType: 'pdf',
};

const result: StatementExtractionResult = {
  transactions: [{ date: '2026-10-15', description: 'Synthetic row', amount: 19.5, type: 'expense' }],
  metadata: {},
  pageCount: 1,
  fileType: 'pdf',
  tokenCount: { input: 40, output: 20 },
  droppedRowCount: 0,
};

const accountId = '10000000-0000-4000-8000-000000000501' as RecordId;
const nextAccountId = '10000000-0000-4000-8000-000000000502' as RecordId;

const selectSyntheticStatement = async ({
  store,
  target,
  fileName,
}: {
  store: ReturnType<typeof useStatementParserStore>;
  target: RecordId;
  fileName: string;
}) => {
  const file = new File(['not a document; ignored by the fake transport'], fileName, { type: 'text/plain' });
  await store.setFiles({ files: [file] });
  await store.estimateCosts();
  await store.extractAll();
  store.selectAccount({ account: { id: target } as AccountModel, isNew: true });
  await store.proceedFromAccountSelection();
};

const mountStore = () => {
  const pinia = createPinia();
  const queryClient = new QueryClient();
  let store!: ReturnType<typeof useStatementParserStore>;
  const Host = defineComponent({
    setup() {
      store = useStatementParserStore();
      return () => null;
    },
  });
  const wrapper = mount(Host, { global: { plugins: [pinia, [VueQueryPlugin, { queryClient }]] } });
  return { store, wrapper, queryClient };
};

const ready = async () => {
  const host = mountStore();
  await selectSyntheticStatement({ store: host.store, target: accountId, fileName: 'synthetic.txt' });
  return host;
};

const terminal = ({ jobId, batchId }: { jobId: string; batchId: string }): StatementImportProgress => ({
  jobId,
  status: 'completed',
  processedCount: 1,
  totalCount: 1,
  summary: { batchId, imported: 1, skipped: 0, errors: [], newTransactionIds: ['synthetic-tx'] },
});

const enrolledListener = (): ((event: StatementImportProgress) => void) => {
  expect(transport.sseOn).toHaveBeenCalledExactlyOnceWith(
    SSE_EVENT_TYPES.STATEMENT_IMPORT_PROGRESS,
    expect.any(Function),
  );
  return transport.sseOn.mock.calls[0]![1];
};

beforeEach(() => {
  vi.resetAllMocks();
  transport.estimate.mockResolvedValue(estimate);
  transport.extract.mockResolvedValue(result);
  transport.sseConnect.mockResolvedValue(undefined);
  transport.sseOn.mockReturnValue(transport.sseUnsubscribe);
});

describe('statement import request ownership at the real store and job tracker boundary', () => {
  it('serializes file requests, retries only the eligible failure and refreshes allowance once per extraction batch', async () => {
    const { store, wrapper, queryClient } = mountStore();
    const invalidate = vi.spyOn(queryClient, 'invalidateQueries');
    const estimateA = Promise.withResolvers<StatementCostEstimate>();
    const extractA = Promise.withResolvers<StatementExtractionResult>();
    const fakeFile = (name: string, value: string) => new File([value], name, { type: 'text/plain' });
    const estimateBlocked = {
      success: false,
      textExtraction: {
        success: false,
        characterCount: 0,
        pageCount: 1,
        errorCode: 'PASSWORD_REQUIRED',
      },
      fileType: 'pdf',
      suggestion: 'Synthetic password required',
    };
    transport.estimate
      .mockReturnValueOnce(estimateA.promise)
      .mockResolvedValueOnce(estimate)
      .mockResolvedValueOnce(estimateBlocked);
    transport.extract.mockReturnValueOnce(extractA.promise).mockResolvedValue(result);

    try {
      await store.setFiles({
        files: [
          fakeFile('first.txt', 'synthetic A'),
          fakeFile('second.txt', 'synthetic B'),
          fakeFile('third.txt', 'synthetic C'),
        ],
      });
      const [a, b, c] = store.fileEntries;
      if (!a || !b || !c) throw new Error('expected three independently selected statement fixtures');
      store.setDocumentPassword({ id: a.id, password: 'synthetic-a' });
      store.setDocumentPassword({ id: b.id, password: 'synthetic-b' });
      const estimatePayload = [
        { fileBase64: btoa('synthetic A'), password: 'synthetic-a' },
        { fileBase64: btoa('synthetic B'), password: 'synthetic-b' },
        { fileBase64: btoa('synthetic C'), password: undefined },
      ];
      const extractingPayload = estimatePayload.slice(0, 2).map((entry) => ({
        ...entry,
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      }));
      const estimating = store.estimateCosts();
      await store.estimateCosts();
      expect(transport.estimate).toHaveBeenCalledExactlyOnceWith(estimatePayload[0]);
      expect(store.estimatingFileId).toBe(a.id);
      estimateA.resolve(estimate);
      await estimating;
      expect(transport.estimate.mock.calls).toEqual(estimatePayload.map((p) => [p]));
      expect(store.estimatingFileId).toBeNull();
      expect(store.estimateFailures.map(({ id, estimateErrorCode }) => [id, estimateErrorCode])).toEqual([
        [c.id, 'PASSWORD_REQUIRED'],
      ]);
      expect(invalidate).not.toHaveBeenCalled();

      const extracting = store.extractAll();
      await store.extractAll();
      expect(transport.extract).toHaveBeenCalledExactlyOnceWith(extractingPayload[0]);
      expect(store.extractingFileId).toBe(a.id);
      extractA.reject(new Error('Synthetic extraction failure'));
      await extracting;
      expect(transport.extract.mock.calls).toEqual(extractingPayload.map((p) => [p]));
      expect(store.extractingFileId).toBeNull();
      expect(store.extractionFailures.map(({ id }) => id)).toEqual([a.id]);
      expect(store.extractedEntries.map(({ id }) => id)).toEqual([b.id]);
      expect(store.currentStepKey).toBe('upload');
      expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus });

      store.clearFailures({ phase: 'extract' });
      await store.extractAll();
      expect(transport.extract.mock.calls).toEqual([...extractingPayload, extractingPayload[0]].map((p) => [p]));
      expect(store.extractedEntries.map(({ id }) => id)).toEqual([a.id, b.id]);
      expect(store.estimateFailures.map(({ id }) => id)).toEqual([c.id]);
      expect(store.currentStepKey).toBe('upload');
      expect(transport.analytics.mock.calls).toEqual([
        [{ event: 'ai_feature_used', properties: { feature: 'statement_parser' } }],
        [{ event: 'ai_feature_used', properties: { feature: 'statement_parser' } }],
      ]);
      expect(invalidate.mock.calls).toEqual([
        [{ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus }],
        [{ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus }],
      ]);
      expect(transport.enqueue).not.toHaveBeenCalled();
    } finally {
      estimateA.resolve(estimate);
      extractA.resolve(result);
      store.reset();
      wrapper.unmount();
    }
  });

  it('sends one enqueue while pending or queued and accepts terminal progress only for its job ID', async () => {
    const { store, wrapper } = await ready();
    const ack = Promise.withResolvers<{ jobId: string }>();
    transport.enqueue.mockReturnValueOnce(ack.promise);
    const pending = store.executeImport();

    try {
      await store.executeImport();
      expect(transport.enqueue).toHaveBeenCalledExactlyOnceWith({
        accountId,
        transactions: result.transactions,
        skipIndices: [],
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      });
      expect(store.isImporting).toBe(true);
      expect(transport.sseOn).not.toHaveBeenCalled();

      ack.resolve({ jobId: 'current-job' });
      await pending;
      const notify = enrolledListener();
      await store.executeImport();
      expect(transport.enqueue).toHaveBeenCalledTimes(1);

      notify(terminal({ jobId: 'different-job', batchId: 'wrong-batch' }));
      expect(store.importResult).toBeNull();
      expect(store.isImporting).toBe(true);
      expect(transport.completed).not.toHaveBeenCalled();

      const done = terminal({ jobId: 'current-job', batchId: 'right-batch' });
      notify(done);
      notify(done);
      expect(store.importResult?.batchId).toBe('right-batch');
      expect(store.isImporting).toBe(false);
      expect(transport.completed).toHaveBeenCalledExactlyOnceWith('import-csv');
      expect(transport.sseUnsubscribe).toHaveBeenCalledTimes(1);
      expect(transport.status).not.toHaveBeenCalled();
      expect(transport.duplicates).not.toHaveBeenCalled();
      expect(transport.loadTransactions).not.toHaveBeenCalled();
    } finally {
      ack.resolve({ jobId: 'current-job' });
      await pending;
      store.reset();
      wrapper.unmount();
    }
  });

  it('follows the exact job from a conflict response without re-enqueuing', async () => {
    const { store, wrapper } = await ready();
    transport.enqueue.mockRejectedValueOnce(
      new ApiErrorResponseError('Synthetic active job', {
        code: API_ERROR_CODES.conflict,
        details: { jobId: 'existing-job' },
      }),
    );
    try {
      await store.executeImport();
      await store.executeImport();
      expect(transport.enqueue).toHaveBeenCalledTimes(1);
      expect(store.isImporting).toBe(true);
      expect(store.importError).toBeNull();
      const notify = enrolledListener();
      notify(terminal({ jobId: 'wrong-job', batchId: 'wrong-batch' }));
      expect(store.importResult).toBeNull();
      notify(terminal({ jobId: 'existing-job', batchId: 'conflict-batch' }));
      expect(store.importResult?.batchId).toBe('conflict-batch');
      expect(transport.completed).toHaveBeenCalledExactlyOnceWith('import-csv');
    } finally {
      store.reset();
      wrapper.unmount();
    }
  });

  it('discards an already-started status poll after terminal completion and a new import target', async () => {
    const { store, wrapper } = await ready();
    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'Date'] });
    const poll = Promise.withResolvers<StatementImportProgress>();
    transport.status.mockReturnValueOnce(poll.promise);
    transport.enqueue.mockResolvedValueOnce({ jobId: 'first-job' }).mockResolvedValueOnce({ jobId: 'second-job' });
    try {
      await store.executeImport();
      const notifyFormer = enrolledListener();
      await vi.advanceTimersByTimeAsync(2000);
      expect(transport.status).toHaveBeenCalledExactlyOnceWith({ jobId: 'first-job' });

      notifyFormer(terminal({ jobId: 'first-job', batchId: 'first-batch' }));
      expect(store.importResult?.batchId).toBe('first-batch');
      expect(transport.completed).toHaveBeenCalledTimes(1);

      store.reset();
      await selectSyntheticStatement({ store, target: nextAccountId, fileName: 'second-synthetic.txt' });
      await store.executeImport();
      await store.executeImport();
      const payload = {
        transactions: result.transactions,
        skipIndices: [],
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      };
      expect(transport.enqueue.mock.calls).toEqual([
        [{ ...payload, accountId }],
        [{ ...payload, accountId: nextAccountId }],
      ]);

      poll.resolve(terminal({ jobId: 'first-job', batchId: 'late-old-poll' }));
      await vi.advanceTimersByTimeAsync(0);
      expect(store.selectedAccount?.id).toBe(nextAccountId);
      expect(store.importResult).toBeNull();
      expect(store.isImporting).toBe(true);
      expect(transport.completed).toHaveBeenCalledTimes(1);

      expect(transport.sseOn).toHaveBeenCalledTimes(2);
      const notifyLatest = transport.sseOn.mock.calls[1]![1] as (progress: StatementImportProgress) => void;
      notifyLatest(terminal({ jobId: 'second-job', batchId: 'second-batch' }));
      expect(store.importResult?.batchId).toBe('second-batch');
      expect(store.isImporting).toBe(false);
      expect(transport.completed).toHaveBeenCalledTimes(2);
    } finally {
      poll.resolve(terminal({ jobId: 'first-job', batchId: 'cleanup' }));
      store.reset();
      vi.useRealTimers();
      wrapper.unmount();
    }
  });
});
