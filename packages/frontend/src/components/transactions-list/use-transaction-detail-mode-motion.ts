import { onScopeDispose, type Ref } from 'vue';

/** Owns the temporary height and WAAPI animation, not the editor mode or DOM. */
export function useTransactionDetailModeMotion({
  body,
  open,
}: {
  body: Readonly<Ref<HTMLElement | null>>;
  open: Readonly<Ref<boolean>>;
}) {
  let bodyMotion: Animation | undefined;
  let heldBody: { element: HTMLElement; height: number } | undefined;
  const prefersReducedMotion = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const stopBodyMotion = () => {
    if (heldBody) heldBody.element.style.removeProperty('height');
    heldBody = undefined;
    bodyMotion?.cancel();
    bodyMotion = undefined;
  };
  onScopeDispose(stopBodyMotion);

  const prepareModeHeight = () => {
    const element = body.value;
    const height = element ? Number.parseFloat(getComputedStyle(element).height) : 0;
    stopBodyMotion();
    if (element?.animate && height > 0 && !prefersReducedMotion()) {
      // Keep the sheet anchored between the outgoing and incoming panels.
      heldBody = { element, height };
      element.style.height = `${height}px`;
    }
  };

  const animateModeHeight = () => {
    const held = heldBody;
    if (!held) return;
    const { element, height } = held;
    stopBodyMotion();
    // The preference may change while the outgoing panel is leaving.
    if (!element.isConnected || !open.value || prefersReducedMotion()) return;
    const to = element.offsetHeight;
    if (Math.abs(to - height) < 2) return;
    const motion = getComputedStyle(element);
    const animation = element.animate([{ height: `${height}px` }, { height: `${to}px` }], {
      duration: Number.parseFloat(motion.getPropertyValue('--kasana-motion-normal')),
      easing: motion.getPropertyValue('--kasana-motion-ease').trim(),
    });
    bodyMotion = animation;
    void animation.finished
      .catch(() => undefined)
      .then(() => {
        if (bodyMotion === animation) bodyMotion = undefined;
      });
  };

  return { stopBodyMotion, prepareModeHeight, animateModeHeight };
}

// The panel becomes interactive before its transition ends. The heading is a
// fallback, not a reason to move focus away from a control or an open picker.
export function focusEnteredTransactionPanel(panel: Element) {
  if (!panel.isConnected || panel.closest('[inert]')) return;
  const active = panel.ownerDocument.activeElement;
  if (panel.contains(active)) return;
  const overlay = active?.closest('[data-lajur-overlay-layer="open"][data-lajur-nested-overlay]');
  if (overlay && !overlay.contains(panel)) return;
  (
    panel.querySelector<HTMLElement>('[data-transaction-heading]') ??
    (panel instanceof HTMLElement && panel.matches('[data-transaction-heading]') ? panel : null)
  )?.focus({ preventScroll: true });
}
