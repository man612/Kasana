import { type MetricType, percentChange } from '@/common/utils/analytics-metric';
import type { CashFlowCategoryData, CashFlowPeriodData } from '@bt/shared/types';

import { type BarGranularity, groupPeriods } from '../group-periods';

export interface MonthlyComparisonPoint {
  periodStart: string;
  periodEnd: string;
  value: number;
  momChange?: number;
  categories?: CashFlowCategoryData[];
}

export const getMonthlyComparisonCategoryAmount = ({
  category,
  metric,
}: {
  category: CashFlowCategoryData;
  metric: MetricType;
}): number => (metric === 'expenses' ? category.expenseAmount : category.incomeAmount);

// Expense is already a magnitude unless refunds exceed purchases in this period.
const getDisplayedValue = ({ period, metric }: { period: CashFlowPeriodData; metric: MetricType }): number =>
  period.categories?.length
    ? period.categories.reduce((sum, category) => sum + getMonthlyComparisonCategoryAmount({ category, metric }), 0)
    : metric === 'expenses'
      ? period.expenses
      : period.income;

export function buildMonthlyComparisonSeries({
  periods,
  granularity,
  metric,
  decorateCategory,
}: {
  periods: CashFlowPeriodData[];
  granularity: BarGranularity;
  metric: MetricType;
  decorateCategory: (category: CashFlowCategoryData) => CashFlowCategoryData;
}): MonthlyComparisonPoint[] {
  const buckets = groupPeriods({ periods, granularity });
  return buckets.map((period, index) => {
    const currentValue = getDisplayedValue({ period, metric });
    const previous = buckets[index - 1];
    const momChange = previous
      ? percentChange({ current: currentValue, previous: getDisplayedValue({ period: previous, metric }) })
      : undefined;

    return {
      periodStart: period.periodStart,
      periodEnd: period.periodEnd,
      value: currentValue,
      momChange,
      categories: period.categories?.map(decorateCategory),
    };
  });
}

export function getMonthlyComparisonChartCategories({
  points,
  metric,
}: {
  points: MonthlyComparisonPoint[];
  metric: MetricType;
}) {
  // For this chart the first bucket owns the API's category universe and ordering.
  return (points[0]?.categories ?? []).filter(({ categoryId }) =>
    points.some((point) => {
      const category = point.categories?.find((candidate) => candidate.categoryId === categoryId);
      return category && getMonthlyComparisonCategoryAmount({ category, metric }) !== 0;
    }),
  );
}

export function getMonthlyComparisonAverage({ points }: { points: MonthlyComparisonPoint[] }): number | null {
  if (points.length < 3) return null;
  return points.map(({ value }) => value).reduce((a, b) => a + b, 0) / points.length;
}
