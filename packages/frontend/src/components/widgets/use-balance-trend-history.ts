import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { loadCombinedBalanceTrendData } from '@/services/stats';
import { useQuery } from '@tanstack/vue-query';
import { differenceInDays, min, subDays } from 'date-fns';
import { computed, ref, watch } from 'vue';

type BalanceTrendPeriod = { from: Date; to: Date };

/** Owns both balance-history queries and the period associated with the displayed data. */
export function useBalanceTrendHistory(selectedPeriod: () => BalanceTrendPeriod) {
  // We store actual and prev period separately, so when new data is loading, we
  // can still show the old period, to avoid UI flickering
  const actualDataPeriod = ref(selectedPeriod());
  const prevDataPeriod = ref(selectedPeriod());
  // Include both from and to in query key to ensure cache invalidation when period changes
  const periodQueryKey = computed(() => `${selectedPeriod().from.getTime()}-${selectedPeriod().to.getTime()}`);

  // For data fetching, cap the 'to' date at today - we can't have balance history
  // for future dates. The chart x-axis end is controlled separately by `chartXAxisEnd`.
  const fetchPeriod = computed(() => ({
    from: selectedPeriod().from,
    to: min([selectedPeriod().to, new Date()]),
  }));

  const {
    data: balanceHistory,
    isFetching: isBalanceHistoryFetching,
    isError: balanceHistoryError,
    refetch: refetchBalanceHistory,
  } = useQuery({
    queryKey: [...VUE_QUERY_CACHE_KEYS.widgetBalanceTrend, periodQueryKey],
    queryFn: () => loadCombinedBalanceTrendData(fetchPeriod.value),
    staleTime: Infinity,
    placeholderData: (prevData) => prevData,
  });

  // Fetch the previous period's balance to compare against
  // The previous period has the same duration and ends right before the current period starts
  const prevPeriod = computed(() => {
    const durationInDays = differenceInDays(selectedPeriod().to, selectedPeriod().from) + 1;
    const prevTo = subDays(selectedPeriod().from, 1); // Day before current period starts
    const prevFrom = subDays(selectedPeriod().from, durationInDays);

    return {
      from: prevFrom,
      to: min([prevTo, new Date()]),
    };
  });

  const { data: prevPeriodBalance, isFetching: isPrevPeriodBalanceFetching } = useQuery({
    queryKey: [...VUE_QUERY_CACHE_KEYS.widgetBalanceTrendPrev, periodQueryKey],
    queryFn: () => loadCombinedBalanceTrendData(prevPeriod.value),
    staleTime: Infinity,
    placeholderData: (prevData) => prevData,
  });

  const isWidgetDataFetching = computed(() => isBalanceHistoryFetching.value || isPrevPeriodBalanceFetching.value);
  // Only show full loading state on initial load (when we have no data to display)
  const isInitialLoading = computed(() => isWidgetDataFetching.value && !balanceHistory.value);

  // On each "selectedPeriod" change we immediately set it as "actualDataPeriod"
  // but if "isWidgetDataFetching" is also triggered, means we started loading new
  // data, then we need to actually reassing "actualDataPeriod" to be as "prevDataPeriod",
  // so there won't be any data flickering. Once data is fully loaded, we assign
  // actual values to both of them
  watch(
    () => selectedPeriod(),
    (value) => {
      actualDataPeriod.value = value;
    },
  );
  watch(
    isWidgetDataFetching,
    (value) => {
      if (value) {
        actualDataPeriod.value = prevDataPeriod.value;
      } else {
        actualDataPeriod.value = selectedPeriod();
        prevDataPeriod.value = selectedPeriod();
      }
    },
    { immediate: true },
  );

  const isDataEmpty = computed(() => !balanceHistory.value?.length);

  return {
    actualDataPeriod,
    periodQueryKey,
    balanceHistory,
    balanceHistoryError,
    refetchBalanceHistory,
    prevPeriodBalance,
    isWidgetDataFetching,
    isInitialLoading,
    isDataEmpty,
  };
}
