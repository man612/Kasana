import type { CashFlowCategoryData, CashFlowPeriodData, RecordId } from '@bt/shared/types';
import { describe, expect, it } from 'vitest';

import {
  buildMonthlyComparisonSeries,
  getMonthlyComparisonAverage,
  getMonthlyComparisonChartCategories,
} from './monthly-comparison-series';

const category = ({ key, expense, income = 0 }: { key: string; expense: number; income?: number }) => ({
  categoryId: key as RecordId,
  name: key,
  color: 'red',
  expenseAmount: expense,
  incomeAmount: income,
});
const months: CashFlowPeriodData[] = [
  {
    periodStart: '2026-01-01',
    periodEnd: '2026-01-31',
    income: 10,
    expenses: 900,
    netFlow: -890,
    categories: [
      category({ key: 'refunds', expense: -100.25, income: 0 }),
      category({ key: 'purchase', expense: 20, income: 2 }),
      category({ key: 'zero-first', expense: 0, income: 0 }),
    ],
  },
  {
    periodStart: '2026-02-01',
    periodEnd: '2026-02-28',
    income: 9,
    expenses: 450,
    netFlow: -441,
    categories: [
      category({ key: 'refunds', expense: -75, income: 0 }),
      category({ key: 'purchase', expense: 5, income: 3 }),
      category({ key: 'zero-first', expense: 4, income: 0 }),
      category({ key: 'later-only', expense: 7, income: 0 }),
    ],
  },
  { periodStart: '2026-04-01', periodEnd: '2026-04-30', income: 0, expenses: 0, netFlow: 0, categories: [] },
];

const decorate = (item: CashFlowCategoryData) => ({ ...item, name: `Synthetic ${item.name}`, color: 'blue' });

describe('monthly comparison series', () => {
  it('preserves signed displayed expense, first-bucket category universe, exact amount and arithmetic average', () => {
    const points = buildMonthlyComparisonSeries({
      periods: months,
      granularity: 'monthly',
      metric: 'expenses',
      decorateCategory: decorate,
    });
    expect(points.map((point) => [point.value, point.momChange])).toEqual([
      [-80.25, undefined],
      [-59, 26],
      [0, 100],
    ]);
    expect(
      getMonthlyComparisonChartCategories({ points, metric: 'expenses' }).map(({ categoryId, color }) => [
        categoryId,
        color,
      ]),
    ).toEqual([
      ['refunds', 'blue'],
      ['purchase', 'blue'],
      ['zero-first', 'blue'],
    ]);
    expect(getMonthlyComparisonAverage({ points: points.slice(0, 2) })).toBeNull();
    expect(getMonthlyComparisonAverage({ points })).toBe((-80.25 - 59) / 3);
    expect(months[0]!.categories![0]!.name).toBe('refunds');
  });

  it('does not invent a change percentage over zero and keeps original grouped date bounds', () => {
    const points = buildMonthlyComparisonSeries({
      periods: [months[2]!, { ...months[2]!, periodStart: '2026-07-01', periodEnd: '2026-07-31', income: 5 }],
      granularity: 'quarterly',
      metric: 'income',
      decorateCategory: decorate,
    });
    expect(points).toEqual([
      { periodStart: '2026-04-01', periodEnd: '2026-04-30', value: 0, momChange: undefined, categories: [] },
      { periodStart: '2026-07-01', periodEnd: '2026-07-31', value: 5, momChange: undefined, categories: [] },
    ]);
    const quarterly = buildMonthlyComparisonSeries({
      periods: months,
      granularity: 'quarterly',
      metric: 'expenses',
      decorateCategory: decorate,
    });
    expect(quarterly[0]).toMatchObject({ periodStart: '2026-01-01', periodEnd: '2026-02-28', value: -139.25 });
    expect(months[0]!.periodEnd).toBe('2026-01-31');
  });
});
