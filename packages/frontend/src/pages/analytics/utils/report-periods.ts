import type { Period } from '@/composable/use-period-navigation';
import { differenceInDays, endOfMonth, startOfMonth, subDays, subMonths } from 'date-fns';

export function getTrailingCalendarYearPeriod(): Period {
  return { from: startOfMonth(subMonths(new Date(), 11)), to: endOfMonth(new Date()) };
}

/** The immediately preceding span of the same inclusive number of local days. */
export function getPreviousEqualDayPeriod(period: Period): Period {
  const days = differenceInDays(period.to, period.from) + 1;
  return { from: subDays(period.from, days), to: subDays(period.from, 1) };
}
