import { onBeforeUnmount, onMounted, ref } from 'vue';

import { createToastStackMotion } from './toast-stack-motion';
import { holdToastTimers, releaseToastTimers } from './toast-timers';

const STACK_HOVER_GRACE_PX = 12;
const LIST_SELECTOR = 'ol[data-sonner-toaster]';

/** The Sonner DOM interaction lifecycle; timer and animation policies stay with their owners. */
export function useToastStackInteraction() {
  const isStackExpanded = ref(false);
  const toasterListEl = ref<HTMLElement | null>(null);
  let stackEmptyObserver: MutationObserver | null = null;
  let touchHoldPointerId: number | null = null;
  let isPointerHoldingStack = false;
  let isFocusHoldingStack = false;
  let focusLeaveTimeout: ReturnType<typeof setTimeout> | null = null;

  // Never use the <ol>'s own rect here: every toast is absolutely positioned, so the list box
  // measures zero height.
  const getStackArea = () => {
    const list = toasterListEl.value;
    if (!list?.isConnected) return null;

    const toasts = list.querySelectorAll<HTMLElement>(
      '[data-sonner-toast]:not([data-visible="false"]):not([data-removed="true"])',
    );
    if (!toasts.length) return null;

    let top = Infinity;
    let left = Infinity;
    let right = -Infinity;
    let bottom = -Infinity;

    toasts.forEach((toastEl) => {
      const rect = toastEl.getBoundingClientRect();
      top = Math.min(top, rect.top);
      left = Math.min(left, rect.left);
      right = Math.max(right, rect.right);
      bottom = Math.max(bottom, rect.bottom);
    });

    return { top, left, right, bottom };
  };

  const isPointerInStackArea = ({ x, y }: { x: number; y: number }) => {
    const area = getStackArea();
    if (!area) return false;

    return (
      x >= area.left - STACK_HOVER_GRACE_PX &&
      x <= area.right + STACK_HOVER_GRACE_PX &&
      y >= area.top - STACK_HOVER_GRACE_PX &&
      y <= area.bottom + STACK_HOVER_GRACE_PX
    );
  };

  const getLiveToasterList = () => {
    const tracked = toasterListEl.value;
    if (tracked?.isConnected) return tracked;

    return document.querySelector<HTMLElement>(LIST_SELECTOR);
  };

  const stackMotion = createToastStackMotion({
    getList: getLiveToasterList,
    getIsExpanded: () => isStackExpanded.value,
  });

  const isFocusInsideStack = () => {
    const active = document.activeElement;
    return active instanceof Element && Boolean(active.closest(LIST_SELECTOR));
  };

  // A hold from any source outranks a release from another: the timers stay frozen until nothing
  // is holding them, and then every toast restarts from its full duration.
  const releaseTimersIfIdle = () => {
    if (isStackExpanded.value || touchHoldPointerId !== null || document.hidden || isFocusInsideStack()) return;

    releaseToastTimers();
  };

  const collapseStack = () => {
    isPointerHoldingStack = false;
    isFocusHoldingStack = false;
    document.removeEventListener('pointermove', handleStackPointerMove);
    isStackExpanded.value = false;
    stackMotion.syncStack();
    releaseTimersIfIdle();
  };

  const releasePointerHold = () => {
    isPointerHoldingStack = false;
    document.removeEventListener('pointermove', handleStackPointerMove);
    if (!isFocusInsideStack()) collapseStack();
  };

  const releaseFocusHold = () => {
    if (isFocusInsideStack()) return;

    isFocusHoldingStack = false;
    if (!isPointerHoldingStack) collapseStack();
  };

  function handleStackPointerMove(event: PointerEvent) {
    if (!isPointerInStackArea({ x: event.clientX, y: event.clientY })) releasePointerHold();
  }

  // Collapse once the last toast leaves the DOM, otherwise the next batch mounts already fanned out.
  // The attribute flips drive the stack motion compensation, which only ever runs while hovering.
  const observeStackEmptied = ({ list }: { list: HTMLElement }) => {
    stackEmptyObserver?.disconnect();
    stackEmptyObserver?.observe(list, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ['data-removed', 'data-expanded', 'style'],
    });
  };

  const trackToasterList = ({ list }: { list: HTMLElement }) => {
    if (toasterListEl.value !== list) observeStackEmptied({ list });
    toasterListEl.value = list;
  };

  const handleDocumentPointerOver = (event: PointerEvent) => {
    // A touch tap fires pointerover with no matching pointerout, so tracking it pins the stack open forever.
    if (event.pointerType === 'touch') return;

    const target = event.target;
    if (!(target instanceof Element)) return;

    const list = target.closest<HTMLElement>(LIST_SELECTOR);
    if (!list) return;

    const isNewList = toasterListEl.value !== list;
    trackToasterList({ list });
    if (isPointerHoldingStack && !isNewList) return;

    isPointerHoldingStack = true;
    isStackExpanded.value = true;
    holdToastTimers();
    document.addEventListener('pointermove', handleStackPointerMove);
  };

  // Sonner's Alt+T hotkey and a plain Tab both land focus in the list; without this the timers keep
  // running and the clamped text never reveals for anyone not using a pointer.
  const handleDocumentFocusIn = (event: FocusEvent) => {
    const target = event.target;
    if (!(target instanceof Element)) return;

    const list = target.closest<HTMLElement>(LIST_SELECTOR);
    if (!list) return;

    trackToasterList({ list });
    isFocusHoldingStack = true;
    isStackExpanded.value = true;
    holdToastTimers();
    stackMotion.handlePointerOver({ event });
  };

  // Keyed on the flag rather than the event target: dismissing a focused toast detaches it before
  // focusout fires, and a detached target no longer resolves to the list.
  const handleDocumentFocusOut = (event: FocusEvent) => {
    if (!isFocusHoldingStack) return;

    const next = event.relatedTarget;
    if (next instanceof Element && next.closest(LIST_SELECTOR)) return;

    // A null relatedTarget covers both a real leave and a window blur, and focusout runs before the
    // next element takes focus, so only a deferred read of activeElement can tell them apart.
    if (focusLeaveTimeout !== null) clearTimeout(focusLeaveTimeout);
    focusLeaveTimeout = setTimeout(() => {
      focusLeaveTimeout = null;
      releaseFocusHold();
    });
  };

  // Touch never produces the pointerover the area tracker runs on, so a tap-and-hold on the stack
  // is the only signal that the user is reading it.
  const handleDocumentPointerDown = (event: PointerEvent) => {
    if (event.pointerType !== 'touch' || touchHoldPointerId !== null) return;

    const target = event.target;
    if (!(target instanceof Element) || !target.closest(LIST_SELECTOR)) return;

    touchHoldPointerId = event.pointerId;
    holdToastTimers();
  };

  const handleDocumentPointerRelease = (event: PointerEvent) => {
    if (touchHoldPointerId !== event.pointerId) return;

    touchHoldPointerId = null;
    releaseTimersIfIdle();
  };

  const handleDocumentVisibilityChange = () => {
    if (document.hidden) {
      holdToastTimers();
      return;
    }

    releaseTimersIfIdle();
  };

  const handleStackHoverChange = (event: PointerEvent) => stackMotion.handlePointerOver({ event });

  // Re-test the coordinates instead of collapsing on any null relatedTarget: that also fires when
  // a toast grabs pointer capture mid-swipe, which would cancel the swipe.
  const handleDocumentPointerOut = (event: PointerEvent) => {
    if (event.relatedTarget !== null || !isStackExpanded.value) return;
    if (!isPointerInStackArea({ x: event.clientX, y: event.clientY })) releasePointerHold();
  };

  onMounted(() => {
    stackEmptyObserver = new MutationObserver((records) => {
      stackMotion.syncStack();

      const stackChanged = records.some(
        (record) =>
          record.type === 'childList' && record.target instanceof Element && record.target.matches(LIST_SELECTOR),
      );
      if (!stackChanged) return;

      if (!toasterListEl.value?.querySelector('li[data-sonner-toast]')) collapseStack();
    });

    // `handleStackHoverChange` must come after `handleDocumentPointerOver` so the expanded flag it
    // reads is already up to date.
    document.addEventListener('pointerover', handleDocumentPointerOver);
    document.addEventListener('pointerover', handleStackHoverChange);
    document.addEventListener('pointerout', handleDocumentPointerOut);
    document.addEventListener('pointerdown', handleDocumentPointerDown);
    document.addEventListener('pointerup', handleDocumentPointerRelease);
    document.addEventListener('pointercancel', handleDocumentPointerRelease);
    document.addEventListener('focusin', handleDocumentFocusIn);
    document.addEventListener('focusout', handleDocumentFocusOut);
    document.addEventListener('visibilitychange', handleDocumentVisibilityChange);
    document.documentElement.addEventListener('mouseleave', releasePointerHold);

    // Booting in a background tab never fires visibilitychange, so the hold has to be taken here.
    if (document.hidden) holdToastTimers();
  });

  onBeforeUnmount(() => {
    document.removeEventListener('pointerover', handleDocumentPointerOver);
    document.removeEventListener('pointerover', handleStackHoverChange);
    document.removeEventListener('pointerout', handleDocumentPointerOut);
    document.removeEventListener('pointerdown', handleDocumentPointerDown);
    document.removeEventListener('pointerup', handleDocumentPointerRelease);
    document.removeEventListener('pointercancel', handleDocumentPointerRelease);
    document.removeEventListener('focusin', handleDocumentFocusIn);
    document.removeEventListener('focusout', handleDocumentFocusOut);
    document.removeEventListener('visibilitychange', handleDocumentVisibilityChange);
    document.documentElement.removeEventListener('mouseleave', releasePointerHold);
    document.removeEventListener('pointermove', handleStackPointerMove);
    if (focusLeaveTimeout !== null) clearTimeout(focusLeaveTimeout);
    focusLeaveTimeout = null;
    stackMotion.reset();
    touchHoldPointerId = null;
    isPointerHoldingStack = false;
    isFocusHoldingStack = false;
    // Nothing is left to lift a hold once the listeners are gone, so drop it unconditionally.
    releaseToastTimers();
    stackEmptyObserver?.disconnect();
    stackEmptyObserver = null;
  });

  return { isStackExpanded };
}
