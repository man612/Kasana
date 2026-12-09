import { useElementSize, useLocalStorage } from '@vueuse/core';
import { computed, ref } from 'vue';

import { CUSTOM_BREAKPOINTS, useWindowBreakpoints } from './window-breakpoints';

/**
 * Shared measured layout for Analytics and Settings. The page owns its route,
 * navigation markup, transition readiness and independent collapse preference.
 */
export const useSectionNavigationLayout = ({ storageKey }: { storageKey: string }) => {
  const containerRef = ref<HTMLElement | null>(null);
  const { width: containerWidth } = useElementSize(containerRef);

  const isMobileView = useWindowBreakpoints(CUSTOM_BREAKPOINTS.uiMobile, { wait: 50 });
  const isCompactLayout = computed(() => containerWidth.value < 920);
  const navMaxHeight = computed(() => (isCompactLayout.value ? '' : 'max-h-[calc(100dvh-var(--header-height)-2rem)]'));
  const isCollapsed = useLocalStorage(storageKey, false);

  return { containerRef, isMobileView, isCompactLayout, navMaxHeight, isCollapsed };
};
