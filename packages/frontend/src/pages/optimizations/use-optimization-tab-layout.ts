import { useElementSize } from '@vueuse/core';
import { computed, ref } from 'vue';

const MOBILE_MODE_MAX_WIDTH_PX = 672;

/** Measure the available page width (not viewport width) and style only the active tab. */
export const useOptimizationTabLayout = <Tab extends string>({ activeTab }: { activeTab: { readonly value: Tab } }) => {
  const pageRef = ref<HTMLElement | null>(null);
  const { width: pageWidth } = useElementSize(pageRef);
  const isMobileMode = computed(() => pageWidth.value > 0 && pageWidth.value < MOBILE_MODE_MAX_WIDTH_PX);

  // An inactive TabsContent uses hidden; adding display:flex would override that attribute.
  const tabContentClass = ({ tab }: { tab: Tab }) =>
    activeTab.value === tab ? 'mt-3 flex min-h-0 flex-1 flex-col' : undefined;

  return { pageRef, isMobileMode, tabContentClass };
};
