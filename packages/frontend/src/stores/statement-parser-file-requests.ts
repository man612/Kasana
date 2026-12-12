import { estimateStatementCost, extractStatementTransactions } from '@/api/import-export';
import { i18n } from '@/i18n';
import { extractApiErrorMessage } from '@/js/errors';
import { trackAnalyticsEvent } from '@/lib/posthog';
import {
  type StatementCostEstimate,
  type StatementCostEstimateFailure,
  type StatementExtractionResult,
  type StatementTextExtractionErrorCode,
} from '@bt/shared/types';
import { type Ref, computed, ref } from 'vue';

/** One selected file plus its per-file estimate and extraction outcome. */
export interface StatementFileEntry {
  /** `name:size:lastModified` — how a re-selection of the same file is recognised. */
  id: string;
  file: File;
  fileBase64: string;
  /** Password for an encrypted file, sent with both the estimate and the extraction. */
  password: string | null;
  costEstimate: StatementCostEstimate | null;
  estimateError: string | null;
  /** Lets the upload step ask for a password instead of only showing the message. */
  estimateErrorCode: StatementTextExtractionErrorCode | null;
  extraction: StatementExtractionResult | null;
  extractionError: string | null;
}

export type StatementFileStatus = 'pending' | 'estimated' | 'estimateFailed' | 'extracted' | 'extractionFailed';

export function entryStatus({ entry }: { entry: StatementFileEntry }): StatementFileStatus {
  if (entry.extraction) return 'extracted';
  if (entry.extractionError) return 'extractionFailed';
  if (entry.estimateError) return 'estimateFailed';
  if (entry.costEstimate) return 'estimated';
  return 'pending';
}

/**
 * Per-file estimate and extraction: request eligibility, sequential dispatch,
 * outcome and busy state. File selection and wizard/job transitions remain with
 * the caller; accepted transport is not canceled by a local progress reset.
 */
export function useStatementFileRequests({
  fileEntries,
  invalidateAllowance,
  extractionFinished,
}: {
  fileEntries: Ref<StatementFileEntry[]>;
  invalidateAllowance: () => void;
  extractionFinished: (batch: { extractedSomething: boolean }) => void;
}) {
  // Step 2: Cost estimate. Per-file results live on the entries; these track
  // which file the batch is currently working through, for progress reporting.
  const isEstimating = ref(false);
  const estimatingFileId = ref<string | null>(null);

  // Step 3: Extraction (per-file results also live on the entries).
  const isExtracting = ref(false);
  const extractingFileId = ref<string | null>(null);

  const entriesWithStatus = ({ status }: { status: StatementFileStatus }) =>
    fileEntries.value.filter((entry) => entryStatus({ entry }) === status);

  const extractedEntries = computed(() => entriesWithStatus({ status: 'extracted' }));
  const extractionFailures = computed(() => entriesWithStatus({ status: 'extractionFailed' }));
  const estimateFailures = computed(() => entriesWithStatus({ status: 'estimateFailed' }));
  const pendingEstimateEntries = computed(() => entriesWithStatus({ status: 'pending' }));
  // Estimate and extract share the server-side text extraction: a file whose
  // estimate failed (or never ran) is not sent to the paid extract call.
  const extractableEntries = computed(() => entriesWithStatus({ status: 'estimated' }));

  /** Sets the password for one file and clears its estimate failure so `estimateCosts` retries it. */
  function setDocumentPassword({ id, password }: { id: string; password: string | null }) {
    const entry = fileEntries.value.find((candidate) => candidate.id === id);
    if (!entry) return;

    entry.password = password;
    entry.estimateError = null;
    entry.estimateErrorCode = null;
  }

  /** Estimates pending files only; already-estimated files are never re-sent. */
  async function estimateCosts() {
    if (isEstimating.value || !fileEntries.value.length) return;

    isEstimating.value = true;

    try {
      for (const entry of pendingEstimateEntries.value) {
        estimatingFileId.value = entry.id;

        try {
          const result = await estimateStatementCost({
            fileBase64: entry.fileBase64,
            password: entry.password ?? undefined,
          });

          if ('success' in result && (result as StatementCostEstimateFailure).success === false) {
            const failure = result as StatementCostEstimateFailure;
            entry.estimateError =
              failure.error?.message ||
              failure.suggestion ||
              i18n.global.t('pages.statementParser.errors.estimateFailed');
            entry.estimateErrorCode = failure.textExtraction.success
              ? null
              : (failure.textExtraction.errorCode ?? null);
          } else {
            // A successful estimate and an estimate error never coexist on an entry.
            entry.costEstimate = result as StatementCostEstimate;
            entry.estimateError = null;
            entry.estimateErrorCode = null;
          }
        } catch (error) {
          entry.estimateError =
            extractApiErrorMessage(error) || i18n.global.t('pages.statementParser.errors.estimateFailed');
          entry.estimateErrorCode = null;
        }
      }
    } finally {
      estimatingFileId.value = null;
      isEstimating.value = false;
    }
  }

  /** Extracts estimated files one at a time; a failure is recorded on its entry and the rest continue. */
  async function extractAll() {
    if (isExtracting.value || !fileEntries.value.length) return;

    isExtracting.value = true;

    let extractedSomething = false;

    try {
      for (const entry of extractableEntries.value) {
        extractingFileId.value = entry.id;

        try {
          // A successful extraction and an extraction error never coexist on an entry.
          entry.extraction = await extractStatementTransactions({
            fileBase64: entry.fileBase64,
            password: entry.password ?? undefined,
            timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
          });
          entry.extractionError = null;
          extractedSomething = true;

          trackAnalyticsEvent({
            event: 'ai_feature_used',
            properties: { feature: 'statement_parser' },
          });
        } catch (error) {
          entry.extractionError =
            extractApiErrorMessage(error) || i18n.global.t('pages.statementParser.errors.extractFailed');
        }
      }
    } finally {
      extractingFileId.value = null;
      isExtracting.value = false;
      invalidateAllowance();
    }

    extractionFinished({ extractedSomething });
  }

  /** Clears one phase's recorded failures so the next `estimateCosts` / `extractAll` retries them. */
  function clearFailures({ phase }: { phase: 'estimate' | 'extract' }) {
    fileEntries.value.forEach((entry) => {
      if (phase === 'estimate') {
        entry.estimateError = null;
        entry.estimateErrorCode = null;
      } else {
        entry.extractionError = null;
      }
    });
  }

  function resetProgress() {
    isEstimating.value = false;
    estimatingFileId.value = null;
    isExtracting.value = false;
    extractingFileId.value = null;
  }

  return {
    isEstimating,
    estimatingFileId,
    isExtracting,
    extractingFileId,
    extractedEntries,
    extractionFailures,
    estimateFailures,
    pendingEstimateEntries,
    extractableEntries,
    setDocumentPassword,
    estimateCosts,
    extractAll,
    clearFailures,
    resetProgress,
  };
}
