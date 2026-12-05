import { linkTransactionsToSubscription, loadSuggestedMatches } from '@/api/subscriptions';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { useSubscriptionSuggestions } from './use-subscription-suggestions';

vi.mock('@/api/subscriptions', () => ({
  linkTransactionsToSubscription: vi.fn(),
  loadSuggestedMatches: vi.fn(),
}));

const cleanup: Array<() => void> = [];
beforeEach(() => {
  vi.resetAllMocks();
});
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup() {
  const subscriptionId = ref('subscription-1');
  const invalidateQueries = vi.fn();
  const addSuccessNotification = vi.fn();
  const addErrorNotification = vi.fn();
  let state: ReturnType<typeof useSubscriptionSuggestions> | undefined;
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
  return { subscriptionId, invalidateQueries, addSuccessNotification, addErrorNotification, state: state! };
}

describe('subscription suggestion dialog boundary', () => {
  it('opens only after a successful load and clears the previous selection', async () => {
    const { state, subscriptionId } = setup();
    subscriptionId.value = 'subscription-2';
    state.toggleSuggestionSelection({ transactionId: 'old' });
    vi.mocked(loadSuggestedMatches).mockResolvedValue([]);
    expect(state.isSuggestDialogOpen.value).toBe(false);
    await state.handleSuggestMatches();
    expect(loadSuggestedMatches).toHaveBeenCalledWith({ id: 'subscription-2' });
    expect(state.isSuggestDialogOpen.value).toBe(true);
    expect(state.suggestedMatches.value).toEqual([]);
    expect(state.selectedSuggestionIds.value.size).toBe(0);
  });

  it('ignores a second load while the first is pending', async () => {
    const { state } = setup();
    let resolve!: (value: Awaited<ReturnType<typeof loadSuggestedMatches>>) => void;
    vi.mocked(loadSuggestedMatches).mockReturnValue(
      new Promise((done) => {
        resolve = done;
      }),
    );
    const pending = state.handleSuggestMatches();
    await state.handleSuggestMatches();
    expect(loadSuggestedMatches).toHaveBeenCalledTimes(1);
    expect(state.isSuggestDialogOpen.value).toBe(false);
    resolve([]);
    await pending;
    expect(state.isSuggestDialogOpen.value).toBe(true);
  });

  it('notifies load failure and allows a retry without losing selection on failure', async () => {
    const { state, addErrorNotification } = setup();
    state.toggleSuggestionSelection({ transactionId: 'old' });
    vi.mocked(loadSuggestedMatches).mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce([]);
    await state.handleSuggestMatches();
    expect(addErrorNotification).toHaveBeenCalledWith('planned.subscriptions.suggestError');
    expect(state.isSuggestDialogOpen.value).toBe(false);
    expect([...state.selectedSuggestionIds.value]).toEqual(['old']);
    await state.handleSuggestMatches();
    expect(state.isSuggestDialogOpen.value).toBe(true);
    expect(state.selectedSuggestionIds.value.size).toBe(0);
  });

  it('toggles selection without mutating its previous set and does not link an empty selection', async () => {
    const { state } = setup();
    const previous = state.selectedSuggestionIds.value;
    state.toggleSuggestionSelection({ transactionId: 'a' });
    expect(previous.size).toBe(0);
    state.toggleSuggestionSelection({ transactionId: 'a' });
    await state.handleLinkSelected();
    expect(linkTransactionsToSubscription).not.toHaveBeenCalled();
  });

  it('links selected IDs and closes only after success, preserving retry on failure', async () => {
    const { state, invalidateQueries, addSuccessNotification, addErrorNotification } = setup();
    state.isSuggestDialogOpen.value = true;
    state.toggleSuggestionSelection({ transactionId: 'a' });
    state.toggleSuggestionSelection({ transactionId: 'b' });
    vi.mocked(linkTransactionsToSubscription)
      .mockRejectedValueOnce(new Error('network'))
      .mockResolvedValueOnce({ linked: 2 });
    await state.handleLinkSelected();
    expect(addErrorNotification).toHaveBeenCalledWith('planned.subscriptions.linkError');
    expect(state.isSuggestDialogOpen.value).toBe(true);
    expect(invalidateQueries).not.toHaveBeenCalled();
    await state.handleLinkSelected();
    expect(linkTransactionsToSubscription).toHaveBeenLastCalledWith({
      id: 'subscription-1',
      transactionIds: ['a', 'b'],
    });
    expect(invalidateQueries).toHaveBeenCalledTimes(1);
    expect(state.isSuggestDialogOpen.value).toBe(false);
    expect(addSuccessNotification).toHaveBeenCalledWith('planned.subscriptions.linkSuccess');
  });
});
