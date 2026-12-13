import { type BudgetPlanScheduled, type BudgetPlanScheduledItem, type BudgetPlanTrendPeriod } from '@bt/shared/types';
import { describe, expect, it } from 'vitest';

import {
  availablePillClass,
  headerStats,
  isPastPeriod,
  lineBarsOf,
  lineIdsWithHistory,
  scheduledForLines,
  spentSummaryOf,
  periodProgress,
  periodSpend,
  spendingPace,
  sumOverspent,
} from '../helpers';
import { trendBars, trendPaddingStarts } from './reporting-trends';

describe('periodSpend', () => {
  it('measures spent against spent plus what is left', () => {
    expect(periodSpend({ header: { totalActivity: -750, totalAvailable: 250 } })).toEqual({
      funded: 1000,
      percent: 75,
    });
  });

  it('reads as 100 percent when the period is overspent, with funded as spent minus the overspend', () => {
    expect(periodSpend({ header: { totalActivity: -500, totalAvailable: -40 } })).toEqual({
      funded: 460,
      percent: 100,
    });
  });

  it('ignores net-positive activity and never reports a negative funded amount', () => {
    expect(periodSpend({ header: { totalActivity: 30, totalAvailable: 200 } })).toEqual({ funded: 200, percent: 0 });
    expect(periodSpend({ header: { totalActivity: 0, totalAvailable: -50 } })).toEqual({ funded: 0, percent: 0 });
    expect(periodSpend({ header: { totalActivity: 0, totalAvailable: 0 } })).toEqual({ funded: 0, percent: 0 });
  });
});

describe('availablePillClass', () => {
  it('lets an underfunded goal outrank the sign of the amount', () => {
    expect(availablePillClass({ amount: 50, underfunded: true })).toContain('text-warning-text');
    expect(availablePillClass({ amount: 50, underfunded: true })).not.toContain('text-success-text');
  });

  it('tones by sign otherwise, with zero muted', () => {
    expect(availablePillClass({ amount: 50 })).toContain('text-success-text');
    expect(availablePillClass({ amount: -50 })).toContain('text-app-expense-color');
    expect(availablePillClass({ amount: 0 })).toContain('text-muted-foreground');
  });
});

describe('sumOverspent', () => {
  it('sums only the negative availables', () => {
    expect(sumOverspent({ lines: [{ available: -500 }, { available: 120 }, { available: -380 }] })).toEqual({
      total: -880,
      lineCount: 2,
    });
  });

  it('returns a zero total when nothing is overspent', () => {
    expect(sumOverspent({ lines: [{ available: 0 }, { available: 12 }] })).toEqual({ total: 0, lineCount: 0 });
  });
});

describe('lineBarsOf', () => {
  const line = ({ carriedIn = 0, assigned = 0, activity = 0 }) => ({
    carriedIn,
    assigned,
    activity,
    available: carriedIn + assigned + activity,
  });

  it('shows an empty bar when nothing is funded or spent', () => {
    expect(lineBarsOf({ line: line({}) })).toEqual({
      carried: 0,
      assigned: 0,
      spendPercent: 0,
      deficitPercent: 0,
      overspentFundedPercent: 0,
      carriedSpentPercent: 0,
      assignedSpentPercent: 0,
      isOverspent: false,
    });
  });

  it('splits an overspent bar into its funded share and the excess', () => {
    expect(lineBarsOf({ line: line({ assigned: 20, activity: -80 }) }).overspentFundedPercent).toBe(25);
    expect(lineBarsOf({ line: line({ activity: -30 }) }).overspentFundedPercent).toBe(0);
    expect(lineBarsOf({ line: line({ assigned: 100, activity: -40 }) }).overspentFundedPercent).toBe(100);
  });

  it('sizes the excess by the deficit, not by spend, when a deficit is carried in', () => {
    expect(
      lineBarsOf({ line: line({ carriedIn: -100, assigned: 100, activity: -50 }) }).overspentFundedPercent,
    ).toBeCloseTo(66.67, 2);
    expect(lineBarsOf({ line: line({ carriedIn: -100, assigned: 40 }) }).overspentFundedPercent).toBe(40);
  });

  it('measures spend against carried-in plus assigned', () => {
    expect(lineBarsOf({ line: line({ carriedIn: 50, assigned: 150, activity: -50 }) })).toMatchObject({
      carried: 50,
      assigned: 150,
      spendPercent: 25,
      isOverspent: false,
    });
  });

  it('spends the carried-in capsule before the assigned one', () => {
    expect(lineBarsOf({ line: line({ carriedIn: 40, assigned: 100, activity: -20 }) })).toMatchObject({
      carriedSpentPercent: 50,
      assignedSpentPercent: 0,
    });
    expect(lineBarsOf({ line: line({ carriedIn: 40, assigned: 100, activity: -90 }) })).toMatchObject({
      carriedSpentPercent: 100,
      assignedSpentPercent: 50,
    });
  });

  it('treats a negative carry-in as nothing funded from the past', () => {
    expect(lineBarsOf({ line: line({ carriedIn: -100, assigned: 100, activity: -50 }) })).toMatchObject({
      carried: 0,
      assigned: 100,
      spendPercent: 0,
      assignedSpentPercent: 50,
      isOverspent: true,
    });
  });

  it('clamps at 100% and flags the line once it is overspent', () => {
    expect(lineBarsOf({ line: line({ assigned: 100, activity: -150 }) })).toMatchObject({
      spendPercent: 100,
      assignedSpentPercent: 100,
      isOverspent: true,
    });
  });

  it('fills the whole track when spending happens with nothing funded', () => {
    expect(lineBarsOf({ line: line({ activity: -30 }) })).toMatchObject({ spendPercent: 100, isOverspent: true });
  });

  it("counts a carried-in deficit as used, ahead of this period's spend", () => {
    const bars = lineBarsOf({ line: line({ carriedIn: -100, assigned: 150, activity: -40 }) });
    expect(bars.isOverspent).toBe(false);
    expect(bars.deficitPercent).toBeCloseTo(66.67, 2);
    expect(bars.spendPercent).toBeCloseTo(26.67, 2);
  });

  it('lets income on the line pay down a carried-in deficit', () => {
    expect(lineBarsOf({ line: line({ carriedIn: -100, assigned: 200, activity: 30 }) })).toMatchObject({
      deficitPercent: 35,
      spendPercent: 0,
    });
  });

  it('ignores income on the line', () => {
    expect(lineBarsOf({ line: line({ assigned: 100, activity: 40 }) }).spendPercent).toBe(0);
  });
});

describe('spentSummaryOf', () => {
  const line = ({ carriedIn = 0, assigned = 0, activity = 0 }) => ({
    carriedIn,
    assigned,
    activity,
    available: carriedIn + assigned + activity,
  });

  it('reports the used share of the funded amount', () => {
    expect(spentSummaryOf({ line: line({ carriedIn: 80, assigned: 500, activity: -441.76 }) })).toEqual({
      kind: 'used',
      used: 441.76,
      funded: 580,
      percent: '76',
    });
    expect(spentSummaryOf({ line: line({ assigned: 550 }) })).toMatchObject({ kind: 'used', percent: '0' });
    expect(spentSummaryOf({ line: line({ assigned: 100, activity: -100 }) })).toMatchObject({ percent: '100' });
  });

  it('counts a carried-in deficit as used', () => {
    expect(spentSummaryOf({ line: line({ carriedIn: -100, assigned: 150, activity: -40 }) })).toEqual({
      kind: 'used',
      used: 140,
      funded: 150,
      percent: '93',
    });
    expect(spentSummaryOf({ line: line({ carriedIn: -100, assigned: 200, activity: 30 }) })).toMatchObject({
      used: 70,
      percent: '35',
    });
  });

  it('reads 100% once nothing is available, despite float drift in the deficit sum', () => {
    expect(spentSummaryOf({ line: { carriedIn: -0.1, assigned: 0.8, activity: -0.7, available: 0 } })).toMatchObject({
      kind: 'used',
      percent: '100',
    });
  });

  it('never rounds a partly spent line to 0% or 100%', () => {
    expect(spentSummaryOf({ line: line({ assigned: 960, activity: -1 }) })).toMatchObject({ percent: '<1' });
    expect(spentSummaryOf({ line: line({ assigned: 1000, activity: -999 }) })).toMatchObject({ percent: '99' });
  });

  it('reports the overspend by the negative available amount', () => {
    expect(spentSummaryOf({ line: line({ assigned: 20, activity: -50 }) })).toEqual({
      kind: 'overspent',
      used: 50,
      funded: 20,
      overBy: 30,
    });
    expect(spentSummaryOf({ line: line({ carriedIn: -100, assigned: 100, activity: -50 }) })).toEqual({
      kind: 'overspent',
      used: 150,
      funded: 100,
      overBy: 50,
    });
  });

  it('reports spending on a line with nothing funded as overspent', () => {
    expect(spentSummaryOf({ line: line({ activity: -30 }) })).toEqual({
      kind: 'overspent',
      used: 30,
      funded: 0,
      overBy: 30,
    });
  });

  it('flags a line with nothing funded and nothing owed', () => {
    expect(spentSummaryOf({ line: line({}) })).toEqual({ kind: 'unfunded' });
    expect(spentSummaryOf({ line: line({ activity: 40 }) })).toEqual({ kind: 'unfunded' });
  });
});

describe('lineIdsWithHistory', () => {
  const periods = [
    { startDate: '2026-08-01', isCurrent: false },
    { startDate: '2026-09-01', isCurrent: true },
  ];

  it('keeps only lines that started before the current period', () => {
    const lines = [
      { id: 'past', activeFrom: '2026-08-01' },
      { id: 'current', activeFrom: '2026-09-01' },
    ];
    expect(lineIdsWithHistory({ lines, periods })).toEqual(new Set(['past']));
  });

  it('treats every line as having history when no period is current', () => {
    const lines = [{ id: 'line', activeFrom: '2026-09-01' }];
    expect(lineIdsWithHistory({ lines, periods: [{ startDate: '2026-09-01', isCurrent: false }] })).toEqual(
      new Set(['line']),
    );
  });
});

describe('periodProgress', () => {
  const period = { startDate: '2026-09-01', endDate: '2026-10-01' };

  it('counts today as elapsed and clamps to the period', () => {
    expect(periodProgress({ ...period, now: new Date(2026, 8, 27) })).toEqual({ day: 27, totalDays: 30, daysLeft: 3 });
    expect(periodProgress({ ...period, now: new Date(2026, 7, 20) })).toEqual({ day: 0, totalDays: 30, daysLeft: 30 });
    expect(periodProgress({ ...period, now: new Date(2026, 9, 5) })).toEqual({ day: 30, totalDays: 30, daysLeft: 0 });
  });
});

describe('spendingPace', () => {
  const period = { startDate: '2026-09-01', endDate: '2026-10-01' };

  it('measures spent against carried-in plus assigned and counts today as elapsed', () => {
    const pace = spendingPace({
      ...period,
      activity: -300,
      carriedIn: 200,
      assigned: 800,
      now: new Date(2026, 8, 23, 15),
    });
    expect(pace).toMatchObject({ spent: 300, total: 1000, spentPercent: 30, daysLeft: 7 });
    expect(pace.elapsedPercent).toBeCloseTo((23 / 30) * 100);
  });

  it('ignores income when counting spent', () => {
    expect(spendingPace({ ...period, activity: 50, carriedIn: 0, assigned: 100 }).spent).toBe(0);
  });

  it('counts a negative carry-in as 0, matching the spend segment of the row bar', () => {
    const figures = { activity: -50, carriedIn: -40, assigned: 100 };
    const pace = spendingPace({ ...period, ...figures });
    expect(pace).toMatchObject({ total: 100, spentPercent: 50 });
    const bars = lineBarsOf({ line: { ...figures, available: 10 } });
    expect(bars.spendPercent).toBe(pace.spentPercent);
  });

  it('reports full spend when there is no money to spend but something was spent', () => {
    const now = new Date(2026, 8, 10);
    expect(spendingPace({ ...period, activity: -20, carriedIn: 0, assigned: 0, now }).spentPercent).toBe(100);
    expect(spendingPace({ ...period, activity: 0, carriedIn: 0, assigned: 0, now }).spentPercent).toBe(0);
  });

  it('shows nothing elapsed for a period that has not started', () => {
    const pace = spendingPace({ ...period, activity: 0, carriedIn: 0, assigned: 100, now: new Date(2026, 7, 20) });
    expect(pace).toMatchObject({ elapsedPercent: 0, daysLeft: 30 });
  });

  it('caps elapsed at the end of the period', () => {
    const pace = spendingPace({ ...period, activity: 0, carriedIn: 0, assigned: 100, now: new Date(2026, 9, 5) });
    expect(pace).toMatchObject({ elapsedPercent: 100, daysLeft: 0 });
  });
});

describe('trendBars', () => {
  const trendPeriod = ({
    assigned,
    activity,
    lines = [],
  }: {
    assigned: number;
    activity: number;
    lines?: BudgetPlanTrendPeriod['lines'];
  }): BudgetPlanTrendPeriod => ({
    periodId: 'p',
    startDate: '2026-09-01',
    endDate: '2026-10-01',
    assigned,
    activity,
    carriedIn: 0,
    available: 0,
    lines,
  });

  it('puts assigned and spent on one scale when assigned varies between periods', () => {
    const { bars } = trendBars({
      periods: [
        trendPeriod({ assigned: 200, activity: -100 }),
        trendPeriod({ assigned: 400, activity: -300 }),
        trendPeriod({ assigned: 100, activity: -50 }),
      ],
      lineIds: [],
    });
    expect(bars.map((bar) => bar.assignedPercent)).toEqual([50, 100, 25]);
    expect(bars.map((bar) => bar.withinPercent)).toEqual([25, 75, 12.5]);
    expect(bars.map((bar) => bar.over)).toEqual([0, 0, 0]);
  });

  const line = ({ assigned, activity, available }: { assigned: number; activity: number; available: number }) => [
    { lineId: 'food', assigned, activity, available },
  ];

  it('splits overspending into an over part that sets the scale', () => {
    const { bars } = trendBars({
      periods: [
        trendPeriod({ assigned: 300, activity: -400, lines: line({ assigned: 300, activity: -400, available: -100 }) }),
        trendPeriod({ assigned: 0, activity: -100, lines: line({ assigned: 0, activity: -100, available: -100 }) }),
      ],
      lineIds: [],
    });
    expect(bars[0]).toMatchObject({ over: 100, assignedPercent: 75, withinPercent: 75, overPercent: 25 });
    expect(bars[1]).toMatchObject({ over: 100, assignedPercent: 0, withinPercent: 0, overPercent: 25 });
  });

  it('has no over when carried-in money covers spending above assigned', () => {
    const { bars } = trendBars({
      periods: [
        trendPeriod({ assigned: 100, activity: -200, lines: line({ assigned: 100, activity: -200, available: 0 }) }),
      ],
      lineIds: [],
    });
    expect(bars[0]).toMatchObject({ over: 0, assignedPercent: 50, withinPercent: 100, overPercent: 0 });
  });

  it('caps over at the spending of the period, so a carried-in deficit alone is not over', () => {
    const { bars } = trendBars({
      periods: [
        trendPeriod({ assigned: 0, activity: 0, lines: line({ assigned: 0, activity: 0, available: -40 }) }),
        trendPeriod({ assigned: 0, activity: -10, lines: line({ assigned: 0, activity: -10, available: -50 }) }),
      ],
      lineIds: [],
    });
    expect(bars.map((bar) => bar.over)).toEqual([0, 10]);
  });

  it('counts income as no spend and has no heights when everything is 0', () => {
    const result = trendBars({
      periods: [trendPeriod({ assigned: 0, activity: 40 }), trendPeriod({ assigned: 0, activity: 0 })],
      lineIds: [],
    });
    expect(result.bars.map((bar) => [bar.spent, bar.assignedPercent, bar.withinPercent])).toEqual([
      [0, 0, 0],
      [0, 0, 0],
    ]);
    expect(result).toMatchObject({ usedPercent: null, averageUsedPercent: null });
  });

  it('sums the selected lines, ignores the rest and treats a period without the line as 0', () => {
    const lines = [
      { lineId: 'food', assigned: 100, activity: -80, available: 20 },
      { lineId: 'fun', assigned: 50, activity: -10, available: 40 },
      { lineId: 'rent', assigned: 300, activity: -100, available: 200 },
    ];
    const { bars } = trendBars({
      periods: [trendPeriod({ assigned: 600, activity: 0 }), trendPeriod({ assigned: 500, activity: -200, lines })],
      lineIds: ['food', 'fun'],
    });
    expect(bars.map(({ assigned, spent }) => ({ assigned, spent }))).toEqual([
      { assigned: 0, spent: 0 },
      { assigned: 150, spent: 90 },
    ]);
  });

  it('reports the current period usage and the usage across the earlier funded periods', () => {
    const result = trendBars({
      periods: [
        trendPeriod({ assigned: 0, activity: 0 }),
        trendPeriod({ assigned: 100, activity: -50 }),
        trendPeriod({ assigned: 300, activity: -250 }),
        trendPeriod({ assigned: 200, activity: -50 }),
      ],
      lineIds: [],
    });
    expect(result).toMatchObject({ usedPercent: 25, averageUsedPercent: 75 });
  });

  it('takes over from each overspent line, limited to the selected lines', () => {
    const lines = [
      { lineId: 'food', assigned: 100, activity: -80, available: 20 },
      { lineId: 'fun', assigned: 50, activity: -55, available: -5 },
      { lineId: 'rent', assigned: 300, activity: -400, available: -100 },
    ];
    const period = trendPeriod({ assigned: 450, activity: -535, lines });
    expect(trendBars({ periods: [period], lineIds: [] }).bars[0]!.over).toBe(105);
    expect(trendBars({ periods: [period], lineIds: ['food', 'fun'] }).bars[0]!.over).toBe(5);
    expect(trendBars({ periods: [period], lineIds: ['food'] }).bars[0]!.over).toBe(0);
  });

  it('treats negative assigned as nothing assigned', () => {
    const result = trendBars({
      periods: [
        trendPeriod({ assigned: -50, activity: -50 }),
        trendPeriod({ assigned: 100, activity: 0 }),
        trendPeriod({ assigned: 0, activity: -30 }),
      ],
      lineIds: [],
    });
    expect(result.bars[0]).toMatchObject({ assigned: -50, assignedPercent: 0, withinPercent: 50 });
    expect(result).toMatchObject({ usedPercent: null, averageUsedPercent: 50 });
  });

  it('averages only the 5 periods before the current one', () => {
    const periods = [1000, 100, 100, 100, 100, 100, 100].map((spent) =>
      trendPeriod({ assigned: 100, activity: -spent }),
    );
    expect(trendBars({ periods, lineIds: [] }).averageUsedPercent).toBe(100);
  });

  it('has no bars or usage without periods', () => {
    expect(trendBars({ periods: [], lineIds: [] })).toEqual({ bars: [], usedPercent: null, averageUsedPercent: null });
  });

  it('has no average for a single period', () => {
    expect(trendBars({ periods: [trendPeriod({ assigned: 80, activity: -20 })], lineIds: [] })).toMatchObject({
      usedPercent: 25,
      averageUsedPercent: null,
    });
  });
});

describe('isPastPeriod', () => {
  const period = { endDate: '2026-10-01' };

  it('counts a period as past from its exclusive end date', () => {
    expect(isPastPeriod({ period, now: new Date(2026, 8, 30, 23) })).toBe(false);
    expect(isPastPeriod({ period, now: new Date(2026, 9, 1) })).toBe(true);
  });
});

describe('scheduledForLines', () => {
  const item = ({ id, date, amount, lineId }: Pick<BudgetPlanScheduledItem, 'id' | 'date' | 'amount' | 'lineId'>) =>
    ({
      id,
      date,
      amount,
      lineId,
      source: 'planned',
      name: id,
      currencyCode: 'USD',
      nativeAmount: amount,
      categoryId: null,
      accountId: null,
    }) satisfies BudgetPlanScheduledItem;

  const scheduled: BudgetPlanScheduled = {
    items: [
      item({ id: 'rent', date: '2026-09-24', amount: -1000, lineId: 'home' }),
      item({ id: 'gym', date: '2026-09-25', amount: -40, lineId: 'fun' }),
      item({ id: 'refund', date: '2026-09-27', amount: 15, lineId: 'fun' }),
      item({ id: 'bill', date: '2026-09-28', amount: -60, lineId: 'fun' }),
    ],
    outflows: { total: -1100, count: 3 },
    inflows: { total: 15, count: 1 },
    nextDate: '2026-09-24',
  };

  it('returns the whole period untouched without a line', () => {
    expect(scheduledForLines({ scheduled, lineIds: [] })).toBe(scheduled);
  });

  it('keeps only the line items and re-sums them', () => {
    expect(scheduledForLines({ scheduled, lineIds: ['fun'] })).toEqual({
      items: scheduled.items.slice(1),
      outflows: { total: -100, count: 2 },
      inflows: { total: 15, count: 1 },
      nextDate: '2026-09-25',
    });
  });

  it('returns the empty shape when the line has nothing scheduled', () => {
    expect(scheduledForLines({ scheduled, lineIds: ['car'] })).toEqual({
      items: [],
      outflows: { total: 0, count: 0 },
      inflows: { total: 0, count: 0 },
      nextDate: null,
    });
  });

  it('unions the items of several lines', () => {
    expect(scheduledForLines({ scheduled, lineIds: ['home', 'car'] })).toEqual({
      items: scheduled.items.slice(0, 1),
      outflows: { total: -1000, count: 1 },
      inflows: { total: 0, count: 0 },
      nextDate: '2026-09-24',
    });
  });
});

describe('trendPaddingStarts', () => {
  it('extrapolates earlier monthly periods so there are 6 slots', () => {
    expect(
      trendPaddingStarts({
        oldest: { startDate: '2026-08-01', endDate: '2026-09-01' },
        cadence: 'months',
        periodCount: 2,
      }),
    ).toEqual(['2026-04-01', '2026-05-01', '2026-06-01', '2026-07-01']);
  });

  it('steps back by the period length for day cadences', () => {
    expect(
      trendPaddingStarts({
        oldest: { startDate: '2026-09-15', endDate: '2026-09-29' },
        cadence: 'days',
        periodCount: 4,
      }),
    ).toEqual(['2026-08-18', '2026-09-01']);
  });

  it('leaves semi-monthly padding unlabelled', () => {
    expect(
      trendPaddingStarts({
        oldest: { startDate: '2026-09-01', endDate: '2026-09-16' },
        cadence: 'semi_monthly',
        periodCount: 5,
      }),
    ).toEqual([null]);
  });

  it('adds no padding when every slot has a period', () => {
    expect(
      trendPaddingStarts({
        oldest: { startDate: '2026-04-01', endDate: '2026-05-01' },
        cadence: 'months',
        periodCount: 6,
      }),
    ).toEqual([]);
  });
});

describe('headerStats', () => {
  it('lists assigned, spent, available and overspent with the overspent line count', () => {
    const result = headerStats({
      view: {
        header: { totalAssigned: 500, totalActivity: -320, totalAvailable: 180 },
        lines: [{ available: -20 }, { available: 250 }, { available: -50 }],
      } as Parameters<typeof headerStats>[0]['view'],
    });
    expect(result.overspentLineCount).toBe(2);
    expect(result.stats.map(({ key, amount, toned }) => ({ key, amount, toned }))).toEqual([
      { key: 'assigned', amount: 500, toned: false },
      { key: 'spent', amount: 320, toned: false },
      { key: 'available', amount: 180, toned: true },
      { key: 'overspent', amount: -70, toned: true },
    ]);
  });
});
