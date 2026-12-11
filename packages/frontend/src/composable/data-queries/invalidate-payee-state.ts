import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import type { QueryClient } from '@tanstack/vue-query';

export const invalidatePayeesScope = (queryClient: QueryClient) => {
  queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.payeesList });
  queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.payeesLookup });
  queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.payeesByAccount });
  queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.payeeById });
};
