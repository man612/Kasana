import { describe, expect, it } from 'vitest';

import { buildBalanceTrendHeadline } from './balance-trend-headline';
import { compareBalancePeriods } from './compare-balance-periods';
import { composeNetWorth } from './net-worth-composition';

const row = {
  accountsBalance: 123456.78,
  portfoliosBalance: 500,
  venturesBalance: 300,
  vehiclesBalance: 200,
  loansBalance: -400,
  totalBalance: 124056.78,
};
const previous = { ...row, accountsBalance: 120000, loansBalance: -500 };
const getEffectiveTotal = (point: typeof row) =>
  composeNetWorth({ point, settings: { includeVehicles: true, includeVentures: false, includeLoans: true } });

describe('balance trend headline', () => {
  it.each([
    ['accounts', 123456.78, 120000],
    ['portfolios', 500, 500],
    ['ventures', 300, 300],
    ['vehicles', 200, 200],
    ['loans', 400, 500],
  ] as const)('preserves %s values and uses the last raw row', (balanceType, current, prior) => {
    expect(
      buildBalanceTrendHeadline({
        history: [previous, row],
        previousHistory: [row, previous],
        balanceType,
        getEffectiveTotal,
      }),
    ).toEqual({ current, previous: prior });
  });

  it('uses the selected net-worth composition without rounding the native values', () => {
    const headline = buildBalanceTrendHeadline({
      history: [row],
      previousHistory: [previous],
      balanceType: 'total',
      getEffectiveTotal,
    });
    expect(headline.current).toBeCloseTo(123756.78, 6);
    expect(headline.previous).toBe(120200);
  });

  it('preserves missing-current and zero-previous behavior without inventing a percentage', () => {
    expect(
      buildBalanceTrendHeadline({
        history: [],
        previousHistory: [previous],
        balanceType: 'accounts',
        getEffectiveTotal,
      }),
    ).toEqual({ current: 0, previous: 0 });
    expect(
      buildBalanceTrendHeadline({
        history: [row],
        previousHistory: undefined,
        balanceType: 'accounts',
        getEffectiveTotal,
      }),
    ).toEqual({ current: 123456.78, previous: 0 });
    const result = buildBalanceTrendHeadline({
      history: [row],
      previousHistory: [{ ...row, accountsBalance: 0 }],
      balanceType: 'accounts',
      getEffectiveTotal,
    });
    expect(result).toEqual({ current: 123456.78, previous: 0 });
    expect(compareBalancePeriods(result)).toEqual({ absolute: 123456.78, percent: null });
    expect(compareBalancePeriods({ current: result.current, previous: null })).toEqual({
      absolute: null,
      percent: null,
    });
  });
});
