import {
  BUDGET_LINE_GOAL_ANCHORED_FREQUENCIES,
  BUDGET_LINE_GOAL_REPEAT_MAX,
  type BudgetLineGoalBehavior,
  type BudgetLineGoalFrequency,
  type BudgetLineGoalRepeatUnit,
  type BudgetLineGoalStatus,
  type BudgetPlanCadence,
  type BudgetPlanPeriodViewLine,
  type BudgetPlanPeriodViewLineGoal,
  type SetBudgetLineGoalPayload,
} from '@bt/shared/types';
import { format, isValid, parseISO } from 'date-fns';

type GoalDisplayKind = BudgetLineGoalStatus | 'progress';

const GOAL_DISPLAY_TONES: Record<GoalDisplayKind, { textClass: string; barClass: string }> = {
  underfunded: { textClass: 'text-warning-text', barClass: 'bg-warning' },
  funded: { textClass: 'text-success-text', barClass: 'bg-success-text' },
  achieved: { textClass: 'text-success-text', barClass: 'bg-success-text' },
  progress: { textClass: 'text-primary-text', barClass: 'bg-primary' },
  snoozed: {
    textClass: 'text-muted-foreground',
    barClass: 'bg-muted-foreground/40',
  },
};

/** An open-ended goal never asks, so instead of "funded" it shows how far along it is. */
export const goalStatusDisplay = ({
  goal,
}: {
  goal: Pick<BudgetPlanPeriodViewLineGoal, 'frequency' | 'status' | 'progress' | 'target'>;
}) => {
  const kind: GoalDisplayKind = goal.status === 'funded' && goal.frequency === 'open_ended' ? 'progress' : goal.status;
  const ratio = goal.target > 0 ? goal.progress / goal.target : 0;
  const percent = kind === 'achieved' ? 100 : Math.min(100, Math.max(0, Math.floor(ratio * 100)));
  return { kind, percent, ...GOAL_DISPLAY_TONES[kind] };
};

/** The word goal copy uses for one plan period: only a one-month plan says "month". */
export type GoalPeriodUnit = 'month' | 'period';

export const goalPeriodUnit = ({
  cadence,
  intervalN,
}: {
  cadence: BudgetPlanCadence;
  intervalN: number;
}): GoalPeriodUnit => (cadence === 'months' && intervalN === 1 ? 'month' : 'period');

export type GoalTextParam =
  | { money: number }
  | { date: string; pattern: string }
  | { weekday: number }
  | { part: GoalTextPart }
  | { value: number | string };

/** An i18n key plus raw params; `useGoalText` formats and translates it. */
export interface GoalTextPart {
  key: string;
  params?: Record<string, GoalTextParam>;
}

const GOAL_FULL_DATE_PATTERN = 'PP';
const GOAL_DAY_MONTH_PATTERN = 'd MMM';
const GOAL_ORDINAL_DAY_PATTERN = 'do';

export const goalTitle = ({
  goal,
}: {
  goal: Pick<BudgetPlanPeriodViewLineGoal, 'behavior' | 'amount'>;
}): GoalTextPart => ({
  key: `budgetPlans.goals.title.${goal.behavior}`,
  params: { amount: { money: goal.amount } },
});

export const goalSubtitle = ({
  goal,
  unit,
}: {
  goal: Pick<BudgetPlanPeriodViewLineGoal, 'frequency' | 'weekday' | 'anchorDate' | 'dueDate'>;
  unit: GoalPeriodUnit;
}): GoalTextPart => {
  const date = goal.dueDate ?? goal.anchorDate ?? '';
  switch (goal.frequency) {
    case 'every_period':
      return { key: `budgetPlans.goals.unit.${unit}.frequency` };
    case 'weekly':
      return {
        key: 'budgetPlans.goals.subtitle.weeklyOn',
        params: { weekday: { weekday: goal.weekday ?? 0 } },
      };
    case 'biweekly':
      return { key: 'budgetPlans.goals.subtitle.biweekly' };
    case 'yearly':
      return {
        key: 'budgetPlans.goals.subtitle.yearlyDue',
        params: { date: { date, pattern: GOAL_DAY_MONTH_PATTERN } },
      };
    case 'by_date':
      return {
        key: 'budgetPlans.goals.dueBy',
        params: { date: { date, pattern: GOAL_FULL_DATE_PATTERN } },
      };
    case 'open_ended':
      return { key: 'budgetPlans.goals.subtitle.noDeadline' };
  }
};

/** The status text on a grid row. */
export const goalCaption = ({
  goal,
  unit,
}: {
  goal: Pick<
    BudgetPlanPeriodViewLineGoal,
    'frequency' | 'status' | 'ask' | 'progress' | 'target' | 'fundedThrough' | 'nextNeededDate'
  >;
  unit: GoalPeriodUnit;
}): { part: GoalTextPart; icon: 'check' | 'moon' | null } => {
  const display = goalStatusDisplay({ goal });
  if (display.kind === 'snoozed') return { part: { key: 'budgetPlans.goals.status.snoozed' }, icon: 'moon' };
  if (display.kind === 'achieved')
    return {
      part: { key: 'budgetPlans.goals.status.achieved' },
      icon: 'check',
    };
  if (display.kind === 'funded') return { part: { key: 'budgetPlans.goals.status.funded' }, icon: 'check' };
  if (display.kind === 'progress') {
    return {
      part: {
        key: 'budgetPlans.goals.progressFraction',
        params: {
          progress: { money: goal.progress },
          target: { money: goal.target },
          percent: { value: display.percent },
        },
      },
      icon: null,
    };
  }

  const isWeekly = goal.frequency === 'weekly' || goal.frequency === 'biweekly';
  if (isWeekly && goal.fundedThrough) {
    return {
      part: {
        key: 'budgetPlans.goals.fundedThrough',
        params: {
          date: { date: goal.fundedThrough, pattern: GOAL_ORDINAL_DAY_PATTERN },
        },
      },
      icon: null,
    };
  }
  if (isWeekly && goal.nextNeededDate) {
    return {
      part: {
        key: 'budgetPlans.goals.needBy',
        params: {
          amount: { money: goal.ask },
          date: {
            date: goal.nextNeededDate,
            pattern: GOAL_ORDINAL_DAY_PATTERN,
          },
        },
      },
      icon: null,
    };
  }
  return {
    part: {
      key: `budgetPlans.goals.unit.${unit}.need`,
      params: { amount: { money: goal.ask } },
    },
    icon: null,
  };
};

/** The goal peek's figures, by behaviour. */
export const goalPeekStats = ({
  goal,
  line,
  unit,
}: {
  goal: Pick<BudgetPlanPeriodViewLineGoal, 'behavior' | 'progress' | 'target' | 'periodTarget' | 'ask'>;
  line: Pick<BudgetPlanPeriodViewLine, 'assigned'>;
  unit: GoalPeriodUnit;
}): { labelKey: string; amount: number }[] => {
  const need = {
    labelKey: `budgetPlans.goals.unit.${unit}.needLabel`,
    amount: goal.ask,
  };
  if (goal.behavior === 'reach_balance') {
    return [
      { labelKey: 'budgetPlans.goals.stats.saved', amount: goal.progress },
      { labelKey: 'budgetPlans.goals.stats.target', amount: goal.target },
      {
        labelKey: 'budgetPlans.goals.stats.leftToSave',
        amount: Math.max(0, goal.target - goal.progress),
      },
      need,
    ];
  }
  if (goal.behavior === 'refill_up_to') {
    return [
      { labelKey: 'budgetPlans.goals.stats.balance', amount: goal.progress },
      { labelKey: 'budgetPlans.goals.stats.refillTo', amount: goal.target },
      need,
    ];
  }
  return [
    {
      labelKey: `budgetPlans.goals.unit.${unit}.budgeted`,
      amount: line.assigned,
    },
    {
      labelKey: `budgetPlans.goals.unit.${unit}.target`,
      amount: goal.periodTarget,
    },
    need,
  ];
};

export const GOAL_EDITOR_FREQUENCIES = [
  'weekly',
  'biweekly',
  'every_period',
  'yearly',
  'by_date',
  'open_ended',
] as const satisfies readonly BudgetLineGoalFrequency[];

const MONDAY = 1;

const defaultGoalBehavior = ({ frequency }: { frequency: BudgetLineGoalFrequency }): BudgetLineGoalBehavior =>
  frequency === 'by_date' || frequency === 'open_ended' ? 'reach_balance' : 'budget_another';

export interface GoalEditorState {
  frequency: BudgetLineGoalFrequency;
  behavior: BudgetLineGoalBehavior;
  amount: number | null;
  weekday: number;
  anchorDate: Date | null;
  repeats: boolean;
  repeatEvery: number | null;
  repeatUnit: BudgetLineGoalRepeatUnit;
  hasStopAtBalance: boolean;
  stopAtBalance: number | null;
  hasFundingCap: boolean;
  fundingCap: number | null;
}

export const goalEditorStateFrom = ({
  goal,
}: {
  goal: Pick<
    BudgetPlanPeriodViewLineGoal,
    | 'frequency'
    | 'behavior'
    | 'amount'
    | 'weekday'
    | 'anchorDate'
    | 'repeatEvery'
    | 'repeatUnit'
    | 'stopAtBalance'
    | 'fundingCap'
  > | null;
}): GoalEditorState => ({
  frequency: goal?.frequency ?? 'every_period',
  behavior: goal?.behavior ?? 'budget_another',
  amount: goal?.amount ?? null,
  weekday: goal?.weekday ?? MONDAY,
  anchorDate: goal?.anchorDate ? parseISO(goal.anchorDate) : null,
  repeats: Boolean(goal?.repeatEvery),
  repeatEvery: goal?.repeatEvery ?? 1,
  repeatUnit: goal?.repeatUnit ?? 'months',
  hasStopAtBalance: goal?.stopAtBalance != null,
  stopAtBalance: goal?.stopAtBalance ?? null,
  hasFundingCap: goal?.fundingCap != null,
  fundingCap: goal?.fundingCap ?? null,
});

/** Resets the behaviour to the frequency's default and keeps everything else, the amount included. */
export const setGoalFrequency = ({
  state,
  frequency,
}: {
  state: GoalEditorState;
  frequency: BudgetLineGoalFrequency;
}): GoalEditorState => ({
  ...state,
  frequency,
  behavior: defaultGoalBehavior({ frequency }),
});

/** Which optional fields the current frequency and behaviour use. */
export const goalEditorFields = ({ state }: { state: Pick<GoalEditorState, 'frequency' | 'behavior'> }) => {
  const { frequency, behavior } = state;
  return {
    weekday: frequency === 'weekly',
    anchorDate: BUDGET_LINE_GOAL_ANCHORED_FREQUENCIES.includes(frequency),
    repeat: frequency === 'by_date' && behavior !== 'reach_balance',
    stopAtBalance: behavior === 'budget_another',
    fundingCap: behavior === 'refill_up_to',
  };
};

interface GoalEditorErrors {
  amount: string | null;
  anchorDate: string | null;
  repeatEvery: string | null;
  stopAtBalance: string | null;
  fundingCap: string | null;
}

const isPositive = ({ value }: { value: number | null }) => value !== null && value > 0;

/** The backend compares due dates to the UTC calendar day. */
const toUtcDay = ({ now }: { now: Date }) => now.toISOString().slice(0, 10);

/** Mirrors the backend's 422 rules; values are i18n keys. */
export const validateGoalEditor = ({
  state,
  now = new Date(),
}: {
  state: GoalEditorState;
  now?: Date;
}): GoalEditorErrors => {
  const fields = goalEditorFields({ state });
  const amountError = 'budgetPlans.goals.errors.amount';
  const repeats = fields.repeat && state.repeats;

  let anchorDate: string | null = null;
  if (fields.anchorDate) {
    if (!state.anchorDate || !isValid(state.anchorDate)) anchorDate = 'budgetPlans.goals.errors.dateRequired';
    else if (state.frequency === 'by_date' && !repeats && format(state.anchorDate, 'yyyy-MM-dd') <= toUtcDay({ now })) {
      anchorDate = 'budgetPlans.goals.errors.dueDateFuture';
    }
  }

  const repeatEvery = state.repeatEvery;
  const repeatValid =
    repeatEvery !== null &&
    Number.isInteger(repeatEvery) &&
    repeatEvery >= 1 &&
    repeatEvery <= BUDGET_LINE_GOAL_REPEAT_MAX[state.repeatUnit];

  return {
    amount: isPositive({ value: state.amount }) ? null : amountError,
    anchorDate,
    repeatEvery: repeats && !repeatValid ? 'budgetPlans.goals.errors.repeatEvery' : null,
    stopAtBalance:
      fields.stopAtBalance && state.hasStopAtBalance && !isPositive({ value: state.stopAtBalance })
        ? amountError
        : null,
    fundingCap:
      fields.fundingCap && state.hasFundingCap && !isPositive({ value: state.fundingCap }) ? amountError : null,
  };
};

/** Fields the frequency and behaviour don't use go out as `null`, so an edit clears them. */
export const buildGoalPayload = ({
  state,
  periodId,
}: {
  state: GoalEditorState;
  periodId?: string;
}): SetBudgetLineGoalPayload => {
  const fields = goalEditorFields({ state });
  const repeats = fields.repeat && state.repeats;
  return {
    frequency: state.frequency,
    behavior: state.behavior,
    amount: state.amount ?? 0,
    weekday: fields.weekday ? state.weekday : null,
    anchorDate: fields.anchorDate && state.anchorDate ? format(state.anchorDate, 'yyyy-MM-dd') : null,
    repeatEvery: repeats ? state.repeatEvery : null,
    repeatUnit: repeats ? state.repeatUnit : null,
    stopAtBalance: fields.stopAtBalance && state.hasStopAtBalance ? state.stopAtBalance : null,
    fundingCap: fields.fundingCap && state.hasFundingCap ? state.fundingCap : null,
    ...(periodId && { periodId }),
  };
};

/** The editor's summary sentence; `null` until the editor has what it needs. */
export const goalSummary = ({ state, unit }: { state: GoalEditorState; unit: GoalPeriodUnit }): GoalTextPart | null => {
  if (!isPositive({ value: state.amount })) return null;
  const amount = { money: state.amount! };
  if (state.frequency === 'open_ended') return { key: 'budgetPlans.goals.summary.open_ended', params: { amount } };

  let when: GoalTextPart;
  switch (state.frequency) {
    case 'every_period':
      when = { key: `budgetPlans.goals.unit.${unit}.each` };
      break;
    case 'weekly':
      when = {
        key: 'budgetPlans.goals.when.eachWeekOn',
        params: { weekday: { weekday: state.weekday } },
      };
      break;
    case 'biweekly':
      when = { key: 'budgetPlans.goals.when.everyTwoWeeks' };
      break;
    case 'yearly':
      when = { key: 'budgetPlans.goals.when.eachYear' };
      break;
    case 'by_date': {
      if (!state.anchorDate || !isValid(state.anchorDate)) return null;
      const date = {
        date: format(state.anchorDate, 'yyyy-MM-dd'),
        pattern: GOAL_FULL_DATE_PATTERN,
      };
      if (state.behavior === 'reach_balance')
        return {
          key: 'budgetPlans.goals.summary.by_date',
          params: { amount, date },
        };
      when =
        state.repeats && state.repeatEvery
          ? {
              key: `budgetPlans.goals.when.byDateRepeating.${state.repeatUnit}`,
              params: { date, count: { value: state.repeatEvery } },
            }
          : { key: 'budgetPlans.goals.when.byDate', params: { date } };
      break;
    }
  }
  const behavior = state.behavior === 'refill_up_to' ? 'refill_up_to' : 'budget_another';
  return {
    key: `budgetPlans.goals.summary.${behavior}`,
    params: { amount, when: { part: when } },
  };
};
