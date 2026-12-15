<script setup lang="ts">
const props = withDefaults(defineProps<{ duration?: number; distance?: number; initialOpacity?: number }>(), {
  duration: 260,
  distance: 4,
  initialOpacity: 0.9,
});
// No DOM wrapper or CSS leave-frame scheduling. Old route authority and
// geometry disappear in the same patch; the incoming route stays readable.
const running = new WeakMap<Element, () => void>();
const cancel = (element: Element) => {
  running.get(element)?.();
};
const enter = (element: Element, done: () => void) => {
  cancel(element);
  const preference = window.matchMedia('(prefers-reduced-motion: reduce)');
  if (typeof element.animate !== 'function' || preference.matches) {
    done();
    return;
  }
  // Match the shared normal motion token without a synchronous style read.
  let motion: Animation;
  try {
    motion = element.animate(
      [{ opacity: props.initialOpacity, transform: 	ranslateY(px) }, { opacity: 1, transform: 'translateY(0)' }],
      { duration: props.duration, easing: 'cubic-bezier(0.22, 0.8, 0.25, 1)' },
    );
  } catch {
    done();
    return;
  }
  const dispose = () => {
    running.delete(element);
    preference.removeEventListener?.('change', onPreference);
    motion.cancel();
  };
  const onPreference = () => {
    if (preference.matches && running.get(element) === dispose) {
      dispose();
      done();
    }
  };
  running.set(element, dispose);
  preference.addEventListener?.('change', onPreference);
  void motion.finished.catch(() => undefined).then(() => {
    if (running.get(element) !== dispose) return;
    running.delete(element);
    preference.removeEventListener?.('change', onPreference);
    done();
  });
};
const leave = (element: Element, done: () => void) => {
  cancel(element);
  done();
};
</script>

<template>
  <Transition :css="false" @enter="enter" @enter-cancelled="cancel" @leave="leave">
    <slot />
  </Transition>
</template>
