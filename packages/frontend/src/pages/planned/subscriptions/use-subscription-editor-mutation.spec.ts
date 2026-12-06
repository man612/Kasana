import { updateSubscription } from '@/api/subscriptions';
import { ApiErrorResponseError } from '@/js/errors';
import { API_ERROR_CODES, type SubscriptionModel } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { buildSubscription } from './subscription-fixtures';
import { useSubscriptionEditorMutation } from './use-subscription-editor-mutation';

vi.mock('@/api/subscriptions', () => ({ updateSubscription: vi.fn() }));
const update = vi.mocked(updateSubscription);
const cleanup: Array<() => void> = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup() {
  const subscriptionId = ref('subscription-a');
  const open = ref(true);
  const formError = ref<string | null>(null);
  const invalidateSubscriptionQueries = vi.fn();
  const addSuccessNotification = vi.fn();
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  let state!: ReturnType<typeof useSubscriptionEditorMutation>;
  const wrapper = mount(
    defineComponent({
      setup() {
        const { t } = useI18n();
        state = useSubscriptionEditorMutation({
          subscriptionId,
          open,
          formError,
          invalidateSubscriptionQueries,
          addSuccessNotification,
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
  return { state, subscriptionId, open, formError, invalidateSubscriptionQueries, addSuccessNotification };
}

describe('subscription editor mutation lifecycle', () => {
  it('admits a single pending save, preserving the exact field slice and invalidating only on success', async () => {
    const s = setup();
    const pending = Promise.withResolvers<SubscriptionModel>();
    update.mockReturnValueOnce(pending.promise);
    const payload = { name: 'Rent', expectedAmount: 125000.25, expectedCurrencyCode: 'IDR' };
    s.state.mutate(payload);
    s.state.mutate({ name: 'Duplicate' });
    await vi.waitFor(() => expect(update).toHaveBeenCalledExactlyOnceWith({ id: 'subscription-a', payload }));
    expect(s.state.isPending.value).toBe(true);
    expect(s.invalidateSubscriptionQueries).not.toHaveBeenCalled();
    pending.resolve(buildSubscription());
    await vi.waitFor(() => expect(s.state.isPending.value).toBe(false));
    expect(s.open.value).toBe(false);
    expect(s.invalidateSubscriptionQueries).toHaveBeenCalledTimes(1);
    expect(s.addSuccessNotification).toHaveBeenCalledExactlyOnceWith('planned.subscriptions.updateSuccess');
  });

  it('captures the original subscription and payload before the logo reset, without closing a newer editor', async () => {
    const s = setup();
    const reset = Promise.withResolvers<void>();
    const beforeUpdate = vi.fn(() => reset.promise);
    update.mockResolvedValueOnce(buildSubscription());
    const payload = { name: 'Original', dueDate: '2026-12-31', maxOccurrences: 12 };
    s.state.mutate(payload, beforeUpdate);
    await vi.waitFor(() => expect(beforeUpdate).toHaveBeenCalledExactlyOnceWith('subscription-a'));
    expect(update).not.toHaveBeenCalled();
    s.open.value = false;
    s.subscriptionId.value = 'subscription-b';
    s.open.value = true;
    reset.resolve();
    await vi.waitFor(() => expect(s.state.isPending.value).toBe(false));
    expect(update).toHaveBeenCalledExactlyOnceWith({ id: 'subscription-a', payload });
    expect(s.invalidateSubscriptionQueries).toHaveBeenCalledTimes(1);
    expect(s.open.value).toBe(true);
  });

  it('does not update after a failed logo reset and supports retry', async () => {
    const s = setup();
    const beforeUpdate = vi.fn().mockRejectedValueOnce(new Error('reset failed')).mockResolvedValueOnce(undefined);
    const payload = { name: 'New name' };
    s.state.mutate(payload, beforeUpdate);
    await vi.waitFor(() => expect(s.state.isPending.value).toBe(false));
    expect(update).not.toHaveBeenCalled();
    expect(s.open.value).toBe(true);
    expect(s.formError.value).toBe('planned.subscriptions.updateError');
    update.mockResolvedValueOnce(buildSubscription());
    s.state.mutate(payload, beforeUpdate);
    await vi.waitFor(() => expect(s.open.value).toBe(false));
    expect(beforeUpdate).toHaveBeenCalledTimes(2);
    expect(update).toHaveBeenCalledExactlyOnceWith({ id: 'subscription-a', payload });
    expect(s.formError.value).toBeNull();
  });

  it('keeps the current draft open on API error and preserves its message', async () => {
    const s = setup();
    update.mockRejectedValueOnce(
      new ApiErrorResponseError('failed', { code: API_ERROR_CODES.forbidden, message: 'Denied' }),
    );
    s.state.mutate({ notes: null });
    await vi.waitFor(() => expect(s.state.isPending.value).toBe(false));
    expect(s.formError.value).toBe('Denied');
    expect(s.open.value).toBe(true);
    expect(s.invalidateSubscriptionQueries).not.toHaveBeenCalled();
  });

  it('does not write a stale error into a reopened editor even for the same ID', async () => {
    const s = setup();
    const pending = Promise.withResolvers<SubscriptionModel>();
    update.mockReturnValueOnce(pending.promise);
    s.state.mutate({ notes: 'old' });
    await vi.waitFor(() => expect(update).toHaveBeenCalledTimes(1));
    s.open.value = false;
    s.open.value = true;
    s.formError.value = 'new error';
    pending.reject(new Error('offline'));
    await vi.waitFor(() => expect(s.state.isPending.value).toBe(false));
    expect(s.formError.value).toBe('new error');
    expect(s.open.value).toBe(true);
  });
});
