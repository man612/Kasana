import { cn } from '@/lib/utils';
import type {
  BudgetPlanCadence,
  BudgetPlanLineEntry,
  BudgetPlanPeriod,
  BudgetPlanPeriodView,
  BudgetPlanPeriodViewLine,
  BudgetPlanScheduled,
  BudgetPlanTrends,
} from '@bt/shared/types';
import { differenceInCalendarDays, format, parseISO } from 'date-fns';

import type { GoalPeriodUnit } from './goal-presentation';

/** `total` is negative (or 0) — the sum of the lines that went past their cap. */
export const sumOverspent = ({ lines }: { lines: { available: number }[] }): { total: number; lineCount: number } => {
  const overspent = lines.filter((line) => line.available < 0);
  return {
    total: overspent.reduce((sum, line) => sum + line.available, 0),
    lineCount: overspent.length,
  };
};

/** The four period figures shown in the summary strip and the mobile overview. */
export const headerStats = ({ view }: { view: Pick<BudgetPlanPeriodView, 'header' | 'lines'> }) => {
  const overspent = sumOverspent({ lines: view.lines });
  return {
    overspentLineCount: overspent.lineCount,
    stats: [
      {
        key: 'assigned',
        labelKey: 'budgetPlans.tiles.assigned',
        amount: view.header.totalAssigned,
        toned: false,
      },
      {
        key: 'spent',
        labelKey: 'budgetPlans.tiles.spent',
        amount: -view.header.totalActivity,
        toned: false,
      },
      {
        key: 'available',
        labelKey: 'budgetPlans.tiles.available',
        amount: view.header.totalAvailable,
        toned: true,
      },
      {
        key: 'overspent',
        labelKey: 'budgetPlans.tiles.overspent',
        amount: overspent.total,
        toned: true,
      },
    ],
  };
};

export const amountToneClass = ({ amount }: { amount: number }): string =>
  cn(
    amount > 0 && 'text-app-income-color',
    amount < 0 && 'text-app-expense-color',
    amount === 0 && 'text-muted-foreground',
  );

export const GRID_ROW_CLASS = 'grid grid-cols-[1.25rem_minmax(0,1fr)_repeat(3,7rem)_2.5rem] items-center gap-2 px-3';

/** An underfunded goal outranks the amount's sign. */
export const availablePillClass = ({ amount, underfunded = false }: { amount: number; underfunded?: boolean }) =>
  cn(
    'inline-block rounded-full px-2 py-0.5 text-sm font-medium tabular-nums',
    underfunded && 'bg-warning/15 text-warning-text',
    !underfunded && amount > 0 && 'bg-success-text/15 text-success-text',
    !underfunded && amount < 0 && 'bg-app-expense-color/15 text-app-expense-color',
    !underfunded && amount === 0 && 'bg-muted text-muted-foreground',
  );

export const spentOf = ({ line }: { line: Pick<BudgetPlanPeriodViewLine, 'activity'> }) => Math.max(0, -line.activity);

const clampedPercent = ({ part, whole }: { part: number; whole: number }) => {
  if (whole <= 0) return part > 0 ? 100 : 0;
  return Math.min(100, Math.max(0, (part / whole) * 100));
};

/** A negative carry-in funds nothing, so it counts as 0. */
const fundedOf = ({ carriedIn, assigned }: { carriedIn: number; assigned: number }) =>
  Math.max(0, carriedIn) + Math.max(0, assigned);

export type LineAmounts = Pick<BudgetPlanPeriodViewLine, 'carriedIn' | 'assigned' | 'activity' | 'available'>;

/** "Anything left" comes from `available`: `used` is a float sum that can land a hair under `funded`. */
const usedPercentLabel = ({ used, funded, available }: { used: number; funded: number; available: number }) => {
  const rounded = Math.round((used / funded) * 100);
  if (used > 0 && rounded === 0) return '<1';
  if (available > 0 && rounded === 100) return '99';
  return String(rounded);
};

/** Net activity plus any deficit carried in: what has eaten into the funded amount. */
const usedOf = ({ line }: { line: Pick<LineAmounts, 'activity' | 'carriedIn'> }) =>
  Math.max(0, -(line.activity + Math.min(0, line.carriedIn)));

export const overspendOf = ({ line }: { line: Pick<LineAmounts, 'available'> }) => Math.max(0, -line.available);

export const spentSummaryOf = ({ line }: { line: LineAmounts }) => {
  const used = usedOf({ line });
  const funded = fundedOf(line);
  const overBy = overspendOf({ line });
  if (overBy > 0) return { kind: 'overspent' as const, used, funded, overBy };
  if (funded <= 0) return { kind: 'unfunded' as const };
  return {
    kind: 'used' as const,
    used,
    funded,
    percent: usedPercentLabel({ used, funded, available: line.available }),
  };
};

/** Percents are of the funded amount, except `overspentFundedPercent`: funded as a share of funded plus overspend. */
export const lineBarsOf = ({ line }: { line: LineAmounts }) => {
  const carried = Math.max(0, line.carriedIn);
  const assigned = Math.max(0, line.assigned);
  const spent = spentOf({ line });
  const used = usedOf({ line });
  const funded = fundedOf(line);
  const overspend = overspendOf({ line });
  const deficitPercent = clampedPercent({ part: Math.min(-Math.min(0, line.carriedIn), used), whole: funded });
  return {
    carried,
    assigned,
    deficitPercent,
    spendPercent: clampedPercent({ part: used, whole: funded }) - deficitPercent,
    overspentFundedPercent: clampedPercent({ part: funded, whole: funded + overspend }),
    carriedSpentPercent: clampedPercent({
      part: Math.min(spent, carried),
      whole: carried,
    }),
    assignedSpentPercent: clampedPercent({
      part: spent - carried,
      whole: assigned,
    }),
    isOverspent: overspend > 0,
  };
};

/** `funded` is spent plus what is left; an overspent period reads as 100 percent. */
export const periodSpend = ({
  header,
}: {
  header: Pick<BudgetPlanPeriodView['header'], 'totalActivity' | 'totalAvailable'>;
}) => {
  const spent = spentOf({ line: { activity: header.totalActivity } });
  return {
    funded: Math.max(0, spent + header.totalAvailable),
    percent: clampedPercent({ part: spent, whole: spent + Math.max(0, header.totalAvailable) }),
  };
};

/** Lines that started before the current period. Without a current period every line counts, so delete keeps its warning. */
export const lineIdsWithHistory = ({
  lines,
  periods,
}: {
  lines: Pick<BudgetPlanLineEntry, 'id' | 'activeFrom'>[];
  periods: Pick<BudgetPlanPeriod, 'startDate' | 'isCurrent'>[];
}): Set<string> => {
  const currentStart = periods.find((period) => period.isCurrent)?.startDate;
  return new Set(lines.filter((line) => !currentStart || line.activeFrom < currentStart).map((line) => line.id));
};

/** Today counts as elapsed. Spent is measured against the funded amount and can pass 100%. */
export const spendingPace = ({
  activity,
  carriedIn,
  assigned,
  startDate,
  endDate,
  now = new Date(),
}: {
  activity: number;
  carriedIn: number;
  assigned: number;
  startDate: string;
  endDate: string;
  now?: Date;
}) => {
  const spent = spentOf({ line: { activity } });
  const total = fundedOf({ carriedIn, assigned });
  const spentPercent = total > 0 ? (spent / total) * 100 : clampedPercent({ part: spent, whole: total });
  const { day, totalDays, daysLeft } = periodProgress({
    startDate,
    endDate,
    now,
  });

  return {
    spent,
    total,
    spentPercent,
    elapsedPercent: totalDays > 0 ? (day / totalDays) * 100 : 0,
    daysLeft,
  };
};

/** `day` counts today as elapsed and is clamped to the period, so it reads as "Day 12 of 30". */
export const periodProgress = ({
  startDate,
  endDate,
  now = new Date(),
}: {
  startDate: string;
  endDate: string;
  now?: Date;
}) => {
  const totalDays = differenceInCalendarDays(parseISO(endDate), parseISO(startDate));
  const day = Math.min(totalDays, Math.max(0, differenceInCalendarDays(now, parseISO(startDate)) + 1));
  return { day, totalDays, daysLeft: totalDays - day };
};

export interface PanelContext {
  planId: string;
  cadence: BudgetPlanCadence;
  unit: GoalPeriodUnit;
  period: BudgetPlanPeriod;
  /** Empty for the whole-period overview; several ids aggregate the selection. */
  lineIds: string[];
  figures: LineAmounts;
  trends?: BudgetPlanTrends;
  /** Already narrowed to `lineIds`. */
  scheduled?: BudgetPlanScheduled;
}

export const isPastPeriod = ({ period, now = new Date() }: { period: Pick<BudgetPlanPeriod, 'endDate'>; now?: Date }) =>
  period.endDate <= format(now, 'yyyy-MM-dd');

export const scheduledForLines = ({
  scheduled,
  lineIds,
}: {
  scheduled: BudgetPlanScheduled;
  lineIds: string[];
}): BudgetPlanScheduled => {
  if (!lineIds.length) return scheduled;
  const ids = new Set(lineIds);
  const items = scheduled.items.filter((item) => item.lineId !== null && ids.has(item.lineId));
  const sum = ({ outflow }: { outflow: boolean }) => {
    const matching = items.filter((item) => (outflow ? item.amount < 0 : item.amount >= 0));
    return {
      total: matching.reduce((total, item) => total + item.amount, 0),
      count: matching.length,
    };
  };
  return {
    items,
    outflows: sum({ outflow: true }),
    inflows: sum({ outflow: false }),
    nextDate: items[0]?.date ?? null,
  };
};
