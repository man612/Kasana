import { loadBudgetPlan, loadBudgetPlanPeriodView, loadBudgetPlanPeriods } from '@/api/budget-plans';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { isResourceMissingError } from '@/js/errors';
import { ROUTES_NAMES } from '@/routes/constants';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/vue-query';
import { computed, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { lineIdsWithHistory, periodProgress } from '../helpers';
import { goalPeriodUnit } from '../helpers/goal-presentation';

/** Owns the plan-period read model and route/cache coordination, not edits or selection. */
export const useBudgetPlanData = () => {
  const route = useRoute();
  const router = useRouter();
  const queryClient = useQueryClient();
  const planId = computed(() => String(route.params.planId));

  const {
    data: plan,
    error: planError,
    refetch: refetchPlan,
  } = useQuery({
    queryKey: computed(() => [...VUE_QUERY_CACHE_KEYS.budgetPlan, planId.value]),
    queryFn: () => loadBudgetPlan({ planId: planId.value }),
  });

  const {
    data: periods,
    error: periodsError,
    refetch: refetchPeriods,
  } = useQuery({
    queryKey: computed(() => [...VUE_QUERY_CACHE_KEYS.budgetPlanPeriods, planId.value]),
    queryFn: () => loadBudgetPlanPeriods({ planId: planId.value }),
  });

  const selectedPeriodId = computed(() => {
    const list = periods.value ?? [];
    const requested = typeof route.query.period === 'string' ? route.query.period : undefined;
    if (requested && list.some((period) => period.id === requested)) return requested;
    return list.find((period) => period.isCurrent)?.id ?? list[0]?.id;
  });

  const selectedPeriod = computed(() => periods.value?.find((period) => period.id === selectedPeriodId.value));

  const previousPeriod = computed(() => {
    const list = periods.value ?? [];
    const index = list.findIndex((period) => period.id === selectedPeriodId.value);
    const previous = index > 0 ? list[index - 1] : undefined;
    const poolFrom = plan.value?.plan.poolFrom;
    // Periods before the pool started have no pool balance to carry over.
    if (previous && poolFrom && previous.startDate < poolFrom) return undefined;
    return previous;
  });

  const {
    data: view,
    error: viewError,
    isPlaceholderData: isViewPlaceholder,
    refetch: refetchView,
  } = useQuery({
    queryKey: computed(() => [...VUE_QUERY_CACHE_KEYS.budgetPlanPeriodView, planId.value, selectedPeriodId.value]),
    queryFn: () =>
      loadBudgetPlanPeriodView({
        planId: planId.value,
        periodId: selectedPeriodId.value!,
      }),
    enabled: computed(() => Boolean(selectedPeriodId.value)),
    placeholderData: keepPreviousData,
  });

  const isPlanMissing = computed(
    () => isResourceMissingError(planError.value) || isResourceMissingError(periodsError.value),
  );
  // A failed background refetch keeps the cached data, so only a query with nothing to show counts as a load error.
  const hasLoadError = computed(
    () =>
      !isPlanMissing.value &&
      Boolean(
        (planError.value && !plan.value) || (periodsError.value && !periods.value) || (viewError.value && !view.value),
      ),
  );

  // Drop the cache first, otherwise the budget page reads the stale list and redirects straight back here.
  watch(
    isPlanMissing,
    (missing) => {
      if (!missing) return;
      queryClient.removeQueries({ queryKey: VUE_QUERY_CACHE_KEYS.budgetPlans });
      router.replace({ name: ROUTES_NAMES.budget });
    },
    { immediate: true },
  );

  const retryLoad = () => {
    if (planError.value) refetchPlan();
    if (periodsError.value) refetchPeriods();
    if (viewError.value) refetchView();
  };

  const selectPeriod = ({ periodId }: { periodId: string }) => {
    router.replace({ query: { ...route.query, period: periodId } });
  };

  const progress = computed(() => (selectedPeriod.value?.isCurrent ? periodProgress(selectedPeriod.value) : undefined));

  const goalUnit = computed(() =>
    plan.value
      ? goalPeriodUnit({
          cadence: plan.value.plan.cadence,
          intervalN: plan.value.plan.intervalN,
        })
      : 'period',
  );

  const archivedLines = computed(() => (plan.value?.lines ?? []).filter((line) => line.activeUntil !== null));

  const liveGroupIds = computed(
    () =>
      new Set(
        (plan.value?.lines ?? []).flatMap((line) => (line.activeUntil === null && line.groupId ? [line.groupId] : [])),
      ),
  );

  const historyLineIds = computed(() =>
    lineIdsWithHistory({
      lines: plan.value?.lines ?? [],
      periods: periods.value ?? [],
    }),
  );

  // The backend rejects future starts, so current and future periods leave it unset and default to the current period.
  const pastActiveFrom = computed(() => {
    const current = periods.value?.find((period) => period.isCurrent);
    const selected = selectedPeriod.value;
    return selected && current && selected.startDate < current.startDate ? selected.startDate : undefined;
  });

  return {
    planId,
    plan,
    periods,
    selectedPeriodId,
    previousPeriod,
    view,
    isViewPlaceholder,
    hasLoadError,
    retryLoad,
    selectPeriod,
    progress,
    goalUnit,
    archivedLines,
    liveGroupIds,
    historyLineIds,
    pastActiveFrom,
  };
};
