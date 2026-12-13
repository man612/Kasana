import { describe, expect, it } from 'vitest';

import {
  goalCaption,
  goalPeekStats,
  goalPeriodUnit,
  goalStatusDisplay,
  goalSubtitle,
  goalTitle,
} from './goal-presentation';
import {
  buildGoalPayload,
  type GoalEditorState,
  goalEditorFields,
  goalEditorStateFrom,
  goalSummary,
  setGoalFrequency,
  validateGoalEditor,
} from './goals';

describe('goalStatusDisplay', () => {
  const goal = { frequency: 'every_period' as const, status: 'funded' as const, progress: 50, target: 100 };

  it('tints an underfunded goal orange and fills the bar to progress over target', () => {
    expect(goalStatusDisplay({ goal: { ...goal, status: 'underfunded' } })).toEqual({
      kind: 'underfunded',
      percent: 50,
      textClass: 'text-warning-text',
      barClass: 'bg-warning',
    });
  });

  it('tints a funded goal green', () => {
    expect(goalStatusDisplay({ goal: { ...goal, progress: 100 } })).toMatchObject({
      kind: 'funded',
      percent: 100,
      textClass: 'text-success-text',
    });
  });

  it('shows an open-ended goal as progress in the accent colour', () => {
    const display = goalStatusDisplay({ goal: { ...goal, frequency: 'open_ended', progress: 87.6 } });
    expect(display).toMatchObject({ kind: 'progress', percent: 87, textClass: 'text-primary-text' });
  });

  it('keeps a dated goal as funded', () => {
    expect(goalStatusDisplay({ goal: { ...goal, frequency: 'by_date' } }).kind).toBe('funded');
  });

  it('fills an achieved goal and mutes a snoozed one', () => {
    expect(goalStatusDisplay({ goal: { ...goal, status: 'achieved', progress: 10 } }).percent).toBe(100);
    expect(goalStatusDisplay({ goal: { ...goal, status: 'snoozed' } })).toMatchObject({
      kind: 'snoozed',
      textClass: 'text-muted-foreground',
    });
  });

  it('clamps the bar between 0 and 100', () => {
    expect(goalStatusDisplay({ goal: { ...goal, progress: -20 } }).percent).toBe(0);
    expect(goalStatusDisplay({ goal: { ...goal, progress: 250 } }).percent).toBe(100);
    expect(goalStatusDisplay({ goal: { ...goal, target: 0 } }).percent).toBe(0);
  });
});

describe('goalPeriodUnit', () => {
  it('says month only for a one-month plan', () => {
    expect(goalPeriodUnit({ cadence: 'months', intervalN: 1 })).toBe('month');
    expect(goalPeriodUnit({ cadence: 'months', intervalN: 2 })).toBe('period');
    expect(goalPeriodUnit({ cadence: 'semi_monthly', intervalN: 1 })).toBe('period');
    expect(goalPeriodUnit({ cadence: 'days', intervalN: 7 })).toBe('period');
  });
});

describe('goalTitle / goalSubtitle', () => {
  const goal = { frequency: 'every_period' as const, weekday: null, anchorDate: null, dueDate: null };

  it('titles the goal by behaviour', () => {
    expect(goalTitle({ goal: { behavior: 'reach_balance', amount: 6500 } })).toEqual({
      key: 'budgetPlans.goals.title.reach_balance',
      params: { amount: { money: 6500 } },
    });
  });

  it('names the rhythm, using the plan unit for every period', () => {
    expect(goalSubtitle({ goal, unit: 'month' }).key).toBe('budgetPlans.goals.unit.month.frequency');
    expect(goalSubtitle({ goal, unit: 'period' }).key).toBe('budgetPlans.goals.unit.period.frequency');
    expect(goalSubtitle({ goal: { ...goal, frequency: 'weekly', weekday: 1 }, unit: 'month' })).toEqual({
      key: 'budgetPlans.goals.subtitle.weeklyOn',
      params: { weekday: { weekday: 1 } },
    });
    expect(goalSubtitle({ goal: { ...goal, frequency: 'biweekly' }, unit: 'month' }).key).toBe(
      'budgetPlans.goals.subtitle.biweekly',
    );
    expect(goalSubtitle({ goal: { ...goal, frequency: 'open_ended' }, unit: 'month' }).key).toBe(
      'budgetPlans.goals.subtitle.noDeadline',
    );
  });

  it('dates a dated goal by the active cycle, falling back to the anchor', () => {
    const byDate = { ...goal, frequency: 'by_date' as const, anchorDate: '2027-03-28' };
    expect(goalSubtitle({ goal: byDate, unit: 'month' })).toEqual({
      key: 'budgetPlans.goals.dueBy',
      params: { date: { date: '2027-03-28', pattern: 'PP' } },
    });
    const yearly = { ...goal, frequency: 'yearly' as const, anchorDate: '2026-03-28', dueDate: '2027-03-28' };
    expect(goalSubtitle({ goal: yearly, unit: 'month' }).params?.date).toEqual({
      date: '2027-03-28',
      pattern: 'd MMM',
    });
  });
});

describe('goalCaption', () => {
  const goal = {
    frequency: 'every_period' as const,
    status: 'underfunded' as const,
    ask: 71.43,
    progress: 0,
    target: 100,
    fundedThrough: null,
    nextNeededDate: null,
  };

  it('asks for the amount this period', () => {
    expect(goalCaption({ goal, unit: 'month' })).toEqual({
      part: { key: 'budgetPlans.goals.unit.month.need', params: { amount: { money: 71.43 } } },
      icon: null,
    });
  });

  it('asks by the next needed date for weekly goals', () => {
    const weekly = { ...goal, frequency: 'weekly' as const, nextNeededDate: '2026-09-19' };
    expect(goalCaption({ goal: weekly, unit: 'month' }).part).toEqual({
      key: 'budgetPlans.goals.needBy',
      params: { amount: { money: 71.43 }, date: { date: '2026-09-19', pattern: 'do' } },
    });
  });

  it('says how far a partly funded biweekly goal reaches', () => {
    const biweekly = { ...goal, frequency: 'biweekly' as const, fundedThrough: '2026-09-12' };
    expect(goalCaption({ goal: biweekly, unit: 'month' }).part.key).toBe('budgetPlans.goals.fundedThrough');
  });

  it('prefers the funded-through date when a partly funded weekly goal also has a next needed date', () => {
    const weekly = {
      ...goal,
      frequency: 'weekly' as const,
      fundedThrough: '2026-09-14',
      nextNeededDate: '2026-09-21',
      progress: 71.43,
      target: 100,
    };
    expect(goalCaption({ goal: weekly, unit: 'period' })).toEqual({
      part: { key: 'budgetPlans.goals.fundedThrough', params: { date: { date: '2026-09-14', pattern: 'do' } } },
      icon: null,
    });
  });

  it('falls back to the generic ask for a weekly goal with no funded-through or next needed date', () => {
    const weekly = { ...goal, frequency: 'weekly' as const };
    expect(goalCaption({ goal: weekly, unit: 'period' })).toEqual({
      part: { key: 'budgetPlans.goals.unit.period.need', params: { amount: { money: 71.43 } } },
      icon: null,
    });
  });

  it('marks funded, achieved and snoozed goals', () => {
    expect(goalCaption({ goal: { ...goal, status: 'funded' }, unit: 'month' })).toEqual({
      part: { key: 'budgetPlans.goals.status.funded' },
      icon: 'check',
    });
    expect(goalCaption({ goal: { ...goal, status: 'achieved' }, unit: 'month' }).part.key).toBe(
      'budgetPlans.goals.status.achieved',
    );
    expect(goalCaption({ goal: { ...goal, status: 'snoozed' }, unit: 'month' })).toEqual({
      part: { key: 'budgetPlans.goals.status.snoozed' },
      icon: 'moon',
    });
  });

  it('shows an open-ended goal as a fraction', () => {
    const openEnded = { ...goal, frequency: 'open_ended' as const, status: 'funded' as const, progress: 13073.5 };
    expect(goalCaption({ goal: { ...openEnded, target: 15000 }, unit: 'month' }).part).toEqual({
      key: 'budgetPlans.goals.progressFraction',
      params: { progress: { money: 13073.5 }, target: { money: 15000 }, percent: { value: 87 } },
    });
  });
});

describe('goalPeekStats', () => {
  const goal = { progress: 40, target: 100, periodTarget: 100, ask: 60 };
  const line = { assigned: 40 };
  const labels = (stats: { labelKey: string }[]) => stats.map((stat) => stat.labelKey.split('.').pop());

  it('shows saved, target, left to save and need for a balance goal', () => {
    const stats = goalPeekStats({ goal: { ...goal, behavior: 'reach_balance' }, line, unit: 'month' });
    expect(labels(stats)).toEqual(['saved', 'target', 'leftToSave', 'needLabel']);
    expect(stats.map((stat) => stat.amount)).toEqual([40, 100, 60, 60]);
  });

  it('shows balance and refill target for refill up to', () => {
    const stats = goalPeekStats({ goal: { ...goal, behavior: 'refill_up_to' }, line, unit: 'month' });
    expect(labels(stats)).toEqual(['balance', 'refillTo', 'needLabel']);
  });

  it('shows budgeted and this period target for budget another', () => {
    const stats = goalPeekStats({ goal: { ...goal, behavior: 'budget_another' }, line, unit: 'period' });
    expect(stats).toEqual([
      { labelKey: 'budgetPlans.goals.unit.period.budgeted', amount: 40 },
      { labelKey: 'budgetPlans.goals.unit.period.target', amount: 100 },
      { labelKey: 'budgetPlans.goals.unit.period.needLabel', amount: 60 },
    ]);
  });

  it('uses the period target, not the cycle total, for a dated budget another', () => {
    const dated = { ...goal, behavior: 'budget_another' as const, target: 6500, periodTarget: 571.43 };
    expect(goalPeekStats({ goal: dated, line, unit: 'month' })[1]!.amount).toBe(571.43);
  });
});

const editorState = (overrides: Partial<GoalEditorState> = {}): GoalEditorState => ({
  ...goalEditorStateFrom({ goal: null }),
  amount: 100,
  ...overrides,
});

describe('goalEditorStateFrom', () => {
  it('starts a new goal as an every-period budget on Mondays', () => {
    expect(goalEditorStateFrom({ goal: null })).toEqual({
      frequency: 'every_period',
      behavior: 'budget_another',
      amount: null,
      weekday: 1,
      anchorDate: null,
      repeats: false,
      repeatEvery: 1,
      repeatUnit: 'months',
      hasStopAtBalance: false,
      stopAtBalance: null,
      hasFundingCap: false,
      fundingCap: null,
    });
  });

  it('reads an existing goal back', () => {
    const state = goalEditorStateFrom({
      goal: {
        frequency: 'by_date',
        behavior: 'refill_up_to',
        amount: 500,
        weekday: null,
        anchorDate: '2027-03-28',
        repeatEvery: 3,
        repeatUnit: 'months',
        stopAtBalance: null,
        fundingCap: 80,
      },
    });
    expect(state).toMatchObject({ frequency: 'by_date', repeats: true, repeatEvery: 3, hasFundingCap: true });
    expect(state.anchorDate?.getDate()).toBe(28);
  });
});

describe('setGoalFrequency', () => {
  it('resets the behaviour to the default and keeps the amount', () => {
    const state = editorState({ behavior: 'refill_up_to', amount: 250 });
    expect(setGoalFrequency({ state, frequency: 'by_date' })).toMatchObject({
      behavior: 'reach_balance',
      amount: 250,
    });
    expect(setGoalFrequency({ state, frequency: 'open_ended' }).behavior).toBe('reach_balance');
    expect(setGoalFrequency({ state, frequency: 'weekly' }).behavior).toBe('budget_another');
  });
});

describe('goalEditorFields', () => {
  const fields = ({ frequency, behavior }: Pick<GoalEditorState, 'frequency' | 'behavior'>) =>
    goalEditorFields({ state: { frequency, behavior } });

  it('asks for a weekday only on a weekly goal', () => {
    expect(fields({ frequency: 'weekly', behavior: 'budget_another' }).weekday).toBe(true);
    for (const frequency of ['biweekly', 'every_period', 'yearly', 'by_date', 'open_ended'] as const) {
      expect(fields({ frequency, behavior: 'budget_another' }).weekday).toBe(false);
    }
  });

  it('asks for an anchor date on biweekly, yearly and by-date goals', () => {
    for (const frequency of ['biweekly', 'yearly', 'by_date'] as const) {
      expect(fields({ frequency, behavior: 'budget_another' }).anchorDate).toBe(true);
    }
    for (const frequency of ['weekly', 'every_period', 'open_ended'] as const) {
      expect(fields({ frequency, behavior: 'budget_another' }).anchorDate).toBe(false);
    }
  });

  it('offers repeat on a by-date goal unless it saves up to a balance', () => {
    expect(fields({ frequency: 'by_date', behavior: 'budget_another' }).repeat).toBe(true);
    expect(fields({ frequency: 'by_date', behavior: 'refill_up_to' }).repeat).toBe(true);
    expect(fields({ frequency: 'by_date', behavior: 'reach_balance' }).repeat).toBe(false);
    expect(fields({ frequency: 'yearly', behavior: 'budget_another' }).repeat).toBe(false);
  });

  it('ties the stop-at balance to budget_another and the funding cap to refill_up_to', () => {
    expect(fields({ frequency: 'every_period', behavior: 'budget_another' })).toMatchObject({
      stopAtBalance: true,
      fundingCap: false,
    });
    expect(fields({ frequency: 'every_period', behavior: 'refill_up_to' })).toMatchObject({
      stopAtBalance: false,
      fundingCap: true,
    });
    expect(fields({ frequency: 'open_ended', behavior: 'reach_balance' })).toMatchObject({
      stopAtBalance: false,
      fundingCap: false,
    });
  });
});

describe('validateGoalEditor', () => {
  const now = new Date(2026, 8, 23, 12);
  const valid = { amount: null, anchorDate: null, repeatEvery: null, stopAtBalance: null, fundingCap: null };

  it('passes a positive amount', () => {
    expect(validateGoalEditor({ state: editorState(), now })).toEqual(valid);
  });

  it('rejects a missing, zero or negative amount', () => {
    for (const amount of [null, 0, -5]) {
      expect(validateGoalEditor({ state: editorState({ amount }), now }).amount).toBe(
        'budgetPlans.goals.errors.amount',
      );
    }
  });

  it('requires a date for biweekly, yearly and by date', () => {
    for (const frequency of ['biweekly', 'yearly', 'by_date'] as const) {
      expect(validateGoalEditor({ state: editorState({ frequency }), now }).anchorDate).toBe(
        'budgetPlans.goals.errors.dateRequired',
      );
    }
    expect(validateGoalEditor({ state: editorState({ anchorDate: new Date('nope') }), now }).anchorDate).toBeNull();
  });

  it('requires a future due date only for a non-repeating by-date goal', () => {
    const past = new Date(2026, 0, 1);
    const byDate = editorState({ frequency: 'by_date', behavior: 'reach_balance', anchorDate: past });
    expect(validateGoalEditor({ state: byDate, now }).anchorDate).toBe('budgetPlans.goals.errors.dueDateFuture');
    expect(validateGoalEditor({ state: { ...byDate, anchorDate: new Date(2026, 8, 24) }, now }).anchorDate).toBeNull();
    expect(
      validateGoalEditor({ state: { ...byDate, behavior: 'budget_another', repeats: true }, now }).anchorDate,
    ).toBeNull();
    expect(validateGoalEditor({ state: { ...byDate, frequency: 'yearly' }, now }).anchorDate).toBeNull();
  });

  it('bounds the repeat by its unit', () => {
    const repeating = editorState({
      frequency: 'by_date',
      behavior: 'budget_another',
      anchorDate: new Date(2027, 0, 1),
      repeats: true,
    });
    expect(validateGoalEditor({ state: { ...repeating, repeatEvery: 11 }, now }).repeatEvery).toBeNull();
    expect(validateGoalEditor({ state: { ...repeating, repeatEvery: 12 }, now }).repeatEvery).toBe(
      'budgetPlans.goals.errors.repeatEvery',
    );
    expect(validateGoalEditor({ state: { ...repeating, repeatEvery: 6, repeatUnit: 'years' }, now }).repeatEvery).toBe(
      'budgetPlans.goals.errors.repeatEvery',
    );
    expect(validateGoalEditor({ state: { ...repeating, repeatEvery: 1.5 }, now }).repeatEvery).not.toBeNull();
    expect(
      validateGoalEditor({ state: { ...repeating, behavior: 'reach_balance', repeatEvery: 99 }, now }).repeatEvery,
    ).toBeNull();
  });

  it('checks a switched-on cap only for its behaviour', () => {
    const stop = editorState({ hasStopAtBalance: true, stopAtBalance: null });
    expect(validateGoalEditor({ state: stop, now }).stopAtBalance).toBe('budgetPlans.goals.errors.amount');
    expect(validateGoalEditor({ state: { ...stop, behavior: 'refill_up_to' }, now }).stopAtBalance).toBeNull();
    const cap = editorState({ behavior: 'refill_up_to', hasFundingCap: true, fundingCap: 0 });
    expect(validateGoalEditor({ state: cap, now }).fundingCap).toBe('budgetPlans.goals.errors.amount');
  });
});

describe('buildGoalPayload', () => {
  const anchorDate = new Date(2027, 2, 28);

  it('sends an every-period goal with every optional field cleared', () => {
    expect(buildGoalPayload({ state: editorState({ anchorDate, weekday: 3 }) })).toEqual({
      frequency: 'every_period',
      behavior: 'budget_another',
      amount: 100,
      weekday: null,
      anchorDate: null,
      repeatEvery: null,
      repeatUnit: null,
      stopAtBalance: null,
      fundingCap: null,
    });
  });

  it('sends the weekday only for weekly and the date for anchored frequencies', () => {
    expect(buildGoalPayload({ state: editorState({ frequency: 'weekly', weekday: 0 }) }).weekday).toBe(0);
    expect(buildGoalPayload({ state: editorState({ frequency: 'biweekly', anchorDate }) })).toMatchObject({
      weekday: null,
      anchorDate: '2027-03-28',
    });
  });

  it('sends the repeat only for a repeating by-date budget another or refill', () => {
    const state = editorState({
      frequency: 'by_date',
      behavior: 'budget_another',
      anchorDate,
      repeats: true,
      repeatEvery: 2,
      repeatUnit: 'years',
    });
    expect(buildGoalPayload({ state })).toMatchObject({ repeatEvery: 2, repeatUnit: 'years' });
    expect(buildGoalPayload({ state: { ...state, behavior: 'reach_balance' } })).toMatchObject({
      repeatEvery: null,
      repeatUnit: null,
    });
    expect(buildGoalPayload({ state: { ...state, repeats: false } }).repeatEvery).toBeNull();
  });

  it('sends a switched-on cap only for its behaviour', () => {
    const state = editorState({ hasStopAtBalance: true, stopAtBalance: 500, hasFundingCap: true, fundingCap: 50 });
    expect(buildGoalPayload({ state })).toMatchObject({ stopAtBalance: 500, fundingCap: null });
    expect(buildGoalPayload({ state: { ...state, behavior: 'refill_up_to' } })).toMatchObject({
      stopAtBalance: null,
      fundingCap: 50,
    });
    expect(buildGoalPayload({ state: { ...state, hasStopAtBalance: false } }).stopAtBalance).toBeNull();
  });

  it('adds the period only when given', () => {
    expect(buildGoalPayload({ state: editorState(), periodId: '42' }).periodId).toBe('42');
    expect(buildGoalPayload({ state: editorState() })).not.toHaveProperty('periodId');
  });
});

describe('goalSummary', () => {
  const anchorDate = new Date(2027, 2, 28);

  it('describes an every-period goal in the plan unit', () => {
    expect(goalSummary({ state: editorState(), unit: 'month' })).toEqual({
      key: 'budgetPlans.goals.summary.budget_another',
      params: { amount: { money: 100 }, when: { part: { key: 'budgetPlans.goals.unit.month.each' } } },
    });
    expect(goalSummary({ state: editorState({ behavior: 'refill_up_to' }), unit: 'period' })).toEqual({
      key: 'budgetPlans.goals.summary.refill_up_to',
      params: { amount: { money: 100 }, when: { part: { key: 'budgetPlans.goals.unit.period.each' } } },
    });
  });

  it('names the weekday of a weekly goal', () => {
    expect(
      goalSummary({ state: editorState({ frequency: 'weekly', weekday: 1 }), unit: 'month' })?.params?.when,
    ).toEqual({ part: { key: 'budgetPlans.goals.when.eachWeekOn', params: { weekday: { weekday: 1 } } } });
  });

  it('describes balance goals with and without a deadline', () => {
    expect(
      goalSummary({
        state: editorState({ frequency: 'by_date', behavior: 'reach_balance', anchorDate }),
        unit: 'month',
      }),
    ).toEqual({
      key: 'budgetPlans.goals.summary.by_date',
      params: { amount: { money: 100 }, date: { date: '2027-03-28', pattern: 'PP' } },
    });
    expect(
      goalSummary({ state: editorState({ frequency: 'open_ended', behavior: 'reach_balance' }), unit: 'month' }),
    ).toEqual({ key: 'budgetPlans.goals.summary.open_ended', params: { amount: { money: 100 } } });
  });

  it('adds the repeat interval to a repeating by-date goal', () => {
    const state = editorState({ frequency: 'by_date', anchorDate, repeats: true, repeatEvery: 1, repeatUnit: 'years' });
    expect(goalSummary({ state, unit: 'month' })?.params?.when).toEqual({
      part: {
        key: 'budgetPlans.goals.when.byDateRepeating.years',
        params: { date: { date: '2027-03-28', pattern: 'PP' }, count: { value: 1 } },
      },
    });
    expect(goalSummary({ state: { ...state, repeats: false }, unit: 'month' })?.params?.when).toEqual({
      part: { key: 'budgetPlans.goals.when.byDate', params: { date: { date: '2027-03-28', pattern: 'PP' } } },
    });
  });

  it('stays empty without an amount or, for by date, a due date', () => {
    expect(goalSummary({ state: editorState({ amount: null }), unit: 'month' })).toBeNull();
    expect(goalSummary({ state: editorState({ frequency: 'by_date' }), unit: 'month' })).toBeNull();
  });
});
