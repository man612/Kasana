import { describe, expect, it, vi } from 'vitest';

import { buildBalanceTrendHeadline } from './balance-trend-metrics';
import { type BalanceTypeValue, buildBalanceTrendSeries } from './balance-trend-series';
import { buildBalanceTrendTooltipData } from './balance-trend-tooltip-data';

const row = {
  date: '2026-12-01',
  accountsBalance: 100.25,
  portfoliosBalance: 50.75,
  venturesBalance: 12,
  vehiclesBalance: 30,
  loansBalance: -40.5,
  totalBalance: 152.5,
};

describe('balance trend metric across readouts', () => {
  it('orients selected debt but retains a signed liability for the total tooltip', () => {
    const history = [row, { ...row, date: '2026-12-02', loansBalance: -30, totalBalance: 163 }];
    const readTotal = vi.fn((point: { totalBalance: number }) => point.totalBalance);
    const headline = buildBalanceTrendHeadline({
      history,
      previousHistory: [row],
      balanceType: 'loans',
      getEffectiveTotal: readTotal,
    });
    expect(headline).toEqual({ current: 30, previous: 40.5 });
    expect(readTotal).not.toHaveBeenCalled();

    const series = buildBalanceTrendSeries({ history, balanceType: 'loans', getEffectiveTotal: readTotal });
    expect(series.map(({ value, totalBalance }) => [value, totalBalance])).toEqual([
      [40.5, 152.5],
      [30, 163],
    ]);
    expect(readTotal).toHaveBeenCalledTimes(2);
    expect(buildBalanceTrendTooltipData({ point: series[1], previous: series[0] })).toMatchObject({
      totalBalance: 30,
      deltaAbsolute: -10.5,
      breakdown: { loans: { value: -30, delta: 10.5 } },
    });
  });

  it('preserves headline fallback and signed zero separately from the series and breakdown', () => {
    const history = [row, { ...row, date: '2026-12-02', accountsBalance: NaN, loansBalance: -0 }];
    const getEffectiveTotal = () => 200;
    expect(
      buildBalanceTrendHeadline({ history, previousHistory: undefined, balanceType: 'accounts', getEffectiveTotal }),
    ).toEqual({ current: 0, previous: 0 });
    expect(
      buildBalanceTrendSeries({ history, balanceType: 'accounts', getEffectiveTotal }).map(({ value }) => value),
    ).toEqual([100.25]);

    const loans = buildBalanceTrendSeries({ history, balanceType: 'loans', getEffectiveTotal });
    expect(
      buildBalanceTrendHeadline({ history, previousHistory: undefined, balanceType: 'loans', getEffectiveTotal }),
    ).toEqual({ current: -0, previous: -0 });
    expect(loans[1]?.value).toBe(0);
    expect(buildBalanceTrendTooltipData({ point: loans[1] }).breakdown.loans.value).toBe(-0);

    // Unsupported selector input still uses total, never an inherited object property.
    const balanceType = 'constructor' as BalanceTypeValue;
    expect(buildBalanceTrendSeries({ history, balanceType, getEffectiveTotal }).map(({ value }) => value)).toEqual([
      200, 200,
    ]);
    expect(buildBalanceTrendHeadline({ history, previousHistory: [row], balanceType, getEffectiveTotal })).toEqual({
      current: 200,
      previous: 200,
    });
  });
});
