import { afterEach, describe, expect, it, vi } from 'vitest';
import { effectScope } from 'vue';

import { getMiniKeyboardIndex, useBalanceTrendInteraction } from './use-balance-trend-interaction';

const cleanup: (() => void)[] = [];
afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

function setup() {
  vi.useFakeTimers();
  const scope = effectScope();
  cleanup.push(() => scope.stop());
  const frames = new Map<number, FrameRequestCallback>();
  let id = 0;
  vi.stubGlobal('requestAnimationFrame', (fn: FrameRequestCallback) => {
    frames.set(++id, fn);
    return id;
  });
  vi.stubGlobal('cancelAnimationFrame', (frame: number) => frames.delete(frame));
  const render = vi.fn();
  const hide = vi.fn();
  const state = scope.run(() => useBalanceTrendInteraction({ hidePoint: hide, render }))!;
  hide.mockImplementation(() => {
    state.stopTooltipTimer();
    state.cancelHover();
  });
  const tick = () => {
    const callbacks = [...frames.values()];
    frames.clear();
    callbacks.forEach((fn) => fn(0));
  };
  return { scope, ...state, frames, render, hide, tick };
}

function pointer(overrides: Partial<PointerEvent> = {}): PointerEvent {
  return {
    isPrimary: true,
    pointerId: 1,
    pointerType: 'touch',
    button: 0,
    buttons: 1,
    clientX: 0,
    clientY: 0,
    ...overrides,
  } as PointerEvent;
}

describe('mini balance trend keyboard navigation', () => {
  it('steps across actual sparse points, clamps both ends and leaves unrelated keys alone', () => {
    const points = [
      { date: '2026-12-01', value: 123456 },
      { date: '2026-12-03', value: -234567 },
      { date: '2026-12-08', value: 345678 },
    ];
    const step = (key: string, index: number) => getMiniKeyboardIndex({ key, index, pointCount: points.length });
    expect(points[step('ArrowLeft', 2)!]).toEqual(points[1]);
    expect(points[step('ArrowDown', 1)!]).toEqual(points[0]);
    expect(step('ArrowLeft', 0)).toBe(0);
    expect(points[step('ArrowRight', 0)!]).toEqual(points[1]);
    expect(points[step('ArrowUp', 1)!]).toEqual(points[2]);
    expect(step('ArrowRight', 2)).toBe(2);
    expect(step('Home', 2)).toBe(0);
    expect(step('End', 0)).toBe(2);
    expect(step('Escape', 1)).toBeUndefined();
    expect(step('Tab', 1)).toBeUndefined();
    expect(getMiniKeyboardIndex({ key: 'ArrowRight', index: 0, pointCount: 1 })).toBe(0);
    expect(getMiniKeyboardIndex({ key: 'Home', index: 0, pointCount: 0 })).toBeUndefined();
  });

  it('cancels a queued pointer inspection and touch linger before keyboard inspection', () => {
    const s = setup();
    const inspect = vi.fn();
    expect(s.queuePointInspection({ event: pointer(), inspect })).toBe(true);
    s.finishTooltipPointer(pointer());
    s.stopTooltipTimer();
    s.cancelHover();
    expect(s.queuePointInspection({ event: pointer({ buttons: 0 }), inspect })).toBe(false);
    expect(s.queuePointInspection({ event: pointer({ isPrimary: false }), inspect })).toBe(false);
    s.tick();
    vi.advanceTimersByTime(500);
    expect(inspect).not.toHaveBeenCalled();
    expect(s.hide).not.toHaveBeenCalled();
    expect(s.queuePointInspection({ event: pointer({ pointerType: 'mouse', buttons: 0 }), inspect })).toBe(true);
    s.tick();
    expect(inspect).toHaveBeenCalledTimes(1);
  });
});

describe('balance trend interaction lifecycle', () => {
  it('coalesces resize/render requests, retains the latest hover, and filters non-primary or released touches', () => {
    const s = setup();
    const first = vi.fn();
    const last = vi.fn();
    s.scheduleChartRender();
    s.scheduleChartRender();
    s.queuePointInspection({ event: pointer(), inspect: first });
    s.queuePointInspection({ event: pointer({ pointerType: 'mouse', buttons: 0 }), inspect: last });
    s.queuePointInspection({ event: pointer({ isPrimary: false }), inspect: first });
    s.queuePointInspection({ event: pointer({ buttons: 0 }), inspect: first });
    expect(s.frames.size).toBe(2);
    s.tick();
    expect(s.render).toHaveBeenCalledTimes(1);
    expect(last).toHaveBeenCalledTimes(1);
    expect(first).not.toHaveBeenCalled();
    s.scheduleChartRender();
    s.tick();
    expect(s.render).toHaveBeenCalledTimes(2);
  });

  it('suppresses exactly one click following a drag, but not a tap or a different pointer', () => {
    const s = setup();
    const event = new MouseEvent('click');
    const stop = vi.spyOn(event, 'stopPropagation');
    s.rememberChartPointer(pointer());
    s.finishChartPointer(pointer({ pointerId: 2, clientX: 100 }));
    s.protectChartPan(event);
    expect(stop).not.toHaveBeenCalled();
    s.finishChartPointer(pointer({ clientX: 10 }));
    s.protectChartPan(event);
    s.protectChartPan(event);
    expect(stop).toHaveBeenCalledTimes(1);
    s.rememberChartPointer(pointer());
    s.finishChartPointer(pointer({ clientX: 9 }));
    s.protectChartPan(event);
    expect(stop).toHaveBeenCalledTimes(1);
  });

  it('keeps the 320ms touch linger, does not extend it on leave, and preserves table selection on mouse leave', () => {
    const s = setup();
    s.finishTooltipPointer(pointer());
    vi.advanceTimersByTime(200);
    s.leaveChart(pointer());
    vi.advanceTimersByTime(119);
    expect(s.hide).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1);
    expect(s.hide).toHaveBeenCalledTimes(1);
    s.leaveChart(pointer({ pointerType: 'mouse' }));
    expect(s.hide).toHaveBeenLastCalledWith({ preserveSelection: true });
  });

  it('cancels all scheduled work on disposal and rejects later frame scheduling', () => {
    const s = setup();
    const inspect = vi.fn();
    s.queuePointInspection({ event: pointer(), inspect });
    s.scheduleChartRender();
    s.rememberChartPointer(pointer());
    s.finishChartPointer(pointer());
    expect(s.frames.size).toBe(2);
    s.scope.stop();
    expect(s.frames.size).toBe(0);
    s.scheduleChartRender();
    s.queuePointInspection({ event: pointer(), inspect });
    vi.advanceTimersByTime(500);
    s.tick();
    expect(s.hide).not.toHaveBeenCalled();
    expect(inspect).not.toHaveBeenCalled();
    expect(s.render).not.toHaveBeenCalled();
  });
});
