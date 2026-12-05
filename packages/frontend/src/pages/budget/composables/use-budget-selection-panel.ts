import type { BudgetPlanPeriodView } from '@bt/shared/types';
import { computed, ref, watch, type Ref } from 'vue';

import { groupLines, sumLineTotals } from '../helpers';
import { useLineSelection } from './use-line-selection';

/** Coordinates the same selection across table, floating panel and mobile drawer. */
export const useBudgetSelectionPanel = ({
  view,
  isNarrow,
  panelOpen,
}: {
  view: Readonly<Ref<BudgetPlanPeriodView | undefined>>;
  isNarrow: Readonly<Ref<boolean>>;
  panelOpen: Ref<boolean>;
}) => {
  const isPanelSheetOpen = ref(false);
  const selectMode = ref(false);
  watch(isNarrow, (narrow) => {
    if (!narrow) selectMode.value = false;
  });

  const togglePanel = () => {
    if (isNarrow.value) isPanelSheetOpen.value = true;
    else panelOpen.value = !panelOpen.value;
  };

  const orderedLineIds = computed(() => {
    if (!view.value) return [];
    const { ungrouped, groups } = groupLines({
      lines: view.value.lines,
      groups: view.value.groups,
    });
    return [...ungrouped, ...groups.flatMap((section) => section.lines)].map((line) => line.lineId);
  });
  const selection = useLineSelection({ orderedIds: orderedLineIds });
  const selectedLines = computed(() => {
    const ids = new Set(selection.selectedIds.value);
    return (view.value?.lines ?? []).filter((line) => ids.has(line.lineId));
  });

  const openPanelIfHidden = () => {
    if (!selection.count.value) return;
    if (isNarrow.value) isPanelSheetOpen.value = true;
    else panelOpen.value = true;
  };

  const toggleLine = ({ lineId }: { lineId: string }) => {
    selection.select({ lineId });
    openPanelIfHidden();
  };

  const openOverviewSheet = () => {
    if (!selectMode.value) selection.clear();
    isPanelSheetOpen.value = true;
  };

  const exitSelectMode = () => {
    selectMode.value = false;
    selection.clear();
  };

  // In select mode the drawer only previews the selection, so closing it keeps the checkboxes.
  watch(isPanelSheetOpen, (open) => {
    if (!open && !selectMode.value) selection.clear();
  });

  const selectedLine = computed(() => (selectedLines.value.length === 1 ? selectedLines.value[0] : undefined));

  const selectionAvailable = computed(() => sumLineTotals({ lines: selectedLines.value }).available);
  const panelTabAvailable = computed(() =>
    selectedLines.value.length ? selectionAvailable.value : (view.value?.header.totalAvailable ?? 0),
  );

  return {
    isPanelSheetOpen,
    selectMode,
    togglePanel,
    orderedLineIds,
    selection,
    selectedLines,
    openPanelIfHidden,
    toggleLine,
    openOverviewSheet,
    exitSelectMode,
    selectedLine,
    selectionAvailable,
    panelTabAvailable,
  };
};
