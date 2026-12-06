import * as d3 from 'd3';
import { onBeforeUnmount, shallowRef, watch, type Ref } from 'vue';

import type { buildMiniTrend } from './balance-trend-series';

export function useBalanceTrendMiniAnimation({
  miniTrend,
  motion,
}: {
  miniTrend: Readonly<Ref<ReturnType<typeof buildMiniTrend>>>;
  motion: Readonly<Ref<string>>;
}) {
  const miniAnimation = shallowRef<{ path: string; area: string }>();
  let miniFrame = 0;
  watch(miniTrend, (next, previous) => {
    cancelAnimationFrame(miniFrame);
    const visible = miniAnimation.value ?? previous;
    miniAnimation.value = undefined;
    if (!visible || !next || next.pointCount !== previous?.pointCount || motion.value === 'reduce') return;
    const line = d3.interpolateString(visible.path, next.path);
    const area = d3.interpolateString(visible.area, next.area);
    const start = performance.now();
    const renderMiniFrame = (time: number) => {
      const progress = Math.min(1, (time - start) / 240);
      if (progress >= 1) {
        miniAnimation.value = undefined;
        return;
      }
      const step = d3.easeCubicOut(progress);
      miniAnimation.value = { path: line(step), area: area(step) };
      miniFrame = requestAnimationFrame(renderMiniFrame);
    };
    miniFrame = requestAnimationFrame(renderMiniFrame);
  });
  watch(motion, (preference) => {
    if (preference !== 'reduce') return;
    cancelAnimationFrame(miniFrame);
    miniAnimation.value = undefined;
  });
  onBeforeUnmount(() => cancelAnimationFrame(miniFrame));

  return { miniAnimation };
}
