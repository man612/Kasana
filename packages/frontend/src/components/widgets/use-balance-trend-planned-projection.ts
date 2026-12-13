import { loadTransactions } from '@/api/transactions';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { selectProjectedTotalAccounts, usePlannedDateLabel } from '@/composable/use-projected-balance';
import { SORT_DIRECTIONS, type AccountModel } from '@bt/shared/types';
import { useQuery } from '@tanstack/vue-query';
import { endOfDay, min, startOfDay } from 'date-fns';
import { computed, type Ref } from 'vue';

import { type BalanceProjection, buildBalanceProjection } from './balance-trend-projection';
import type { BalanceTypeValue, ChartPoint } from './balance-trend-series';

/** Owns the widget's planned slice and its displayed horizon without owning the chart window. */
export function useBalanceTrendPlannedProjection({
  accounts,
  actualDataPeriod,
  chartData,
  fitToLatestData,
  includePlanned,
  periodQueryKey,
  readBalanceType,
  readSelectedPeriodEnd,
}: {
  accounts: Readonly<Ref<AccountModel[] | null | undefined>>;
  actualDataPeriod: Readonly<Ref<{ to: Date }>>;
  chartData: Readonly<Ref<readonly Pick<ChartPoint, 'date' | 'value'>[]>>;
  fitToLatestData: Readonly<Ref<boolean>>;
  includePlanned: Readonly<Ref<boolean>>;
  periodQueryKey: Readonly<Ref<string>>;
  readBalanceType: () => BalanceTypeValue;
  readSelectedPeriodEnd: () => Date;
}) {
  // Plans only ever sit on money accounts, so the projection continues the accounts line
  // and the total line; the other balance types have nothing pending to add.
  const isProjectionEligible = computed(() => readBalanceType() === 'total' || readBalanceType() === 'accounts');
  const isPeriodEndCurrentOrFuture = computed(
    () => startOfDay(readSelectedPeriodEnd()).getTime() >= startOfDay(new Date()).getTime(),
  );

  // The widget previews where the period lands, not every plan, so it reads a bounded slice.
  // The endpoint orders by time DESC by default; ascending order is what makes the truncated
  // slice the nearest plans instead of the furthest-out ones.
  const PENDING_PLANS_LIMIT = 30;

  const { data: pendingPlans } = useQuery({
    queryKey: [...VUE_QUERY_CACHE_KEYS.widgetBalanceTrendPlanned, periodQueryKey, includePlanned],
    queryFn: () =>
      loadTransactions({
        isPlanned: true,
        offset: 0,
        limit: PENDING_PLANS_LIMIT,
        order: SORT_DIRECTIONS.asc,
        to: endOfDay(readSelectedPeriodEnd()).toISOString(),
      }),
    staleTime: Infinity,
    placeholderData: (prevData) => prevData,
    enabled: computed(() => includePlanned.value && isPeriodEndCurrentOrFuture.value),
  });

  // The plans endpoint spans every account the user owns, archived included, while the chart's
  // lines are built from the projected-total scope — a plan outside it would move the dashed
  // line without ever having moved the solid one.
  const projectionAccountIds = computed(
    () => new Set(selectProjectedTotalAccounts({ accounts: accounts.value ?? [] }).map((account) => account.id)),
  );

  const projection = computed<BalanceProjection | null>(() => {
    if (!includePlanned.value || !isProjectionEligible.value) return null;
    if (!pendingPlans.value || pendingPlans.value.length === 0) return null;

    const lastChartPoint = chartData.value[chartData.value.length - 1];
    if (!lastChartPoint) return null;

    const scopedPlans = pendingPlans.value.filter((tx) => projectionAccountIds.value.has(tx.accountId));
    if (scopedPlans.length === 0) return null;

    return buildBalanceProjection({
      lastRealPoint: { date: lastChartPoint.date, value: lastChartPoint.value },
      plans: scopedPlans.map((tx) => ({
        time: tx.time,
        refAmount: tx.refAmount,
        transactionType: tx.transactionType,
        note: tx.note,
      })),
      periodEnd: startOfDay(actualDataPeriod.value.to).getTime(),
      now: Date.now(),
    });
  });

  const { formatPlannedDate } = usePlannedDateLabel();
  const projectionThroughDate = computed(() => formatPlannedDate({ time: projection.value?.latestPlanTime ?? null }));

  // End date the chart x-axis should reach. Trimmed to today when fitToLatestData is on —
  // unless a projection is drawn, whose dashed tail through the period end is itself the
  // latest data the axis has to fit.
  const chartXAxisEnd = computed(() => {
    if (!fitToLatestData.value || projection.value) return actualDataPeriod.value.to;
    return min([actualDataPeriod.value.to, new Date()]);
  });

  return { projection, projectionThroughDate, chartXAxisEnd };
}
