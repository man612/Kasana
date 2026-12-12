import {
  BUDGET_LINE_GOAL_ANCHORED_FREQUENCIES,
  BUDGET_LINE_GOAL_REPEAT_MAX,
  type BudgetLineGoalBehavior,
  type BudgetLineGoalFrequency,
  type BudgetLineGoalRepeatUnit,
  type BudgetPlanPeriodViewLineGoal,
  type SetBudgetLineGoalPayload,
} from '@bt/shared/types';
import { format, isValid, parseISO } from 'date-fns';

import { GOAL_FULL_DATE_PATTERN, type GoalPeriodUnit, type GoalTextPart } from './goal-presentation';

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
