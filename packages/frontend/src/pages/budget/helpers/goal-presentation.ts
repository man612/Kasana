import type {
  BudgetLineGoalStatus,
  BudgetPlanCadence,
  BudgetPlanPeriodViewLine,
  BudgetPlanPeriodViewLineGoal,
} from '@bt/shared/types';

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

export const GOAL_FULL_DATE_PATTERN = 'PP';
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
