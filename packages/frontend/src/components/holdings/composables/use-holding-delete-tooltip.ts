import { ref, watch } from 'vue';

/** Keep the trigger mounted while blocking tooltip reopen from dialog focus restoration. */
export const useHoldingDeleteTooltip = ({
  dialogOpen,
  hasHover,
}: {
  dialogOpen: () => boolean;
  hasHover: () => boolean;
}) => {
  const open = ref(false);
  let focusPhase: 'ready' | 'awaiting-return' | 'returned' = 'ready';

  watch(
    [dialogOpen, hasHover],
    ([dialog, hover]) => {
      if (dialog || !hover) open.value = false;
    },
    { flush: 'sync' },
  );

  const requestOpen = (next: boolean) => {
    open.value = next && hasHover() && !dialogOpen() && focusPhase === 'ready';
  };

  const beginConfirmation = ({ focused }: { focused: boolean }) => {
    // Reka will restore the element that owned focus before the dialog mounted.
    focusPhase = focused ? 'awaiting-return' : 'ready';
    open.value = false;
  };

  const onFocus = () => {
    if (focusPhase === 'awaiting-return') focusPhase = 'returned';
  };

  const onBlur = () => {
    open.value = false;
    // The blur into the dialog is not a fresh interaction with the trigger.
    if (focusPhase === 'returned' && !dialogOpen()) focusPhase = 'ready';
  };

  const onPointerMove = () => {
    if (!dialogOpen()) focusPhase = 'ready';
  };

  return { open, requestOpen, beginConfirmation, onFocus, onBlur, onPointerMove };
};
