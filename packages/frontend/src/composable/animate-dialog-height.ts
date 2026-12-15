import type { Directive } from 'vue';

// One geometry owner: animate the outer border box, not text scale. During
// animation its ResizeObserver measures our own output, not intrinsic content.
// Retarget on actual DOM changes rather than treating every animation frame
// as a new target. Read the natural size only on a coalesced content change.
const observers = new WeakMap<HTMLElement, () => void>();
const OMEGA = 26;
const MIN_CHANGE_PX = 4;
type Spring = { from: number; to: number; velocity: number; duration: number };
export function springHeightState(from: number, to: number, velocity: number, time: number) {
  const delta = from - to;
  const coefficient = velocity + OMEGA * delta;
  const decay = Math.exp(-OMEGA * time);
  return {
    height: to + (delta + coefficient * time) * decay,
    velocity: (coefficient - OMEGA * (delta + coefficient * time)) * decay,
  };
}
export function springHeightFrames(from: number, to: number, velocity = 0) {
  const step = 1 / 120;
  let count = 1;
  for (; count < 72; count++) {
    const state = springHeightState(from, to, velocity, count * step);
    if (Math.abs(state.height - to) < 0.35 && Math.abs(state.velocity) < 10) break;
  }
  const duration = count * step;
  const frames = Array.from({ length: count + 1 }, (_, i) => ({
    height: `${i === count ? to : Math.max(1, springHeightState(from, to, velocity, i * step).height)}px`,
    offset: i / count,
  }));
  return { frames, duration };
}

export function observeDialogHeight(element: HTMLElement): () => void {
  if (typeof ResizeObserver === 'undefined' || typeof element.animate !== 'function') return () => {};

  let previousHeight: number | undefined;
  let wasResizingForKeyboard = element.hasAttribute('data-keyboard-resize');
  let animation: Animation | null = null;
  let target = 0;
  let spring: Spring | null = null;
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
    spring = null;
    old?.cancel();
  };
  const start = (from: number, to: number, velocity = 0) => {
    previousHeight = to;
    if (Math.abs(from - to) < MIN_CHANGE_PX || blocked() || capped(to)) return;
    const boundedVelocity = Math.max(-3000, Math.min(3000, velocity));
    const { frames, duration } = springHeightFrames(from, to, boundedVelocity);
    target = to;
    spring = { from, to, velocity: boundedVelocity, duration };
    const next = element.animate(frames, { duration: duration * 1000, easing: 'linear' });
    animation = next;
    void next.finished.catch(() => undefined).then(() => {
      if (disposed || animation !== next) return;
      animation = null;
      spring = null;
      previousHeight = to;
    });
  };
  const retarget = () => {
    frame = 0;
    const current = animation;
    const motion = spring;
    if (disposed || !current || !motion) return;
    if (blocked()) {
      cancel();
      previousHeight = undefined;
      return;
    }
    const elapsed = Math.max(0, Math.min(motion.duration, Number(current.currentTime ?? 0) / 1000));
    const { velocity } = springHeightState(motion.from, motion.to, motion.velocity, elapsed);
    const from = element.offsetHeight;
    // Temporarily detach the keyframe effect to read intrinsic geometry.
    // Restore the SAME timeline before paint if its destination is unchanged.
    // This avoids restarting on cosmetic class/attribute mutations.
    const effect = current.effect;
    if (!(effect instanceof KeyframeEffect)) return;
    let natural: number;
    try {
      effect.target = null;
      natural = element.offsetHeight;
    } finally {
      effect.target = element;
    }
    if (!Number.isFinite(natural) || natural <= 0) return;
    if (Math.abs(natural - target) < MIN_CHANGE_PX) return;
    cancel();
    start(from, natural, velocity);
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
