import { describe, expect, it } from 'vitest';

import { layoutBalanceTrendAxes } from './balance-trend-axis-layout';

const period = { fromDate: new Date(2026, 10, 1), toDate: new Date(2026, 10, 30) };
const formatAxisValue = (value: number) => 'Rp ' + value.toFixed(0);
const history = [{ value: -2000 }, { value: 5000 }];
const common = { ...period, formatAxisValue, width: 320, height: 300, points: history };

describe('balance trend plot geometry', () => {
  it('uses the same expanded label space and domain for visible projections on narrow screens', () => {
    const historical = layoutBalanceTrendAxes({ ...common, projectedPoints: [] });
    const projected = layoutBalanceTrendAxes({ ...common, projectedPoints: [{ value: 12345678901 }] });

    expect(projected.isMobile).toBe(true);
    expect(projected.margin.left).toBe(107);
    expect(projected.margin.left).toBeGreaterThan(historical.margin.left);
    expect(projected.margin.right).toBe(46);
    expect(projected.innerHeight).toBe(255);
    expect(projected.yScale(12345678901)).toBeGreaterThanOrEqual(0);
    expect(projected.yScale(-2000)).toBeLessThanOrEqual(projected.innerHeight);
    expect(projected.yTickValues).toHaveLength(5);
    expect(projected.yTickValues[1]! - projected.yTickValues[0]!).toBe(projected.yTickStep);
  });

  it('keeps flat history within a padded range and preserves desktop plot dimensions', () => {
    const result = layoutBalanceTrendAxes({
      ...common,
      width: 500,
      points: [{ value: 8000 }, { value: 8000 }],
      projectedPoints: [],
    });
    expect(result.isMobile).toBe(false);
    expect(result.margin.right).toBe(40);
    expect(result.yScale.domain()).toEqual([7000, 9000]);
    expect(result.yScale(8000)).toBe(result.innerHeight / 2);
    expect(result.xScale(+period.fromDate)).toBeCloseTo(0);
    expect(result.xScale(+period.toDate)).toBeCloseTo(result.innerWidth);
  });

  it('keeps labels within the existing 40-percent cap on very narrow layouts', () => {
    const result = layoutBalanceTrendAxes({
      ...common,
      width: 240,
      formatAxisValue: () => 'a deliberately long axis label',
      projectedPoints: [],
    });
    expect(result.margin.left).toBe(96);
    expect(result.innerWidth).toBe(98);
  });
});
