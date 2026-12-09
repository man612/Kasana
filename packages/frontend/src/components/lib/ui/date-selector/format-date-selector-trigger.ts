import { type Period } from '@/composable/use-period-navigation';
import { isSameMonth } from 'date-fns';

/** The floating-layer variants share date labels, with explicit month-display policies. */
export function formatDateSelectorTrigger({
  period: { from, to },
  now,
  formatFn,
  currentMonthLabel,
  includeCurrentMonthDate,
  monthPattern,
}: {
  period: Period;
  now: Date;
  formatFn: (date: Date, pattern: string) => string;
  currentMonthLabel: () => string;
  includeCurrentMonthDate: boolean;
  monthPattern: () => 'MMM yyyy' | 'MMMM yyyy';
}): string {
  if (isSameMonth(now, to) && isSameMonth(from, to)) {
    const label = currentMonthLabel();
    return includeCurrentMonthDate ? `${label} · ${formatFn(from, 'MMMM yyyy')}` : label;
  }

  // Preserve the existing Jan 1–Dec 31 trigger convention, even across years.
  if (from.getMonth() === 0 && from.getDate() === 1 && to.getMonth() === 11 && to.getDate() === 31) {
    return `${from.getFullYear()}`;
  }

  if (isSameMonth(from, to)) {
    return formatFn(from, monthPattern());
  }

  if (from.getFullYear() === to.getFullYear()) {
    return `${formatFn(from, 'dd MMM')} – ${formatFn(to, 'dd MMM yyyy')}`;
  }

  return `${formatFn(from, 'dd MMM yyyy')} – ${formatFn(to, 'dd MMM yyyy')}`;
}
