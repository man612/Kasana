import { VUE_QUERY_CACHE_KEYS, VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const/vue-query';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { type Ref, defineComponent, ref } from 'vue';

import { useImportExportStore } from './import-export';
import { useUserStore } from './user';

// ----- module mocks -----

// The store does `await import('@/api/import-export')` inside its action, so we
// mock the module statically here and Vitest intercepts the dynamic import too.
vi.mock('@/api/import-export', () => ({
  detectDuplicates: vi.fn(),
  parseCsv: vi.fn(),
  extractUniqueValues: vi.fn(),
  executeImport: vi.fn(),
  getCsvImportStatus: vi.fn(),
}));

// The execute action is now asynchronous: it enqueues a BullMQ job and arms the
// `useImportJobProgress` watchdog (SSE + status poll). The watchdog is mocked so
// the test controls the async boundary deterministically instead of driving real
// timers/SSE. The mock captures the config object the store passes at
// construction time, so a test can later invoke the real onComplete/onFailure/
// onLostContact callbacks to drive completion/failure and assert side-effects.
type ImportJobProgressConfig = Parameters<
  typeof import('@/composable/use-import-job-progress').useImportJobProgress
>[0];

let capturedJobProgressConfig: ImportJobProgressConfig | null = null;
let mockJobProgressStart: ReturnType<typeof vi.fn>;
let mockJobProgressStop: ReturnType<typeof vi.fn>;
let mockJobProgressSetExecuteError: ReturnType<typeof vi.fn>;
let mockJobProgress: Ref<unknown>;
let mockJobExecuteError: Ref<string | null>;

vi.mock('@/composable/use-import-job-progress', () => ({
  useImportJobProgress: vi.fn((config: ImportJobProgressConfig) => {
    capturedJobProgressConfig = config;
    return {
      progress: mockJobProgress,
      executeError: mockJobExecuteError,
      setExecuteError: mockJobProgressSetExecuteError,
      start: mockJobProgressStart,
      stop: mockJobProgressStop,
    };
  }),
}));

// useQueryClient is called at store construction time. We keep a reference to the
// shared QueryClient so tests can spy on it (the store captures it at init time,
// so everyone must share the same instance).
let sharedQueryClient: QueryClient;

vi.mock('@tanstack/vue-query', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@tanstack/vue-query')>();
  return {
    ...actual,
    useQueryClient: vi.fn(() => sharedQueryClient),
  };
});

vi.mock('./onboarding', () => ({
  useOnboardingStore: vi.fn(() => ({ completeTask: vi.fn() })),
}));

// Only reached through the resolve engine's account link targets; mocked so the
// real store's accounts query never fires.
vi.mock('./accounts', () => ({
  useAccountsStore: vi.fn(() => ({ importLinkableAccounts: [] })),
}));

vi.mock('./categories/categories', () => ({
  useCategoriesStore: vi.fn(() => ({ loadCategories: vi.fn() })),
}));

// onComplete refreshes the Pinia tags store when the import created tags; mock it
// so a completed payload with tagsCreated > 0 doesn't reach the real store.
vi.mock('./tags', () => ({
  useTagsStore: vi.fn(() => ({ loadTags: vi.fn() })),
}));

// The store reads the persisted recalculate-balance default from user settings at
// construction and PATCHes the chosen value back after a successful execute. Mocked
// so no real settings query fires; tests drive `data` and assert on `patchAsync`.
let mockUserSettingsData: Ref<
  { import?: { recalculateAccountBalance?: boolean; categoryMappingPresets?: CategoryMappingPreset[] } } | undefined
>;
let mockPatchUserSettingsAsync: ReturnType<typeof vi.fn>;

vi.mock('@/composable/data-queries/user-settings', () => ({
  useUserSettings: vi.fn(() => ({
    data: mockUserSettingsData,
    patchAsync: mockPatchUserSettingsAsync,
  })),
}));

// ----- helpers -----

import * as apiModule from '@/api/import-export';
import {
  AccountOptionValue,
  asCents,
  type CategoryMappingPreset,
  CategoryOptionValue,
  type CsvImportSummary,
  CurrencyOptionValue,
  type DetectDuplicatesResponse,
  type ExecuteImportResponse,
  MAX_CATEGORY_MAPPING_PRESETS,
  type ParsedTransactionRow,
  type SourceAccount,
  TagOptionValue,
  TransactionTypeOptionValue,
} from '@bt/shared/types';

import { useCategoriesStore } from './categories/categories';

const mockDetectDuplicatesApi = vi.mocked(apiModule.detectDuplicates);
const mockExecuteImportApi = vi.mocked(apiModule.executeImport);

/** Async execute now resolves to a bare job id; the summary arrives later over the watchdog. */
const EXECUTE_RESPONSE: ExecuteImportResponse = { jobId: 'job-1' };

/**
 * Builds a terminal `completed` watchdog payload. The store's onComplete reads
 * only `summary.*Created` counters, so the rest of the summary is filled with
 * neutral defaults that each test can override.
 */
const completedPayload = (summary: Partial<CsvImportSummary> = {}) => ({
  jobId: 'job-1',
  status: 'completed' as const,
  processedCount: 0,
  totalCount: 0,
  summary: {
    imported: 0,
    skipped: 0,
    skippedUnpriceable: 0,
    accountsCreated: 0,
    categoriesCreated: 0,
    tagsCreated: 0,
    payeesCreated: 0,
    errors: [],
    newTransactionIds: [],
    batchId: 'batch-1',
    accountBalanceChanges: [],
    ...summary,
  } satisfies CsvImportSummary,
});

/** Invokes the onComplete callback the store registered with the mocked watchdog. */
const fireOnComplete = async (summary: Partial<CsvImportSummary> = {}) => {
  // The store always constructs the watchdog at init, so config is captured.
  await capturedJobProgressConfig!.onComplete(completedPayload(summary) as never);
};

/** Mount a minimal component so Pinia + VueQuery plugins are active. */
const mountWithPlugins = () => {
  // Create a fresh shared client before each test so spies start clean.
  sharedQueryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });

  // Reset the mocked watchdog before the store is constructed so each test gets
  // its own spies, fresh refs, and a freshly-captured config.
  capturedJobProgressConfig = null;
  mockJobProgressStart = vi.fn();
  mockJobProgressStop = vi.fn();
  mockJobProgressSetExecuteError = vi.fn((message: string | null) => {
    mockJobExecuteError.value = message;
  });
  mockJobProgress = ref(null);
  mockJobExecuteError = ref<string | null>(null);
  mockUserSettingsData = ref(undefined);
  mockPatchUserSettingsAsync = vi.fn(() => Promise.resolve({}));

  const pinia = createPinia();
  setActivePinia(pinia);

  const Wrapper = defineComponent({ setup() {}, template: '<div />' });
  mount(Wrapper, {
    global: { plugins: [pinia, [VueQueryPlugin, { queryClient: sharedQueryClient }]] },
  });
};

const BASE_RESPONSE: DetectDuplicatesResponse = {
  validRows: [],
  invalidRows: [],
  duplicates: [],
};

// Minimum column mapping to satisfy store's non-null assertions
const seedStore = (store: ReturnType<typeof useImportExportStore>) => {
  store.fileContent = 'date,amount\n2026-01-01,100';
  store.columnMapping.date = 'date';
  store.columnMapping.dateFieldOrder = 'month-first';
  store.columnMapping.amount = 'amount';
  store.columnMapping.currency = { option: 'existing-currency' as never, currencyCode: 'USD' };
  store.columnMapping.account = { option: 'existing-account' as never, accountId: 'acc-1' };
  store.columnMapping.category = { option: 'existing-category' as never, categoryId: 'cat-1' };
  store.columnMapping.transactionType = { option: 'amount-sign' as never };
};

// ----- tests -----

describe('useImportExportStore – detectDuplicates', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('sends the browser timezone in the request payload', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);

    await store.detectDuplicates();

    const resolvedTimezone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    expect(mockDetectDuplicatesApi).toHaveBeenCalledWith(expect.objectContaining({ timezone: resolvedTimezone }));
    expect(resolvedTimezone.length).toBeGreaterThan(0);
  });

  it('sends the confirmed dateFieldOrder in the columnMapping payload', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);

    await store.detectDuplicates();

    expect(mockDetectDuplicatesApi).toHaveBeenCalledWith(
      expect.objectContaining({
        columnMapping: expect.objectContaining({ dateFieldOrder: 'month-first' }),
      }),
    );
  });

  it('bails with detectError instead of calling the API when dateFieldOrder is unconfirmed', async () => {
    const store = useImportExportStore();
    seedStore(store);
    store.columnMapping.dateFieldOrder = null;
    store.currentStepKey = 'map';

    await store.detectDuplicates();

    expect(mockDetectDuplicatesApi).not.toHaveBeenCalled();
    expect(store.detectError).not.toBeNull();
    expect(store.currentStepKey).toBe('map');
  });

  it('advances to the review step on a successful detection', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);
    store.currentStepKey = 'map';

    await store.detectDuplicates();

    expect(store.currentStepKey).toBe('review');
  });

  // N-5: network error — loading resets, detect-error state set, step does not advance
  it('resets isDetectingDuplicates and sets detectError when the API rejects, step stays unchanged', async () => {
    const networkError = new Error('Network failure');
    mockDetectDuplicatesApi.mockRejectedValue(networkError);

    const store = useImportExportStore();
    seedStore(store);
    store.currentStepKey = 'map';

    await expect(store.detectDuplicates()).rejects.toThrow('Network failure');

    expect(store.isDetectingDuplicates).toBe(false);
    expect(store.detectError).not.toBeNull();
    expect(store.currentStepKey).toBe('map');
  });

  // N-5: after error→success the step advances and validRows is populated
  it('clears detectError, advances step, and populates validRows on successful re-run after network error', async () => {
    const networkError = new Error('Network failure');
    mockDetectDuplicatesApi.mockRejectedValueOnce(networkError);

    const successResponse: DetectDuplicatesResponse = {
      ...BASE_RESPONSE,
      validRows: [{ rowIndex: 0, date: '2026-01-01T00:00:00Z', amount: 100, description: 'Coffee' } as never],
    };
    mockDetectDuplicatesApi.mockResolvedValueOnce(successResponse);

    const store = useImportExportStore();
    seedStore(store);
    store.currentStepKey = 'map';

    // First call: network error
    await expect(store.detectDuplicates()).rejects.toThrow('Network failure');
    expect(store.detectError).not.toBeNull();
    expect(store.currentStepKey).toBe('map');

    // Second call: success
    await store.detectDuplicates();

    expect(store.detectError).toBeNull();
    expect(store.currentStepKey).toBe('review');
    expect(store.validRows).toHaveLength(1);
  });
});

describe('useImportExportStore – duplicate review ownership', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  // A failing race assertion can leave a one-shot response queued. Do not let
  // that response affect the next case or the remaining baseline tests.
  afterEach(() => {
    mockDetectDuplicatesApi.mockReset();
    vi.mocked(apiModule.parseCsv).mockReset();
  });

  const deferred = <T>() => {
    let resolve!: (value: T) => void;
    let reject!: (error: Error) => void;
    const promise = new Promise<T>((res, rej) => {
      resolve = res;
      reject = rej;
    });
    return { promise, resolve, reject };
  };

  const responseFor = (index: number): DetectDuplicatesResponse => {
    const row: ParsedTransactionRow = {
      rowIndex: index,
      accountName: 'Checking',
      date: '2026-01-01T00:00:00.000Z',
      amount: asCents(12345),
      description: 'fixture',
      currencyCode: 'IDR',
      transactionType: 'expense',
    };
    return {
      validRows: [row],
      invalidRows: [{ rowIndex: index + 1, errors: ['invalid'], rawData: {} }],
      duplicates: [
        {
          rowIndex: index,
          importedTransaction: row,
          existingTransaction: {
            id: 'existing-' + index,
            date: row.date,
            amount: row.amount,
            note: row.description,
            accountId: 'acc-1',
          },
          matchType: 'exact',
          confidence: 100,
        },
      ],
      unpriceableRows: [{ rowIndex: index + 2, currencyCode: 'CZK' }],
    };
  };

  const setup = () => {
    const store = useImportExportStore();
    seedStore(store);
    store.goToStep('map');
    return store;
  };

  const waitForCall = (count: number) => vi.waitFor(() => expect(mockDetectDuplicatesApi).toHaveBeenCalledTimes(count));

  const expectEmptyReview = (store: ReturnType<typeof useImportExportStore>) => {
    expect(store.hasCurrentReview).toBe(false);
    expect(store.validRows).toEqual([]);
    expect(store.invalidRows).toEqual([]);
    expect(store.duplicates).toEqual([]);
    expect(store.unpriceableRows).toEqual([]);
    expect(store.unmarkedDuplicateIndices.size).toBe(0);
  };

  it('ignores an older success while the latest request is still loading, then publishes the latest rows', async () => {
    const older = deferred<DetectDuplicatesResponse>();
    const latest = deferred<DetectDuplicatesResponse>();
    mockDetectDuplicatesApi.mockReturnValueOnce(older.promise).mockReturnValueOnce(latest.promise);
    const store = setup();
    const first = store.detectDuplicates();
    await waitForCall(1);
    const second = store.detectDuplicates();
    await waitForCall(2);

    older.resolve(responseFor(2));
    await first;
    expect(store.currentStepKey).toBe('map');
    expect(store.isDetectingDuplicates).toBe(true);
    expectEmptyReview(store);
    const response = responseFor(8);
    latest.resolve(response);
    await second;
    expect(store.currentStepKey).toBe('review');
    expect(store.hasCurrentReview).toBe(true);
    expect(store.isDetectingDuplicates).toBe(false);
    expect(store.validRows).toEqual(response.validRows);
    expect(store.invalidRows).toEqual(response.invalidRows);
    expect(store.duplicates).toEqual(response.duplicates);
    expect(store.unpriceableRows).toEqual(response.unpriceableRows);
  });

  it('ignores an older failure after latest success without resetting row decisions', async () => {
    const older = deferred<DetectDuplicatesResponse>();
    mockDetectDuplicatesApi.mockReturnValueOnce(older.promise).mockResolvedValueOnce(responseFor(8));
    const store = setup();
    const first = store.detectDuplicates();
    await waitForCall(1);
    await store.detectDuplicates();
    store.toggleDuplicateUnmark(8);
    older.reject(new Error('stale failure'));
    await expect(first).resolves.toBeUndefined();
    expect(store.detectError).toBeNull();
    expect(store.hasCurrentReview).toBe(true);
    expect(store.unmarkedDuplicateIndices.has(8)).toBe(true);
    expect(store.currentStepKey).toBe('review');
  });

  it('preserves a genuine latest rejection even if an older success arrives afterward', async () => {
    const older = deferred<DetectDuplicatesResponse>();
    const error = new Error('latest failure');
    mockDetectDuplicatesApi.mockReturnValueOnce(older.promise).mockRejectedValueOnce(error);
    const store = setup();
    const first = store.detectDuplicates();
    await waitForCall(1);
    await expect(store.detectDuplicates()).rejects.toBe(error);
    const message = store.detectError;
    expect(message).not.toBeNull();
    older.resolve(responseFor(2));
    await first;
    expect(store.detectError).toBe(message);
    expect(store.isDetectingDuplicates).toBe(false);
    expect(store.currentStepKey).toBe('map');
    expectEmptyReview(store);
  });

  it.each(['success', 'failure'] as const)('revokes pending %s on reset', async (outcome) => {
    const pending = deferred<DetectDuplicatesResponse>();
    mockDetectDuplicatesApi.mockReturnValueOnce(pending.promise);
    const store = setup();
    const operation = store.detectDuplicates();
    await waitForCall(1);
    store.reset();
    if (outcome === 'success') pending.resolve(responseFor(2));
    else pending.reject(new Error('stale failure'));
    await expect(operation).resolves.toBeUndefined();
    expect(store.currentStepKey).toBe('upload');
    expect(store.completedStepKeys.size).toBe(0);
    expect(store.detectError).toBeNull();
    expect(store.isDetectingDuplicates).toBe(false);
    expectEmptyReview(store);
  });

  it('revokes a pending response after backward wizard navigation', async () => {
    const pending = deferred<DetectDuplicatesResponse>();
    mockDetectDuplicatesApi.mockReturnValueOnce(pending.promise);
    const store = setup();
    const operation = store.detectDuplicates();
    await waitForCall(1);
    store.goBack();
    expect(store.isDetectingDuplicates).toBe(false);
    pending.resolve(responseFor(2));
    await operation;
    expect(store.currentStepKey).toBe('upload');
    expectEmptyReview(store);
  });

  it('revokes on a nested mapping edit even when reverted, and replays the latest exact payload', async () => {
    const pending = deferred<DetectDuplicatesResponse>();
    mockDetectDuplicatesApi.mockReturnValueOnce(pending.promise).mockResolvedValueOnce(responseFor(8));
    const store = setup();
    store.accountMapping = { Checking: { action: 'create-new', currentBalance: null } };
    const operation = store.detectDuplicates();
    await waitForCall(1);
    store.accountMapping.Checking = { action: 'skip' };
    store.accountMapping.Checking = { action: 'create-new', currentBalance: null };
    expect(store.isDetectingDuplicates).toBe(false);
    pending.resolve(responseFor(2));
    await operation;
    expectEmptyReview(store);
    expect(store.currentStepKey).toBe('map');

    store.columnMapping.dateFieldOrder = 'day-first';
    store.categoryMapping = { Food: { action: 'create-new' } };
    store.tagMapping = { travel: { action: 'skip' } };
    await store.detectDuplicates();
    expect(mockDetectDuplicatesApi).toHaveBeenNthCalledWith(2, {
      fileContent: store.fileContent,
      delimiter: store.detectedDelimiter,
      columnMapping: {
        date: 'date',
        dateFieldOrder: 'day-first',
        amount: 'amount',
        category: store.columnMapping.category,
        account: store.columnMapping.account,
        currency: store.columnMapping.currency,
        transactionType: store.columnMapping.transactionType,
      },
      accountMapping: store.accountMapping,
      categoryMapping: store.categoryMapping,
      tagMapping: store.tagMapping,
      timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
    });
    expect(store.hasCurrentReview).toBe(true);
    expect(store.validRows.map((row) => row.rowIndex)).toEqual([8]);
    expect(store.duplicates.map((row) => row.rowIndex)).toEqual([8]);
    expect(store.unpriceableRows.map((row) => row.rowIndex)).toEqual([10]);
    expect(store.currentStepKey).toBe('review');
  });

  it('invalidates completed review on payload change but not a duplicate toggle or balance choice', async () => {
    mockDetectDuplicatesApi.mockResolvedValueOnce(responseFor(8));
    const store = setup();
    await store.detectDuplicates();
    store.toggleDuplicateUnmark(8);
    store.recalculateBalance = !store.recalculateBalance;
    expect(store.hasCurrentReview).toBe(true);
    expect(store.unmarkedDuplicateIndices.has(8)).toBe(true);
    store.columnMapping.dateFieldOrder = 'day-first';
    expectEmptyReview(store);
    expect(store.currentStepKey).toBe('map');
  });

  it('retains current review on failed replacement but revokes it on a successful replacement', async () => {
    mockDetectDuplicatesApi.mockResolvedValueOnce(responseFor(8));
    const store = setup();
    await store.detectDuplicates();
    const originalContent = store.fileContent;
    const originalFile = { name: 'old.csv', text: () => Promise.resolve(originalContent!) } as unknown as File;
    store.uploadedFiles = [originalFile];
    const file = { name: 'new.csv', text: () => Promise.resolve('date,amount\n2026-02-01,200') } as unknown as File;
    const parse = vi.mocked(apiModule.parseCsv);
    parse.mockRejectedValueOnce(new Error('parse failure')).mockResolvedValueOnce({
      headers: ['date', 'amount'],
      preview: [{ date: '2026-02-01', amount: '200' }],
      detectedDelimiter: ',',
      totalRows: 1,
    });
    await expect(store.parseFiles({ files: [file] })).rejects.toThrow('parse failure');
    expect(store.fileContent).toBe(originalContent);
    expect(store.uploadedFiles).toEqual([originalFile]);
    expect(store.hasCurrentReview).toBe(true);
    expect(store.validRows.map((row) => row.rowIndex)).toEqual([8]);
    await store.parseFiles({ files: [file] });
    expect(store.uploadedFiles).toEqual([file]);
    expect(store.currentStepKey).toBe('map');
    expectEmptyReview(store);
  });

  it('revokes pending detection when a successful CSV replacement is published', async () => {
    const pending = deferred<DetectDuplicatesResponse>();
    mockDetectDuplicatesApi.mockReturnValueOnce(pending.promise);
    const store = setup();
    const operation = store.detectDuplicates();
    await waitForCall(1);
    const file = { name: 'new.csv', text: () => Promise.resolve('date,amount\n2026-02-01,200') } as unknown as File;
    vi.mocked(apiModule.parseCsv).mockResolvedValueOnce({
      headers: ['date', 'amount'],
      preview: [{ date: '2026-02-01', amount: '200' }],
      detectedDelimiter: ',',
      totalRows: 1,
    });
    await store.parseFiles({ files: [file] });
    expect(store.isDetectingDuplicates).toBe(false);
    pending.resolve(responseFor(2));
    await operation;
    expect(store.currentStepKey).toBe('map');
    expectEmptyReview(store);
  });

  it('marks an empty successful response as a current review', async () => {
    mockDetectDuplicatesApi.mockResolvedValueOnce(BASE_RESPONSE);
    const store = setup();
    await store.detectDuplicates();
    expect(store.hasCurrentReview).toBe(true);
    expect(store.validRows).toEqual([]);
    expect(store.currentStepKey).toBe('review');
  });
});

describe('useImportExportStore – unpriceableRows', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('stores unpriceableRows from the detect response', async () => {
    const response: DetectDuplicatesResponse = {
      ...BASE_RESPONSE,
      unpriceableRows: [
        { rowIndex: 3, currencyCode: 'CZK' },
        { rowIndex: 7, currencyCode: 'PLN' },
      ],
    };
    mockDetectDuplicatesApi.mockResolvedValue(response);

    const store = useImportExportStore();
    seedStore(store);

    await store.detectDuplicates();

    expect(store.unpriceableRows).toEqual([
      { rowIndex: 3, currencyCode: 'CZK' },
      { rowIndex: 7, currencyCode: 'PLN' },
    ]);
  });

  it('defaults unpriceableRows to [] when the field is absent from the detect response', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);

    await store.detectDuplicates();

    expect(store.unpriceableRows).toEqual([]);
  });

  it('clears unpriceableRows at the start of each detect run so stale state does not linger', async () => {
    // First run returns unpriceable rows
    mockDetectDuplicatesApi.mockResolvedValueOnce({
      ...BASE_RESPONSE,
      unpriceableRows: [{ rowIndex: 1, currencyCode: 'CZK' }],
    });
    // Second run returns a clean response (no unpriceableRows field)
    mockDetectDuplicatesApi.mockResolvedValueOnce(BASE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);

    await store.detectDuplicates();
    expect(store.unpriceableRows).toHaveLength(1);

    await store.detectDuplicates();
    expect(store.unpriceableRows).toHaveLength(0);
  });

  it('reset clears unpriceableRows', async () => {
    mockDetectDuplicatesApi.mockResolvedValue({
      ...BASE_RESPONSE,
      unpriceableRows: [{ rowIndex: 2, currencyCode: 'HUF' }],
    });

    const store = useImportExportStore();
    seedStore(store);
    await store.detectDuplicates();
    expect(store.unpriceableRows).toHaveLength(1);

    store.reset();

    expect(store.unpriceableRows).toHaveLength(0);
  });
});

describe('useImportExportStore – executeImport async payload', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('passes skipUnpriceableIndices to the API on the skip path', async () => {
    mockDetectDuplicatesApi.mockResolvedValue({
      ...BASE_RESPONSE,
      unpriceableRows: [
        { rowIndex: 3, currencyCode: 'CZK' },
        { rowIndex: 7, currencyCode: 'PLN' },
      ],
    });
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);
    await store.detectDuplicates();

    await store.executeImport({ skipUnpriceableIndices: [3, 7] });

    expect(mockExecuteImportApi).toHaveBeenCalledWith(expect.objectContaining({ skipUnpriceableIndices: [3, 7] }));
  });

  it('omits skipUnpriceableIndices from the API payload when not provided (normal import path)', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);
    await store.detectDuplicates();

    await store.executeImport();

    expect(mockExecuteImportApi).toHaveBeenCalledWith(expect.objectContaining({ skipUnpriceableIndices: undefined }));
  });

  it('sends the async payload (raw fileContent + mapping + timezone), never pre-parsed validRows', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);
    await store.detectDuplicates();

    await store.executeImport();

    const payload = mockExecuteImportApi.mock.calls[0]![0];
    // The worker re-parses server-side, so the request carries the raw file + the
    // built columnMapping config, the per-entity mappings, the skip indices, and
    // the browser timezone — but NOT pre-parsed validRows or the removed
    // defaultAccountId / defaultCategoryId (the backend derives those now).
    expect(payload).toEqual(
      expect.objectContaining({
        fileContent: store.fileContent,
        delimiter: store.detectedDelimiter,
        columnMapping: expect.any(Object),
        accountMapping: store.accountMapping,
        categoryMapping: store.categoryMapping,
        skipDuplicateIndices: expect.any(Array),
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      }),
    );
    expect(payload).not.toHaveProperty('validRows');
    expect(payload).not.toHaveProperty('defaultAccountId');
    expect(payload).not.toHaveProperty('defaultCategoryId');
  });

  it('arms the progress watchdog with the returned jobId and advances the wizard to results', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockResolvedValue({ jobId: 'job-xyz' });

    const store = useImportExportStore();
    seedStore(store);
    await store.detectDuplicates();

    await store.executeImport();

    // Job accepted: the watchdog is started with the server's jobId seeded into
    // the initial (queued) progress, and the wizard moves to the results step.
    expect(mockJobProgressStart).toHaveBeenCalledWith({
      initialProgress: expect.objectContaining({ jobId: 'job-xyz', status: 'queued' }),
    });
    expect(store.currentStepKey).toBe('results');
  });
});

describe('useImportExportStore – import completion cache invalidation', () => {
  // Cache invalidation no longer runs inline in executeImport — it runs in the
  // watchdog's onComplete when the job reports `completed`. These tests drive that
  // callback directly via the captured config.
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('invalidates transactionChange-prefixed queries on job completion', async () => {
    const invalidateSpy = vi.spyOn(sharedQueryClient, 'invalidateQueries');

    useImportExportStore();
    await fireOnComplete();

    // All transaction-change queries (widgets, analytics, records, accounts, balances, etc.)
    // must be invalidated so views reflect newly imported transactions.
    expect(invalidateSpy).toHaveBeenCalledWith(
      expect.objectContaining({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] }),
    );
  });

  it('invalidates currencies-prefixed queries on job completion', async () => {
    const invalidateSpy = vi.spyOn(sharedQueryClient, 'invalidateQueries');

    useImportExportStore();
    await fireOnComplete();

    // Import can connect new user currencies; invalidate the whole currencies prefix
    // so userCurrencies, allCurrencies, baseCurrency and rate queries all refresh.
    expect(invalidateSpy).toHaveBeenCalledWith(
      expect.objectContaining({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.currencies] }),
    );
  });

  it('invalidates categoriesByAccount queries on job completion', async () => {
    const invalidateSpy = vi.spyOn(sharedQueryClient, 'invalidateQueries');

    useImportExportStore();
    await fireOnComplete();

    // Import can create new categories; categoriesByAccount has no prefix so it
    // must be explicitly invalidated (not covered by transactionChange).
    expect(invalidateSpy).toHaveBeenCalledWith(
      expect.objectContaining({ queryKey: VUE_QUERY_CACHE_KEYS.categoriesByAccount }),
    );
  });

  it('invalidates the payees list on job completion', async () => {
    const invalidateSpy = vi.spyOn(sharedQueryClient, 'invalidateQueries');

    useImportExportStore();
    await fireOnComplete();

    // Import can create payees (mapped payee column) and always shifts the
    // transaction-count stats on the payee list; payeesList has no shared prefix
    // so it must be invalidated explicitly (not covered by transactionChange).
    expect(invalidateSpy).toHaveBeenCalledWith(expect.objectContaining({ queryKey: VUE_QUERY_CACHE_KEYS.payeesList }));
  });

  it('does not invalidate caches when enqueuing the job fails (no completion)', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockRejectedValue(new Error('Import failed'));

    const invalidateSpy = vi.spyOn(sharedQueryClient, 'invalidateQueries');

    const store = useImportExportStore();
    seedStore(store);
    await store.detectDuplicates();

    // The enqueue failure is handled internally (no re-throw) and the job never
    // reaches `completed`, so onComplete never runs and nothing is invalidated.
    await store.executeImport();

    expect(invalidateSpy).not.toHaveBeenCalled();
  });
});

describe('useImportExportStore – categories store refresh on completion', () => {
  // The conditional loadCategories refresh moved into the watchdog's onComplete,
  // gated on summary.categoriesCreated. Drive that callback to exercise it.
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('calls loadCategories when the completed import created new categories', async () => {
    const mockLoadCategories = vi.fn();
    vi.mocked(useCategoriesStore).mockReturnValue({ loadCategories: mockLoadCategories } as never);

    useImportExportStore();
    await fireOnComplete({ categoriesCreated: 2 });

    // The Pinia categories store is not VueQuery-backed, so invalidateQueries
    // alone won't refresh it — loadCategories must be called explicitly so
    // newly-created categories appear in pickers without a full page reload.
    expect(mockLoadCategories).toHaveBeenCalledOnce();
  });

  it('does not call loadCategories when no categories were created', async () => {
    const mockLoadCategories = vi.fn();
    vi.mocked(useCategoriesStore).mockReturnValue({ loadCategories: mockLoadCategories } as never);

    useImportExportStore();
    await fireOnComplete({ categoriesCreated: 0 });

    expect(mockLoadCategories).not.toHaveBeenCalled();
  });

  it('does not call loadCategories when enqueuing the job fails (no completion)', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockRejectedValue(new Error('Import failed'));

    const mockLoadCategories = vi.fn();
    vi.mocked(useCategoriesStore).mockReturnValue({ loadCategories: mockLoadCategories } as never);

    const store = useImportExportStore();
    seedStore(store);
    await store.detectDuplicates();

    // Enqueue failure short-circuits before the job exists, so onComplete (and
    // therefore the categories refresh) never runs.
    await store.executeImport();

    expect(mockLoadCategories).not.toHaveBeenCalled();
  });
});

describe('useImportExportStore – executeImport tagMapping inclusion', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('includes tagMapping in the request when a tags column is mapped', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);
    store.columnMapping.tags = { option: 'map-data-source-column' as never, columnName: 'labels' };
    store.uniqueTagsInCSV = ['Food'];
    store.tagMapping = { Food: { action: 'create-new' } };
    await store.detectDuplicates();

    await store.executeImport();

    expect(mockExecuteImportApi).toHaveBeenCalledWith(
      expect.objectContaining({ tagMapping: { Food: { action: 'create-new' } } }),
    );
  });

  // Regression for B1: deselecting the tags column must not leak stale tagMapping,
  // otherwise the backend creates tags the user opted out of.
  it('omits tagMapping from the request when the tags column is deselected, even if stale tagMapping lingers', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);
    // Tags column is NOT set, but a stale mapping is present from a prior selection.
    store.columnMapping.tags = null;
    store.tagMapping = { OrphanTag: { action: 'create-new' } };
    await store.detectDuplicates();

    await store.executeImport();

    expect(mockExecuteImportApi).toHaveBeenCalledWith(expect.objectContaining({ tagMapping: undefined }));
  });
});

describe('useImportExportStore – execute error handling', () => {
  // The two real failure modes of the async import:
  //   1. enqueue failure — the execute POST itself rejects, surfaced via the
  //      watchdog's setExecuteError; the wizard must NOT advance off `review`.
  //   2. job failure — the enqueued job later reports `failed`, surfaced via the
  //      watchdog's `progress`/`executeError` (driven here through the captured
  //      onFailure callback). The old `importError`/`importResult` refs are gone.
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('records the error and stays on review when enqueuing the job fails', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockRejectedValue(new Error('Import failed'));

    const store = useImportExportStore();
    seedStore(store);
    await store.detectDuplicates();
    expect(store.currentStepKey).toBe('review');

    // The store no longer re-throws on an enqueue failure; it sets the terminal
    // error via the watchdog and leaves the user on `review` to retry.
    await store.executeImport();

    expect(mockJobProgressSetExecuteError).toHaveBeenCalledWith(expect.any(String));
    expect(store.executeError).not.toBeNull();
    // Wizard must not advance to results, and the watchdog must not be armed.
    expect(store.currentStepKey).toBe('review');
    expect(mockJobProgressStart).not.toHaveBeenCalled();
  });

  it('does not arm the watchdog or advance when the column mapping cannot be built', async () => {
    const store = useImportExportStore();
    // No seedStore: an empty mapping makes toColumnMappingConfig return null, so
    // executeImport bails early with a terminal error before ever calling the API.
    await store.executeImport();

    expect(mockExecuteImportApi).not.toHaveBeenCalled();
    expect(mockJobProgressSetExecuteError).toHaveBeenCalledWith(expect.any(String));
    expect(mockJobProgressStart).not.toHaveBeenCalled();
  });

  it('surfaces a failed job via progress/executeError once the job reports failure', async () => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);

    const store = useImportExportStore();
    seedStore(store);
    await store.detectDuplicates();
    await store.executeImport();

    // The job was accepted, so the wizard is on results with the watchdog armed.
    expect(store.currentStepKey).toBe('results');

    // Simulate the watchdog observing a terminal `failed` payload: it updates its
    // `progress` ref and runs onFailure. The store exposes that failure through
    // `progress` (status === 'failed') rather than the removed importError ref.
    const failedPayload = {
      jobId: 'job-1',
      status: 'failed' as const,
      processedCount: 0,
      totalCount: 0,
      error: 'Worker blew up',
    };
    mockJobProgress.value = failedPayload;
    await capturedJobProgressConfig!.onFailure(failedPayload as never);

    expect(store.progress).toEqual(expect.objectContaining({ status: 'failed', error: 'Worker blew up' }));
  });

  it('reset clears the watchdog error and stops the watchdog', () => {
    const store = useImportExportStore();

    store.reset();

    // reset() tears the watchdog down and clears its terminal error.
    expect(mockJobProgressStop).toHaveBeenCalled();
    expect(mockJobProgressSetExecuteError).toHaveBeenCalledWith(null);
    expect(store.executeError).toBeNull();
  });
});

describe('useImportExportStore – isMapStepValid', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('is true when every required field has both a method and its decision', () => {
    const store = useImportExportStore();
    seedStore(store);

    expect(store.isMapStepValid).toBe(true);
  });

  // The wizard forces an explicit date-format confirmation: a mapped date
  // column alone must not let Next through.
  it('is false until the user confirms the dateFieldOrder', () => {
    const store = useImportExportStore();
    seedStore(store);

    store.columnMapping.dateFieldOrder = null;
    expect(store.isMapStepValid).toBe(false);

    store.columnMapping.dateFieldOrder = 'day-first';
    expect(store.isMapStepValid).toBe(true);
  });

  // Regression: picking a category method without selecting a CSV column must NOT let Next through.
  it('is false when category uses a CSV-column method but no column is selected', () => {
    const store = useImportExportStore();
    seedStore(store);

    store.columnMapping.category = { option: CategoryOptionValue.createNewCategories, columnName: '' };
    expect(store.isMapStepValid).toBe(false);

    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: '' };
    expect(store.isMapStepValid).toBe(false);

    // Choosing the column resolves it.
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };
    expect(store.isMapStepValid).toBe(true);
  });

  it('is false when account or currency from-column methods have no column selected', () => {
    const store = useImportExportStore();
    seedStore(store);

    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: '' };
    expect(store.isMapStepValid).toBe(false);

    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.columnMapping.currency = { option: CurrencyOptionValue.dataSourceColumn, columnName: '' };
    expect(store.isMapStepValid).toBe(false);
  });

  it('is false when transaction-type from-column lacks a column or either value list', () => {
    const store = useImportExportStore();
    seedStore(store);

    store.columnMapping.transactionType = {
      option: TransactionTypeOptionValue.dataSourceColumn,
      columnName: 'type',
      incomeValues: [],
      expenseValues: [],
    };
    expect(store.isMapStepValid).toBe(false);

    store.columnMapping.transactionType = {
      option: TransactionTypeOptionValue.dataSourceColumn,
      columnName: 'type',
      incomeValues: ['Ingreso'],
      expenseValues: ['Gasto'],
    };
    expect(store.isMapStepValid).toBe(true);
  });
});

describe('useImportExportStore – per-step resolve validity', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('accounts step: true when all resolved, false when a link row has an empty id', () => {
    const store = useImportExportStore();
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.uniqueAccountsInCSV = [
      { name: 'Checking', currency: 'USD' },
      { name: 'Savings', currency: 'USD' },
    ] as SourceAccount[];

    store.accountMapping = {
      Checking: { action: 'link-existing', accountId: 'acc-1' },
      Savings: { action: 'create-new', currentBalance: null },
    };
    expect(store.isResolveAccountsStepValid).toBe(true);

    // A link-existing row with an empty target id is not fully resolved.
    store.accountMapping = {
      Checking: { action: 'link-existing', accountId: '' },
      Savings: { action: 'create-new', currentBalance: null },
    };
    expect(store.isResolveAccountsStepValid).toBe(false);
  });

  it('accounts step: skip counts as a complete decision', () => {
    const store = useImportExportStore();
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.uniqueAccountsInCSV = [
      { name: 'Checking', currency: 'USD' },
      { name: 'Savings', currency: 'USD' },
    ] as SourceAccount[];

    store.accountMapping = {
      Checking: { action: 'link-existing', accountId: 'acc-1' },
      Savings: { action: 'skip' },
    };
    expect(store.isResolveAccountsStepValid).toBe(true);
  });

  it('categories step: true when all resolved, false when a link row has an empty id', () => {
    const store = useImportExportStore();
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };
    store.uniqueCategoriesInCSV = ['Food', 'Travel'];

    store.categoryMapping = {
      Food: { action: 'link-existing', categoryId: 'cat-1' },
      Travel: { action: 'create-new' },
    };
    expect(store.isResolveCategoriesStepValid).toBe(true);

    store.categoryMapping = {
      Food: { action: 'link-existing', categoryId: '' },
      Travel: { action: 'create-new' },
    };
    expect(store.isResolveCategoriesStepValid).toBe(false);
  });

  it('categories step: tag skip counts as resolved; a link row with an empty id does not', () => {
    const store = useImportExportStore();
    store.columnMapping.tags = { option: TagOptionValue.mapDataSourceColumn, columnName: 'labels' };
    store.uniqueTagsInCSV = ['urgent', 'work'];

    // skip is a complete decision, on par with create-new / a linked id.
    store.tagMapping = {
      urgent: { action: 'skip' },
      work: { action: 'link-existing', tagId: 'tag-1' },
    };
    expect(store.isResolveCategoriesStepValid).toBe(true);

    store.tagMapping = {
      urgent: { action: 'skip' },
      work: { action: 'link-existing', tagId: '' },
    };
    expect(store.isResolveCategoriesStepValid).toBe(false);
  });

  it('extraction failure blocks both resolve steps even when the unique lists are empty', () => {
    const store = useImportExportStore();
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };

    // A failed extraction leaves the unique lists empty; `.every()` over an empty
    // list must not read as "all resolved" while the error is showing.
    store.extractError = 'Account "Monobank" has transactions with multiple currencies';
    expect(store.isResolveAccountsStepValid).toBe(false);
    expect(store.isResolveCategoriesStepValid).toBe(false);

    store.extractError = null;
    expect(store.isResolveAccountsStepValid).toBe(true);
    expect(store.isResolveCategoriesStepValid).toBe(true);
  });

  it('ignores stale decisions for inactive methods but still gates a tag-only resolve step', () => {
    const store = useImportExportStore();
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.columnMapping.category = { option: CategoryOptionValue.createNewCategories, columnName: 'category' };
    store.uniqueAccountsInCSV = [{ name: 'Synthetic account', currency: 'IDR' }];
    store.uniqueCategoriesInCSV = ['Synthetic category'];
    store.uniqueTagsInCSV = ['Synthetic tag'];
    store.accountMapping = { 'Synthetic account': { action: 'link-existing', accountId: '' } };
    store.categoryMapping = { 'Synthetic category': { action: 'link-existing', categoryId: '' } };
    store.tagMapping = { 'Synthetic tag': { action: 'skip' } };
    store.extractError = 'Synthetic unresolved sources';

    expect(store.isResolveAccountsStepValid).toBe(false);
    expect(store.isResolveCategoriesStepValid).toBe(false);
    store.columnMapping.account = null;
    store.columnMapping.category = null;
    expect(store.isResolveAccountsStepValid).toBe(true);
    expect(store.isResolveCategoriesStepValid).toBe(true);

    store.columnMapping.tags = { option: TagOptionValue.mapDataSourceColumn, columnName: 'tags' };
    expect(store.visibleSteps.map(({ key }) => key)).toEqual([
      'upload',
      'map',
      'resolve-categories',
      'review',
      'results',
    ]);
    expect(store.isResolveCategoriesStepValid).toBe(false);
    store.extractError = null;
    expect(store.isResolveCategoriesStepValid).toBe(true);

    // Decisions for inactive methods are neither used by the active gate nor erased by it.
    expect(store.accountMapping['Synthetic account']).toEqual({ action: 'link-existing', accountId: '' });
    expect(store.categoryMapping['Synthetic category']).toEqual({ action: 'link-existing', categoryId: '' });
    expect(store.tagMapping['Synthetic tag']).toEqual({ action: 'skip' });
    expect(store.hasCurrentReview).toBe(false);
  });

  it('the two steps gate independently: unresolved categories never block the accounts step', () => {
    const store = useImportExportStore();
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };
    store.uniqueAccountsInCSV = [{ name: 'Checking', currency: 'USD' }] as SourceAccount[];
    store.uniqueCategoriesInCSV = ['Food'];
    store.accountMapping = { Checking: { action: 'create-new', currentBalance: null } };

    expect(store.isResolveAccountsStepValid).toBe(true);
    expect(store.isResolveCategoriesStepValid).toBe(false);
  });
});

describe('useImportExportStore – resolve-step flags & visibleSteps', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  const stepKeys = (store: ReturnType<typeof useImportExportStore>) => store.visibleSteps.map((s) => s.key);

  it('category map-from-column adds only the categories resolve step', () => {
    const store = useImportExportStore();
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };

    expect(store.needsCategoriesResolveStep).toBe(true);
    expect(store.needsAccountResolution).toBe(false);
    expect(stepKeys(store)).toEqual(['upload', 'map', 'resolve-categories', 'review', 'results']);
  });

  it('category create-new adds only the categories resolve step', () => {
    const store = useImportExportStore();
    store.columnMapping.category = { option: CategoryOptionValue.createNewCategories, columnName: 'category' };

    expect(store.needsCategoriesResolveStep).toBe(true);
    expect(stepKeys(store)).toContain('resolve-categories');
    expect(stepKeys(store)).not.toContain('resolve-accounts');
  });

  it('account from-column adds only the accounts resolve step', () => {
    const store = useImportExportStore();
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };

    expect(store.needsAccountResolution).toBe(true);
    expect(store.needsCategoriesResolveStep).toBe(false);
    expect(stepKeys(store)).toEqual(['upload', 'map', 'resolve-accounts', 'review', 'results']);
  });

  it('tags map-from-column adds only the categories resolve step', () => {
    const store = useImportExportStore();
    store.columnMapping.tags = { option: TagOptionValue.mapDataSourceColumn, columnName: 'labels' };

    expect(store.needsCategoriesResolveStep).toBe(true);
    expect(stepKeys(store)).toContain('resolve-categories');
    expect(stepKeys(store)).not.toContain('resolve-accounts');
  });

  it('accounts and categories from columns show both resolve steps, accounts first', () => {
    const store = useImportExportStore();
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };

    expect(stepKeys(store)).toEqual(['upload', 'map', 'resolve-accounts', 'resolve-categories', 'review', 'results']);
  });

  it('currency from-column does NOT add a resolve step', () => {
    const store = useImportExportStore();
    store.columnMapping.currency = { option: CurrencyOptionValue.dataSourceColumn, columnName: 'currency' };

    expect(store.needsAccountResolution).toBe(false);
    expect(store.needsCategoriesResolveStep).toBe(false);
    expect(stepKeys(store)).toEqual(['upload', 'map', 'review', 'results']);
  });

  it('transaction-type from-column does NOT add a resolve step', () => {
    const store = useImportExportStore();
    store.columnMapping.transactionType = {
      option: TransactionTypeOptionValue.dataSourceColumn,
      columnName: 'type',
      incomeValues: ['Ingreso'],
      expenseValues: ['Gasto'],
    };

    expect(store.needsAccountResolution).toBe(false);
    expect(store.needsCategoriesResolveStep).toBe(false);
    expect(stepKeys(store)).toEqual(['upload', 'map', 'review', 'results']);
  });
});

describe('useImportExportStore – skipped accounts', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  /**
   * Both account and category read from CSV columns, over four rows:
   * `Shared` is used by both accounts, `Food` only by Checking, `Travel` only by Savings.
   */
  const seedAccountAndCategoryColumns = (store: ReturnType<typeof useImportExportStore>) => {
    seedStore(store);
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };
    store.csvDataRowHeaders = ['date', 'amount', 'account', 'category'];
    store.csvDataRows = [
      ['2026-01-01', '10', 'Checking', 'Food'],
      ['2026-01-02', '20', 'Checking', ' Shared '],
      ['2026-01-03', '30', 'Savings', 'Travel'],
      ['2026-01-04', '40', 'Savings', 'Shared'],
    ];
    store.uniqueAccountsInCSV = [
      { name: 'Checking', currency: 'USD' },
      { name: 'Savings', currency: 'USD' },
    ] as SourceAccount[];
    store.uniqueCategoriesInCSV = ['Food', 'Shared', 'Travel'];
  };

  it('drops rows of a skipped account from importSummary.willImport', () => {
    const store = useImportExportStore();
    seedAccountAndCategoryColumns(store);
    store.totalRows = 3;
    store.validRows = [
      { rowIndex: 0, accountName: 'Checking' },
      { rowIndex: 1, accountName: 'Savings' },
      { rowIndex: 2, accountName: 'Savings' },
    ] as ParsedTransactionRow[];

    expect(store.importSummary.willImport).toBe(3);

    store.accountMapping = {
      Checking: { action: 'create-new', currentBalance: null },
      Savings: { action: 'skip' },
    };

    expect(store.importSummary.willImport).toBe(1);
    // The parse-level counters describe the file, not the user's skip choices.
    expect(store.importSummary.validRows).toBe(3);
  });

  it('keeps review counts and execute skip indices aligned across duplicate toggles and account skips', async () => {
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);
    const store = useImportExportStore();
    seedAccountAndCategoryColumns(store);
    store.totalRows = 5;
    const makeRow = (rowIndex: number, accountName: string): ParsedTransactionRow => ({
      rowIndex,
      accountName,
      date: '2026-01-01T00:00:00.000Z',
      amount: asCents(12345),
      description: 'fixture',
      currencyCode: 'IDR',
      transactionType: 'expense',
    });
    store.validRows = [makeRow(2, 'Checking'), makeRow(5, 'Checking'), makeRow(8, 'Savings'), makeRow(11, 'Savings')];
    store.invalidRows = [{ rowIndex: 14, errors: ['invalid'], rawData: {} }];
    store.duplicates = [store.validRows[1]!, store.validRows[2]!].map((row) => ({
      rowIndex: row.rowIndex,
      importedTransaction: row,
      existingTransaction: {
        id: 'existing-' + row.rowIndex,
        date: row.date,
        amount: row.amount,
        note: row.description,
        accountId: 'acc-1',
      },
      matchType: 'exact',
      confidence: 100,
    }));
    store.accountMapping = { Savings: { action: 'skip' } };
    expect(store.importSummary).toEqual({ totalRows: 5, validRows: 4, invalidRows: 1, duplicates: 2, willImport: 1 });

    store.toggleDuplicateUnmark(5);
    expect(store.importSummary).toEqual({ totalRows: 5, validRows: 4, invalidRows: 1, duplicates: 1, willImport: 2 });
    await store.executeImport({ skipUnpriceableIndices: [14] });
    expect(mockExecuteImportApi).toHaveBeenCalledExactlyOnceWith(
      expect.objectContaining({
        skipDuplicateIndices: [8],
        skipUnpriceableIndices: [14],
        accountMapping: { Savings: { action: 'skip' } },
        fileContent: store.fileContent,
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      }),
    );
    expect(mockExecuteImportApi.mock.calls[0]![0]).not.toHaveProperty('validRows');
    expect(store.validRows.map((row) => row.rowIndex)).toEqual([2, 5, 8, 11]);
    expect(store.duplicates.map((row) => row.rowIndex)).toEqual([5, 8]);
  });

  it('projects only visible category and tag decisions without deleting stored choices', async () => {
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);
    const store = useImportExportStore();
    seedAccountAndCategoryColumns(store);
    store.columnMapping.tags = { option: TagOptionValue.mapDataSourceColumn, columnName: 'labels' };
    store.csvDataRowHeaders = ['date', 'amount', 'account', 'category', 'labels'];
    store.csvDataRows = [
      ['2026-01-01', '10', 'Checking', 'Food', 'food; shared'],
      ['2026-01-02', '20', 'Savings', 'Travel', 'travel; shared'],
    ];
    store.uniqueTagsInCSV = ['food', 'shared', 'travel'];
    store.accountMapping = { Savings: { action: 'skip' } };
    store.categoryMapping = { Food: { action: 'create-new' }, Travel: { action: 'create-new' } };
    store.tagMapping = { food: { action: 'create-new' }, shared: { action: 'skip' }, travel: { action: 'create-new' } };

    await store.executeImport();
    expect(mockExecuteImportApi).toHaveBeenNthCalledWith(
      1,
      expect.objectContaining({
        categoryMapping: { Food: { action: 'create-new' } },
        tagMapping: { food: { action: 'create-new' }, shared: { action: 'skip' } },
      }),
    );
    expect(store.categoryMapping.Travel).toEqual({ action: 'create-new' });
    expect(store.tagMapping.travel).toEqual({ action: 'create-new' });

    store.accountMapping = {};
    store.columnMapping.tags = null;
    await store.executeImport();
    expect(mockExecuteImportApi).toHaveBeenNthCalledWith(
      2,
      expect.objectContaining({
        categoryMapping: { Food: { action: 'create-new' }, Travel: { action: 'create-new' } },
        tagMapping: undefined,
      }),
    );
    expect(store.tagMapping.travel).toEqual({ action: 'create-new' });
  });

  it('hides categories used only by skipped accounts and restores them on unskip', () => {
    const store = useImportExportStore();
    seedAccountAndCategoryColumns(store);

    expect(store.visibleCategoriesToResolve).toEqual(['Food', 'Shared', 'Travel']);

    store.accountMapping = { Savings: { action: 'skip' } };

    expect(store.skippedAccountNames).toEqual(['Savings']);
    expect(store.visibleCategoriesToResolve).toEqual(['Food', 'Shared']);

    store.accountMapping = { Savings: { action: 'create-new', currentBalance: null } };

    expect(store.visibleCategoriesToResolve).toEqual(['Food', 'Shared', 'Travel']);
  });

  it('keeps the full category list when the account column is not a data-source column', () => {
    const store = useImportExportStore();
    seedAccountAndCategoryColumns(store);
    store.columnMapping.account = { option: AccountOptionValue.existingAccount, accountId: 'acc-1' };
    store.accountMapping = { Savings: { action: 'skip' } };

    expect(store.visibleCategoriesToResolve).toEqual(['Food', 'Shared', 'Travel']);
  });

  it('categories step validity ignores categories hidden by a skipped account', () => {
    const store = useImportExportStore();
    seedAccountAndCategoryColumns(store);
    store.categoryMapping = { Food: { action: 'create-new' }, Shared: { action: 'create-new' } };

    expect(store.isResolveCategoriesStepValid).toBe(false);

    store.accountMapping = { Savings: { action: 'skip' } };

    expect(store.isResolveCategoriesStepValid).toBe(true);
  });

  it('prunes hidden category mappings from the execute payload but keeps skipped accounts', async () => {
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);

    const store = useImportExportStore();
    seedAccountAndCategoryColumns(store);
    store.accountMapping = {
      Checking: { action: 'create-new', currentBalance: null },
      Savings: { action: 'skip' },
    };
    store.categoryMapping = {
      Food: { action: 'create-new' },
      Shared: { action: 'create-new' },
      Travel: { action: 'create-new' },
    };

    await store.executeImport();

    const payload = mockExecuteImportApi.mock.calls[0]![0];
    expect(payload.categoryMapping).toEqual({
      Food: { action: 'create-new' },
      Shared: { action: 'create-new' },
    });
    expect(payload.accountMapping).toEqual({
      Checking: { action: 'create-new', currentBalance: null },
      Savings: { action: 'skip' },
    });
  });

  /**
   * Account and tags read from CSV columns, over three rows: `shared` is used by
   * both accounts, `travel` only by Savings. One cell carries two names so the
   * comma split matches the backend's `splitTagCell`.
   */
  const seedAccountAndTagColumns = (store: ReturnType<typeof useImportExportStore>) => {
    seedStore(store);
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.columnMapping.tags = { option: TagOptionValue.mapDataSourceColumn, columnName: 'labels' };
    store.csvDataRowHeaders = ['date', 'amount', 'account', 'labels'];
    store.csvDataRows = [
      ['2026-01-01', '10', 'Checking', 'food; shared'],
      ['2026-01-02', '20', 'Savings', 'travel'],
      ['2026-01-03', '30', 'Savings', 'shared'],
    ];
    store.uniqueAccountsInCSV = [
      { name: 'Checking', currency: 'USD' },
      { name: 'Savings', currency: 'USD' },
    ] as SourceAccount[];
    store.uniqueTagsInCSV = ['food', 'shared', 'travel'];
  };

  it('hides tags used only by skipped accounts and restores them on unskip', () => {
    const store = useImportExportStore();
    seedAccountAndTagColumns(store);

    expect(store.visibleTagsToResolve).toEqual(['food', 'shared', 'travel']);

    store.accountMapping = { Savings: { action: 'skip' } };

    expect(store.visibleTagsToResolve).toEqual(['food', 'shared']);

    store.accountMapping = { Savings: { action: 'create-new', currentBalance: null } };

    expect(store.visibleTagsToResolve).toEqual(['food', 'shared', 'travel']);
  });

  it('categories step validity ignores tags hidden by a skipped account', () => {
    const store = useImportExportStore();
    seedAccountAndTagColumns(store);
    store.tagMapping = { food: { action: 'create-new' }, shared: { action: 'skip' } };

    expect(store.isResolveCategoriesStepValid).toBe(false);

    store.accountMapping = { Savings: { action: 'skip' } };

    expect(store.isResolveCategoriesStepValid).toBe(true);
  });

  it('prunes hidden tag mappings from the execute payload', async () => {
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);

    const store = useImportExportStore();
    seedAccountAndTagColumns(store);
    store.accountMapping = {
      Checking: { action: 'create-new', currentBalance: null },
      Savings: { action: 'skip' },
    };
    store.tagMapping = {
      food: { action: 'create-new' },
      shared: { action: 'create-new' },
      travel: { action: 'create-new' },
    };

    await store.executeImport();

    expect(mockExecuteImportApi.mock.calls[0]![0].tagMapping).toEqual({
      food: { action: 'create-new' },
      shared: { action: 'create-new' },
    });
  });
});

describe('useImportExportStore – parseFiles', () => {
  const mockParseCsvApi = vi.mocked(apiModule.parseCsv);

  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  /** Minimal File stand-in: parseFiles reads `.name` and calls `.text()` (via the merge util). */
  const fakeFile = (content: string, name = 'test.csv') =>
    ({ name, text: () => Promise.resolve(content) }) as unknown as File;

  const deferred = <T>() => {
    let resolve!: (value: T) => void;
    let reject!: (reason: unknown) => void;
    const promise = new Promise<T>((res, rej) => {
      resolve = res;
      reject = rej;
    });
    return { promise, resolve, reject };
  };

  type ParseResponse = Awaited<ReturnType<typeof apiModule.parseCsv>>;
  const responseFor = (amount: string, headers = ['date', 'amount']): ParseResponse => ({
    headers,
    preview: [{ date: '2026-01-01', amount }],
    detectedDelimiter: ',',
    totalRows: 1,
  });

  // Snapshot plain data, not live Vue proxies. Include the positional headers,
  // full rows, mapping, fingerprint and wizard transition in every comparison.
  const uploadSnapshot = (store: ReturnType<typeof useImportExportStore>) =>
    JSON.stringify({
      files: store.uploadedFiles.map((file) => file.name),
      content: store.fileContent,
      rows: store.csvDataRows,
      rowHeaders: store.csvDataRowHeaders,
      headers: store.csvHeaders,
      preview: store.csvPreview,
      fingerprint: store.headersFingerprint,
      delimiter: store.detectedDelimiter,
      totalRows: store.totalRows,
      match: store.columnMatch,
      mapping: store.columnMapping,
      step: store.currentStepKey,
      completed: [...store.completedStepKeys],
    });

  it('does not publish or parse an older file whose read finishes after a newer upload', async () => {
    const store = useImportExportStore();
    const read = deferred<string>();
    const text = vi.fn(() => read.promise);
    const olderFile = { name: 'older.csv', text } as unknown as File;
    const newerFile = fakeFile('date,amount\n2026-01-01,200', 'newer.csv');
    mockParseCsvApi.mockResolvedValue(responseFor('200'));

    const older = store.parseFiles({ files: [olderFile] });
    await vi.waitFor(() => expect(text).toHaveBeenCalledTimes(1));
    await store.parseFiles({ files: [newerFile] });
    const published = uploadSnapshot(store);

    read.resolve('date,amount\n2026-01-01,100');
    await older;

    expect(mockParseCsvApi).toHaveBeenCalledTimes(1);
    expect(store.uploadedFiles.map((file) => file.name)).toEqual(['newer.csv']);
    expect(store.fileContent).toContain('200');
    expect(store.csvDataRows).toEqual([['2026-01-01', '200']]);
    expect(uploadSnapshot(store)).toBe(published);
  });

  it('ignores an older backend parse that resolves after the newer upload', async () => {
    const store = useImportExportStore();
    const pending = deferred<ParseResponse>();
    mockParseCsvApi.mockReturnValueOnce(pending.promise).mockResolvedValueOnce(responseFor('200'));
    const older = store.parseFiles({ files: [fakeFile('date,amount,type\n2026-01-01,100,Income', 'older.csv')] });
    await vi.waitFor(() => expect(mockParseCsvApi).toHaveBeenCalledTimes(1));
    const beforeNewer = uploadSnapshot(store);
    await store.parseFiles({ files: [fakeFile('date,amount\n2026-01-01,200', 'newer.csv')] });
    const published = uploadSnapshot(store);

    pending.resolve(responseFor('100', ['date', 'amount', 'type']));
    await older;

    expect(JSON.parse(beforeNewer).content).toBeNull();
    expect(store.csvHeaders).toEqual(['date', 'amount']);
    expect(store.csvPreview).toEqual([{ date: '2026-01-01', amount: '200' }]);
    expect(store.currentStepKey).toBe('map');
    expect(uploadSnapshot(store)).toBe(published);
  });

  it('suppresses a stale parse rejection but propagates the newest rejection', async () => {
    const store = useImportExportStore();
    const initial = uploadSnapshot(store);
    const olderResponse = deferred<ParseResponse>();
    const newerResponse = deferred<ParseResponse>();
    mockParseCsvApi.mockReturnValueOnce(olderResponse.promise).mockReturnValueOnce(newerResponse.promise);
    const older = store.parseFiles({ files: [fakeFile('date,amount\n2026-01-01,100', 'older.csv')] });
    await vi.waitFor(() => expect(mockParseCsvApi).toHaveBeenCalledTimes(1));
    const newer = store.parseFiles({ files: [fakeFile('date,amount\n2026-01-01,200', 'newer.csv')] });
    await vi.waitFor(() => expect(mockParseCsvApi).toHaveBeenCalledTimes(2));

    const staleResult = expect(older).resolves.toBeUndefined();
    olderResponse.reject(new Error('obsolete parse error'));
    const currentError = new Error('current parse error');
    const currentResult = expect(newer).rejects.toBe(currentError);
    newerResponse.reject(currentError);
    await Promise.all([staleResult, currentResult]);

    expect(uploadSnapshot(store)).toBe(initial);
  });

  it('preserves the previous selection and edited mapping on fingerprint failure, then retries', async () => {
    const store = useImportExportStore();
    mockParseCsvApi.mockResolvedValueOnce(responseFor('100'));
    await store.parseFiles({ files: [fakeFile('date,amount\n2026-01-01,100', 'original.csv')] });
    store.columnMapping.dateFieldOrder = 'month-first';
    store.goToStep('upload');
    const previous = uploadSnapshot(store);
    const pending = deferred<string>();
    const fingerprint = vi.spyOn(await import('@/common/utils/layout-fingerprint'), 'layoutFingerprint');
    fingerprint.mockImplementationOnce(() => pending.promise);
    const replacement = fakeFile('date,amount,type\n2026-01-01,200,Income', 'replacement.csv');
    mockParseCsvApi.mockResolvedValue(responseFor('200', ['date', 'amount', 'type']));

    try {
      const attempt = store.parseFiles({ files: [replacement] });
      await vi.waitFor(() => expect(fingerprint).toHaveBeenCalledTimes(1));
      const whilePending = uploadSnapshot(store);
      const error = new Error('fingerprint failed');
      const failed = expect(attempt).rejects.toBe(error);
      pending.reject(error);
      await failed;
      expect(whilePending).toBe(previous);
      expect(uploadSnapshot(store)).toBe(previous);

      await store.parseFiles({ files: [replacement] });
      expect(store.uploadedFiles.map((file) => file.name)).toEqual(['replacement.csv']);
      expect(store.csvHeaders).toEqual(['date', 'amount', 'type']);
      expect(store.csvDataRows).toEqual([['2026-01-01', '200', 'Income']]);
      expect(store.currentStepKey).toBe('map');
      expect(store.completedStepKeys.has('upload')).toBe(true);
    } finally {
      fingerprint.mockRestore();
    }
  });

  it.each([false, true])('reset revokes a pending fingerprint (reject: %s)', async (reject) => {
    const store = useImportExportStore();
    const initial = uploadSnapshot(store);
    const pending = deferred<string>();
    const fingerprint = vi.spyOn(await import('@/common/utils/layout-fingerprint'), 'layoutFingerprint');
    fingerprint.mockImplementationOnce(() => pending.promise);
    mockParseCsvApi.mockResolvedValue(responseFor('100'));

    try {
      const attempt = store.parseFiles({ files: [fakeFile('date,amount\n2026-01-01,100')] });
      await vi.waitFor(() => expect(fingerprint).toHaveBeenCalledTimes(1));
      store.reset();
      const afterReset = uploadSnapshot(store);
      const settled = expect(attempt).resolves.toBeUndefined();
      if (reject) pending.reject(new Error('obsolete fingerprint error'));
      else pending.resolve('obsolete-fingerprint');
      await settled;

      expect(afterReset).toBe(initial);
      expect(uploadSnapshot(store)).toBe(initial);
      expect(store.currentStepKey).toBe('upload');
      expect(store.completedStepKeys.size).toBe(0);
    } finally {
      fingerprint.mockRestore();
    }
  });

  it('classifies rows after the 50-row preview using positional headers across input delimiters', async () => {
    const store = useImportExportStore();
    const preview = Array.from({ length: 50 }, () => ({ '': '0', date: '2026-01-01', amount: '100', type: 'Gasto' }));
    mockParseCsvApi.mockResolvedValue({
      headers: ['', 'date', 'amount', 'type'],
      preview,
      detectedDelimiter: ',',
      totalRows: 52,
    });
    const first = fakeFile(
      [',date,amount,type', ...preview.map(() => '0,2026-01-01,100,Gasto')].join('\n'),
      'first.csv',
    );
    const second = fakeFile(';date;amount;type\n1;2026-01-02;200;Ingreso\n2;2026-01-03;300;Income', 'second.csv');

    await store.parseFiles({ files: [first, second] });

    expect(store.csvPreview).toHaveLength(50);
    expect(store.csvDataRows).toHaveLength(52);
    expect(store.csvDataRows.slice(50)).toEqual([
      ['1', '2026-01-02', '200', 'Ingreso'],
      ['2', '2026-01-03', '300', 'Income'],
    ]);
    expect(store.csvDataRowHeaders).toEqual(['', 'date', 'amount', 'type']);
    expect(store.csvHeaders).toEqual(['date', 'amount', 'type']);
    expect(store.detectedDelimiter).toBe(',');
    expect(store.totalRows).toBe(52);
    expect(store.columnMapping.transactionType).toMatchObject({
      option: TransactionTypeOptionValue.dataSourceColumn,
      columnName: 'type',
      incomeValues: ['Ingreso', 'Income'],
      expenseValues: ['Gasto'],
    });
    expect(store.uncoveredTransactionTypeValues).toEqual([]);
  });

  it('strips empty-string headers and seeds columnMapping/columnMatch from the parse response', async () => {
    mockParseCsvApi.mockResolvedValue({
      // A trailing empty header (common with a dangling delimiter) must be dropped.
      headers: ['date', 'amount', ''],
      preview: [{ date: '2026-01-01', amount: '100', '': '' }],
      detectedDelimiter: ',',
      totalRows: 1,
    });

    const store = useImportExportStore();

    await store.parseFiles({ files: [fakeFile('date,amount,\n2026-01-01,100,')] });

    expect(store.csvHeaders).toEqual(['date', 'amount']);
    expect(store.csvHeaders).not.toContain('');

    // Matcher ran over the cleaned headers and seeded both the raw match result
    // and the working mapping (date/amount are recognised simple columns).
    expect(store.columnMatch).not.toBeNull();
    expect(store.columnMapping.date).toBe('date');
    expect(store.columnMapping.amount).toBe('amount');

    // Upload is marked done and the wizard advances to the Map step.
    expect(store.currentStepKey).toBe('map');
  });

  it('merges several files into one combined payload before parsing', async () => {
    mockParseCsvApi.mockResolvedValue({
      headers: ['date', 'amount'],
      preview: [{ date: '2026-01-01', amount: '100' }],
      detectedDelimiter: ',',
      totalRows: 2,
    });

    const store = useImportExportStore();

    await store.parseFiles({
      files: [fakeFile('date,amount\n2026-01-01,100', 'jan.csv'), fakeFile('date,amount\n2026-02-01,200', 'feb.csv')],
    });

    // Both files are retained, and the backend received a single combined CSV
    // carrying every file's rows.
    expect(store.uploadedFiles).toHaveLength(2);
    expect(mockParseCsvApi).toHaveBeenCalledTimes(1);
    const sentContent = mockParseCsvApi.mock.calls[0]![0].fileContent;
    expect(sentContent).toContain('2026-01-01');
    expect(sentContent).toContain('2026-02-01');
    expect(store.currentStepKey).toBe('map');
  });

  it('propagates a MergeCsvError when headers differ across files', async () => {
    const store = useImportExportStore();

    await expect(
      store.parseFiles({
        files: [fakeFile('date,amount\n2026-01-01,100', 'a.csv'), fakeFile('date,total\n2026-02-01,200', 'b.csv')],
      }),
    ).rejects.toMatchObject({ code: 'HEADER_MISMATCH', fileName: 'b.csv' });

    // The backend parse is never reached, and the wizard stays on upload.
    expect(mockParseCsvApi).not.toHaveBeenCalled();
    expect(store.currentStepKey).toBe('upload');
  });

  it('classifies transaction-type values over the full data, covering values past the preview', async () => {
    // Preview shows only the first (Spanish) row, mirroring the real bug: the
    // English values appear later. Re-classification over the full data must cover them.
    mockParseCsvApi.mockResolvedValue({
      headers: ['date', 'amount', 'type'],
      preview: [{ date: '2026-01-01', amount: '100', type: 'Gasto' }],
      detectedDelimiter: ',',
      totalRows: 4,
    });

    const store = useImportExportStore();

    await store.parseFiles({
      files: [
        fakeFile(
          'date,amount,type\n2026-01-01,100,Gasto\n2026-01-02,200,Ingreso\n2026-01-03,300,Expense\n2026-01-04,400,Income',
          'mixed.csv',
        ),
      ],
    });

    expect(store.uncoveredTransactionTypeValues).toEqual([]);

    const transactionType = store.columnMapping.transactionType;
    expect(transactionType.option).toBe(TransactionTypeOptionValue.dataSourceColumn);
    if (transactionType.option === TransactionTypeOptionValue.dataSourceColumn) {
      // Assert each list separately so an income/expense swap is caught — a merged-and-sorted
      // union would still pass even if the classifier mislabelled every value.
      expect([...transactionType.incomeValues].sort()).toEqual(['Income', 'Ingreso']);
      expect([...transactionType.expenseValues].sort()).toEqual(['Expense', 'Gasto']);
    }
  });

  it('flags transaction-type values it cannot classify and blocks the Map step', async () => {
    mockParseCsvApi.mockResolvedValue({
      headers: ['date', 'amount', 'type'],
      preview: [{ date: '2026-01-01', amount: '100', type: 'ZZZ' }],
      detectedDelimiter: ',',
      totalRows: 2,
    });

    const store = useImportExportStore();

    await store.parseFiles({
      files: [fakeFile('date,amount,type\n2026-01-01,100,ZZZ\n2026-01-02,200,QQQ', 'unknown.csv')],
    });

    expect(store.uncoveredTransactionTypeValues).toEqual(['ZZZ', 'QQQ']);
    expect(store.isMapStepValid).toBe(false);
  });

  // Regression: `csvHeaders` drops an empty header name (a pandas-style index
  // column), shifting every column after it. Row scans must index against
  // `csvDataRowHeaders`.
  it('keeps row scans aligned when the first column has an empty header name', async () => {
    mockParseCsvApi.mockResolvedValue({
      headers: ['', 'date', 'amount', 'account', 'category'],
      preview: [{ '': '0', date: '2026-01-01', amount: '10', account: 'Checking', category: 'Food' }],
      detectedDelimiter: ',',
      totalRows: 3,
    });

    const store = useImportExportStore();

    await store.parseFiles({
      files: [
        fakeFile(
          ',date,amount,account,category\n0,2026-01-01,10,Checking,Food\n1,2026-01-02,20,Savings,Travel\n2,2026-01-03,30,Savings,Food',
          'indexed.csv',
        ),
      ],
    });

    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };
    store.uniqueCategoriesInCSV = ['Food', 'Travel'];
    store.accountMapping = { Savings: { action: 'skip' } };

    expect(store.csvHeaders).toEqual(['date', 'amount', 'account', 'category']);
    // Travel appears only on Savings rows, so skipping that account hides it.
    expect(store.visibleCategoriesToResolve).toEqual(['Food']);
  });
});

// Integration wiring only — the toggle's behavior matrix (persisted default,
// override precedence, only-when-changed persistence) is covered by the
// composable's own tests in use-recalculate-balance-toggle.test.ts.
describe('useImportExportStore – recalculate-balance toggle wiring', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('sends the toggle value in the execute payload and persists it once the job is accepted', async () => {
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);
    const store = useImportExportStore();
    seedStore(store);

    store.recalculateBalance = true;
    await store.executeImport();

    expect(mockExecuteImportApi).toHaveBeenCalledWith(expect.objectContaining({ recalculateBalance: true }));
    expect(mockPatchUserSettingsAsync).toHaveBeenCalledTimes(1);
    expect(mockPatchUserSettingsAsync).toHaveBeenCalledWith({ import: { recalculateAccountBalance: true } });
  });

  it('reset() clears the override back to the persisted value', () => {
    mockUserSettingsData.value = { import: { recalculateAccountBalance: true } };
    const store = useImportExportStore();

    store.recalculateBalance = false;
    store.reset();

    expect(store.recalculateBalance).toBe(true);
  });
});

describe('useImportExportStore – resolve-step extraction cache', () => {
  const mockExtractUniqueValuesApi = vi.mocked(apiModule.extractUniqueValues);

  beforeEach(() => {
    vi.clearAllMocks();
    mockExtractUniqueValuesApi.mockReset();
    mountWithPlugins();
    mockExtractUniqueValuesApi.mockResolvedValue({
      sourceAccounts: [{ name: 'Checking', currency: 'USD' }],
      sourceCategories: [],
      sourceTags: [],
    });
  });

  const seedAccountColumn = (store: ReturnType<typeof useImportExportStore>) => {
    seedStore(store);
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account' };
  };

  it('extracts once when both resolve steps run on unchanged column choices', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);

    await store.prepareResolveStep();
    await store.prepareResolveStep();

    expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(1);
  });

  it('refreshes source lists and prunes only stale mappings while preserving live decisions', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };
    store.columnMapping.tags = { option: TagOptionValue.mapDataSourceColumn, columnName: 'labels' };
    store.accountMapping = { Checking: { action: 'skip' }, Old: { action: 'create-new', currentBalance: null } };
    store.categoryMapping = { Food: { action: 'link-existing', categoryId: 'cat-1' }, Old: { action: 'create-new' } };
    store.tagMapping = { food: { action: 'skip' }, old: { action: 'create-new' } };

    mockExtractUniqueValuesApi.mockResolvedValueOnce({
      sourceAccounts: [{ name: 'Checking', currency: 'IDR' }],
      sourceCategories: ['Food', 'Travel'],
      sourceTags: ['food', 'work'],
      currencyMismatchWarning: 'fixture warning',
    });

    await store.extractUniqueValues();

    expect(store.uniqueAccountsInCSV).toEqual([{ name: 'Checking', currency: 'IDR' }]);
    expect(store.uniqueCategoriesInCSV).toEqual(['Food', 'Travel']);
    expect(store.uniqueTagsInCSV).toEqual(['food', 'work']);
    expect(store.accountMapping).toEqual({ Checking: { action: 'skip' } });
    expect(store.categoryMapping).toEqual({ Food: { action: 'link-existing', categoryId: 'cat-1' } });
    expect(store.tagMapping).toEqual({ food: { action: 'skip' } });
    expect(store.currencyMismatchWarning).toBe('fixture warning');
    expect(store.extractError).toBeNull();
    expect(store.isExtracting).toBe(false);
  });

  it('retains inactive category choices but prunes stale accounts and tags on extraction', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    store.categoryMapping = { Old: { action: 'create-new' } };
    store.accountMapping = { Old: { action: 'skip' } };
    store.tagMapping = { old: { action: 'skip' } };
    store.currencyMismatchWarning = 'old warning';

    await store.extractUniqueValues();

    expect(store.categoryMapping).toEqual({ Old: { action: 'create-new' } });
    expect(store.accountMapping).toEqual({});
    expect(store.tagMapping).toEqual({});
    expect(store.currencyMismatchWarning).toBeNull();
  });

  it('keeps a failed extraction retryable and blocks account resolution until a successful retry', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    mockExtractUniqueValuesApi.mockRejectedValueOnce(new Error('temporary failure'));

    await store.prepareResolveStep();

    expect(store.extractError).not.toBeNull();
    expect(store.isExtracting).toBe(false);
    expect(store.isResolveAccountsStepValid).toBe(false);
    expect(store.currentStepKey).toBe('upload');
    expect(mockExecuteImportApi).not.toHaveBeenCalled();

    await store.prepareResolveStep();

    expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(2);
    expect(store.extractError).toBeNull();
    expect(store.isResolveAccountsStepValid).toBe(true);
    expect(store.accountMapping.Checking).toEqual({ action: 'create-new', currentBalance: null });
  });

  it('resets extraction state and cached column identity before reusing the same mapping', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    await store.prepareResolveStep();
    store.extractError = 'fixture error';
    store.tagsLoadFailed = true;
    store.currencyMismatchWarning = 'fixture warning';

    store.reset();

    expect(store.extractError).toBeNull();
    expect(store.tagsLoadFailed).toBe(false);
    expect(store.currencyMismatchWarning).toBeNull();
    expect(store.isExtracting).toBe(false);
    seedAccountColumn(store);
    await store.prepareResolveStep();
    expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(2);
  });

  it('re-extracts once a mapped column changes', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);

    await store.prepareResolveStep();
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'account_name' };
    await store.prepareResolveStep();

    expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(2);
  });

  type ExtractionResponse = Awaited<ReturnType<typeof apiModule.extractUniqueValues>>;
  const deferred = <T>() => {
    let resolve!: (value: T) => void;
    let reject!: (reason: unknown) => void;
    const promise = new Promise<T>((res, rej) => {
      resolve = res;
      reject = rej;
    });
    return { promise, resolve, reject };
  };
  const responseFor = (name: string): ExtractionResponse => ({
    sourceAccounts: [{ name, currency: 'USD' }],
    sourceCategories: [name],
    sourceTags: [name],
    currencyMismatchWarning: `${name} warning`,
  });

  it('shares an in-flight extraction and keeps user decisions on the next Resolve step', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    const pending = deferred<ExtractionResponse>();
    mockExtractUniqueValuesApi.mockReturnValueOnce(pending.promise);

    const first = store.prepareResolveStep();
    const second = store.prepareResolveStep();
    await vi.waitFor(() => expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(1));
    pending.resolve(responseFor('Checking'));
    await Promise.all([first, second]);
    store.accountMapping.Checking = { action: 'skip' };
    await store.prepareResolveStep();

    expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(1);
    expect(store.accountMapping.Checking).toEqual({ action: 'skip' });
  });

  it('re-extracts for new content with identical columns, a delimiter change and a wire validation change', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    store.fileContent = 'date,amount,account\n2026-01-01,100,Checking';
    await store.prepareResolveStep();
    mockExtractUniqueValuesApi.mockResolvedValue(responseFor('Savings'));
    store.fileContent = 'date,amount,account\n2026-01-01,100,Savings';
    await store.prepareResolveStep();
    expect(store.uniqueAccountsInCSV).toEqual([{ name: 'Savings', currency: 'USD' }]);
    expect(store.accountMapping.Checking).toBeUndefined();
    expect(store.accountMapping.Savings).toEqual({ action: 'create-new', currentBalance: null });
    expect(mockExtractUniqueValuesApi).toHaveBeenLastCalledWith(
      expect.objectContaining({ fileContent: store.fileContent, delimiter: ',' }),
    );

    store.detectedDelimiter = ';';
    await store.prepareResolveStep();
    expect(mockExtractUniqueValuesApi).toHaveBeenLastCalledWith(expect.objectContaining({ delimiter: ';' }));
    store.columnMapping.date = 'posted_at';
    await store.prepareResolveStep();
    expect(mockExtractUniqueValuesApi).toHaveBeenLastCalledWith(
      expect.objectContaining({ columnMapping: expect.objectContaining({ date: 'posted_at' }) }),
    );
    expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(4);
  });

  it('snapshots the wire payload and does not send an invalidated pre-import request', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    const stale = store.extractUniqueValues();
    store.columnMapping.account = { option: AccountOptionValue.dataSourceColumn, columnName: 'wallet' };
    const pending = deferred<ExtractionResponse>();
    mockExtractUniqueValuesApi.mockReturnValueOnce(pending.promise);
    const current = store.extractUniqueValues();
    await vi.waitFor(() => expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(1));
    await stale;

    const payload = mockExtractUniqueValuesApi.mock.calls[0]![0];
    expect(payload.columnMapping.account).toEqual({
      option: AccountOptionValue.dataSourceColumn,
      columnName: 'wallet',
    });
    const account = store.columnMapping.account;
    if (account?.option !== AccountOptionValue.dataSourceColumn) throw new Error('fixture account mapping');
    account.columnName = 'different_wallet';
    expect(payload.columnMapping.account).toEqual({
      option: AccountOptionValue.dataSourceColumn,
      columnName: 'wallet',
    });
    pending.resolve(responseFor('Obsolete'));
    await current;
    expect(store.uniqueAccountsInCSV).toEqual([]);
    expect(store.isExtracting).toBe(false);
  });

  it.each(['success', 'failure'] as const)(
    'ignores stale %s/finally while the newer extraction is pending',
    async (outcome) => {
      const store = useImportExportStore();
      seedAccountColumn(store);
      store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };
      store.columnMapping.tags = { option: TagOptionValue.mapDataSourceColumn, columnName: 'labels' };
      const old = deferred<ExtractionResponse>();
      const latest = deferred<ExtractionResponse>();
      mockExtractUniqueValuesApi.mockReturnValueOnce(old.promise).mockReturnValueOnce(latest.promise);
      const older = store.extractUniqueValues();
      await vi.waitFor(() => expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(1));
      store.fileContent = 'date,amount\n2026-01-02,200';
      const newer = store.extractUniqueValues();
      await vi.waitFor(() => expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(2));
      store.accountMapping = { Current: { action: 'skip' } };
      store.categoryMapping = { Current: { action: 'link-existing', categoryId: 'cat-1' } };
      store.tagMapping = { Current: { action: 'skip' } };

      if (outcome === 'success') old.resolve(responseFor('Obsolete'));
      else old.reject(new Error('obsolete extraction failure'));
      await older;
      expect(store.isExtracting).toBe(true);
      expect(store.extractError).toBeNull();
      expect(store.uniqueAccountsInCSV).toEqual([]);
      expect(store.uniqueCategoriesInCSV).toEqual([]);
      expect(store.uniqueTagsInCSV).toEqual([]);
      expect(store.currencyMismatchWarning).toBeNull();
      expect(store.accountMapping).toEqual({ Current: { action: 'skip' } });
      expect(store.categoryMapping).toEqual({ Current: { action: 'link-existing', categoryId: 'cat-1' } });
      expect(store.tagMapping).toEqual({ Current: { action: 'skip' } });

      latest.resolve(responseFor('Current'));
      await newer;
      expect(store.isExtracting).toBe(false);
      expect(store.uniqueAccountsInCSV).toEqual([{ name: 'Current', currency: 'USD' }]);
      expect(store.uniqueCategoriesInCSV).toEqual(['Current']);
      expect(store.uniqueTagsInCSV).toEqual(['Current']);
      expect(store.currencyMismatchWarning).toBe('Current warning');
      expect(store.accountMapping).toEqual({ Current: { action: 'skip' } });
      expect(store.categoryMapping).toEqual({ Current: { action: 'link-existing', categoryId: 'cat-1' } });
      expect(store.tagMapping).toEqual({ Current: { action: 'skip' } });
    },
  );

  it.each(['reset', 'revert'] as const)(
    'revokes an old extraction on %s even when the effective input is restored',
    async (transition) => {
      const store = useImportExportStore();
      seedAccountColumn(store);
      const old = deferred<ExtractionResponse>();
      mockExtractUniqueValuesApi.mockReturnValueOnce(old.promise).mockResolvedValueOnce(responseFor('Current'));
      const older = store.prepareResolveStep();
      await vi.waitFor(() => expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(1));
      if (transition === 'reset') {
        store.reset();
        seedAccountColumn(store);
      } else {
        store.detectedDelimiter = ';';
        store.detectedDelimiter = ',';
      }
      await store.prepareResolveStep();
      store.accountMapping.Current = { action: 'skip' };
      old.resolve(responseFor('Obsolete'));
      await older;
      await store.prepareResolveStep();

      expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(2);
      expect(store.uniqueAccountsInCSV).toEqual([{ name: 'Current', currency: 'USD' }]);
      expect(store.uniqueCategoriesInCSV).toEqual(['Current']);
      expect(store.uniqueTagsInCSV).toEqual(['Current']);
      expect(store.currencyMismatchWarning).toBe('Current warning');
      expect(store.accountMapping).toEqual({ Current: { action: 'skip' } });
      expect(store.extractError).toBeNull();
      expect(store.isExtracting).toBe(false);
    },
  );

  it('does not repopulate state when reset happens without a new extraction', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    const old = deferred<ExtractionResponse>();
    mockExtractUniqueValuesApi.mockReturnValueOnce(old.promise);
    const older = store.prepareResolveStep();
    await vi.waitFor(() => expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(1));
    store.reset();
    old.resolve(responseFor('Obsolete'));
    await older;
    expect(store.uniqueAccountsInCSV).toEqual([]);
    expect(store.uniqueCategoriesInCSV).toEqual([]);
    expect(store.uniqueTagsInCSV).toEqual([]);
    expect(store.accountMapping).toEqual({});
    expect(store.currencyMismatchWarning).toBeNull();
    expect(store.extractError).toBeNull();
    expect(store.isExtracting).toBe(false);
  });

  it('stops stale category readiness before tag loading or auto-match', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };
    store.columnMapping.tags = { option: TagOptionValue.mapDataSourceColumn, columnName: 'labels' };
    const { useTagsStore } = await import('./tags');
    const categoryMock = vi.mocked(useCategoriesStore);
    const tagMock = vi.mocked(useTagsStore);
    const previousCategories = categoryMock.getMockImplementation()!;
    const previousTags = tagMock.getMockImplementation()!;
    const old = deferred<void>();
    const loadCategories = vi.fn().mockReturnValueOnce(old.promise).mockResolvedValue(undefined);
    const loadTags = vi.fn().mockResolvedValue(undefined);
    categoryMock.mockReturnValue({ categories: [], formattedCategories: [], loadCategories } as never);
    tagMock.mockReturnValue({ tags: [], loadTags } as never);
    try {
      mockExtractUniqueValuesApi
        .mockResolvedValueOnce(responseFor('Obsolete'))
        .mockResolvedValueOnce(responseFor('Current'));
      const older = store.prepareResolveStep();
      await vi.waitFor(() => expect(loadCategories).toHaveBeenCalledTimes(1));
      store.fileContent = 'date,amount\n2026-01-02,200';
      await store.prepareResolveStep();
      // Leave current decisions absent to detect any stale non-destructive auto-match.
      store.accountMapping = {};
      store.categoryMapping = {};
      store.tagMapping = {};
      old.resolve(undefined);
      await older;
      expect(loadTags).toHaveBeenCalledTimes(1);
      expect(store.accountMapping).toEqual({});
      expect(store.categoryMapping).toEqual({});
      expect(store.tagMapping).toEqual({});
      expect(store.uniqueAccountsInCSV).toEqual([{ name: 'Current', currency: 'USD' }]);
    } finally {
      categoryMock.mockImplementation(previousCategories);
      tagMock.mockImplementation(previousTags);
    }
  });

  it.each(['success', 'failure'] as const)('ignores late tag readiness %s after new input', async (outcome) => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    store.columnMapping.tags = { option: TagOptionValue.mapDataSourceColumn, columnName: 'labels' };
    const { useTagsStore } = await import('./tags');
    const tagMock = vi.mocked(useTagsStore);
    const previousTags = tagMock.getMockImplementation()!;
    const old = deferred<void>();
    const loadTags = vi.fn().mockReturnValueOnce(old.promise).mockResolvedValue(undefined);
    tagMock.mockReturnValue({ tags: [], loadTags } as never);
    try {
      mockExtractUniqueValuesApi
        .mockResolvedValueOnce(responseFor('Obsolete'))
        .mockResolvedValueOnce(responseFor('Current'));
      const older = store.prepareResolveStep();
      await vi.waitFor(() => expect(loadTags).toHaveBeenCalledTimes(1));
      store.fileContent = 'date,amount\n2026-01-02,200';
      await store.prepareResolveStep();
      delete store.tagMapping.Current;
      if (outcome === 'success') old.resolve(undefined);
      else old.reject(new Error('obsolete tag failure'));
      await older;
      expect(store.tagsLoadFailed).toBe(false);
      expect(store.tagMapping).toEqual({});
      expect(store.uniqueTagsInCSV).toEqual(['Current']);
    } finally {
      tagMock.mockImplementation(previousTags);
    }
  });

  it('retains accepted Resolve state on failed replacement and revokes it on successful replacement', async () => {
    const store = useImportExportStore();
    seedAccountColumn(store);
    const mapping = JSON.parse(JSON.stringify(store.columnMapping)) as typeof store.columnMapping;
    const file = {
      name: 'fixture.csv',
      text: () => Promise.resolve('date,amount,account\n2026-01-01,100,Checking'),
    } as File;
    const parse = vi.mocked(apiModule.parseCsv);
    const response = {
      headers: ['date', 'amount', 'account'],
      preview: [{ date: '2026-01-01', amount: '100', account: 'Checking' }],
      detectedDelimiter: ',',
      totalRows: 1,
    };
    parse.mockResolvedValueOnce(response);
    await store.parseFiles({ files: [file] });
    store.columnMapping = mapping;
    await store.prepareResolveStep();
    store.accountMapping.Checking = { action: 'skip' };
    const content = store.fileContent;
    const replacement = { name: 'replacement.csv', text: file.text } as File;
    parse.mockRejectedValueOnce(new Error('replacement failed'));
    await expect(store.parseFiles({ files: [replacement] })).rejects.toThrow('replacement failed');
    await store.prepareResolveStep();
    expect(store.fileContent).toBe(content);
    expect(store.uploadedFiles[0]?.name).toBe('fixture.csv');
    expect(store.accountMapping.Checking).toEqual({ action: 'skip' });
    expect(store.uniqueAccountsInCSV).toEqual([{ name: 'Checking', currency: 'USD' }]);
    expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(1);

    parse.mockResolvedValueOnce(response);
    await store.parseFiles({ files: [replacement] });
    store.columnMapping = mapping;
    expect(store.fileContent).toBe(content);
    expect(store.uniqueAccountsInCSV).toEqual([]);
    await store.prepareResolveStep();
    expect(mockExtractUniqueValuesApi).toHaveBeenCalledTimes(2);
    expect(store.accountMapping.Checking).toEqual({ action: 'skip' });
  });
});

describe('useImportExportStore – remembered category mappings', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  /** Runs one import that maps a single category, and returns the preset list it persisted. */
  const persistViaImport = async ({
    stored,
    fingerprint,
  }: {
    stored: CategoryMappingPreset[];
    fingerprint: string;
  }): Promise<CategoryMappingPreset[]> => {
    mockDetectDuplicatesApi.mockResolvedValue(BASE_RESPONSE);
    mockExecuteImportApi.mockResolvedValue(EXECUTE_RESPONSE);
    mockUserSettingsData.value = { import: { categoryMappingPresets: stored } };

    const store = useImportExportStore();
    seedStore(store);
    store.columnMapping.category = { option: CategoryOptionValue.mapDataSourceColumn, columnName: 'category' };
    store.uniqueCategoriesInCSV = ['Groceries'];
    store.categoryMapping = { Groceries: { action: 'create-new' } };
    store.headersFingerprint = fingerprint;
    await store.detectDuplicates();

    await store.executeImport();

    return mockPatchUserSettingsAsync.mock.calls.at(-1)![0].import.categoryMappingPresets;
  };

  const unnamedPreset = (fingerprint: string): CategoryMappingPreset => ({
    fingerprint,
    categoryMapping: {},
    updatedAt: '2025-01-01T00:00:00.000Z',
  });

  it('applies the preset to present source names, skips deleted link targets, and overwrites current choices', () => {
    mockUserSettingsData.value = {
      import: {
        categoryMappingPresets: [
          {
            fingerprint: 'fp-1',
            categoryMapping: {
              Groceries: { action: 'link-existing', categoryId: 'cat-1' },
              Fuel: { action: 'link-existing', categoryId: 'deleted-cat' },
              Rent: { action: 'create-new' },
              NotInThisFile: { action: 'create-new' },
            },
            updatedAt: '2026-01-01T00:00:00.000Z',
          },
        ],
      },
    };
    vi.mocked(useCategoriesStore).mockReturnValue({
      loadCategories: vi.fn(),
      categoriesMap: { 'cat-1': { id: 'cat-1' } },
    } as never);

    const store = useImportExportStore();
    store.headersFingerprint = 'fp-1';
    store.uniqueCategoriesInCSV = ['Groceries', 'Fuel', 'Rent'];
    store.categoryMapping = { Rent: { action: 'link-existing', categoryId: 'cat-1' } };

    store.applyCategoryPreset({ preset: store.matchingCategoryPreset! });

    expect(store.categoryMapping).toEqual({
      Groceries: { action: 'link-existing', categoryId: 'cat-1' },
      Rent: { action: 'create-new' },
    });
  });

  it('replaces the same-fingerprint preset on execute instead of appending, and caps the stored list', async () => {
    const presets = await persistViaImport({
      stored: [
        { ...unnamedPreset('fp-1'), categoryMapping: { Old: { action: 'create-new' } } },
        ...Array.from({ length: MAX_CATEGORY_MAPPING_PRESETS }, (_, index) => unnamedPreset(`fp-other-${index}`)),
      ],
      fingerprint: 'fp-1',
    });

    expect(presets).toHaveLength(MAX_CATEGORY_MAPPING_PRESETS);
    expect(presets[0]).toEqual(
      expect.objectContaining({ fingerprint: 'fp-1', categoryMapping: { Groceries: { action: 'create-new' } } }),
    );
    expect(presets.filter((preset: CategoryMappingPreset) => preset.fingerprint === 'fp-1')).toHaveLength(1);
  });

  it('keeps the name when re-persisting the same fingerprint', async () => {
    const presets = await persistViaImport({
      stored: [{ ...unnamedPreset('fp-1'), name: 'PKO Bank' }],
      fingerprint: 'fp-1',
    });

    expect(presets).toEqual([
      expect.objectContaining({
        fingerprint: 'fp-1',
        name: 'PKO Bank',
        categoryMapping: { Groceries: { action: 'create-new' } },
      }),
    ]);
  });

  it('evicts the oldest unnamed preset over the cap and keeps the named ones', async () => {
    const stored = [
      ...Array.from({ length: MAX_CATEGORY_MAPPING_PRESETS - 1 }, (_, index) => unnamedPreset(`fp-other-${index}`)),
      { ...unnamedPreset('fp-template'), name: 'Template' },
    ];

    const presets = await persistViaImport({ stored, fingerprint: 'fp-new' });

    expect(presets).toHaveLength(MAX_CATEGORY_MAPPING_PRESETS);
    expect(presets.map((preset) => preset.fingerprint)).toContain('fp-template');
    expect(presets.map((preset) => preset.fingerprint)).not.toContain(`fp-other-${MAX_CATEGORY_MAPPING_PRESETS - 2}`);
  });

  it('renames a preset in place without reordering or bumping updatedAt', async () => {
    const stored = [unnamedPreset('fp-1'), { ...unnamedPreset('fp-2'), updatedAt: '2024-01-01T00:00:00.000Z' }];
    mockUserSettingsData.value = { import: { categoryMappingPresets: stored } };

    const store = useImportExportStore();
    await store.renameCategoryPreset({ fingerprint: 'fp-2', name: '  Template  ' });

    expect(mockPatchUserSettingsAsync.mock.calls.at(-1)![0].import.categoryMappingPresets).toEqual([
      stored[0],
      { ...stored[1], name: 'Template' },
    ]);
  });

  it('ignores a rename that trims to nothing', async () => {
    mockUserSettingsData.value = { import: { categoryMappingPresets: [unnamedPreset('fp-1')] } };

    const store = useImportExportStore();
    await store.renameCategoryPreset({ fingerprint: 'fp-1', name: '   ' });

    expect(mockPatchUserSettingsAsync).not.toHaveBeenCalled();
  });

  it('deletes a preset by fingerprint', async () => {
    const kept = unnamedPreset('fp-1');
    mockUserSettingsData.value = { import: { categoryMappingPresets: [kept, unnamedPreset('fp-2')] } };

    const store = useImportExportStore();
    await store.deleteCategoryPreset({ fingerprint: 'fp-2' });

    expect(mockPatchUserSettingsAsync.mock.calls.at(-1)![0].import.categoryMappingPresets).toEqual([kept]);
  });

  it('lists named presets newest first and excludes the current layout', () => {
    mockUserSettingsData.value = {
      import: {
        categoryMappingPresets: [
          { ...unnamedPreset('fp-1'), name: 'Current' },
          { ...unnamedPreset('fp-2'), name: 'Older', updatedAt: '2024-01-01T00:00:00.000Z' },
          { ...unnamedPreset('fp-3'), name: 'Newer', updatedAt: '2026-01-01T00:00:00.000Z' },
          unnamedPreset('fp-4'),
        ],
      },
    };

    const store = useImportExportStore();
    store.headersFingerprint = 'fp-1';

    expect(store.namedCategoryPresets.map((preset) => preset.name)).toEqual(['Newer', 'Older']);
  });

  it('derives a different fingerprint for a different header row', async () => {
    const parseCsvMock = vi.mocked(apiModule.parseCsv);
    const parseResponse = (headers: string[]) =>
      ({ headers, preview: [], detectedDelimiter: ',', totalRows: 0 }) as never;

    const csvFile = {
      name: 'test.csv',
      text: () => Promise.resolve('date,amount\n2026-01-01,100'),
    } as unknown as File;

    const store = useImportExportStore();

    parseCsvMock.mockResolvedValue(parseResponse(['date', 'amount']));
    await store.parseFiles({ files: [csvFile] });
    const firstFingerprint = store.headersFingerprint;

    parseCsvMock.mockResolvedValue(parseResponse(['date', 'amount', 'category']));
    await store.parseFiles({ files: [csvFile] });

    expect(firstFingerprint).toMatch(/^[0-9a-f]{64}$/);
    expect(store.headersFingerprint).not.toBe(firstFingerprint);
  });
});

describe('CSV accepted import ownership', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mountWithPlugins();
  });

  it('enqueues one job for overlapping confirms and preserves its result handoff', async () => {
    const store = useImportExportStore();
    seedStore(store);
    let accept!: (value: ExecuteImportResponse) => void;
    mockExecuteImportApi.mockImplementation(
      () =>
        new Promise<ExecuteImportResponse>((resolve) => {
          accept = resolve;
        }),
    );

    const pending = store.executeImport();
    expect(store.isExecuting).toBe(true);
    const repeated = store.executeImport();
    expect(mockExecuteImportApi).toHaveBeenCalledTimes(1);
    accept({ jobId: 'original-csv-job' });
    await Promise.all([pending, repeated]);
    expect(mockJobProgressStart).toHaveBeenCalledExactlyOnceWith({
      initialProgress: { jobId: 'original-csv-job', status: 'queued', processedCount: 0, totalCount: 0 },
    });
    expect(store.currentStepKey).toBe('results');
  });

  it.each(['reset', 'account change'] as const)(
    'ignores an accepted enqueue from before %s without changing the new review or busy state',
    async (switchKind) => {
      const userStore = useUserStore();
      const user = (id: number) => ({ id }) as NonNullable<typeof userStore.user>;
      userStore.user = user(101);
      const store = useImportExportStore();
      seedStore(store);
      let acceptOld!: (value: ExecuteImportResponse) => void;
      let acceptNew!: (value: ExecuteImportResponse) => void;
      mockExecuteImportApi
        .mockImplementationOnce(
          () =>
            new Promise((resolve) => {
              acceptOld = resolve;
            }),
        )
        .mockImplementationOnce(
          () =>
            new Promise((resolve) => {
              acceptNew = resolve;
            }),
        );
      const old = store.executeImport();
      if (switchKind === 'reset') store.reset();
      else userStore.user = user(202);
      expect(store.fileContent).toBeNull();
      expect(store.isExecuting).toBe(false);
      seedStore(store);
      store.fileContent = 'date,amount\n2026-01-02,75';
      const pending = store.executeImport();
      acceptOld({ jobId: 'old-job' });
      await old;
      expect(store.isExecuting).toBe(true);
      expect(store.currentStepKey).not.toBe('results');
      expect(mockJobProgressStart).not.toHaveBeenCalled();
      expect(mockPatchUserSettingsAsync).not.toHaveBeenCalled();
      acceptNew({ jobId: 'new-job' });
      await pending;
      expect(mockJobProgressStart).toHaveBeenCalledExactlyOnceWith({
        initialProgress: { jobId: 'new-job', status: 'queued', processedCount: 0, totalCount: 0 },
      });
      expect(store.fileContent).toContain('2026-01-02,75');
    },
  );

  it('does not publish an enqueue error after a wizard reset, but keeps a current retry possible', async () => {
    const store = useImportExportStore();
    seedStore(store);
    let rejectOld!: (reason: unknown) => void;
    mockExecuteImportApi
      .mockImplementationOnce(
        () =>
          new Promise((_resolve, reject) => {
            rejectOld = reject;
          }),
      )
      .mockRejectedValueOnce(new Error('current synthetic enqueue error'))
      .mockResolvedValueOnce({ jobId: 'retry-job' });
    const old = store.executeImport();
    store.reset();
    rejectOld(new Error('obsolete synthetic enqueue error'));
    await old;
    expect(store.executeError).toBeNull();
    expect(mockJobProgressStart).not.toHaveBeenCalled();
    seedStore(store);
    await store.executeImport();
    expect(store.executeError).not.toBeNull();
    expect(store.isExecuting).toBe(false);
    await store.executeImport();
    expect(store.executeError).toBeNull();
    expect(mockJobProgressStart).toHaveBeenCalledExactlyOnceWith({
      initialProgress: { jobId: 'retry-job', status: 'queued', processedCount: 0, totalCount: 0 },
    });
  });

  it('resumes the same accepted job after lost contact without sending another import', async () => {
    const store = useImportExportStore();
    seedStore(store);
    mockExecuteImportApi.mockResolvedValueOnce({ jobId: 'accepted-csv-job' });
    await store.executeImport();

    const last = { jobId: 'accepted-csv-job', status: 'running', processedCount: 4, totalCount: 9 };
    mockJobProgress.value = last;
    mockJobExecuteError.value = 'Lost contact';
    capturedJobProgressConfig!.onLostContact();
    expect(store.currentStepKey).toBe('results');
    expect(store.canResumeProgress).toBe(true);
    expect(store.executeError).toBe('Lost contact');

    await store.executeImport();
    expect(mockExecuteImportApi).toHaveBeenCalledTimes(1);
    store.resumeProgress();
    store.resumeProgress();
    expect(mockJobProgressStart).toHaveBeenCalledTimes(2);
    expect(mockJobProgressStart).toHaveBeenLastCalledWith({ initialProgress: last });
    expect(store.canResumeProgress).toBe(false);
    expect(mockExecuteImportApi).toHaveBeenCalledTimes(1);
  });

  it('cannot resume a prior accepted job after the wizard is reset', async () => {
    const store = useImportExportStore();
    seedStore(store);
    mockExecuteImportApi.mockResolvedValueOnce({ jobId: 'previous-csv-job' });
    await store.executeImport();
    mockJobProgress.value = { jobId: 'previous-csv-job', status: 'queued', processedCount: 0, totalCount: 0 };
    capturedJobProgressConfig!.onLostContact();
    store.reset();
    store.resumeProgress();
    expect(store.canResumeProgress).toBe(false);
    expect(mockJobProgressStart).toHaveBeenCalledTimes(1);
    expect(mockExecuteImportApi).toHaveBeenCalledTimes(1);
  });
});
