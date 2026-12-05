import { revertSubscriptionPeriod, skipSubscriptionPeriod, unlinkSubscriptionPeriodTransaction } from '@/api/subscriptions';
import { ApiErrorResponseError } from '@/js/errors';
import { API_ERROR_CODES, SUBSCRIPTION_PERIOD_STATUSES, type RecordId, type SubscriptionPeriodModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { useSubscriptionPeriodActions } from './use-subscription-period-actions';

vi.mock('@/api/subscriptions', () => ({
  revertSubscriptionPeriod: vi.fn(),
  skipSubscriptionPeriod: vi.fn(),
  unlinkSubscriptionPeriodTransaction: vi.fn(),
}));

const params = { id: 'subscription-1', periodId: 'period-1' };
const now = new Date('2026-12-01T00:00:00Z');
const period: SubscriptionPeriodModel = {
  id: params.periodId as RecordId,
  subscriptionId: params.id as RecordId,
  dueDate: '2026-12-01',
  status: SUBSCRIPTION_PERIOD_STATUSES.paid,
  paidAt: now,
  transactionId: null,
  transactionAutoCreated: false,
  notes: null,
  createdAt: now,
  updatedAt: now,
};
const cleanup: Array<() => void> = [];

beforeEach(() => {
  vi.resetAllMocks();
});
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup() {
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  const isMarkingPaid = ref(false);
  const invalidateQueries = vi.fn();
  const addSuccessNotification = vi.fn();
  const addErrorNotification = vi.fn();
  let state: ReturnType<typeof useSubscriptionPeriodActions> | undefined;
  const wrapper = mount(
    defineComponent({
      setup() {
        const { t } = useI18n();
        state = useSubscriptionPeriodActions({
          isMarkingPaid,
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
          [VueQueryPlugin, { queryClient }],
          createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: { en: {} } }),
        ],
      },
    },
  );
  cleanup.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  return { state: state!, isMarkingPaid, invalidateQueries, addSuccessNotification, addErrorNotification };
}

const cases = [
  ['skipMutation', skipSubscriptionPeriod, 'periodSkipped', 'skipFailed'],
  ['unlinkPeriodMutation', unlinkSubscriptionPeriodTransaction, 'transactionUnlinked', 'unlinkFailed'],
  ['revertMutation', revertSubscriptionPeriod, 'periodReverted', 'revertFailed'],
] as const;

describe('subscription period action boundary', () => {
  it.each(cases)('keeps %s pending and invalidates only after success', async (action, api, successKey) => {
    const { state, invalidateQueries, addSuccessNotification, addErrorNotification } = setup();
    state.revertTarget.value = period;
    const pending = Promise.withResolvers<SubscriptionPeriodModel>();
    vi.mocked(api).mockReturnValueOnce(pending.promise);
    state[action](params);
    try {
      await vi.waitFor(() => {
        expect(api).toHaveBeenCalledTimes(1);
        expect(vi.mocked(api).mock.calls[0]?.[0]).toEqual(params);
        expect(state.isPeriodActionPending.value).toBe(true);
      });
      expect(invalidateQueries).not.toHaveBeenCalled();
      expect(addSuccessNotification).not.toHaveBeenCalled();
    } finally {
      pending.resolve(period);
      await vi.waitFor(() => expect(state.isPeriodActionPending.value).toBe(false));
    }
    expect(invalidateQueries).toHaveBeenCalledTimes(1);
    expect(addSuccessNotification).toHaveBeenCalledExactlyOnceWith(
      `planned.subscriptions.periods.notifications.${successKey}`,
    );
    expect(addErrorNotification).not.toHaveBeenCalled();
    expect(state.revertTarget.value).toEqual(action === 'revertMutation' ? null : period);
  });

  it.each(cases)('reports API failure for %s and preserves confirmation state', async (action, api) => {
    const { state, invalidateQueries, addSuccessNotification, addErrorNotification } = setup();
    state.revertTarget.value = period;
    vi.mocked(api).mockRejectedValueOnce(
      new ApiErrorResponseError('request failed', { code: API_ERROR_CODES.forbidden, message: 'Denied' }),
    );
    state[action](params);
    await vi.waitFor(() => expect(addErrorNotification).toHaveBeenCalledExactlyOnceWith('Denied'));
    await vi.waitFor(() => expect(state.isPeriodActionPending.value).toBe(false));
    expect(invalidateQueries).not.toHaveBeenCalled();
    expect(addSuccessNotification).not.toHaveBeenCalled();
    expect(state.revertTarget.value).toEqual(period);
  });

  it.each(cases)('uses the localized fallback for %s on network failure', async (action, api, _successKey, failureKey) => {
    const { state, addErrorNotification } = setup();
    vi.mocked(api).mockRejectedValueOnce(new Error('offline'));
    state[action](params);
    await vi.waitFor(() =>
      expect(addErrorNotification).toHaveBeenCalledExactlyOnceWith(
        `planned.subscriptions.periods.notifications.${failureKey}`,
      ),
    );
    await vi.waitFor(() => expect(state.isPeriodActionPending.value).toBe(false));
  });

  it('combines the mark-paid pending state and distinguishes revert consequences', () => {
    const { state, isMarkingPaid } = setup();
    expect(state.isPeriodActionPending.value).toBe(false);
    isMarkingPaid.value = true;
    expect(state.isPeriodActionPending.value).toBe(true);
    isMarkingPaid.value = false;
    expect(state.isPeriodActionPending.value).toBe(false);
    expect(state.revertDescriptionKey.value).toBe('planned.subscriptions.periods.dialogs.revertDescription');
    state.revertTarget.value = { ...period, transactionId: 'tx-1' as RecordId };
    expect(state.revertDescriptionKey.value).toBe('planned.subscriptions.periods.dialogs.revertDescriptionUnlinksTransaction');
    state.revertTarget.value = { ...state.revertTarget.value, transactionAutoCreated: true };
    expect(state.revertDescriptionKey.value).toBe('planned.subscriptions.periods.dialogs.revertDescriptionDeletesTransaction');
  });
});
