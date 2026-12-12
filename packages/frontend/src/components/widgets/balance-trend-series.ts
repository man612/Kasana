import * as d3 from 'd3';
import { parseISO, startOfDay } from 'date-fns';

import type { NetWorthComponentBalances } from './net-worth-composition';
export type BalanceTypeValue = 'total' | 'accounts' | 'portfolios' | 'ventures' | 'vehicles' | 'loans';
export function buildBalanceTrendSeries({
  history,
  balanceType,
  getEffectiveTotal,
}: {
  history: (NetWorthComponentBalances & { date: string })[] | undefined | null;
  balanceType: BalanceTypeValue;
  getEffectiveTotal: (point: NetWorthComponentBalances) => number;
}) {
  if (!history) return [];

  return history
    .map((point) => {
      const effectiveTotal = getEffectiveTotal(point);

      let value: number;
      switch (balanceType) {
        case 'accounts':
          value = point.accountsBalance;
          break;
        case 'portfolios':
          value = point.portfoliosBalance;
          break;
        case 'ventures':
          value = point.venturesBalance;
          break;
        case 'vehicles':
          value = point.vehiclesBalance;
          break;
        case 'loans':
          value = -point.loansBalance;
          break;
        default:
          value = effectiveTotal;
      }

      return {
        date: startOfDay(parseISO(point.date)).getTime(),
        value,
        accountsBalance: point.accountsBalance,
        portfoliosBalance: point.portfoliosBalance,
        venturesBalance: point.venturesBalance,
        vehiclesBalance: point.vehiclesBalance,
        loansBalance: point.loansBalance,
        totalBalance: effectiveTotal,
      };
    })
    .filter(({ date, value }) => Number.isFinite(date) && Number.isFinite(value));
}
export type ChartPoint = ReturnType<typeof buildBalanceTrendSeries>[number];

export const nearestBalanceTrendPointIndex = d3.bisector<ChartPoint, number>(({ date }) => date).center;
export function buildMiniTrend(points: ChartPoint[]) {
  if (!points.length) return null;
  const first = points[0]!;
  const last = points.at(-1)!;
  const [low = 0, high = 0] = d3.extent(points, ({ value }) => value);
  const scaleX = d3.scaleLinear().domain([first.date, last.date]).range([4, 296]);
  const scaleY = d3.scaleLinear().domain([low, high]).range([42, 6]);
  return {
    x: scaleX,
    y: scaleY,
    pointCount: points.length,
    area:
      d3
        .area<(typeof points)[number]>()
        .x(({ date }) => scaleX(date))
        .y0(44)
        .y1(({ value }) => scaleY(value))(points) ?? '',
    path:
      d3
        .line<(typeof points)[number]>()
        .x(({ date }) => scaleX(date))
        .y(({ value }) => scaleY(value))(points) ?? '',
    end: { x: scaleX(last.date), y: scaleY(last.value) },
  };
}
export function summarizeBalanceTrend(points: ChartPoint[]) {
  const first = points[0];
  const last = points.at(-1);
  if (!first || !last || first.date === last.date) return undefined;
  return { start: first.value, change: last.value - first.value };
}
export function sampleBalanceTrendRows({ rows, inspectedDate }: { rows: ChartPoint[]; inspectedDate: number | null }) {
  if (rows.length <= 12) return rows;
  const lastIndex = rows.length - 1;
  const sample = Array.from({ length: 12 }, (_, i) => rows[Math.round((i * lastIndex) / 11)]!);
  const current = inspectedDate;
  const point =
    current === null || sample.some(({ date }) => date === current)
      ? undefined
      : rows.find(({ date }) => date === current);
  return point ? [...sample, point].sort((left, right) => left.date - right.date) : sample;
}
