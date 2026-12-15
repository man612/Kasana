import type { Directive } from 'vue';

// One geometry owner: animate the outer border box, not text scale. During
// animation its ResizeObserver measures our own output, not intrinsic content.
// Retarget on actual DOM changes rather than treating every animation frame
// as a new target. Read the natural size only on a coalesced content change.
const observers = new WeakMap<HTMLElement, () => void>();
const DURATION_MS = 260;
const MIN_CHANGE_PX = 4;
const EASING = 'cubic-bezier(0.22, 0.8, 0.25, 1)';

export function observeDialogHeight(element: HTMLElement): () => void {
  if (typeof ResizeObserver === 'undefined' || typeof element.animate !== 'function') return () => {};

  let previousHeight: number | undefined;
  let wasResizingForKeyboard = element.hasAttribute('data-keyboard-resize');
  let animation: Animation | null = null;
  let target = 0;
  let deadline = 0;
  let frame = 0;
  let disposed = false;
  const keyboard = () => element.hasAttribute('data-keyboard-resize');
  const reduced = () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  const entering = () =>
    element.getAnimations?.().some((effect) => 'animationName' in effect && effect.playState === 'running');
  const blocked = () => keyboard() || element.dataset.state !== 'open' || reduced() || entering();
  const capped = (height: number) => {
    const max = getComputedStyle(element).maxHeight;
    return max.endsWith('px') && height >= Number.parseFloat(max) - 2;
  };
  const cancel = () => {
    const old = animation;
    animation = null;
    old?.cancel();
  };
  const start = (from: number, to: number, duration = DURATION_MS) => {
    previousHeight = to;
    if (Math.abs(from - to) < MIN_CHANGE_PX || duration < 16 || blocked() || capped(to)) return;
    // CSS height uses the element's box-sizing. Modal primitives are border-box;
    // the split wrapper is also border-box via the shared reset.
    target = to;
    deadline = performance.now() + duration;
    const next = element.animate([{ height: `${from}px` }, { height: `${to}px` }], {
      duration,
      easing: EASING,
    });
    animation = next;
    void next.finished.catch(() => undefined).then(() => {
      if (disposed || animation !== next) return;
      animation = null;
      // The next ResizeObserver notification reconciles non-DOM changes,
      // such as images or a viewport resize. Do not reuse a stale frame.
      previousHeight = to;
    });
  };
  const retarget = () => {
    frame = 0;
    if (disposed || !animation) return;
    if (blocked()) {
      cancel();
      previousHeight = undefined;
      return;
    }
    const from = element.offsetHeight;
    const oldTarget = target;
    const remaining = deadline - performance.now();
    cancel();
    // Cancel exposes the natural height; both reads happen before this paint.
    const natural = element.offsetHeight;
    if (!Number.isFinite(natural) || natural <= 0) {
      previousHeight = undefined;
      return;
    }
    const duration = Math.abs(natural - oldTarget) < MIN_CHANGE_PX ? remaining : DURATION_MS;
    start(from, natural, duration);
  };
  const schedule = () => {
    if (!animation || frame || disposed) return;
    frame = requestAnimationFrame(retarget);
  };

  const observer = new ResizeObserver((entries) => {
    const entry = entries[0];
    if (!entry) return;
    const resizingForKeyboard = keyboard();
    const keyboardChanged = wasResizingForKeyboard !== resizingForKeyboard;
    wasResizingForKeyboard = resizingForKeyboard;
    if (animation) {
      if (!resizingForKeyboard && !keyboardChanged && element.dataset.state === 'open' && !reduced()) return;
      cancel();
    }
    const height = entry.borderBoxSize?.[0]?.blockSize ?? element.offsetHeight;
    if (!Number.isFinite(height) || height <= 0) return;
    const from = previousHeight;
    previousHeight = height;
    if (from === undefined || resizingForKeyboard || keyboardChanged) return;
    start(from, height);
  });

  // The animation itself does not mutate DOM attributes. Observe real content
  // changes, including changed classes/styles of descendants and text/slots.
  // State or keyboard changes must cancel even when the border box is unchanged.
  const mutations = typeof MutationObserver === 'undefined' ? null : new MutationObserver((records) => {
    if (!animation) return;
    if (blocked()) {
      cancel();
      previousHeight = undefined;
      return;
    }
    if (records.some((record) => record.target !== element || record.type === 'childList')) schedule();
  });
  mutations?.observe(element, {
    subtree: true,
    childList: true,
    characterData: true,
    attributes: true,
    attributeFilter: ['class', 'style', 'hidden', 'data-state', 'data-keyboard-resize', 'aria-expanded'],
  });
  observer.observe(element, { box: 'border-box' });
  return () => {
    disposed = true;
    observer.disconnect();
    mutations?.disconnect();
    cancelAnimationFrame(frame);
    cancel();
  };
}

export const vAnimateDialogHeight: Directive<HTMLElement, boolean | undefined> = {
  mounted(element, { value }) {
    if (value === false) return;
    observers.set(element, observeDialogHeight(element));
  },
  updated(element, { value, oldValue }) {
    if ((value === false) === (oldValue === false)) return;
    observers.get(element)?.();
    observers.delete(element);
    if (value !== false) observers.set(element, observeDialogHeight(element));
  },
  unmounted(element) {
    observers.get(element)?.();
    observers.delete(element);
  },
};
