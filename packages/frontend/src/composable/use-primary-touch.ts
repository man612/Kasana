import { createSharedComposable, useMediaQuery } from '@vueuse/core';
import { computed } from 'vue';

// All consumers read the same primary-pointer media query. Keep a single
// reactive source per active app scope, without sharing per-control state.
export const usePrimaryTouch = createSharedComposable(() => {
  const coarse = useMediaQuery('(pointer: coarse)');
  return computed(() => coarse.value);
});
