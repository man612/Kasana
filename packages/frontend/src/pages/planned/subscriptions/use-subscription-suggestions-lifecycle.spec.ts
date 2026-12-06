import { linkTransactionsToSubscription, loadSuggestedMatches } from '@/api/subscriptions';
import type { TransactionModel } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { useSubscriptionSuggestions } from './use-subscription-suggestions';

vi.mock('@/api/subscriptions', () => ({ linkTransactionsToSubscription: vi.fn(), loadSuggestedMatches: vi.fn() }));
const load = vi.mocked(loadSuggestedMatches);
const link = vi.mocked(linkTransactionsToSubscription);
const cleanup: Array<() => void> = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup() {
  const subscriptionId = ref('subscription-a');
  const invalidateQueries = vi.fn();
  const addSuccessNotification = vi.fn();
  const addErrorNotification = vi.fn();
  let state!: ReturnType<typeof useSubscriptionSuggestions>;
  const wrapper = mount(
    defineComponent({
      setup() {
        const { t } = useI18n();
        state = useSubscriptionSuggestions({
          subscriptionId,
          invalidateQueries,
          addSuccessNotification,
          addErrorNotification,
          t,
        });
        return () => null;
      },
    }),
    {
      global: {
        plugins: [
          createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: { en: {} } }),
        ],
      },
    },
  );
  cleanup.push(() => wrapper.unmount());
  return { subscriptionId, state, invalidateQueries, addSuccessNotification, addErrorNotification };
}

describe('subscription suggestion request lifecycle', () => {
  it('rejects an old load after a route change and leaves the new load guard intact', async () => {
    const s = setup();
    const first = Promise.withResolvers<TransactionModel[]>();
    const second = Promise.withResolvers<TransactionModel[]>();
    load.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
    const a = s.state.handleSuggestMatches();
    s.subscriptionId.value = 'subscription-b';
    const b = s.state.handleSuggestMatches();
    first.resolve([]);
    await a;
    expect(s.state.isSuggestDialogOpen.value).toBe(false);
    await s.state.handleSuggestMatches();
    expect(load.mock.calls.map(([args]) => args.id)).toEqual(['subscription-a', 'subscription-b']);
    second.resolve([]);
    await b;
    expect(s.state.isSuggestDialogOpen.value).toBe(true);
  });

  it('blocks duplicate link submissions while preserving selected-ID order', async () => {
    const s = setup();
    s.state.isSuggestDialogOpen.value = true;
    s.state.toggleSuggestionSelection({ transactionId: 'second' });
    s.state.toggleSuggestionSelection({ transactionId: 'first' });
    const pending = Promise.withResolvers<{ linked: number }>();
    link.mockReturnValueOnce(pending.promise);
    const active = s.state.handleLinkSelected();
    await s.state.handleLinkSelected();
    expect(s.state.isLinking.value).toBe(true);
    expect(link).toHaveBeenCalledExactlyOnceWith({ id: 'subscription-a', transactionIds: ['second', 'first'] });
    pending.resolve({ linked: 2 });
    await active;
    expect(s.state.isLinking.value).toBe(false);
    expect(s.state.isSuggestDialogOpen.value).toBe(false);
    expect(s.invalidateQueries).toHaveBeenCalledTimes(1);
  });

  it('invalidates a completed old link without closing or clearing the next subscription dialog', async () => {
    const s = setup();
    s.state.isSuggestDialogOpen.value = true;
    s.state.toggleSuggestionSelection({ transactionId: 'old' });
    const pending = Promise.withResolvers<{ linked: number }>();
    link.mockReturnValueOnce(pending.promise);
    const active = s.state.handleLinkSelected();
    s.subscriptionId.value = 'subscription-b';
    expect(s.state.selectedSuggestionIds.value.size).toBe(0);
    load.mockResolvedValueOnce([]);
    await s.state.handleSuggestMatches();
    s.state.toggleSuggestionSelection({ transactionId: 'new' });
    pending.resolve({ linked: 1 });
    await active;
    expect(s.invalidateQueries).toHaveBeenCalledTimes(1);
    expect(s.state.isSuggestDialogOpen.value).toBe(true);
    expect([...s.state.selectedSuggestionIds.value]).toEqual(['new']);
    expect(s.addSuccessNotification).not.toHaveBeenCalled();
  });

  it('suppresses an old load failure even when navigation returns to the same ID', async () => {
    const s = setup();
    const pending = Promise.withResolvers<TransactionModel[]>();
    load.mockReturnValueOnce(pending.promise);
    const active = s.state.handleSuggestMatches();
    s.subscriptionId.value = 'subscription-b';
    s.subscriptionId.value = 'subscription-a';
    pending.reject(new Error('offline'));
    await active;
    expect(s.addErrorNotification).not.toHaveBeenCalled();
    expect(s.state.isSuggestDialogOpen.value).toBe(false);
  });
});
