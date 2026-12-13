import type { BulkTransferScanBody, BulkTransferScanItem, BulkTransferScanResponse } from '@bt/shared/types';
import { computed, ref } from 'vue';

const PAGE_SIZE = 20;
type TransferScanFilters = Required<Pick<BulkTransferScanBody, 'from' | 'to' | 'includeOutOfWallet' | 'aiReview'>>;

/** Owns the applied scan snapshot, paged readback and invalidation of in-flight reads. */
export function useTransferScanState({
  scan,
  isActionPending,
  onScanError,
}: {
  scan: (request: BulkTransferScanBody) => Promise<BulkTransferScanResponse>;
  isActionPending: () => boolean;
  onScanError: () => void;
}) {
  const appliedFilters = ref<TransferScanFilters>();
  const lastScanUsedAi = computed(() => Boolean(appliedFilters.value?.aiReview));
  const hasScanned = computed(() => appliedFilters.value !== undefined);
  const isScanning = ref(false);
  const resultsNeedRefresh = ref(false);
  let scanGeneration = 0;

  // Accumulated scan results across pages
  const allItems = ref<BulkTransferScanItem[]>([]);
  const totalCount = ref(0);
  const currentOffset = ref(0);
  const isFetchingPage = ref(false);
  const pageLoadFailed = ref(false);

  const selectedItemIndex = ref<number>(0);

  const selectedItem = computed<BulkTransferScanItem | null>(() => {
    if (allItems.value.length === 0) return null;
    return allItems.value[selectedItemIndex.value] ?? null;
  });

  const hasNextPage = computed(() => !lastScanUsedAi.value && currentOffset.value < totalCount.value);

  async function loadNextPage() {
    const filters = appliedFilters.value;
    if (
      !filters ||
      !hasNextPage.value ||
      pageLoadFailed.value ||
      resultsNeedRefresh.value ||
      isFetchingPage.value ||
      isScanning.value ||
      isActionPending()
    )
      return;
    const generation = scanGeneration;
    isFetchingPage.value = true;

    try {
      const data = await scan({
        ...filters,
        offset: currentOffset.value,
        limit: PAGE_SIZE,
      });

      if (generation !== scanGeneration) return;
      const existing = new Set(allItems.value.map(({ expense }) => expense.id));
      allItems.value = [...allItems.value, ...data.items.filter(({ expense }) => !existing.has(expense.id))];
      totalCount.value = data.total;
      currentOffset.value += data.items.length;
      if (!data.items.length) currentOffset.value = data.total;
    } catch {
      if (generation === scanGeneration) pageLoadFailed.value = true;
    } finally {
      isFetchingPage.value = false;
    }
  }

  function retryNextPage() {
    pageLoadFailed.value = false;
    void loadNextPage();
  }

  async function freshScan(filters: TransferScanFilters) {
    if (isScanning.value) return;
    const generation = ++scanGeneration;
    isScanning.value = true;

    try {
      const data = await scan({ ...filters, offset: 0, limit: PAGE_SIZE });

      if (generation !== scanGeneration) return;
      appliedFilters.value = filters;
      allItems.value = data.items;
      totalCount.value = data.total;
      currentOffset.value = data.items.length;
      pageLoadFailed.value = false;
      resultsNeedRefresh.value = false;
      selectedItemIndex.value = 0;
    } catch {
      if (generation === scanGeneration) onScanError();
    } finally {
      isScanning.value = false;
    }
  }

  function markResultsStale() {
    scanGeneration += 1;
    resultsNeedRefresh.value = true;
  }

  return {
    appliedFilters,
    lastScanUsedAi,
    hasScanned,
    isScanning,
    resultsNeedRefresh,
    allItems,
    totalCount,
    currentOffset,
    isFetchingPage,
    pageLoadFailed,
    selectedItemIndex,
    selectedItem,
    hasNextPage,
    loadNextPage,
    retryNextPage,
    freshScan,
    markResultsStale,
  };
}
