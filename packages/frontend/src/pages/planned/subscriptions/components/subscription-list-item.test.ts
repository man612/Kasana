// @vitest-environment jsdom
import { SUBSCRIPTION_PERIOD_STATUSES } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { createI18n } from 'vue-i18n';

import { groupSubscriptions } from '../group-subscriptions';
import { getSubscriptionDueStatus } from '../subscription-due-status';
import { buildSubscription } from '../subscription-fixtures';
import { SUBSCRIPTION_SORT_KEYS } from '../utils';
import SubscriptionListItem from './subscription-list-item.vue';

vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatAmountByCurrencyCode: (amount: number, currency: string) => `${currency} ${amount}`,
  }),
}));

it('keeps overdue precedence, invalid chip omission and different due-soon ranges in each surface', async () => {
  const now = new Date(2026, 5, 15, 23, 55);
  const subscription = buildSubscription({
    nextDueDate: '2026-06-19',
    currentPeriod: { id: 'synthetic-period', dueDate: '2026-06-19', status: SUBSCRIPTION_PERIOD_STATUSES.upcoming },
  });
  const wrapper = mount(SubscriptionListItem, {
    props: { now, subscription, isMarkingPaid: false },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          messages: {
            en: { planned: { subscriptions: { periods: { overdueBadge: 'Overdue', inDays: 'In {count} days' } } } },
          },
        }),
      ],
      stubs: { BrandLogo: true, DesktopOnlyTooltip: { template: '<slot />' } },
    },
  });
  try {
    const chip = () => wrapper.find('span.justify-self-end.rounded-full');
    const listGroup = () =>
      groupSubscriptions({
        subscriptions: [wrapper.props('subscription')],
        sortBy: SUBSCRIPTION_SORT_KEYS.dueDate,
        now,
      })[0]?.key;
    expect(chip().text()).toBe('In 4 days');
    expect(listGroup()).toBe('dueSoon');
    expect(getSubscriptionDueStatus({ subscription, now })).toBeNull();

    const stored = {
      ...subscription,
      currentPeriod: { ...subscription.currentPeriod!, status: SUBSCRIPTION_PERIOD_STATUSES.overdue },
    };
    await wrapper.setProps({ subscription: stored });
    expect(chip().text()).toBe('Overdue');
    expect(listGroup()).toBe('overdue');

    const malformed = { ...stored, nextDueDate: 'not-a-date' };
    await wrapper.setProps({ subscription: malformed });
    expect(chip().exists()).toBe(false);
    expect(listGroup()).toBe('overdue');
    expect(getSubscriptionDueStatus({ subscription: malformed, now })).toBe('overdue');

    const omitted = { ...stored, nextDueDate: null };
    await wrapper.setProps({ subscription: omitted });
    expect(chip().exists()).toBe(false);
    expect(listGroup()).toBe('noSchedule');
    expect(getSubscriptionDueStatus({ subscription: omitted, now })).toBeNull();
    expect(wrapper.emitted()).toEqual({});
  } finally {
    wrapper.unmount();
  }
});
