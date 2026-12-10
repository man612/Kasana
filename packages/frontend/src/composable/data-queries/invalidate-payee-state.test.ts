import { VUE_QUERY_CACHE_KEYS, VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import { QueryClient } from '@tanstack/vue-query';
import { describe, expect, it } from 'vitest';

import { invalidatePayeesScope } from './invalidate-payee-state';

describe('invalidatePayeesScope', () => {
  it('refreshes all four payee cache prefixes without touching transaction or other queries', () => {
    const queryClient = new QueryClient();
    const keys = [
      [...VUE_QUERY_CACHE_KEYS.payeesList, 'name'],
      [...VUE_QUERY_CACHE_KEYS.payeesLookup, 'search'],
      [...VUE_QUERY_CACHE_KEYS.payeesByAccount, 'account'],
      [...VUE_QUERY_CACHE_KEYS.payeeById, 'payee'],
    ];
    const transactionKey = [VUE_QUERY_GLOBAL_PREFIXES.transactionChange, 'other'];
    const unrelated = ['unrelated'];
    [...keys, transactionKey, unrelated].forEach((key) => queryClient.setQueryData(key, 'stale'));

    invalidatePayeesScope(queryClient);

    for (const key of keys) {
      expect(queryClient.getQueryState(key)?.isInvalidated).toBe(true);
    }
    expect(queryClient.getQueryState(transactionKey)?.isInvalidated).toBe(false);
    expect(queryClient.getQueryState(unrelated)?.isInvalidated).toBe(false);
  });
});
