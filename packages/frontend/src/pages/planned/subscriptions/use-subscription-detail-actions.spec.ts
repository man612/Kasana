import { deleteSubscription, toggleSubscriptionActive, type SubscriptionDetail } from '@/api/subscriptions';
import { loadTransactionById } from '@/api/transactions';
import type { RecordId, SubscriptionModel, TransactionModel } from '@bt/shared/types';
import { buildSystemExpenseTransaction } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { buildSubscription } from './subscription-fixtures';
import { useSubscriptionDetailActions } from './use-subscription-detail-actions';

vi.mock('@/api/subscriptions', () => ({ deleteSubscription: vi.fn(), toggleSubscriptionActive: vi.fn() }));
vi.mock('@/api/transactions', () => ({ loadTransactionById: vi.fn() }));
const remove = vi.mocked(deleteSubscription);
const toggle = vi.mocked(toggleSubscriptionActive);
const load = vi.mocked(loadTransactionById);
const cleanup: Array<() => void> = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));
const detail = (id: string): SubscriptionDetail => ({
  ...buildSubscription({ id: id as RecordId }),
  periods: [],
  nextExpectedDate: null,
  tagIds: [],
});

function setup() {
  const subscriptionId = ref('subscription-a');
  const subscription = ref<SubscriptionDetail | undefined>(detail(subscriptionId.value));
  const invalidateQueries = vi.fn();
  const invalidateAfterDelete = vi.fn();
  const navigateAfterDelete = vi.fn();
  const openLinkedTransaction = vi.fn();
  const addSuccessNotification = vi.fn();
  const addErrorNotification = vi.fn();
  let state!: ReturnType<typeof useSubscriptionDetailActions>;
  const wrapper = mount(
    defineComponent({
      setup() {
        const { t } = useI18n();
        state = useSubscriptionDetailActions({
          subscriptionId,
          subscription,
          invalidateQueries,
          invalidateAfterDelete,
          navigateAfterDelete,
          openLinkedTransaction,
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
  const navigate = (id: string) => {
    subscriptionId.value = id;
    subscription.value = detail(id);
  };
  return {
    state,
    subscriptionId,
    subscription,
    navigate,
    invalidateQueries,
    invalidateAfterDelete,
    navigateAfterDelete,
    openLinkedTransaction,
    addSuccessNotification,
    addErrorNotification,
  };
}

describe('subscription detail page actions', () => {
  it('guards duplicate toggles and keeps the original API intent and invalidation', async () => {
    const s = setup();
    const pending = Promise.withResolvers<SubscriptionModel>();
    toggle.mockReturnValueOnce(pending.promise);
    const active = s.state.handleToggleActive();
    await s.state.handleToggleActive();
    expect(toggle).toHaveBeenCalledExactlyOnceWith({ id: 'subscription-a', isActive: false });
    expect(s.state.isToggling.value).toBe(true);
    expect(s.invalidateQueries).not.toHaveBeenCalled();
    pending.resolve(buildSubscription());
    await active;
    expect(s.invalidateQueries).toHaveBeenCalledTimes(1);
    expect(s.state.isToggling.value).toBe(false);
  });

  it('does not mutate a new route ID while the loaded model still belongs to the old route', async () => {
    const s = setup();
    s.subscriptionId.value = 'subscription-b';
    await s.state.handleToggleActive();
    await s.state.handleDelete();
    await s.state.openTransaction({ transactionId: 'old' });
    expect(toggle).not.toHaveBeenCalled();
    expect(remove).not.toHaveBeenCalled();
    expect(load).not.toHaveBeenCalled();
  });

  it('invalidates a completed delete without redirecting away from a newer subscription', async () => {
    const s = setup();
    const pending = Promise.withResolvers<Awaited<ReturnType<typeof deleteSubscription>>>();
    remove.mockReturnValueOnce(pending.promise);
    s.state.isDeleteDialogOpen.value = true;
    const active = s.state.handleDelete();
    await s.state.handleDelete();
    expect(remove).toHaveBeenCalledExactlyOnceWith({ id: 'subscription-a' });
    s.navigate('subscription-b');
    s.state.isDeleteDialogOpen.value = true;
    pending.resolve(undefined);
    await active;
    expect(s.invalidateAfterDelete).toHaveBeenCalledTimes(1);
    expect(s.navigateAfterDelete).not.toHaveBeenCalled();
    expect(s.state.isDeleteDialogOpen.value).toBe(true);
  });

  it('notifies delete failure, closes the current confirmation and allows a retry', async () => {
    const s = setup();
    remove.mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce(undefined);
    s.state.isDeleteDialogOpen.value = true;
    await s.state.handleDelete();
    expect(s.addErrorNotification).toHaveBeenCalledExactlyOnceWith('planned.subscriptions.deleteError');
    expect(s.state.isDeleteDialogOpen.value).toBe(false);
    expect(s.navigateAfterDelete).not.toHaveBeenCalled();
    await s.state.handleDelete();
    expect(s.invalidateAfterDelete).toHaveBeenCalledTimes(1);
    expect(s.navigateAfterDelete).toHaveBeenCalledTimes(1);
  });

  it('does not open a transaction loaded for the previous subscription or release the next request guard', async () => {
    const s = setup();
    const previous = Promise.withResolvers<TransactionModel | null>();
    const next = Promise.withResolvers<TransactionModel | null>();
    load.mockReturnValueOnce(previous.promise).mockReturnValueOnce(next.promise);
    const a = s.state.openTransaction({ transactionId: 'old' });
    s.navigate('subscription-b');
    const b = s.state.openTransaction({ transactionId: 'new' });
    previous.resolve(buildSystemExpenseTransaction());
    await a;
    expect(s.openLinkedTransaction).not.toHaveBeenCalled();
    expect(s.state.isOpeningTransaction.value).toBe(true);
    const tx = buildSystemExpenseTransaction({ amount: 12345.25 });
    next.resolve(tx);
    await b;
    expect(s.openLinkedTransaction).toHaveBeenCalledExactlyOnceWith(tx);
    expect(s.state.isOpeningTransaction.value).toBe(false);
  });
});
