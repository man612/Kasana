import type { ChartPoint } from './balance-trend-series';
import { compareBalancePeriods } from './compare-balance-periods';

export type BalanceTrendBreakdownKey = 'accounts' | 'portfolios' | 'ventures' | 'vehicles' | 'loans';

const componentFields = {
  accounts: 'accountsBalance',
  portfolios: 'portfoliosBalance',
  ventures: 'venturesBalance',
  vehicles: 'vehiclesBalance',
  loans: 'loansBalance',
} as const;

export function buildBalanceTrendTooltipData({
  point,
  previous,
  dateLabel = '',
}: {
  point?: ChartPoint;
  previous?: ChartPoint;
  dateLabel?: string;
}) {
  const row = (key: BalanceTrendBreakdownKey) => {
    const value = point?.[componentFields[key]] ?? 0;
    return { value, delta: point && previous ? value - previous[componentFields[key]] : 0 };
  };
  const { absolute, percent } = point
    ? compareBalancePeriods({ current: point.value, previous: previous?.value })
    : { absolute: null, percent: null };

  return {
    dateLabel,
    // Selected series value (not the net-worth total when inspecting a single component).
    totalBalance: point?.value ?? 0,
    deltaAbsolute: absolute,
    deltaPercent: percent,
    breakdown: {
      accounts: row('accounts'),
      portfolios: row('portfolios'),
      ventures: row('ventures'),
      vehicles: row('vehicles'),
      loans: row('loans'),
    },
  };
}
export type BalanceTrendTooltipData = ReturnType<typeof buildBalanceTrendTooltipData>;
