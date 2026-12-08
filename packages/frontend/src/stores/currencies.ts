import { getAllCurrencies, loadUserBaseCurrency, loadUserCurrencies } from '@/api/currencies';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { invalidatePersistedQuery, queryClient } from '@/lib/query-client';
import { CurrencyModel, UserCurrencyModel } from '@bt/shared/types';
import { hashKey } from '@tanstack/vue-query';
import { defineStore } from 'pinia';
import { computed, onScopeDispose, ref } from 'vue';

export const useCurrenciesStore = defineStore('currencies', () => {
  const systemCurrencies = ref<CurrencyModel[]>([]);
  const currencies = ref<UserCurrencyModel[]>([]);
  const baseCurrency = ref<UserCurrencyModel | null>(null);
  const isBaseCurrencyExists = computed(() => Boolean(baseCurrency.value));

  const systemCurrenciesVerbose = computed<{
    linked: CurrencyModel[];
    unlinked: CurrencyModel[];
  }>(() =>
    systemCurrencies.value.reduce(
      (acc, curr) => {
        if (currencies.value.find((item) => item.currencyCode === curr.code)) {
          acc.linked.push(curr);
        } else {
          acc.unlinked.push(curr);
        }
        return acc;
      },
      { linked: [] as CurrencyModel[], unlinked: [] as CurrencyModel[] },
    ),
  );

  const currenciesMap = computed(() =>
    currencies.value.reduce(
      (acc, curr) => {
        acc[curr.currencyCode] = curr;
        return acc;
      },
      {} as Record<string, UserCurrencyModel>,
    ),
  );

  // Every currency picker reads `systemCurrencies`, so the user's own currencies lead it.
  // ponytail: linked-first, not usage-ranked; rank by transaction counts if the linked set grows long.
  const orderLinkedFirst = () => {
    const linkedCodes = new Set(currencies.value.map((item) => item.currencyCode));
    systemCurrencies.value = [...systemCurrencies.value].sort(
      (a, b) => Number(linkedCodes.has(b.code)) - Number(linkedCodes.has(a.code)),
    );
  };

  const includeBaseCurrency = ({ replace = false }: { replace?: boolean } = {}) => {
    const base = baseCurrency.value;
    if (!base) return;
    const index = currencies.value.findIndex(({ id }) => id === base.id);
    if (index === -1) currencies.value.push(base);
    else if (replace) currencies.value[index] = base;
  };

  const syncBaseCurrency = (result: UserCurrencyModel | null) => {
    baseCurrency.value = result;
    includeBaseCurrency({ replace: true });
    orderLinkedFirst();
  };

  const linkedHash = hashKey(VUE_QUERY_CACHE_KEYS.userCurrencies);
  const baseHash = hashKey(VUE_QUERY_CACHE_KEYS.baseCurrency);

  onScopeDispose(
    queryClient.getQueryCache().subscribe((event) => {
      if (event.type !== 'updated' || event.action.type !== 'success') return;
      if (event.query.queryHash === linkedHash) {
        currencies.value = [...(event.query.state.data as UserCurrencyModel[])];
        includeBaseCurrency();
        orderLinkedFirst();
      } else if (event.query.queryHash === baseHash) {
        syncBaseCurrency(event.query.state.data as UserCurrencyModel | null);
      }
    }),
  );

  // Both fetches run through the vue-query cache (staleTime Infinity) so they dedupe on
  // init and can be persisted/invalidated by key. `force` drops the cached entries first,
  // so post-mutation reloads pull fresh data instead of returning the cache.
  //
  // `fetchQuery`, not `ensureQueryData` – the latter short-circuits on present data
  // and would hand back the entry `force` just invalidated, making the flag inert.
  const loadCurrencies = async ({ force = false }: { force?: boolean } = {}) => {
    if (force) {
      await Promise.all([
        invalidatePersistedQuery({ queryKey: VUE_QUERY_CACHE_KEYS.userCurrencies }),
        invalidatePersistedQuery({ queryKey: VUE_QUERY_CACHE_KEYS.allCurrencies }),
      ]);
    }

    const [userCurrencies, systemOnes] = await Promise.all([
      queryClient.fetchQuery({
        queryKey: VUE_QUERY_CACHE_KEYS.userCurrencies,
        queryFn: loadUserCurrencies,
      }),
      queryClient.fetchQuery({
        queryKey: VUE_QUERY_CACHE_KEYS.allCurrencies,
        queryFn: getAllCurrencies,
        staleTime: Infinity,
      }),
    ]);

    currencies.value = [...userCurrencies];
    includeBaseCurrency();
    systemCurrencies.value = systemOnes;
    orderLinkedFirst();
  };

  const getCurrency = (currencyCode: string) =>
    currencies.value.find((currency) => currency.currencyCode === currencyCode);

  const loadBaseCurrency = async ({ force = false }: { force?: boolean } = {}) => {
    if (force) {
      await invalidatePersistedQuery({ queryKey: VUE_QUERY_CACHE_KEYS.baseCurrency });
    }

    await queryClient.fetchQuery({
      queryKey: VUE_QUERY_CACHE_KEYS.baseCurrency,
      queryFn: loadUserBaseCurrency,
      staleTime: Infinity,
    });

    // A newer cache write may have won while this await was resuming. On a cache
    // hit there is no success event, so synchronize from the current cache value.
    const result = queryClient.getQueryData<UserCurrencyModel | null>(VUE_QUERY_CACHE_KEYS.baseCurrency);
    if (result !== undefined) syncBaseCurrency(result);
  };

  return {
    currencies,
    baseCurrency,
    systemCurrencies,
    currenciesMap,
    systemCurrenciesVerbose,
    isBaseCurrencyExists,
    loadCurrencies,
    loadBaseCurrency,
    getCurrency,
  };
});
