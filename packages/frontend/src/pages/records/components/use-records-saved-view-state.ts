import { DEFAULT_FILTERS, type FiltersStruct } from '@/components/records-filters/const';
import {
  buildViewConfig,
  holdsPresetRange,
  resolveView,
  useActiveView,
} from '@/components/records-filters/saved-views';
import { DEFAULT_SORTING, type TableSorting } from '@/components/transactions-table/columns';
import { MAX_SAVED_TRANSACTION_VIEWS, type SavedTransactionView } from '@bt/shared/types';
import { isEqual } from 'lodash-es';
import { computed, type Ref } from 'vue';

/** Owns tab-local active view and the interpretation of filters as a saved view. */
export function useRecordsSavedViewState({
  views,
  filters,
  sorting,
  onApplied,
}: {
  views: Readonly<Ref<SavedTransactionView[]>>;
  filters: Ref<FiltersStruct>;
  sorting: Ref<TableSorting>;
  onApplied: () => void;
}) {
  const resolvedViews = computed(() => views.value.map((view) => resolveView({ view })));

  const active = useActiveView();
  const activeView = computed(() => views.value.find((view) => view.id === active.value?.id));
  const appliedOn = computed(() => (active.value ? new Date(active.value.appliedOn) : undefined));
  const setActive = ({ id }: { id: string }) => {
    active.value = { id, appliedOn: new Date().toISOString() };
  };
  // `batchId` is never saved, so it must not make the page state differ from a view either.
  const current = computed(() => ({ filters: { ...filters.value, batchId: null }, sorting: sorting.value }));
  const isModified = computed(
    () => !!activeView.value && !isEqual(resolveView({ view: activeView.value, now: appliedOn.value }), current.value),
  );

  // Nothing to save without filters, and a second view with the same filters is only a duplicate.
  const canSaveNew = computed(
    () =>
      views.value.length < MAX_SAVED_TRANSACTION_VIEWS &&
      !isEqual(current.value.filters, DEFAULT_FILTERS) &&
      !(activeView.value && !isModified.value) &&
      !resolvedViews.value.some((resolved) => isEqual(resolved, current.value)),
  );

  const applyView = ({ view }: { view: SavedTransactionView }) => {
    const resolved = resolveView({ view });

    filters.value = resolved.filters;
    sorting.value = resolved.sorting;
    setActive({ id: view.id });
    onApplied();
  };

  const resetView = () => {
    filters.value = { ...DEFAULT_FILTERS };
    sorting.value = { ...DEFAULT_SORTING };
    active.value = null;
    onApplied();
  };

  const revert = () => {
    if (activeView.value) applyView({ view: activeView.value });
  };

  const buildCurrentView = () => buildViewConfig(current.value);

  const prepareActiveViewUpdate = () => {
    const view = activeView.value;
    if (!view || !appliedOn.value) return;

    const config = buildViewConfig(current.value);
    const keepsRolling = holdsPresetRange({ view, filters: filters.value, appliedOn: appliedOn.value });
    const datePreset = config.datePreset ?? (keepsRolling ? view.datePreset : undefined);

    return {
      next: views.value.map((item) => (item.id === view.id ? { ...item, ...config, datePreset } : item)),
      markSaved() {
        // A preset resolved today is now compared relative to today's range.
        if (config.datePreset) setActive({ id: view.id });
      },
    };
  };

  return {
    resolvedViews,
    activeView,
    setActive,
    isModified,
    canSaveNew,
    applyView,
    resetView,
    revert,
    buildCurrentView,
    prepareActiveViewUpdate,
  };
}
