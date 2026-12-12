import { isEqual } from 'lodash-es';
import { computed, ref } from 'vue';

interface RelatedRecordFilters {
  start: Date | undefined;
  end: Date | undefined;
  // InputField has always emitted the original text for these inputs.
  amountGte: string | number | null;
  amountLte: string | number | null;
}

const DEFAULT_FILTERS: RelatedRecordFilters = {
  start: undefined,
  end: undefined,
  amountGte: null,
  amountLte: null,
};

export const useRelatedRecordFilters = () => {
  const isFiltersDialogOpen = ref(false);
  const filters = ref({ ...DEFAULT_FILTERS });
  const appliedFilters = ref({ ...DEFAULT_FILTERS });

  const isResetButtonDisabled = computed(() => isEqual(filters.value, DEFAULT_FILTERS));
  const isAnyFiltersApplied = computed(() => !isEqual(appliedFilters.value, DEFAULT_FILTERS));
  const isFiltersOutOfSync = computed(() => !isEqual(filters.value, appliedFilters.value));
  const resetFilters = () => {
    filters.value = { ...DEFAULT_FILTERS };
    appliedFilters.value = { ...DEFAULT_FILTERS };
    isFiltersDialogOpen.value = false;
  };
  const applyFilters = () => {
    appliedFilters.value = { ...filters.value };
    isFiltersDialogOpen.value = false;
  };

  return {
    isFiltersDialogOpen,
    filters,
    appliedFilters,
    isResetButtonDisabled,
    isAnyFiltersApplied,
    isFiltersOutOfSync,
    resetFilters,
    applyFilters,
  };
};
