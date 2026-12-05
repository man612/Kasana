import {
  type AccountModel,
  BUDGET_PLAN_ATTACHABLE_ACCOUNT_CATEGORIES,
  BUDGET_PLAN_CARRY_POLICIES,
  BUDGET_PLAN_MAX_INTERVAL_N,
  BUDGET_PLAN_TRASH_RETENTION_DAYS,
  type BudgetPlanCadence,
  type BudgetPlanCarryPolicy,
  type BudgetPlanModel,
  type BudgetPlanTypeKey,
  type CreateBudgetPlanPayload,
} from '@bt/shared/types';
import {
  type Locale,
  addDays,
  addMonths,
  differenceInCalendarDays,
  format,
  getDate,
  getDaysInMonth,
  isAfter,
  isLastDayOfMonth,
  isSameMonth,
  isSameYear,
  parseISO,
  setDate,
  startOfDay,
  subDays,
} from 'date-fns';

export const BUDGET_CADENCE_PRESETS = ['monthly', 'semiMonthly', 'biweekly', 'weekly', 'custom'] as const;
export type BudgetCadencePreset = (typeof BUDGET_CADENCE_PRESETS)[number];

export const BUDGET_CUSTOM_CADENCE_UNITS = ['days', 'months'] as const satisfies readonly BudgetPlanCadence[];
export type BudgetCustomCadenceUnit = (typeof BUDGET_CUSTOM_CADENCE_UNITS)[number];

export const isValidCustomInterval = ({
  unit,
  every,
}: {
  unit: BudgetCustomCadenceUnit;
  every: number | null;
}): boolean => every !== null && Number.isInteger(every) && every >= 1 && every <= BUDGET_PLAN_MAX_INTERVAL_N[unit];

const BIWEEKLY_INTERVAL_DAYS = 14;
const WEEKLY_INTERVAL_DAYS = 7;
const HALF_MONTH_DAYS = 15;

/** `endDate` is exclusive, so the label ends on the day before it. */
export const formatPeriodLabel = ({
  startDate,
  endDate,
  locale,
}: {
  startDate: string;
  endDate: string;
  locale?: Locale;
}): string => {
  const start = parseISO(startDate);
  const last = subDays(parseISO(endDate), 1);
  const fmt = ({ date, pattern }: { date: Date; pattern: string }) => format(date, pattern, { locale });
  const end = fmt({ date: last, pattern: 'd MMM yyyy' });

  if (isSameMonth(start, last)) return `${fmt({ date: start, pattern: 'd' })} – ${end}`;
  if (isSameYear(start, last)) return `${fmt({ date: start, pattern: 'd MMM' })} – ${end}`;
  return `${fmt({ date: start, pattern: 'd MMM yyyy' })} – ${end}`;
};

/** Compact label for narrow headers: a whole calendar month drops its day range, every period drops the year when it has days. */
export const formatPeriodShortLabel = ({
  startDate,
  endDate,
  locale,
}: {
  startDate: string;
  endDate: string;
  locale?: Locale;
}): string => {
  const start = parseISO(startDate);
  const last = subDays(parseISO(endDate), 1);
  const fmt = ({ date, pattern }: { date: Date; pattern: string }) => format(date, pattern, { locale });

  if (!isSameMonth(start, last)) {
    return `${fmt({ date: start, pattern: 'd MMM' })} – ${fmt({ date: last, pattern: 'd MMM' })}`;
  }
  if (getDate(start) === 1 && isLastDayOfMonth(last)) return fmt({ date: last, pattern: 'LLL yyyy' });
  return `${fmt({ date: start, pattern: 'd' })} – ${fmt({ date: last, pattern: 'd MMM' })}`;
};

const secondAnchorDayOf = ({ day }: { day: number }): number =>
  day < HALF_MONTH_DAYS ? day + HALF_MONTH_DAYS : day - (HALF_MONTH_DAYS - 1);

const clampedDayOfMonth = ({ month, day }: { month: Date; day: number }): Date =>
  setDate(month, Math.min(day, getDaysInMonth(month)));

type PlanCadenceChoice = {
  preset: BudgetCadencePreset;
  /** Required by the `custom` preset. */
  custom?: { unit: BudgetCustomCadenceUnit; every: number };
};

const cadenceOf = ({
  preset,
  custom,
  startsOn,
}: PlanCadenceChoice & { startsOn: Date }):
  | { cadence: 'days' | 'months'; intervalN: number; anchorDate: string }
  | { cadence: 'semi_monthly'; anchorDate: string; secondAnchorDay: number } => {
  const anchorDate = format(startsOn, 'yyyy-MM-dd');

  switch (preset) {
    case 'monthly':
      return { cadence: 'months', intervalN: 1, anchorDate };
    case 'semiMonthly':
      return {
        cadence: 'semi_monthly',
        anchorDate,
        secondAnchorDay: secondAnchorDayOf({ day: getDate(startsOn) }),
      };
    case 'biweekly':
      return { cadence: 'days', intervalN: BIWEEKLY_INTERVAL_DAYS, anchorDate };
    case 'weekly':
      return { cadence: 'days', intervalN: WEEKLY_INTERVAL_DAYS, anchorDate };
    case 'custom':
      if (!custom) throw new Error('The custom cadence preset needs an interval');
      return { cadence: custom.unit, intervalN: custom.every, anchorDate };
  }
};

const nextResetAfter = ({ preset, custom, startsOn }: PlanCadenceChoice & { startsOn: Date }): Date => {
  const plan = cadenceOf({ preset, custom, startsOn });
  switch (plan.cadence) {
    case 'days':
      return addDays(startsOn, plan.intervalN);
    case 'months':
      return addMonths(startsOn, plan.intervalN);
    case 'semi_monthly':
      return clampedDayOfMonth({
        month: getDate(startsOn) < plan.secondAnchorDay ? startsOn : addMonths(startsOn, 1),
        day: plan.secondAnchorDay,
      });
  }
};

/** A plan always starts in the current period, so its start must be on or before today with the next reset after today. */
export const isValidPlanStart = ({
  preset,
  custom,
  startsOn,
  today = new Date(),
}: PlanCadenceChoice & { startsOn: Date; today?: Date }): boolean => {
  const day = startOfDay(startsOn);
  const now = startOfDay(today);
  return !isAfter(day, now) && isAfter(nextResetAfter({ preset, custom, startsOn: day }), now);
};

/** `custom.every` must already pass `isValidCustomInterval`. */
export const earliestValidPlanStart = ({
  preset,
  custom,
  today = new Date(),
}: PlanCadenceChoice & { today?: Date }): Date => {
  let earliest = startOfDay(today);
  // ponytail: stops at the first invalid day, so semi-monthly on the 16th after a 31-day month
  // hides the still-valid 31st; scan a full cycle if that matters.
  while (isValidPlanStart({ preset, custom, startsOn: subDays(earliest, 1), today })) earliest = subDays(earliest, 1);
  return earliest;
};

export const buildCreatePlanPayload = ({
  name,
  preset,
  custom,
  startsOn,
  accountIds,
  carryPolicy,
  withSuggestedLines,
}: PlanCadenceChoice & {
  name: string;
  startsOn: Date;
  accountIds: string[];
  carryPolicy: BudgetPlanCarryPolicy;
  withSuggestedLines: boolean;
}): CreateBudgetPlanPayload => {
  const type: BudgetPlanTypeKey = 'category_caps';
  return { name, type, accountIds, carryPolicy, withSuggestedLines, ...cadenceOf({ preset, custom, startsOn }) };
};

export const CARRY_POLICY_OPTIONS = BUDGET_PLAN_CARRY_POLICIES.map((value) => ({
  value,
  labelKey: `budgetPlans.carryPolicy.${value}`,
}));

export const isAttachableAccount = ({ account }: { account: AccountModel }) =>
  BUDGET_PLAN_ATTACHABLE_ACCOUNT_CATEGORIES.includes(account.accountCategory) &&
  (!account.share || account.share.isOwner);

/** Whole days before the purge sweep may remove a trashed plan. */
export const trashDaysLeft = ({ deletedAt, now = new Date() }: { deletedAt: string; now?: Date }): number =>
  Math.max(0, BUDGET_PLAN_TRASH_RETENTION_DAYS - differenceInCalendarDays(now, parseISO(deletedAt)));

export type TrashedBudgetPlan = BudgetPlanModel & { deletedAt: string };

/** Soft-deleted plans, most recently deleted first. */
export const trashedPlansOf = ({ plans }: { plans: BudgetPlanModel[] }): TrashedBudgetPlan[] =>
  plans
    .filter((plan): plan is TrashedBudgetPlan => Boolean(plan.deletedAt))
    .sort((a, b) => b.deletedAt.localeCompare(a.deletedAt));

/** Shows the pool / zero-sum switches in plan creation and plan settings. */
export const BUDGET_POOL_ENABLED = false;

export const cadenceLabel = ({
  cadence,
  intervalN,
}: {
  cadence: BudgetPlanCadence;
  intervalN: number;
}): { key: string; params: { n: number } } => {
  const params = { n: intervalN };
  if (cadence === 'semi_monthly') return { key: 'budgetPlans.cadence.semiMonthly', params };
  if (cadence === 'months') {
    return intervalN === 1
      ? { key: 'budgetPlans.cadence.monthly', params }
      : { key: 'budgetPlans.cadence.everyNMonths', params };
  }
  if (intervalN === WEEKLY_INTERVAL_DAYS) return { key: 'budgetPlans.cadence.weekly', params };
  if (intervalN === BIWEEKLY_INTERVAL_DAYS) return { key: 'budgetPlans.cadence.biweekly', params };
  return { key: 'budgetPlans.cadence.everyNDays', params };
};
