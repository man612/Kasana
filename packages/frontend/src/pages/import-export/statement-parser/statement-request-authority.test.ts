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
vi.mock('@/lib/posthog', () => ({ trackAnalyticsEvent: vi.fn() }));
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

const ready = async () => {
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
  await selectSyntheticStatement({ store, target: accountId, fileName: 'synthetic.txt' });
  return { store, wrapper };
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
