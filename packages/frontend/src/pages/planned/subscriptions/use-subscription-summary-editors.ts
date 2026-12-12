import { ref } from 'vue';

export type SubscriptionSummaryEditor = 'basics' | 'schedule' | 'automation' | 'organize';

/** Capture native summary-card openers without changing dialog focus-lifecycle ownership. */
export function useSubscriptionSummaryEditors() {
  const isBasicsEditorOpen = ref(false);
  const isScheduleEditorOpen = ref(false);
  const isAutomationEditorOpen = ref(false);
  const isOrganizeEditorOpen = ref(false);

  const editorOpenBySection = {
    basics: isBasicsEditorOpen,
    schedule: isScheduleEditorOpen,
    automation: isAutomationEditorOpen,
    organize: isOrganizeEditorOpen,
  };
  const summaryEditorOpeners = new Map<SubscriptionSummaryEditor, HTMLButtonElement>();

  const openSummaryEditor = (section: SubscriptionSummaryEditor, trigger: HTMLButtonElement) => {
    summaryEditorOpeners.set(section, trigger);
    editorOpenBySection[section].value = true;
  };

  // These controlled dialogs are opened outside their primitive trigger. Restore
  // focus at the primitive's close lifecycle, not while its focus trap is active.
  const restoreSummaryEditorFocus = (section: SubscriptionSummaryEditor, event: Event) => {
    if (editorOpenBySection[section].value) return;
    const trigger = summaryEditorOpeners.get(section);
    summaryEditorOpeners.delete(section);
    if (
      !trigger?.isConnected ||
      trigger.disabled ||
      !trigger.getClientRects().length ||
      trigger.closest('[inert]') ||
      Object.values(editorOpenBySection).some((open) => open.value)
    ) {
      return;
    }
    event.preventDefault();
    trigger.focus({ preventScroll: true });
  };

  const resetSummaryEditors = () => {
    summaryEditorOpeners.clear();
    isBasicsEditorOpen.value = false;
    isScheduleEditorOpen.value = false;
    isAutomationEditorOpen.value = false;
    isOrganizeEditorOpen.value = false;
  };

  return {
    isBasicsEditorOpen,
    isScheduleEditorOpen,
    isAutomationEditorOpen,
    isOrganizeEditorOpen,
    openSummaryEditor,
    restoreSummaryEditorFocus,
    resetSummaryEditors,
  };
}
