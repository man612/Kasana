import { resetSubscriptionLogo } from '@/api/subscriptions';
import { VUE_QUERY_CACHE_KEYS, VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import { buildSubscription } from '@/pages/planned/subscriptions/subscription-fixtures';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';

import { useInvalidateSubscriptionQueries, useResetSubscriptionLogo } from './subscriptions';

vi.mock('@/api/subscriptions', () => ({ resetSubscriptionLogo: vi.fn() }));

const details = [...VUE_QUERY_CACHE_KEYS.subscriptionDetails, 'synthetic-subscription'];
const list = [...VUE_QUERY_CACHE_KEYS.subscriptionsList, { isActive: true }];
const unfilteredList = VUE_QUERY_CACHE_KEYS.subscriptionsList;
const summary = [...VUE_QUERY_CACHE_KEYS.subscriptionsSummary, 'active'];
const transactions = [VUE_QUERY_GLOBAL_PREFIXES.transactionChange, 'synthetic-feed'];
const unrelated = ['synthetic-unrelated'];
const cleanup: Array<() => void> = [];

afterEach(() => {
  cleanup.splice(0).forEach((dispose) => dispose());
  vi.resetAllMocks();
});

function fixture(scope?: Parameters<typeof useInvalidateSubscriptionQueries>[0]) {
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false }, queries: { staleTime: Infinity } } });
  for (const key of [details, list, unfilteredList, summary, transactions, unrelated]) {
    client.setQueryData(key, ['synthetic-loaded-data']);
  }
  const calls = vi.spyOn(client, 'invalidateQueries');
  let invalidate!: ReturnType<typeof useInvalidateSubscriptionQueries>;
  let reset!: ReturnType<typeof useResetSubscriptionLogo>;
  const wrapper = mount(
    defineComponent({
      setup() {
        invalidate = useInvalidateSubscriptionQueries(scope);
        reset = useResetSubscriptionLogo();
        return () => null;
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient: client }]] } },
  );
  cleanup.push(() => {
    wrapper.unmount();
    client.clear();
  });
  return { client, calls, invalidate, reset };
}

const subscriptionKeys = [
  [{ queryKey: VUE_QUERY_CACHE_KEYS.subscriptionDetails }],
  [{ queryKey: VUE_QUERY_CACHE_KEYS.subscriptionsList }],
  [{ queryKey: VUE_QUERY_CACHE_KEYS.subscriptionsSummary }],
];

describe('subscription query invalidation', () => {
  it('refreshes all filtered and bare subscription prefixes without touching transactions', () => {
    const s = fixture();
    s.invalidate();
    expect(s.calls.mock.calls).toEqual(subscriptionKeys);
    for (const key of [details, list, unfilteredList, summary]) {
      expect(s.client.getQueryState(key)?.isInvalidated).toBe(true);
    }
    for (const key of [transactions, unrelated]) {
      expect(s.client.getQueryState(key)?.isInvalidated).toBe(false);
    }
  });

  it('refreshes the transaction prefix last when the existing caller includes payment activity', () => {
    const s = fixture('subscriptions-and-transactions');
    expect(s.invalidate()).toBeUndefined();
    expect(s.calls.mock.calls).toEqual([
      ...subscriptionKeys,
      [{ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] }],
    ]);
    for (const key of [details, list, unfilteredList, summary, transactions]) {
      expect(s.client.getQueryState(key)?.isInvalidated).toBe(true);
    }
    expect(s.client.getQueryState(unrelated)?.isInvalidated).toBe(false);
  });

  it('refreshes lists and summaries on detail delete without refetching the deleted detail or transaction views', () => {
    const s = fixture('lists-and-summary');
    expect(s.invalidate()).toBeUndefined();
    expect(s.calls.mock.calls).toEqual(subscriptionKeys.slice(1));
    for (const key of [list, unfilteredList, summary]) {
      expect(s.client.getQueryState(key)?.isInvalidated).toBe(true);
    }
    for (const key of [details, transactions, unrelated]) {
      expect(s.client.getQueryState(key)?.isInvalidated).toBe(false);
    }
  });

  it('only refreshes subscription data after the dedicated logo reset succeeds', async () => {
    const s = fixture();
    const id = 'synthetic-subscription';
    const pending = Promise.withResolvers<Awaited<ReturnType<typeof resetSubscriptionLogo>>>();
    vi.mocked(resetSubscriptionLogo).mockRejectedValueOnce(new Error('synthetic failure'));
    await expect(s.reset.mutateAsync({ id })).rejects.toThrow('synthetic failure');
    expect(s.calls).not.toHaveBeenCalled();

    vi.mocked(resetSubscriptionLogo).mockReturnValueOnce(pending.promise);
    const done = s.reset.mutateAsync({ id });
    await vi.waitFor(() => expect(resetSubscriptionLogo).toHaveBeenLastCalledWith({ id }));
    expect(s.calls).not.toHaveBeenCalled();
    pending.resolve(buildSubscription());
    await done;
    expect(s.calls.mock.calls).toEqual(subscriptionKeys);
    expect(s.client.getQueryState(transactions)?.isInvalidated).toBe(false);
  });
});
