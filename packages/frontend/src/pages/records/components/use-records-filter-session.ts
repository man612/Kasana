import type { FiltersStruct } from '@/components/records-filters/const';
import { isAnyGroupDissolvingFilterActive } from '@/components/records-filters/filter-registry';
import { useActiveView } from '@/components/records-filters/saved-views';
import { parseStoredFilters } from '@/components/records-filters/transactions-with-filters';
import { useFiltersFromQuery } from '@/components/records-filters/use-filters-from-query';
import type { TableSorting } from '@/components/transactions-table/columns';
import { useDebounceFn } from '@vueuse/core';
import { computed, onMounted, watch, type Ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { trackNewlyActiveFilters } from './filter-analytics';

const STORED_FILTERS_KEY = 'records:filters';

/** Route-only policy layered on the existing filter result owner. No new queries or filter refs. */
export function useRecordsFilterSession({
  filters,
  appliedFilters,
  sorting,
  applyFilters,
  resetFilters,
}: {
  filters: Ref<FiltersStruct>;
  appliedFilters: Ref<FiltersStruct>;
  sorting: Ref<TableSorting>;
  applyFilters: () => void;
  resetFilters: () => void;
}) {
  const route = useRoute();
  const router = useRouter();
  const { parseFiltersFromQuery } = useFiltersFromQuery();

  // Filters apply automatically – no Apply button. One debounce window covers
  // both typed inputs (coalesces keystrokes) and discrete controls (near-instant).
  const FILTER_AUTO_APPLY_DEBOUNCE_MS = 400;
  const applyFiltersDebounced = useDebounceFn(applyFilters, FILTER_AUTO_APPLY_DEBOUNCE_MS);
  watch(filters, (next, previous) => {
    trackNewlyActiveFilters({ previous, current: next });
    applyFiltersDebounced();
  });

  const timeGroupRange = computed(() => {
    const { start, end } = appliedFilters.value;
    return start || end ? { from: start, to: end } : undefined;
  });
  // Date filters keep groups in the results. Content filters show only their matching transactions.
  const contentFiltersActive = computed(() => isAnyGroupDissolvingFilterActive(appliedFilters.value));

  const selectionScopeKey = computed(() => JSON.stringify({ filters: appliedFilters.value, sorting: sorting.value }));

  // Reset and deep links leave the saved view: its "Update" action must never overwrite the view
  // with filters the user did not build on top of it.
  const activeSavedView = useActiveView();
  const resetFiltersAndView = () => {
    resetFilters();
    activeSavedView.value = null;
  };

  // Initialize filters from query parameters (e.g. deep links from the dashboard),
  // otherwise from the previous visit in this tab.
  onMounted(() => {
    const queryFilters = parseFiltersFromQuery({ query: route.query });
    const stored = queryFilters ? null : parseStoredFilters({ raw: sessionStorage.getItem(STORED_FILTERS_KEY) });
    const initialFilters = queryFilters ?? stored?.filters;

    if (initialFilters) {
      const merged = { ...filters.value, ...initialFilters };

      filters.value = merged;
      appliedFilters.value = merged;
    }
    if (stored?.sorting) sorting.value = stored.sorting;

    if (queryFilters) {
      activeSavedView.value = null;
      // Clear query params from URL (replace to preserve back navigation to dashboard)
      router.replace({ query: {} });
    }
  });

  watch(
    [appliedFilters, sorting],
    () =>
      sessionStorage.setItem(
        STORED_FILTERS_KEY,
        JSON.stringify({ filters: appliedFilters.value, sorting: sorting.value }),
      ),
    { deep: true },
  );

  return { timeGroupRange, contentFiltersActive, selectionScopeKey, resetFiltersAndView };
}
