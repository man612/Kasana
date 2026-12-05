import type { SubscriptionDetail } from '@/api/subscriptions';
import {
  SUBSCRIPTION_PERIOD_STATUSES as STATUS,
  SUBSCRIPTION_TYPES,
  type RecordId,
  type SubscriptionPeriodModel,
} from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, describe, expect, it } from 'vitest';
import { defineComponent, ref } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { buildSubscription } from './subscription-fixtures';
import { useSubscriptionPeriodPresentation } from './use-subscription-period-presentation';

const now = new Date(2025, 5, 15, 13, 30);
const period = (id: string, dueDate: string, status: SubscriptionPeriodModel['status']): SubscriptionPeriodModel => ({
  id: id as RecordId,
  subscriptionId: 'sub-1' as RecordId,
  dueDate,
  status,
  paidAt: status === STATUS.paid ? now : null,
  transactionId: null,
  transactionAutoCreated: false,
  notes: null,
  createdAt: now,
  updatedAt: now,
});
const detail = (overrides: Partial<SubscriptionDetail> = {}): SubscriptionDetail => ({
  ...buildSubscription(),
  periods: [],
  nextExpectedDate: null,
  tagIds: [],
  ...overrides,
});
const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup(initial: SubscriptionDetail | undefined) {
  const subscription = ref(initial);
  const clock = ref(now);
  let state: ReturnType<typeof useSubscriptionPeriodPresentation> | undefined;
  const wrapper = mount(
    defineComponent({
      setup() {
        const { t } = useI18n();
        state = useSubscriptionPeriodPresentation({
          subscription,
          now: clock,
          t,
          formatAmountByCurrencyCode: (amount, code) => code + ' ' + amount,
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
  return { subscription, clock, state: state! };
}

describe('subscription period presentation', () => {
  it('keeps missing and detection-only schedules distinct from installments', () => {
    const { subscription, state } = setup(undefined);
    expect(state.isScheduled.value).toBe(false);
    expect(state.installmentProgress.value).toBeNull();
    expect(state.upcomingPeriod.value).toBeNull();
    subscription.value = detail();
    expect(state.isScheduled.value).toBe(false);
    expect(state.isInstallment.value).toBe(false);
    expect(state.periodGroups.value).toEqual([]);
  });

  it('calculates capped installment progress and preserves skipped/paid distinction', () => {
    const periods = [
      period('p1', '2025-04-01', STATUS.paid),
      period('p2', '2025-05-01', STATUS.skipped),
      period('p3', '2025-06-01', STATUS.upcoming),
    ];
    const { subscription, state } = setup(
      detail({
        type: SUBSCRIPTION_TYPES.installment,
        maxOccurrences: 4,
        expectedAmount: 100,
        expectedCurrencyCode: 'IDR',
        periods,
      }),
    );
    expect(state.isScheduled.value).toBe(true);
    expect(state.isInstallment.value).toBe(true);
    expect(state.installmentProgress.value).toEqual({
      total: 4,
      paid: 1,
      remaining: 3,
      percent: 25,
      remainingTotal: 'IDR 300',
    });
    subscription.value = detail({ ...subscription.value, isActive: false, completedAt: now });
    expect(state.isCompleted.value).toBe(true);
    expect(state.installmentProgress.value?.percent).toBe(100);
    expect(state.installmentProgress.value?.paid).toBe(1);
    expect(state.upcomingPeriod.value).toBeNull();
  });

  it('updates overdue presentation when the shared clock changes', () => {
    const next = period('p1', '2025-06-16', STATUS.upcoming);
    const { state, clock, subscription } = setup(detail({ periods: [next] }));
    expect(state.upcomingPeriod.value?.id).toBe(next.id);
    expect(state.currentPeriodStatus.value).toBe(STATUS.upcoming);
    clock.value = new Date(2025, 5, 17);
    expect(state.currentPeriodStatus.value).toBe(STATUS.overdue);
    expect(next.status).toBe(STATUS.upcoming);
    subscription.value = detail({ periods: [next], endDate: '2025-06-15' });
    expect(state.upcomingPeriod.value).toBeNull();
  });

  it('groups newest month first, retaining original order within a month', () => {
    const { state } = setup(
      detail({
        periods: [
          period('a', '2025-05-01', STATUS.paid),
          period('b', '2025-06-01', STATUS.paid),
          period('c', '2025-06-15', STATUS.upcoming),
        ],
      }),
    );
    expect(state.periodGroups.value.map(([month, rows]) => [month, rows.map((p) => p.id)])).toEqual([
      ['2025-06', ['b', 'c']],
      ['2025-05', ['a']],
    ]);
    expect(state.isStatusActionable({ status: STATUS.overdue })).toBe(true);
    expect(state.isStatusActionable({ status: STATUS.paid })).toBe(false);
    expect(state.isStatusRevertable({ status: STATUS.skipped })).toBe(true);
    expect(state.isStatusRevertable({ status: STATUS.upcoming })).toBe(false);
  });
});
