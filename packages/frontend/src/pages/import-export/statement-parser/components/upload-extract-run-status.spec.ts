import { type StatementFileEntry, entryStatus } from '@/stores/statement-parser';
import { type StatementCostEstimate, type StatementExtractionResult } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { computed, nextTick, reactive } from 'vue';
import { createI18n } from 'vue-i18n';

import UploadExtractStep from './upload-extract-step.vue';

const mocks = vi.hoisted(() => ({
  store: vi.fn(),
  reached: vi.fn<() => boolean>(),
  estimates: vi.fn(),
  extracts: vi.fn(),
  setFiles: vi.fn(),
  setPassword: vi.fn(),
  clear: vi.fn(),
  navigate: vi.fn(),
  logs: vi.fn(),
}));

vi.mock('@/stores/statement-parser', async (original) => ({
  ...(await original<typeof import('@/stores/statement-parser')>()),
  useStatementParserStore: mocks.store,
}));
vi.mock('@/api/client-logs', () => ({ logClientEvent: mocks.logs }));
vi.mock('@/composable/use-ai-allowance', () => ({ useAiAllowance: () => ({ isReached: mocks.reached }) }));
vi.mock('@/components/common/dropzone', () => ({
  MultiFileDropzone: {
    name: 'Dropzone',
    props: ['modelValue', 'disabled'],
    template: '<div><slot name="hint" /></div>',
  },
}));
vi.mock('@/components/fields/input-field.vue', () => ({ default: { template: '<input />' } }));
vi.mock('@/components/common/ai-estimated-cost.vue', () => ({ default: { template: '<i />' } }));
vi.mock('@/components/common/ai-usage/ai-usage-badge.vue', () => ({ default: { template: '<i />' } }));
vi.mock('@/components/common/api-key-source-badge.vue', () => ({ default: { template: '<i />' } }));
vi.mock('./cost-estimate-warnings.vue', () => ({ default: { template: '<i />' } }));

const estimate: StatementCostEstimate = {
  estimatedInputTokens: 900,
  estimatedOutputTokens: 45,
  estimatedCostUsd: 0,
  modelId: 'synthetic',
  modelName: 'Synthetic estimate only',
  usingUserKey: false,
  textExtraction: { success: true, characterCount: 15, pageCount: 1 },
  fileType: 'csv',
};
const extraction: StatementExtractionResult = {
  transactions: [{ date: '2026-01-01', description: 'Synthetic', amount: 1, type: 'expense' }],
  metadata: {},
  pageCount: 1,
  fileType: 'csv',
  tokenCount: { input: 10, output: 5 },
  droppedRowCount: 0,
};
function sample(
  lastModified: number,
  description: string,
  change: Partial<StatementFileEntry> = {},
): StatementFileEntry {
  // Distinct identities even when timestamps alone distinguish the same name and size.
  const file = new File(['date,amount'], description, { type: 'text/csv', lastModified });
  return {
    id: `${file.name}:${file.size}:${file.lastModified}`,
    file,
    fileBase64: '',
    password: null,
    costEstimate: null,
    estimateError: null,
    estimateErrorCode: null,
    extraction: null,
    extractionError: null,
    ...change,
  };
}

const cleanups: Array<() => void> = [];
afterEach(() => {
  cleanups.splice(0).forEach((dispose) => dispose());
  vi.useRealTimers();
});
beforeEach(() => {
  vi.resetAllMocks();
  vi.useFakeTimers();
  mocks.reached.mockReturnValue(false);
  mocks.estimates.mockResolvedValue(undefined);
  mocks.extracts.mockResolvedValue(undefined);
});

function fixture() {
  const state = reactive({
    fileEntries: [
      sample(1, 'synthetic.csv', { costEstimate: estimate, extraction }),
      sample(2, 'synthetic.csv', { costEstimate: estimate }),
      sample(3, 'next.csv', { costEstimate: estimate }),
      sample(4, 'excluded.csv', { estimateError: 'Synthetic estimate failure' }),
    ],
    isEstimating: false,
    isExtracting: false,
    estimatingFileId: null as string | null,
    extractingFileId: null as string | null,
    costEstimateTotals: { ...estimate, fileCount: 3 },
    importSummary: { files: 1 },
    detectedBankName: null,
    detectedCurrency: null,
    detectedCurrencies: [],
    droppedRowCount: 0,
    hasCurrencyConflict: false,
    setFiles: mocks.setFiles,
    setDocumentPassword: mocks.setPassword,
    clearFailures: mocks.clear,
    estimateCosts: mocks.estimates,
    extractAll: mocks.extracts,
    goToStep: mocks.navigate,
  });
  const entriesWith = (status: ReturnType<typeof entryStatus>) =>
    computed(() => state.fileEntries.filter((entry) => entryStatus({ entry }) === status));
  mocks.store.mockReturnValue(
    reactive({
      ...state,
      isEstimating: computed(() => state.isEstimating),
      isExtracting: computed(() => state.isExtracting),
      estimatingFileId: computed(() => state.estimatingFileId),
      extractingFileId: computed(() => state.extractingFileId),
      pendingEstimateEntries: entriesWith('pending'),
      extractableEntries: entriesWith('estimated'),
      estimateFailures: entriesWith('estimateFailed'),
      extractionFailures: entriesWith('extractionFailed'),
      mergedTransactions: computed(() => state.fileEntries.flatMap((entry) => entry.extraction?.transactions ?? [])),
    }),
  );
  const wrapper = mount(UploadExtractStep, {
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              pages: {
                statementParser: {
                  uploadExtract: { progressFile: 'processing {name} ({current}/{total})' },
                },
              },
            },
          },
        }),
      ],
    },
  });
  let disposed = false;
  const unmount = () => {
    if (!disposed) wrapper.unmount();
    disposed = true;
  };
  cleanups.push(unmount);
  const click = (key: string) =>
    wrapper.findAll('button').find((item) => item.text().includes(`uploadExtract.${key}`))!;
  const elapsed = async (ms: number) => {
    await vi.advanceTimersByTimeAsync(ms);
    await nextTick();
  };
  return { state, wrapper, click, unmount, elapsed };
}

describe('statement extraction progress remains a read-only clock', () => {
  it('preserves exact file identity, relevant denominator, ramp cap and timer cleanup across files', async () => {
    const { state, wrapper, unmount, elapsed } = fixture();
    expect(wrapper.findComponent({ name: 'Dropzone' }).props('modelValue')).toEqual(
      state.fileEntries.map(({ file }) => file),
    );
    const quiet = vi.getTimerCount();
    state.isExtracting = true;
    state.extractingFileId = state.fileEntries[1]!.id;
    await nextTick();
    expect(wrapper.text()).toContain('processing synthetic.csv (2/3)');
    expect(wrapper.text()).toContain('33%');
    expect(wrapper.text()).toContain('status.sendingFile');
    expect(wrapper.findComponent({ name: 'Dropzone' }).props('disabled')).toBe(true);
    expect(vi.getTimerCount()).toBe(quiet + 7);

    await elapsed(3000);
    expect(wrapper.text()).toContain('status.readingDocument');
    expect(wrapper.text()).toContain('37%');

    // Switching duplicate/name identity only on exact id cancels both the clock and captions of the retired run.
    state.fileEntries[1]!.extractionError = 'Synthetic extract failure';
    state.extractingFileId = state.fileEntries[2]!.id;
    await nextTick();
    expect(wrapper.text()).toContain('processing next.csv (3/3)');
    expect(wrapper.text()).toContain('67%');
    expect(wrapper.text()).toContain('status.sendingFile');
    await elapsed(5000);
    expect(wrapper.text()).toContain('status.readingDocument');
    expect(wrapper.text()).not.toContain('status.analyzingStructure');

    await elapsed(120000);
    expect(wrapper.text()).toContain('status.almostDone');
    expect(wrapper.text()).toContain('98%');
    expect(wrapper.text()).not.toContain('100%');
    expect(mocks.estimates).not.toHaveBeenCalled();
    expect(mocks.extracts).not.toHaveBeenCalled();
    expect(mocks.setFiles).not.toHaveBeenCalled();
    expect(mocks.setPassword).not.toHaveBeenCalled();
    expect(mocks.logs).not.toHaveBeenCalled();
    unmount();
    expect(vi.getTimerCount()).toBe(quiet);
  });

  it('falls back for an unknown current id and hides completed progress without changing retry/continue calls', async () => {
    const { state, wrapper, click } = fixture();
    const quiet = vi.getTimerCount();
    state.isExtracting = true;
    state.extractingFileId = 'synthetic-unmatched-id';
    await nextTick();
    expect(wrapper.text()).toContain('uploadExtract.progressMessage');
    expect(wrapper.text()).not.toContain('processing synthetic.csv');
    expect(click('extractButton')).toBeUndefined();

    state.extractingFileId = null;
    state.isExtracting = false;
    await nextTick();
    expect(vi.getTimerCount()).toBe(quiet);
    expect(wrapper.text()).not.toContain('uploadExtract.progressMessage');
    expect(wrapper.findComponent({ name: 'Dropzone' }).props('disabled')).toBe(false);

    state.fileEntries[1]!.extractionError = 'Synthetic extract failure';
    await nextTick();
    expect(mocks.extracts).not.toHaveBeenCalled();
    await click('retryFailed').trigger('click');
    expect(mocks.clear).toHaveBeenCalledExactlyOnceWith({ phase: 'extract' });
    expect(mocks.extracts).toHaveBeenCalledTimes(1);
    expect(mocks.clear.mock.invocationCallOrder[0]).toBeLessThan(mocks.extracts.mock.invocationCallOrder[0]!);
    await click('continueButton').trigger('click');
    expect(mocks.navigate).toHaveBeenCalledExactlyOnceWith('account');
    expect(mocks.estimates).not.toHaveBeenCalled();
    expect(mocks.setPassword).not.toHaveBeenCalled();
  });
});
