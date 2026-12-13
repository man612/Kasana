import type { CashFlowPeriodData } from '@bt/shared/types';

export function buildCashFlowChartSeries({ data }: { data: CashFlowPeriodData[] }) {
  return data.map((d) => ({
    periodStart: d.periodStart,
    periodEnd: d.periodEnd,
    income: d.income,
    // All three bar layouts size the expense bar from a magnitude growing away from a baseline. A
    // period whose refunds outweigh its purchases reports negative expenses; it draws as no bar,
    // while the tooltip keeps the real figure.
    expenses: Math.max(d.expenses, 0),
    expensesValue: d.expenses,
    netFlow: d.netFlow,
  }));
}

export type CashFlowChartPoint = ReturnType<typeof buildCashFlowChartSeries>[number];

// Calculate 3-period moving average for net flow
// Uses partial averages at the start (1, 2, then 3 periods) so line starts from first bar
export function calculateCashFlowMovingAverage({
  data,
  periods = 3,
}: {
  data: CashFlowChartPoint[];
  periods?: number;
}) {
  return data.map((_, index) => {
    const availablePeriods = Math.min(index + 1, periods);
    let sum = 0;
    for (let i = 0; i < availablePeriods; i++) {
      sum += data[index - i]!.netFlow;
    }
    return sum / availablePeriods;
  });
}
