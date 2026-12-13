import type { BudgetPlanPeriodViewLine } from '@bt/shared/types';
import { onKeyStroke } from '@vueuse/core';
import { nextTick, type Ref } from 'vue';

type LineAction = 'edit' | 'archive' | 'delete';

/** DOM/event companion to the selection panel, which remains the sole selection owner. */
export const useBudgetSelectionKeyboard = ({
  frameRef,
  isNarrow,
  isPanelSheetOpen,
  selectMode,
  selectedLine,
  toggleLine,
  exitSelectMode,
  clearSelection,
  onLineAction,
}: {
  frameRef: Readonly<Ref<HTMLElement | null>>;
  isNarrow: Readonly<Ref<boolean>>;
  isPanelSheetOpen: Ref<boolean>;
  selectMode: Ref<boolean>;
  selectedLine: Readonly<Ref<BudgetPlanPeriodViewLine | undefined>>;
  toggleLine: (args: { lineId: string }) => void;
  exitSelectMode: () => void;
  clearSelection: () => void;
  onLineAction: (args: { line: BudgetPlanPeriodViewLine; action: LineAction }) => void;
}) => {
  // These drawers are controlled rather than opened by a DrawerTrigger. Remember the
  // actual keyboard opener, not an arbitrary active element from a touch interaction.
  let drawerKeyboardOpener: HTMLElement | null = null;
  const rememberDrawerKeyboardOpener = (event: MouseEvent) => {
    drawerKeyboardOpener =
      event.detail === 0 && event.currentTarget instanceof HTMLElement ? event.currentTarget : null;
  };
  const selectGridLine = (lineId: string, event: MouseEvent) => {
    const wasOpen = isPanelSheetOpen.value;
    toggleLine({ lineId });
    if (!wasOpen && isPanelSheetOpen.value) rememberDrawerKeyboardOpener(event);
  };
  const openSelectedBreakdown = (event: MouseEvent) => {
    if (!isPanelSheetOpen.value) rememberDrawerKeyboardOpener(event);
    isPanelSheetOpen.value = true;
  };
  const restoreDrawerKeyboardFocus = (event: Event) => {
    if (isPanelSheetOpen.value) return;
    const opener = drawerKeyboardOpener;
    drawerKeyboardOpener = null;
    if (!isNarrow.value || !opener?.isConnected || opener.closest('[inert]') || opener.matches(':disabled')) return;
    event.preventDefault();
    opener.focus({ preventScroll: true });
  };

  // The mode controls replace each other in the narrow layout. Wait for Vue to
  // render the destination before moving keyboard focus.
  const focusSelectionModeControl = async (mode: boolean) => {
    await nextTick();
    if (!isNarrow.value || selectMode.value !== mode || isPanelSheetOpen.value) return;
    const selector = mode ? '[data-budget-select-mode-cancel]' : '[data-budget-select-mode-entry]';
    frameRef.value?.querySelector<HTMLElement>(selector)?.focus({ preventScroll: true });
  };
  const enterSelectMode = (event: MouseEvent) => {
    selectMode.value = true;
    if (event.detail === 0) void focusSelectionModeControl(true);
  };
  const exitSelectModeWithFocus = (restoreFocus: boolean) => {
    exitSelectMode();
    if (restoreFocus) void focusSelectionModeControl(false);
  };
  const cancelSelectMode = (event: MouseEvent) => exitSelectModeWithFocus(event.detail === 0);

  // Archive and delete confirm in their own dialog, so the drawer steps aside for them.
  const pickDrawerLineAction = ({ action }: { action: 'edit' | 'archive' | 'delete' }) => {
    const line = selectedLine.value;
    if (!line) return;
    if (action !== 'edit') {
      // The confirmation dialog owns focus during this handoff.
      drawerKeyboardOpener = null;
      isPanelSheetOpen.value = false;
    }
    onLineAction({ line, action });
  };

  onKeyStroke('Escape', (event) => {
    // Escape inside a popover, menu or field belongs to that control.
    if (event.target instanceof Element && event.target.closest('[role="dialog"], [role="menu"], input, textarea')) {
      return;
    }
    if (selectMode.value) exitSelectModeWithFocus(true);
    else clearSelection();
  });

  return {
    selectGridLine,
    openSelectedBreakdown,
    restoreDrawerKeyboardFocus,
    enterSelectMode,
    cancelSelectMode,
    pickDrawerLineAction,
  };
};
