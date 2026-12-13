import { type BalanceTrendBreakdownKey, readBalanceTrendRawComponent } from './balance-trend-metrics';
import type { ChartPoint } from './balance-trend-series';
import { compareBalancePeriods } from './compare-balance-periods';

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
    const value = (point && readBalanceTrendRawComponent(point, key)) ?? 0;
    return { value, delta: point && previous ? value - readBalanceTrendRawComponent(previous, key) : 0 };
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
