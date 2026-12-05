import { startOfDay } from 'date-fns';
import { describe, expect, it } from 'vitest';
import { generateDateSteps, getChartWindow, moveChartWindowStart } from './balance-trend-chart-range';

describe('balance trend date ticks', () => {
  const fromDate = new Date(2026, 0, 1, 14, 30);
  const toDate = new Date(2026, 0, 9, 18, 45);
  const from = startOfDay(fromDate).getTime();
  const to = startOfDay(toDate).getTime();

  it('keeps both local-day endpoints and interpolates the default five ticks', () => {
    expect(generateDateSteps({ fromDate, toDate })).toEqual([
      from,
      Math.floor(from + (to - from) / 4),
      Math.floor(from + ((to - from) * 2) / 4),
      Math.floor(from + ((to - from) * 3) / 4),
      to,
    ]);
    expect(fromDate.getHours()).toBe(14);
    expect(toDate.getHours()).toBe(18);
  });

  it('supports two ticks and retains the existing same-day behavior', () => {
    expect(generateDateSteps({ datesToShow: 2, fromDate, toDate })).toEqual([from, to]);
    expect(generateDateSteps({ datesToShow: 2, fromDate, toDate: fromDate })).toEqual([from, from]);
  });
});

describe('balance trend chart window', () => {
  const data = Array.from({ length: 40 }, (_, i) => i);

  it('returns no subset until a window is selected or when all points fit', () => {
    expect(getChartWindow({ data, start: null, windowSize: 31 })).toBeNull();
    expect(getChartWindow({ data: data.slice(0, 31), start: 0, windowSize: 31 })).toBeNull();
  });

  it('selects the requested range without mutating the original data', () => {
    expect(getChartWindow({ data, start: 3, windowSize: 31 })).toEqual(data.slice(3, 34));
    expect(data).toEqual(Array.from({ length: 40 }, (_, i) => i));
  });

  it('clamps a stale start when the underlying series shrinks', () => {
    expect(getChartWindow({ data, start: 50, windowSize: 31 })).toEqual(data.slice(9));
  });

  it('starts at the last or first window according to the existing pan direction', () => {
    expect(moveChartWindowStart({ start: null, lastStart: 9, points: -1 })).toBe(9);
    expect(moveChartWindowStart({ start: null, lastStart: 9, points: 1 })).toBe(0);
  });

  it('clamps movement in either direction', () => {
    expect(moveChartWindowStart({ start: 4, lastStart: 9, points: 3 })).toBe(7);
    expect(moveChartWindowStart({ start: 4, lastStart: 9, points: 100 })).toBe(9);
    expect(moveChartWindowStart({ start: 4, lastStart: 9, points: -100 })).toBe(0);
  });
});
