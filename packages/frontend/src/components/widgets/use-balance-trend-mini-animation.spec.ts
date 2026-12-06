import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, nextTick, ref } from 'vue';

import { buildMiniTrend, type ChartPoint } from './balance-trend-series';
import { useBalanceTrendMiniAnimation } from './use-balance-trend-mini-animation';

const cleanup: (() => void)[] = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

function setup() {
  const frames = new Map<number, FrameRequestCallback>();
  let id = 0;
  vi.stubGlobal('requestAnimationFrame', (fn: FrameRequestCallback) => {
    frames.set(++id, fn);
    return id;
  });
  vi.stubGlobal('cancelAnimationFrame', (frame: number) => frames.delete(frame));
  vi.spyOn(performance, 'now').mockReturnValue(0);
  const point = (date: number, value: number): ChartPoint => ({
    date,
    value,
    accountsBalance: value,
    portfoliosBalance: 0,
    venturesBalance: 0,
    vehiclesBalance: 0,
    loansBalance: 0,
    totalBalance: value,
  });
  const trend = (middle: number) => buildMiniTrend([point(1, 0), point(2, middle), point(3, 100)]);
  const miniTrend = ref(trend(20));
  const motion = ref('no-preference');
  let result!: ReturnType<typeof useBalanceTrendMiniAnimation>;
  const wrapper = mount(
    defineComponent({
      setup() {
        result = useBalanceTrendMiniAnimation({ miniTrend, motion });
        return () => null;
      },
    }),
  );
  cleanup.push(() => {
    if (wrapper.exists()) wrapper.unmount();
  });
  function tick(time: number) {
    const callbacks = [...frames.values()];
    frames.clear();
    callbacks.forEach((fn) => fn(time));
  }
  return { ...result, miniTrend, motion, trend, frames, tick, wrapper };
}

describe('mini chart animation', () => {
  it('interpolates the current path and clears the temporary path at the end', async () => {
    const s = setup();
    s.miniTrend.value = s.trend(80);
    await nextTick();
    expect(s.frames.size).toBe(1);
    s.tick(120);
    expect(s.miniAnimation.value?.path).toBeTruthy();
    expect(s.miniAnimation.value?.path).not.toBe(s.miniTrend.value?.path);
    s.tick(240);
    expect(s.miniAnimation.value).toBeUndefined();
    expect(s.frames.size).toBe(0);
  });
  it('does not animate reduced-motion updates', async () => {
    const s = setup();
    s.motion.value = 'reduce';
    s.miniTrend.value = s.trend(80);
    await nextTick();
    expect(s.frames.size).toBe(0);
    expect(s.miniAnimation.value).toBeUndefined();
  });
  it('stops a running interpolation when reduced motion is enabled', async () => {
    const s = setup();
    s.miniTrend.value = s.trend(80);
    await nextTick();
    s.tick(120);
    expect(s.frames.size).toBe(1);
    expect(s.miniAnimation.value).toBeDefined();
    s.motion.value = 'reduce';
    await nextTick();
    expect(s.frames.size).toBe(0);
    expect(s.miniAnimation.value).toBeUndefined();
    s.motion.value = 'no-preference';
    await nextTick();
    expect(s.frames.size).toBe(0);
  });
  it('cancels a pending frame on unmount', async () => {
    const s = setup();
    s.miniTrend.value = s.trend(80);
    await nextTick();
    expect(s.frames.size).toBe(1);
    s.wrapper.unmount();
    expect(s.frames.size).toBe(0);
  });
});
