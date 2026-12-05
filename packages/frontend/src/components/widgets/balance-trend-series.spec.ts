import { startOfDay } from 'date-fns';
import { describe, expect, it } from 'vitest';

import {
  buildBalanceTrendSeries,
  buildMiniTrend,
  sampleBalanceTrendRows,
  summarizeBalanceTrend,
} from './balance-trend-series';
import { composeNetWorth } from './net-worth-composition';

const row = (date: string, overrides = {}) => ({
  date,
  accountsBalance: 100,
  portfoliosBalance: 50,
  vehiclesBalance: 20,
  venturesBalance: 30,
  loansBalance: -40,
  totalBalance: 160,
  ...overrides,
});
const series = (history: ReturnType<typeof row>[] | undefined) =>
  buildBalanceTrendSeries({ history, balanceType: 'total', getEffectiveTotal: (point) => point.totalBalance });

describe('balance trend series', () => {
  it.each([
    ['accounts', 100],
    ['portfolios', 50],
    ['vehicles', 20],
    ['ventures', 30],
    ['loans', 40],
    ['total', 130],
  ] as const)('selects the %s series without changing component signs', (balanceType, expected) => {
    const result = buildBalanceTrendSeries({
      history: [row('2026-12-01')],
      balanceType,
      getEffectiveTotal: (point) =>
        composeNetWorth({
          point,
          settings: { includeVentures: false, includeVehicles: true, includeLoans: true },
        }),
    });
    expect(result).toHaveLength(1);
    expect(result[0]).toMatchObject({
      value: expected,
      loansBalance: -40,
      totalBalance: 130,
      date: startOfDay(new Date(2026, 11, 1)).getTime(),
    });
  });

  it('filters invalid date and nonfinite selected values, retaining zero', () => {
    expect(series(undefined)).toEqual([]);
    const result = series([
      row('not-a-date'),
      row('2026-12-02', { totalBalance: Number.NaN }),
      row('2026-12-03', { totalBalance: 0 }),
    ]);
    expect(result.map((p) => p.value)).toEqual([0]);
  });

  it('calculates an absolute change only for distinct dates', () => {
    const points = series([row('2026-12-01'), row('2026-12-02', { totalBalance: 140 })]);
    expect(summarizeBalanceTrend(points)).toEqual({ start: 160, change: -20 });
    expect(summarizeBalanceTrend(points.slice(0, 1))).toBeUndefined();
    expect(summarizeBalanceTrend([])).toBeUndefined();
  });

  it('preserves mini chart endpoints and handles empty/single-point series', () => {
    expect(buildMiniTrend([])).toBeNull();
    const points = series([row('2026-12-01'), row('2026-12-02', { totalBalance: 200 })]);
    expect(buildMiniTrend(points)).toMatchObject({ pointCount: 2, path: 'M4,42L296,6', end: { x: 296, y: 6 } });
    expect(buildMiniTrend(points.slice(0, 1))).toMatchObject({ pointCount: 1, end: { x: 150, y: 24 } });
  });

  it('samples the table without losing a selected unsampled point', () => {
    const points = series(Array.from({ length: 25 }, (_, i) => row('2026-12-' + String(i + 1).padStart(2, '0'))));
    const sample = sampleBalanceTrendRows({ rows: points, inspectedDate: null });
    expect(sample).toHaveLength(12);
    expect(sample[0]).toBe(points[0]);
    expect(sample.at(-1)).toBe(points.at(-1));
    const missing = points.find((p) => !sample.includes(p))!;
    const selected = sampleBalanceTrendRows({ rows: points, inspectedDate: missing.date });
    expect(selected).toHaveLength(13);
    expect(selected).toContain(missing);
    expect(selected.map((p) => p.date)).toEqual(selected.map((p) => p.date).sort((a, b) => a - b));
    expect(sampleBalanceTrendRows({ rows: points, inspectedDate: sample[0]!.date })).toEqual(sample);
    expect(sampleBalanceTrendRows({ rows: points.slice(0, 5), inspectedDate: null })).toEqual(points.slice(0, 5));
  });
});
