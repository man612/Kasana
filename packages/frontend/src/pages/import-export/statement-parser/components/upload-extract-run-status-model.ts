import type { StatementFileStatus } from '@/stores/statement-parser';
import { type Ref, computed, onUnmounted, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

interface ExtractionDisplayEntry {
  id: string;
  name: string;
  state: StatementFileStatus;
  settled: boolean;
}

export interface ExtractingDisplayPosition {
  name: string;
  current: number;
  total: number;
}

/** Owns only the progress presentation clock; it cannot read document data or start an extraction. */
export function useUploadExtractRunStatus({
  entries,
  extractingFileId,
  isExtracting,
}: {
  entries: Readonly<Ref<readonly ExtractionDisplayEntry[]>>;
  extractingFileId: Readonly<Ref<string | null>>;
  isExtracting: Readonly<Ref<boolean>>;
}) {
  const { t } = useI18n();

  const extractionStatus = ref('');
  /** Progress within the file currently being extracted, 0-100. */
  const fileProgress = ref(0);

  /** Files that take part in the current extraction run (estimated, or already settled by it). */
  const extractionRunEntries = computed(() =>
    entries.value.filter((entry) => ['estimated', 'extracted', 'extractionFailed'].includes(entry.state)),
  );

  /** Position of the file being extracted, for the "3 of 5" progress caption. */
  const extractingPosition = computed<ExtractingDisplayPosition | null>(() => {
    const index = extractionRunEntries.value.findIndex((entry) => entry.id === extractingFileId.value);
    if (index === -1) return null;
    return {
      name: extractionRunEntries.value[index]!.name,
      current: index + 1,
      total: extractionRunEntries.value.length,
    };
  });

  /** Settled files count as a whole slice each; the in-flight file adds its animated fraction. */
  const extractionProgress = computed(() => {
    const total = extractionRunEntries.value.length;
    if (!total) return 0;
    const settled = extractionRunEntries.value.filter((entry) => entry.settled).length;
    const inFlight = isExtracting.value ? fileProgress.value / 100 : 0;
    return Math.min(100, Math.round(((settled + inFlight) / total) * 100));
  });

  let progressInterval: ReturnType<typeof setInterval> | null = null;
  let statusTimeouts: ReturnType<typeof setTimeout>[] = [];

  watch(
    () => extractingFileId.value,
    (fileId) => {
      cleanupProgressAnimation();
      fileProgress.value = 0;
      if (!fileId) return;
      extractionStatus.value = t('pages.statementParser.uploadExtract.status.sendingFile');
      startProgressAnimation();
      scheduleStatusMessages();
    },
  );

  onUnmounted(() => {
    cleanupProgressAnimation();
  });

  function cleanupProgressAnimation() {
    if (progressInterval) {
      clearInterval(progressInterval);
      progressInterval = null;
    }
    statusTimeouts.forEach(clearTimeout);
    statusTimeouts = [];
  }

  function startProgressAnimation() {
    fileProgress.value = 0;
    const startTime = Date.now();

    progressInterval = setInterval(() => {
      const elapsed = (Date.now() - startTime) / 1000;

      // Logarithmic progress curve that slows down over time.
      // Caps at 95% so we never claim done before the server says so.
      fileProgress.value = Math.min(95, 100 * (1 - Math.exp(-elapsed / 25)));
    }, 200);
  }

  function scheduleStatusMessages() {
    // AI extraction typically takes 20-60 seconds per file — show progressive status messages.
    const statusUpdates = [
      { delay: 3000, message: t('pages.statementParser.uploadExtract.status.readingDocument') },
      { delay: 8000, message: t('pages.statementParser.uploadExtract.status.analyzingStructure') },
      { delay: 15000, message: t('pages.statementParser.uploadExtract.status.extractingData') },
      { delay: 25000, message: t('pages.statementParser.uploadExtract.status.processingTransactions') },
      { delay: 40000, message: t('pages.statementParser.uploadExtract.status.finalizing') },
      { delay: 55000, message: t('pages.statementParser.uploadExtract.status.almostDone') },
    ];

    statusTimeouts = statusUpdates.map(({ delay, message }) =>
      setTimeout(() => {
        if (isExtracting.value) extractionStatus.value = message;
      }, delay),
    );
  }
  return { extractionStatus, extractionProgress, extractingPosition };
}
