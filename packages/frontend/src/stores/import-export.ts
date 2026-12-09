import {
  type AccountMappingValue,
  AccountOptionValue,
  type CategoryMappingConfig,
  type CategoryMappingPreset,
  type CategoryMappingValue,
  CategoryOptionValue,
  type CsvImportProgress,
  type DetectDuplicatesResponse,
  type DuplicateMatch,
  type InvalidRow,
  type ParsedTransactionRow,
  SSE_EVENT_TYPES,
  type SourceAccount,
  type TagMappingConfig,
  type TagMappingValue,
  TagOptionValue,
  TransactionTypeOptionValue,
} from '@bt/shared/types';
import type { AccountMappingConfig } from '@bt/shared/types';

type UnpriceableRow = NonNullable<DetectDuplicatesResponse['unpriceableRows']>[number];
import { executeImport as executeImportApi, getCsvImportStatus } from '@/api/import-export';
import { VUE_QUERY_CACHE_KEYS, VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const/vue-query';
import { layoutFingerprint } from '@/common/utils/layout-fingerprint';
import { useCategoryMappingPresets } from '@/composable/use-category-mapping-presets';
import { useImportJobProgress } from '@/composable/use-import-job-progress';
import { useRecalculateBalanceToggle } from '@/composable/use-recalculate-balance-toggle';
import { useResolveMapping } from '@/composable/use-resolve-mapping';
import { useWizardSteps } from '@/composable/use-wizard-steps';
import { i18n } from '@/i18n';
import { NetworkError, extractApiErrorMessage } from '@/js/errors';
import { captureException } from '@/lib/sentry';
import { useCsvImportReview } from '@/pages/import-export/composables/use-csv-import-review';
import { useCsvMappingDecisions } from '@/pages/import-export/composables/use-csv-mapping-decisions';
import { useCsvResolvePreparation } from '@/pages/import-export/composables/use-csv-resolve-preparation';
import {
  type ColumnMatchResult,
  classifyTransactionTypeValues,
  matchColumns,
} from '@/pages/import-export/utils/auto-match';
import { type ColumnMapping, buildInitialColumnMapping } from '@/pages/import-export/utils/build-initial-mapping';
import { toColumnMappingConfig } from '@/pages/import-export/utils/column-mapping-config';
import { flattenCategories } from '@/pages/import-export/utils/flatten-categories';
import { distinctColumnValues } from '@/pages/import-export/utils/transaction-type-coverage';
import { useQueryClient } from '@tanstack/vue-query';
import { defineStore } from 'pinia';
import { computed, ref, watch } from 'vue';

import { useAccountsStore } from './accounts';
import { useCategoriesStore } from './categories/categories';
import { useOnboardingStore } from './onboarding';
import { useTagsStore } from './tags';
import { useUserStore } from './user';

/**
 * Wizard step identifiers, in canonical order. Both resolve steps are
 * conditional: `visibleSteps` drops each one when its entities need no mapping.
 */
export type ImportStepKey = 'upload' | 'map' | 'resolve-accounts' | 'resolve-categories' | 'review' | 'results';

/** Every step in canonical order, before conditional filtering. */
const ALL_STEP_KEYS: readonly ImportStepKey[] = [
  'upload',
  'map',
  'resolve-accounts',
  'resolve-categories',
  'review',
  'results',
];

const emptyColumnMapping = (): ColumnMapping => ({
  date: null,
  dateFieldOrder: null,
  amount: null,
  description: null,
  payee: null,
  category: null,
  tags: null,
  account: null,
  currency: null,
  transactionType: { option: TransactionTypeOptionValue.amountSign },
});

export const useImportExportStore = defineStore('importExport', () => {
  const queryClient = useQueryClient();
  const userStore = useUserStore();

  // Only the latest parse may publish; reset also revokes pending ownership.
  let parseRequestId = 0;

  // Step 1: File upload. Several CSVs are merged into one logical file before
  // parsing, so the rest of the pipeline still works on a single `fileContent`.
  const uploadedFiles = ref<File[]>([]);
  const fileContent = ref<string | null>(null);

  // Step 2: Parsing
  // Column names the mapping UI offers: the parsed headers minus the empty ones.
  const csvHeaders = ref<string[]>([]);
  const csvPreview = ref<Record<string, string>[]>([]);
  // All data rows of the combined CSV (no header). The backend preview is capped
  // at 50 rows, so the Map step scans these for the full set of transaction-type
  // values (which can appear past the preview window).
  const csvDataRows = ref<string[][]>([]);
  // Row lookups must index against this list, never `csvHeaders`: `csvHeaders`
  // drops empty header names, which shifts every column that follows one. Holds
  // every parsed header, positionally aligned with `csvDataRows`.
  const csvDataRowHeaders = ref<string[]>([]);
  // Identifies the file's column layout, so a category mapping saved by an earlier import of a
  // same-layout file can be offered again. Null until a file is parsed.
  const headersFingerprint = ref<string | null>(null);
  const detectedDelimiter = ref<string>(',');
  const totalRows = ref<number>(0);

  // Step 3: Column mapping
  const columnMapping = ref<ColumnMapping>(emptyColumnMapping());
  // Raw auto-match result, kept so Map-step rows can render per-field status
  // (auto-matched / suggested / needs-attention). Null until a file is parsed.
  const columnMatch = ref<ColumnMatchResult | null>(null);

  // Step 4: Account, Category, and Tag mapping (after extraction)
  const uniqueAccountsInCSV = ref<SourceAccount[]>([]);
  const accountMapping = ref<AccountMappingConfig>({});
  const uniqueCategoriesInCSV = ref<string[]>([]);
  const categoryMapping = ref<CategoryMappingConfig>({});
  const uniqueTagsInCSV = ref<string[]>([]);
  const tagMapping = ref<TagMappingConfig>({});

  // Step 5: Duplicate detection results
  const validRows = ref<ParsedTransactionRow[]>([]);
  const invalidRows = ref<InvalidRow[]>([]);
  const duplicates = ref<DuplicateMatch[]>([]);
  const unmarkedDuplicateIndices = ref<Set<number>>(new Set());
  // Rows whose currency has no exchange rate; user must skip or abort before import proceeds.
  const unpriceableRows = ref<UnpriceableRow[]>([]);

  // Step 5b: Duplicate-detection async state. Fires when the API call itself
  // fails (network, 5xx, etc.), as opposed to a successful response describing
  // a data problem (invalid rows, unpriceable rows).
  const isDetectingDuplicates = ref<boolean>(false);
  const detectError = ref<string | null>(null);
  const hasCurrentReview = ref(false);
  let detectRequestId = 0;

  // Step 6: Import execution (asynchronous).
  //
  // The execute endpoint enqueues a background job and returns a jobId; the
  // watchdog below follows it over SSE + a status poll, and the terminal
  // `summary` lives on `progress` (the `completed` branch of CsvImportProgress)
  // rather than a separate result ref.
  //
  const canResumeProgress = ref(false);

  // SSE + status-poll watchdog for the running import. Owns the live `progress`
  // and the terminal `executeError`. On success the wizard is already on the
  // `results` step, so completion only refreshes caches. If we lose contact,
  // monitor the same accepted job again rather than enqueueing a second import.
  const jobProgress = useImportJobProgress<CsvImportProgress>({
    sseEventType: SSE_EVENT_TYPES.CSV_IMPORT_PROGRESS,
    fetchStatus: getCsvImportStatus,
    onComplete: async ({ summary }) => {
      // Note: import_completed is tracked on the backend for reliability.

      // Mark onboarding task as complete.
      useOnboardingStore().completeTask('import-csv');

      // Invalidate the query groups that an import can mutate.
      //
      // transactionChange prefix: covers all widgets, analytics, records lists,
      // allAccounts, accountGroups, balances, and everything else keyed on tx changes.
      queryClient.invalidateQueries({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] });

      // currencies prefix: import can connect new user currencies (e.g. a row uses
      // EUR when only USD was active). Covers userCurrencies, allCurrencies, baseCurrency,
      // and exchange-rate-for-date queries in one shot.
      queryClient.invalidateQueries({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.currencies] });

      // categoriesByAccount has no shared prefix, so it must be invalidated explicitly.
      // Import can create new categories that would otherwise be missing from category pickers.
      queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.categoriesByAccount });

      // payeesList/payeesLookup sit outside the transactionChange prefix, so they must be
      // invalidated explicitly. An import can create payees (mapped payee column) and always
      // shifts the transaction-count stats carried in the payee list, so refresh them
      // unconditionally so pickers and the payees table don't keep a pre-import snapshot.
      queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.payeesList });
      queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.payeesLookup });

      // The Pinia categories store is not VueQuery-backed, so invalidateQueries alone won't
      // refresh it. Call loadCategories explicitly so newly-created categories appear in
      // category pickers and lists without a full page reload.
      //
      // The import already succeeded by this point, so a refresh failure must NOT surface
      // as an import error. Swallow and log it instead of letting it reject the handler.
      if (summary.categoriesCreated > 0) {
        try {
          await useCategoriesStore().loadCategories({ force: true });
        } catch (refreshError) {
          captureException({ error: refreshError, context: { scope: 'import-csv:post-import-refresh' } });
        }
      }

      // Same reasoning for tags: Pinia store is not VueQuery-backed, so newly-created
      // tags must be loaded explicitly to appear in tag pickers without a page reload.
      // Also guarded so a post-success refresh failure never fake-fails the import.
      if (summary.tagsCreated > 0) {
        try {
          await useTagsStore().loadTags();
        } catch (refreshError) {
          captureException({ error: refreshError, context: { scope: 'import-csv:post-import-refresh' } });
        }
      }
    },
    // On failure the wizard stays on the results step, where the failed status callout is rendered.
    onFailure: () => {},
    onLostContact: () => {
      canResumeProgress.value = true;
      goToStep('results');
    },
  });
  const progress = jobProgress.progress;
  /** Terminal watchdog error (lost contact / expired job) for the results step. */
  const executeError = jobProgress.executeError;

  const resumeProgress = () => {
    const last = progress.value;
    if (!canResumeProgress.value || !last || (last.status !== 'queued' && last.status !== 'running')) return;
    canResumeProgress.value = false;
    jobProgress.start({ initialProgress: last });
  };

  // Covers the gap between the execute POST being sent and the watchdog being
  // armed (progress is still null at that point), so the review-step button can
  // show a busy state immediately on click.
  const isEnqueuing = ref<boolean>(false);
  let enqueueRequestId = 0;

  // ---- Balance recalculation toggle ----

  // Review-step checkbox backed by the persisted `import.recalculateAccountBalance`
  // user setting; the chosen value is PATCHed back after execute accepts the job.
  const {
    recalculateBalance,
    settingsLoading: recalculateBalanceSettingLoading,
    settingsLoadFailed: recalculateBalanceSettingLoadFailed,
    persistRecalculateBalanceSetting,
    resetOverride: resetRecalculateBalanceOverride,
  } = useRecalculateBalanceToggle({ sentryScope: 'import-csv:persist-recalculate-balance' });

  /** True while the import job is enqueuing or in flight (queued/running). Drives
   *  the review-step button's busy state. */
  const isExecuting = computed(
    () => isEnqueuing.value || progress.value?.status === 'queued' || progress.value?.status === 'running',
  );

  // ---- Step model getters ----

  /** Account assignment reads per-row values from a CSV column → Resolve must map them. */
  const needsAccountResolution = computed(
    () => columnMapping.value.account?.option === AccountOptionValue.dataSourceColumn,
  );

  /** Category assignment maps from a CSV column or creates new per value → Resolve must reconcile them. */
  const needsCategoryResolution = computed(() => {
    const category = columnMapping.value.category;
    return (
      category?.option === CategoryOptionValue.mapDataSourceColumn ||
      category?.option === CategoryOptionValue.createNewCategories
    );
  });

  /** Tags assignment maps per-row values from a CSV column → Resolve must map them. */
  const needsTagResolution = computed(() => columnMapping.value.tags?.option === TagOptionValue.mapDataSourceColumn);

  const needsCategoriesResolveStep = computed(() => needsCategoryResolution.value || needsTagResolution.value);

  // UI state — key-based step model (the single source of truth).
  const {
    currentStepKey,
    completedStepKeys,
    visibleSteps,
    goToStep,
    goNext,
    goBack,
    markStepCompleted,
    reset: resetSteps,
  } = useWizardSteps<ImportStepKey>({
    stepKeys: ALL_STEP_KEYS,
    isStepVisible: (key) => {
      if (key === 'resolve-accounts') return needsAccountResolution.value;
      if (key === 'resolve-categories') return needsCategoriesResolveStep.value;
      return true;
    },
  });

  const {
    uncoveredTransactionTypeValues,
    isMapStepValid,
    isAccountResolved,
    isCategoryResolved,
    isTagResolved,
    skippedAccountNames,
    visibleCategoriesToResolve,
    visibleTagsToResolve,
  } = useCsvMappingDecisions({
    columnMapping,
    csvDataRowHeaders,
    csvDataRows,
    accountMapping,
    uniqueCategoriesInCSV,
    uniqueTagsInCSV,
  });

  /**
   * Shared resolve engine (bulk actions, step validity, duplicate-unmark toggle).
   * Each entity is active only when its column mapping needs reconciliation; an
   * inactive entity is ignored by every action and imposes no validity constraint.
   * Tag link targets, source names, and the `skip` action are CSV-specific and
   * supplied via the optional `tags` config.
   */
  const resolveEngine = useResolveMapping<AccountMappingValue, CategoryMappingValue, TagMappingValue>({
    accounts: {
      isActive: () => needsAccountResolution.value,
      getSources: () =>
        uniqueAccountsInCSV.value.map((account) => ({
          name: account.name,
          currencyCode: account.currency || undefined,
        })),
      getTargets: () =>
        useAccountsStore().importLinkableAccounts.map((account) => ({
          id: String(account.id),
          name: account.name,
          currencyCode: account.currencyCode,
        })),
      mapping: accountMapping,
      toLink: (id) => ({ action: 'link-existing', accountId: id }),
      // `currentBalance: null` = leave the created account at the imported rows'
      // net sum; the Resolve step's balance input overwrites it when the user
      // enters a value.
      toCreate: () => ({ action: 'create-new', currentBalance: null }),
      isResolved: isAccountResolved,
    },
    categories: {
      isActive: () => needsCategoryResolution.value,
      getSources: () => visibleCategoriesToResolve.value.map((name) => ({ name })),
      getTargets: () =>
        flattenCategories({ categories: useCategoriesStore().formattedCategories }).map((category) => ({
          id: category.id,
          name: category.name,
        })),
      mapping: categoryMapping,
      toLink: (id) => ({ action: 'link-existing', categoryId: id }),
      toCreate: () => ({ action: 'create-new' }),
      isResolved: isCategoryResolved,
    },
    tags: {
      isActive: () => needsTagResolution.value,
      getSources: () => visibleTagsToResolve.value.map((name) => ({ name })),
      getTargets: () => useTagsStore().tags.map((tag) => ({ id: String(tag.id), name: tag.name })),
      mapping: tagMapping,
      toLink: (id) => ({ action: 'link-existing', tagId: id }),
      toCreate: () => ({ action: 'create-new' }),
      toSkip: () => ({ action: 'skip' }),
      isResolved: isTagResolved,
    },
    unmarkedDuplicateIndices,
  });

  const {
    autoMatchResolveValues,
    quickMapExactMatches,
    quickCreateNewForUnmatched,
    quickAiMapCategories,
    isAiMappingCategories,
    aiMappingCategoriesError,
    resetAiMapping,
    quickSkipAllTags,
    resetResolveEntity,
  } = resolveEngine;

  const {
    currencyMismatchWarning,
    isExtracting,
    extractError,
    tagsLoadFailed,
    extractUniqueValues,
    prepareResolveStep,
    resetResolvePreparation,
  } = useCsvResolvePreparation({
    columnMapping,
    fileContent,
    detectedDelimiter,
    uniqueAccountsInCSV,
    uniqueCategoriesInCSV,
    uniqueTagsInCSV,
    accountMapping,
    categoryMapping,
    tagMapping,
    needsCategoryResolution,
    needsTagResolution,
    autoMatchResolveValues,
  });

  // A failed extraction leaves the unique lists empty, and `.every()` over an
  // empty list reads as "all resolved" — so both resolve steps must hard-block
  // on the error itself, or Next would walk past the failure to Review.
  const isResolveAccountsStepValid = computed(
    () =>
      !needsAccountResolution.value ||
      (!extractError.value &&
        uniqueAccountsInCSV.value.every((account) => isAccountResolved(accountMapping.value[account.name]))),
  );

  const isResolveCategoriesStepValid = computed(() => {
    if (needsCategoriesResolveStep.value && extractError.value) return false;
    if (
      needsCategoryResolution.value &&
      !visibleCategoriesToResolve.value.every((name) => isCategoryResolved(categoryMapping.value[name]))
    ) {
      return false;
    }
    if (
      needsTagResolution.value &&
      !visibleTagsToResolve.value.every((name) => isTagResolved(tagMapping.value[name]))
    ) {
      return false;
    }
    return true;
  });

  // ---- Remembered category mappings ----

  const {
    matchingPreset: matchingCategoryPreset,
    namedPresets: namedCategoryPresets,
    applyPreset,
    persistPreset: persistCategoryPreset,
    renamePreset: renameCategoryPreset,
    deletePreset: deleteCategoryPreset,
  } = useCategoryMappingPresets({ fingerprint: headersFingerprint });

  const applyCategoryPreset = ({ preset }: { preset: CategoryMappingPreset }) =>
    applyPreset({ preset, categoryMapping, validSourceNames: uniqueCategoriesInCSV.value });

  // ---- Other getters ----

  const { importSummary, buildExecutionSelection } = useCsvImportReview({
    totalRows,
    validRows,
    invalidRows,
    duplicates,
    unmarkedDuplicateIndices,
    skippedAccountNames,
    columnMapping,
    categoryMapping,
    tagMapping,
    visibleCategoriesToResolve,
    visibleTagsToResolve,
  });

  // The review belongs to the actual detection payload, not display-only state.
  // Serialize only the mapping portion (not the potentially large CSV), so
  // nested edits are tracked and request snapshots cannot share mutable refs.
  const getDetectMapping = () => ({
    columnMapping: toColumnMappingConfig({ mapping: columnMapping.value }),
    accountMapping: accountMapping.value,
    categoryMapping: categoryMapping.value,
    tagMapping: tagMapping.value,
  });
  const detectMappingKey = computed(() => JSON.stringify(getDetectMapping()));

  const invalidateReview = () => {
    ++detectRequestId;
    hasCurrentReview.value = false;
    isDetectingDuplicates.value = false;
    detectError.value = null;
    validRows.value = [];
    invalidRows.value = [];
    duplicates.value = [];
    unmarkedDuplicateIndices.value = new Set();
    unpriceableRows.value = [];
    completedStepKeys.value.delete('review');
  };

  // Synchronous invalidation also catches edits reverted before an old request
  // returns. Watch the wire projection, not unrelated UI fields or row choices.
  watch(
    [fileContent, detectedDelimiter, detectMappingKey],
    () => {
      if (!isDetectingDuplicates.value && !hasCurrentReview.value && !detectError.value) return;
      invalidateReview();
      // An input change on Review requires passing through Map/Resolve again.
      if (currentStepKey.value === 'review') goToStep('map');
    },
    { flush: 'sync' },
  );

  // Back/stepper navigation can happen during a request. Only the still-active
  // step may advance on success; the owned success clears loading first.
  watch(
    currentStepKey,
    () => {
      if (isDetectingDuplicates.value) invalidateReview();
    },
    { flush: 'sync' },
  );

  // ---- Async actions ----

  const parseFiles = async ({ files }: { files: File[] }) => {
    const requestId = ++parseRequestId;
    const selection = [...files];

    try {
      // Stage every result locally. Merge errors retain their localized caller
      // contract, and the previously published selection survives a failed retry.
      const { mergeCsvFiles } = await import('@/pages/import-export/utils/merge-csv-files');
      if (requestId !== parseRequestId) return;
      const merged = await mergeCsvFiles({ files: selection });
      if (requestId !== parseRequestId) return;

      const { parseCsv } = await import('@/api/import-export');
      if (requestId !== parseRequestId) return;
      const response = await parseCsv({ fileContent: merged.combinedContent });
      if (requestId !== parseRequestId) return;

      const fingerprint = await layoutFingerprint({ value: JSON.stringify(response.headers) });
      if (requestId !== parseRequestId) return;

      const headers = response.headers.filter((h) => h !== '');
      const match = matchColumns({ headers });
      const mapping = buildInitialColumnMapping({ matchResult: match, preview: response.preview });

      // Classify beyond the capped preview, using the staged rows and positional
      // headers (including empty names), never the previous selection's store refs.
      const transactionType = mapping.transactionType;
      if (transactionType.option === TransactionTypeOptionValue.dataSourceColumn && transactionType.columnName) {
        const distinctValues = distinctColumnValues({
          headers: response.headers,
          dataRows: merged.dataRows,
          columnName: transactionType.columnName,
        });
        const { income, expense } = classifyTransactionTypeValues({ distinctValues });
        mapping.transactionType = { ...transactionType, incomeValues: income, expenseValues: expense };
      }

      // Publish in one synchronous turn only after all preparation succeeds.
      // There is no await between the ownership check and the wizard transition.
      if (requestId !== parseRequestId) return;
      // Even an identical successful replacement starts a new review lifecycle.
      invalidateReview();
      // Only an accepted replacement revokes Resolve, including identical CSVs.
      resetResolvePreparation();
      uniqueAccountsInCSV.value = [];
      uniqueCategoriesInCSV.value = [];
      uniqueTagsInCSV.value = [];
      fileContent.value = merged.combinedContent;
      csvDataRows.value = merged.dataRows;
      csvDataRowHeaders.value = response.headers;
      headersFingerprint.value = fingerprint;
      csvHeaders.value = headers;
      csvPreview.value = response.preview;
      detectedDelimiter.value = response.detectedDelimiter;
      totalRows.value = response.totalRows;
      columnMatch.value = match;
      columnMapping.value = mapping;
      uploadedFiles.value = selection;
      goToStep('map');
      markStepCompleted('upload');
    } catch (error) {
      // A superseded or reset request must not surface an obsolete upload error.
      // The current request still rejects so the caller can show its normal error.
      if (requestId === parseRequestId) throw error;
    }
  };

  const detectDuplicates = async () => {
    invalidateReview();
    const requestId = detectRequestId;
    const ownsRequest = () => requestId === detectRequestId;

    // Capture the exact wire values before any await, including the browser
    // timezone. JSON cloning the mapping matches the API's JSON representation.
    const mapping = JSON.parse(detectMappingKey.value) as ReturnType<typeof getDetectMapping>;
    if (!mapping.columnMapping) {
      detectError.value = i18n.global.t('pages.importExport.resolveValues.extractFailed');
      return;
    }
    const payload = {
      ...mapping,
      fileContent: fileContent.value!,
      delimiter: detectedDelimiter.value,
      columnMapping: mapping.columnMapping,
      timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
    };
    isDetectingDuplicates.value = true;

    try {
      const { detectDuplicates: detectDuplicatesApi } = await import('@/api/import-export');
      if (!ownsRequest()) return;
      const response: DetectDuplicatesResponse = await detectDuplicatesApi(payload);
      if (!ownsRequest()) return;

      validRows.value = response.validRows;
      invalidRows.value = response.invalidRows;
      duplicates.value = response.duplicates;
      unmarkedDuplicateIndices.value = new Set();
      unpriceableRows.value = response.unpriceableRows ?? [];
      hasCurrentReview.value = true;
      isDetectingDuplicates.value = false;

      markStepCompleted('map');
      if (needsAccountResolution.value) markStepCompleted('resolve-accounts');
      if (needsCategoriesResolveStep.value) markStepCompleted('resolve-categories');
      goToStep('review');
    } catch (error) {
      if (!ownsRequest()) return;
      // Only the current request may expose its original failure to callers.
      detectError.value =
        extractApiErrorMessage(error) ??
        (error instanceof NetworkError ? error.message : i18n.global.t('pages.importExport.resolveValues.detectError'));
      captureException({ error, context: { scope: 'import-csv:detect-duplicates' } });
      throw error;
    } finally {
      if (ownsRequest()) isDetectingDuplicates.value = false;
    }
  };

  // Positional signature preserved for the existing `@toggle="store.toggleDuplicateUnmark"`
  // binding in the review-duplicates step; delegates to the shared engine.
  const toggleDuplicateUnmark = (rowIndex: number) => resolveEngine.toggleDuplicateUnmark({ rowIndex });

  /**
   * Enqueues the asynchronous import job and arms the progress watchdog. The
   * server re-parses the raw file inside the worker, so the request carries the
   * raw `fileContent` + mapping (NOT pre-parsed `validRows`); the user's skip
   * indices stay valid only because the worker's re-parse is deterministic given
   * the same timezone the detect-duplicates step sent.
   *
   * Returns right after the job is accepted: the wizard advances to `results`
   * where the execute step renders live progress and the done step renders the
   * terminal summary.
   */
  const executeImport = async ({ skipUnpriceableIndices }: { skipUnpriceableIndices?: number[] } = {}) => {
    // A disabled button alone does not serialize two confirmations before render.
    if (isExecuting.value) return;
    jobProgress.setExecuteError(null);

    // This path runs only after isMapStepValid is true, so the mapping is
    // complete; a null projection here is defensive, not an expected state.
    const config = toColumnMappingConfig({ mapping: columnMapping.value });
    if (!config) {
      jobProgress.setExecuteError(i18n.global.t('pages.importExport.csvImport.results.importFailed'));
      return;
    }

    const { skipDuplicateIndices, categoryMappingPayload, tagMappingPayload } = buildExecutionSelection();

    const requestId = ++enqueueRequestId;
    const userId = userStore.user?.id;
    const ownsEnqueue = () => requestId === enqueueRequestId && userStore.user?.id === userId;
    isEnqueuing.value = true;
    let response: Awaited<ReturnType<typeof executeImportApi>>;
    try {
      response = await executeImportApi({
        fileContent: fileContent.value!,
        delimiter: detectedDelimiter.value,
        columnMapping: config,
        accountMapping: accountMapping.value,
        categoryMapping: categoryMappingPayload,
        tagMapping: tagMappingPayload,
        skipDuplicateIndices,
        skipUnpriceableIndices,
        recalculateBalance: recalculateBalance.value,
        // Must match the timezone the detect-duplicates step sent — the worker
        // re-parses server-side and the user's skip indices are only valid if the
        // parse anchors dates to the same instants.
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      });
    } catch (error) {
      if (!ownsEnqueue()) return;
      // Keep the current review so its user can correct the input and retry.
      jobProgress.setExecuteError(i18n.global.t('pages.importExport.csvImport.results.importFailed'));
      captureException({ error, context: { scope: 'import-csv:execute' } });
      return;
    } finally {
      if (ownsEnqueue()) isEnqueuing.value = false;
    }

    // A reset or account change revokes UI ownership, not the accepted server job.
    if (!ownsEnqueue()) return;

    // Job accepted: remember the balance-recalculation choice for the next
    // import (fire-and-forget), then advance the wizard and arm the watchdog.
    persistRecalculateBalanceSetting();
    if (needsCategoryResolution.value) persistCategoryPreset({ mapping: categoryMappingPayload });
    markStepCompleted('review');
    goToStep('results');
    jobProgress.start({
      initialProgress: {
        jobId: response.jobId,
        status: 'queued',
        processedCount: 0,
        totalCount: 0,
      },
    });
  };

  const reset = () => {
    ++enqueueRequestId;
    ++parseRequestId;
    canResumeProgress.value = false;
    invalidateReview();
    uploadedFiles.value = [];
    fileContent.value = null;
    csvHeaders.value = [];
    csvPreview.value = [];
    csvDataRows.value = [];
    csvDataRowHeaders.value = [];
    headersFingerprint.value = null;
    detectedDelimiter.value = ',';
    totalRows.value = 0;
    columnMapping.value = emptyColumnMapping();
    columnMatch.value = null;
    uniqueAccountsInCSV.value = [];
    accountMapping.value = {};
    uniqueCategoriesInCSV.value = [];
    categoryMapping.value = {};
    uniqueTagsInCSV.value = [];
    tagMapping.value = {};
    resetResolvePreparation();
    isEnqueuing.value = false;
    resetAiMapping();
    resetRecalculateBalanceOverride();
    jobProgress.stop();
    jobProgress.setExecuteError(null);
    progress.value = null;
    resetSteps();
  };

  watch(() => userStore.user?.id, reset, { flush: 'sync' });

  return {
    // State
    uploadedFiles,
    fileContent,
    csvHeaders,
    csvPreview,
    csvDataRows,
    csvDataRowHeaders,
    headersFingerprint,
    detectedDelimiter,
    totalRows,
    columnMapping,
    columnMatch,
    uniqueAccountsInCSV,
    accountMapping,
    uniqueCategoriesInCSV,
    categoryMapping,
    uniqueTagsInCSV,
    tagMapping,
    currencyMismatchWarning,
    isExtracting,
    extractError,
    tagsLoadFailed,
    validRows,
    invalidRows,
    duplicates,
    unmarkedDuplicateIndices,
    unpriceableRows,
    isDetectingDuplicates,
    detectError,
    hasCurrentReview,
    progress,
    executeError,
    canResumeProgress,
    isExecuting,
    recalculateBalance,
    recalculateBalanceSettingLoading,
    recalculateBalanceSettingLoadFailed,
    currentStepKey,
    completedStepKeys,

    // Getters
    needsAccountResolution,
    needsCategoryResolution,
    needsTagResolution,
    needsCategoriesResolveStep,
    visibleSteps,
    isMapStepValid,
    uncoveredTransactionTypeValues,
    isResolveAccountsStepValid,
    isResolveCategoriesStepValid,
    skippedAccountNames,
    visibleCategoriesToResolve,
    visibleTagsToResolve,
    matchingCategoryPreset,
    namedCategoryPresets,
    importSummary,

    // Actions
    goToStep,
    goNext,
    goBack,
    parseFiles,
    detectDuplicates,
    toggleDuplicateUnmark,
    executeImport,
    resumeProgress,
    extractUniqueValues,
    autoMatchResolveValues,
    quickMapExactMatches,
    quickCreateNewForUnmatched,
    quickAiMapCategories,
    isAiMappingCategories,
    aiMappingCategoriesError,
    quickSkipAllTags,
    resetResolveEntity,
    applyCategoryPreset,
    renameCategoryPreset,
    deleteCategoryPreset,
    prepareResolveStep,
    reset,
  };
});
