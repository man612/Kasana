import type { BudgetPlanCadence, BudgetPlanTrendPeriod } from '@bt/shared/types';
import { addMonths, differenceInCalendarDays, differenceInCalendarMonths, format, parseISO, subDays } from 'date-fns';

import { overspendOf, spentOf } from './reporting';

const TREND_AVERAGE_WINDOW = 5;
export const TREND_PERIOD_COUNT = 6;

/**
 * Start dates for the empty slots left of `oldest`, oldest first, so the chart always has `TREND_PERIOD_COUNT` columns.
 * Extrapolated from the oldest period's length; `null` for semi-monthly, whose halves differ in length.
 */
export const trendPaddingStarts = ({
  oldest,
  cadence,
  periodCount,
}: {
  oldest: Pick<BudgetPlanTrendPeriod, 'startDate' | 'endDate'> | undefined;
  cadence: BudgetPlanCadence;
  periodCount: number;
}): (string | null)[] => {
  const padCount = Math.max(0, TREND_PERIOD_COUNT - periodCount);
  const offsets = Array.from({ length: padCount }, (_, index) => padCount - index);
  if (!oldest || cadence === 'semi_monthly') return offsets.map(() => null);

  const start = parseISO(oldest.startDate);
  const end = parseISO(oldest.endDate);
  return offsets.map((offset) => {
    const date =
      cadence === 'months'
        ? addMonths(start, -offset * differenceInCalendarMonths(end, start))
        : subDays(start, offset * differenceInCalendarDays(end, start));
    return format(date, 'yyyy-MM-dd');
  });
};

/**
 * Assigned vs spent per period for `lineIds` (the whole plan when empty), with bar heights as percentages of one
 * shared scale. The last period is the current one; a line missing from a period (not active yet) counts as 0.
 * `over` is the spending that left lines with a negative `available`, so carried-in money offsets it.
 */
export const trendBars = ({ periods, lineIds }: { periods: BudgetPlanTrendPeriod[]; lineIds: string[] }) => {
  const ids = new Set(lineIds);
  const totals = periods.map((period) => {
    const lines = ids.size ? period.lines.filter((line) => ids.has(line.lineId)) : period.lines;
    const sources = ids.size ? lines : [period];
    const assigned = sources.reduce((sum, source) => sum + source.assigned, 0);
    const spent = sources.reduce((sum, source) => sum + spentOf({ line: source }), 0);
    const overspent = lines.reduce((sum, line) => sum + overspendOf({ line }), 0);
    return { assigned, spent, over: Math.min(spent, overspent) };
  });

  const max = Math.max(0, ...totals.flatMap(({ assigned, spent }) => [assigned, spent]));
  const percentOfMax = ({ value }: { value: number }) => (max > 0 ? (Math.max(0, value) / max) * 100 : 0);
  const usedPercent = ({ items }: { items: typeof totals }) => {
    const assigned = items.reduce((sum, item) => sum + Math.max(0, item.assigned), 0);
    return assigned > 0 ? (items.reduce((sum, item) => sum + item.spent, 0) / assigned) * 100 : null;
  };

  return {
    bars: totals.map((total) => ({
      ...total,
      assignedPercent: percentOfMax({ value: total.assigned }),
      withinPercent: percentOfMax({ value: total.spent - total.over }),
      overPercent: percentOfMax({ value: total.over }),
    })),
    usedPercent: usedPercent({ items: totals.slice(-1) }),
    averageUsedPercent: usedPercent({ items: totals.slice(0, -1).slice(-TREND_AVERAGE_WINDOW) }),
  };
};
