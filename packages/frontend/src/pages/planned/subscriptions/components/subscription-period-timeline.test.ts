import type { SubscriptionDetail } from '@/api/subscriptions';
import {
  type RecordId,
  SUBSCRIPTION_PERIOD_STATUSES,
  SUBSCRIPTION_TYPES,
  type SubscriptionPeriodModel,
} from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { expect, it } from 'vitest';
import { ref } from 'vue';
import { createI18n } from 'vue-i18n';

import { buildSubscription } from '../subscription-fixtures';
import { useSubscriptionPeriodPresentation } from '../use-subscription-period-presentation';
import SubscriptionPeriodTimeline from './subscription-period-timeline.vue';

const id = (value: number) => `00000000-0000-0000-0000-${String(value).padStart(12, '0')}` as RecordId;
const date = new Date(2027, 1, 15, 12);
const makePeriod = ({
  value,
  status,
  dueDate,
  ...details
}: Partial<SubscriptionPeriodModel> & {
  value: number;
  status: SubscriptionPeriodModel['status'];
  dueDate: string;
}): SubscriptionPeriodModel => ({
  id: id(value),
  subscriptionId: id(1),
  status,
  dueDate,
  paidAt: null,
  transactionId: null,
  transactionAutoCreated: false,
  notes: null,
  createdAt: date,
  updatedAt: date,
  ...details,
});

const upcoming = makePeriod({ value: 11, dueDate: '2027-02-12', status: SUBSCRIPTION_PERIOD_STATUSES.upcoming });
const linked = makePeriod({
  value: 12,
  dueDate: '2027-01-12',
  status: SUBSCRIPTION_PERIOD_STATUSES.paid,
  transactionId: id(201),
  notes: 'Synthetic linked payment',
});
const trashed = makePeriod({
  value: 13,
  dueDate: '2027-01-10',
  status: SUBSCRIPTION_PERIOD_STATUSES.paid,
  transactionId: id(202),
  transactionInTrash: true,
  notes: 'Synthetic trashed payment',
});

const mountTimeline = ({ periods, inactive = false }: { periods: SubscriptionPeriodModel[]; inactive?: boolean }) => {
  const i18n = createI18n({
    legacy: false,
    locale: 'en-US',
    missingWarn: false,
    fallbackWarn: false,
    messages: {
      'en-US': {
        planned: {
          subscriptions: {
            periods: { dueOn: 'Due {date}', inDays: 'In {count} days' },
            progress: { paidOfTotal: '{paid}/{total} paid' },
          },
        },
      },
    },
  });
  const subscription = ref<SubscriptionDetail>({
    ...buildSubscription({
      type: SUBSCRIPTION_TYPES.installment,
      expectedAmount: 125.25,
      expectedCurrencyCode: 'IDR',
      dueDate: '2027-02-12',
      maxOccurrences: 4,
      isActive: !inactive,
    }),
    nextExpectedDate: '2027-02-12',
    tagIds: [],
    periods,
  });
  const clock = ref(date);
  const presentation = useSubscriptionPeriodPresentation({
    subscription,
    now: clock,
    t: i18n.global.t,
    formatAmountByCurrencyCode: (value, currency) => `${currency} ${value}`,
  });
  const readView = () => ({
    installmentProgress: presentation.installmentProgress.value,
    isInstallment: presentation.isInstallment.value,
    isCompleted: presentation.isCompleted.value,
    isScheduled: presentation.isScheduled.value,
    currentPeriodStatus: presentation.currentPeriodStatus.value,
    upcomingPeriod: presentation.upcomingPeriod.value,
    hasPeriods: presentation.periods.value.length > 0,
    periodGroups: presentation.periodGroups.value,
  });
  const wrapper = mount(SubscriptionPeriodTimeline, {
    props: {
      view: readView(),
      rules: presentation,
      isOpeningTransaction: false,
      isPeriodActionPending: false,
    },
    global: {
      plugins: [i18n],
      stubs: { DesktopOnlyTooltip: { props: ['content'], template: '<slot />' } },
    },
  });
  return { wrapper, clock, readView };
};

it('preserves overdue display vs stored action status, month order, exact period/transaction intents, and trash isolation', async () => {
  const { wrapper } = mountTimeline({ periods: [linked, trashed, upcoming] });
  try {
    const buttons = () => wrapper.findAll('button');
    const history = wrapper.findAll('[class~="rounded-lg"][class~="p-3"]');
    expect(history).toHaveLength(3);
    expect(history[0]!.text()).toContain('Due 2027-02-12');
    expect(history[0]!.text()).toContain('planned.subscriptions.periods.status.overdue');
    expect(history[1]!.text()).toContain('Due 2027-01-12');
    expect(history[2]!.text()).toContain('planned.subscriptions.periods.paymentInTrash');
    expect(history[2]!.text()).not.toContain('planned.subscriptions.periods.viewTransaction');
    expect(wrapper.text()).toContain('2/4 paid');
    expect(wrapper.find('[style*="width: 50%"]').exists()).toBe(true);
    expect(wrapper.emitted()).toEqual({});

    const [nextSkip, nextPay] = buttons();
    await nextSkip!.trigger('click');
    await nextPay!.trigger('click');
    expect(history[0]!.findAll('button')).toHaveLength(2);
    await history[0]!.findAll('button')[0]!.trigger('click');
    expect(wrapper.emitted('skip')).toEqual([[upcoming.id]]);
    expect(wrapper.emitted('pay')).toEqual([[upcoming.id], [upcoming.id]]);

    const [open, unlink, revert] = history[1]!.findAll('button');
    await open!.trigger('click');
    await unlink!.trigger('click');
    await revert!.trigger('click');
    expect(wrapper.emitted('open-transaction')).toEqual([[linked.transactionId]]);
    expect(wrapper.emitted('unlink')).toEqual([[linked.id]]);
    const renderedPeriod = wrapper.props('view').periodGroups[1]![1][0]!;
    expect(renderedPeriod.id).toBe(linked.id);
    expect(wrapper.emitted('revert')?.[0]?.[0]).toBe(renderedPeriod);

    await wrapper.setProps({ isPeriodActionPending: true, isOpeningTransaction: true });
    expect(buttons().every((button) => button.attributes('disabled') !== undefined)).toBe(true);
  } finally {
    wrapper.unmount();
  }
});

it('does not expose next-due actions on paused plans or history for detection-only subscriptions', () => {
  const { wrapper: paused } = mountTimeline({ periods: [upcoming], inactive: true });
  const { wrapper: detectionOnly } = mountTimeline({ periods: [] });
  try {
    expect(paused.text()).toContain('planned.subscriptions.periods.paymentHistory');
    expect(paused.text()).not.toContain('planned.subscriptions.periods.nextDue');
    expect(detectionOnly.text()).not.toContain('planned.subscriptions.periods.paymentHistory');
    expect(detectionOnly.findAll('button')).toHaveLength(0);
  } finally {
    paused.unmount();
    detectionOnly.unmount();
  }
});

it('refreshes the same mounted due row as the local day rolls over without changing its actions', async () => {
  const later = makePeriod({ value: 14, dueDate: '2027-02-16', status: SUBSCRIPTION_PERIOD_STATUSES.upcoming });
  const { wrapper, clock, readView } = mountTimeline({ periods: [later] });
  const history = () => wrapper.get('[class~="rounded-lg"][class~="p-3"]');
  try {
    const row = history().element;
    expect(wrapper.text()).toContain('In 1 days');
    expect(history().text()).toContain('planned.subscriptions.periods.status.upcoming');
    expect(history().findAll('button')).toHaveLength(2);
    expect(wrapper.emitted()).toEqual({});

    clock.value = new Date(2027, 1, 17, 12);
    await wrapper.setProps({ view: readView() });

    expect(history().element).toBe(row);
    expect(history().text()).toContain('planned.subscriptions.periods.status.overdue');
    expect(wrapper.text()).toContain('planned.subscriptions.periods.overdueBadge');
    expect(wrapper.text()).not.toContain('In 1 days');
    expect(later.status).toBe(SUBSCRIPTION_PERIOD_STATUSES.upcoming);
    expect(history().findAll('button')).toHaveLength(2);
    await history().findAll('button')[0]!.trigger('click');
    await history().findAll('button')[1]!.trigger('click');
    expect(wrapper.emitted('pay')).toEqual([[later.id]]);
    expect(wrapper.emitted('skip')).toEqual([[later.id]]);
  } finally {
    wrapper.unmount();
  }
});
