import {
  changeBaseCurrency,
  getAllCurrencies,
  loadUserBaseCurrency,
  loadUserCurrenciesExchangeRates,
  setBaseUserCurrency,
} from '@/api/currencies';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { removePersistedQuery } from '@/lib/query-persister';
import { useCurrenciesStore } from '@/stores/currencies';
import { useUserStore } from '@/stores/user';
import { CurrencyModel, UserCurrencyModel, UserExchangeRatesModel } from '@bt/shared/types';
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query';
import { computed } from 'vue';

/**
 * Query for fetching all system currencies
 */
export const useAllCurrencies = (queryOptions = {}) => {
  const queryClient = useQueryClient();

  const query = useQuery({
    queryFn: getAllCurrencies,
    queryKey: VUE_QUERY_CACHE_KEYS.allCurrencies,
    staleTime: Infinity, // Currencies rarely change
    placeholderData: [] as CurrencyModel[],
    ...queryOptions,
  });

  return {
    ...query,
    invalidate: () => queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.allCurrencies }),
  };
};

/**
 * Query for fetching user's base currency
 */
export const useBaseCurrency = (queryOptions = {}) => {
  const queryClient = useQueryClient();

  const query = useQuery({
    queryFn: loadUserBaseCurrency,
    queryKey: VUE_QUERY_CACHE_KEYS.baseCurrency,
    retry: false,
    ...queryOptions,
  });

  return {
    ...query,
    invalidate: () => queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.baseCurrency }),
  };
};

/**
 * Mutation for setting user's base currency
 */
export const useSetBaseCurrency = () => {
  const queryClient = useQueryClient();
  // Ensure the store's synchronous cache subscription is registered before publishing.
  useCurrenciesStore();
  const userStore = useUserStore();
  const baseKey = VUE_QUERY_CACHE_KEYS.baseCurrency;
  const linkedKey = VUE_QUERY_CACHE_KEYS.userCurrencies;
  const currentBaseQuery = () => queryClient.getQueryCache().find({ queryKey: baseKey, exact: true });

  return useMutation({
    mutationFn: (currencyCode: string) => setBaseUserCurrency(currencyCode),
    onMutate: () => ({ userId: userStore.user?.id, baseQuery: currentBaseQuery() }),
    onSuccess: async (saved, currencyCode, context) => {
      const isCurrentUser = () =>
        context?.userId !== undefined &&
        context.baseQuery !== undefined &&
        userStore.user?.id === context.userId &&
        currentBaseQuery() === context.baseQuery;

      // POST returns the committed default row, not an acknowledgement or a currency code.
      // Never publish an unexpected response or a late response for a previous session.
      if (
        !isCurrentUser() ||
        typeof saved?.id !== 'string' ||
        !saved.id ||
        saved.userId !== context?.userId ||
        saved.currencyCode !== currencyCode ||
        saved.isDefaultCurrency !== true ||
        typeof saved.liveRateUpdate !== 'boolean' ||
        !Number.isFinite(saved.exchangeRate)
      ) {
        return;
      }

      await queryClient.cancelQueries({ queryKey: baseKey, exact: true });
      if (!isCurrentUser()) return;

      // setQueryData publishes synchronously to the Pinia subscriber and fences any
      // queued persister revalidation of an older snapshot via dataUpdateCount.
      queryClient.setQueryData<UserCurrencyModel>(baseKey, saved);

      // Remove only superseded snapshots. Do not invalidate the base key here:
      // the POST already confirmed it. Refreshing linked currencies is best effort.
      await Promise.allSettled([
        removePersistedQuery({ queryKey: baseKey }),
        removePersistedQuery({ queryKey: linkedKey }),
      ]);
      if (isCurrentUser()) {
        // Do not cancel the initial linked-currencies load started during sign-in.
        void queryClient
          .invalidateQueries({ queryKey: linkedKey, exact: true }, { cancelRefetch: false })
          .catch(() => {});
      }
    },
  });
};

/**
 * Enqueues a base-currency change. The mutation resolves as soon as the job is
 * queued; the change runs in the background and the completion handler (which
 * owns cache invalidation, via a full reset + reload) is driven by
 * `use-base-currency-change-status`.
 */
export const useChangeBaseCurrency = () =>
  useMutation({
    mutationFn: (newCurrencyCode: string) => changeBaseCurrency(newCurrencyCode),
  });

/**
 * Query for fetching user's exchange rates.
 * Returns a map where key is the currency code (baseCode) for easy lookups.
 */
export const useExchangeRates = (queryOptions = {}) => {
  const queryClient = useQueryClient();

  const query = useQuery({
    queryFn: loadUserCurrenciesExchangeRates,
    queryKey: VUE_QUERY_CACHE_KEYS.exchangeRates,
    staleTime: Infinity,
    placeholderData: [] as UserExchangeRatesModel[],
    ...queryOptions,
  });

  const ratesMap = computed(() =>
    (query.data.value ?? []).reduce(
      (acc, rate) => {
        acc[rate.baseCode] = rate;
        return acc;
      },
      {} as Record<string, UserExchangeRatesModel>,
    ),
  );

  /**
   * Converts between two currencies via the shared base rate: A→B = A.rate / B.rate,
   * rounded to 2 decimals. Returns null while loading or a rate is missing — treat as
   * "unavailable", not zero.
   */
  const convert = ({ amount, from, to }: { amount: number; from: string; to: string }): number | null => {
    if (from === to) return amount;
    const fromRate = ratesMap.value[from]?.rate;
    const toRate = ratesMap.value[to]?.rate;
    if (!fromRate || !toRate) return null;
    const converted = (amount * fromRate) / toRate;
    if (!Number.isFinite(converted)) return null;
    return Math.round(converted * 100) / 100;
  };

  return {
    ...query,
    ratesMap,
    convert,
    invalidate: () => queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.exchangeRates }),
  };
};
