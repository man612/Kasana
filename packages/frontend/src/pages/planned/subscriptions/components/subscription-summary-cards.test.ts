// @vitest-environment jsdom
import { SUBSCRIPTION_FREQUENCIES, TRANSACTION_TYPES, type RecordId } from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { expect, it } from 'vitest';
import { createI18n } from 'vue-i18n';

import { AUTOMATION_MODES } from '../automation-editor-state';
import { buildSubscription } from '../subscription-fixtures';
import SubscriptionSummaryCards from './subscription-summary-cards.vue';

const i18n = createI18n({
  legacy: false,
  locale: 'en',
  missingWarn: false,
  fallbackWarn: false,
  messages: { en: { planned: { subscriptions: { editors: { organize: { tagsMore: '+{count} more' } } } } } },
});

it('renders four read-only slices and relays the exact native editor trigger', async () => {
  const view = mount(SubscriptionSummaryCards, {
    props: {
      subscription: {
        ...buildSubscription({
          transactionType: TRANSACTION_TYPES.income,
          frequency: SUBSCRIPTION_FREQUENCIES.monthly,
        }),
        expectedCurrencyCode: 'IDR',
        endDate: '2027-02-16',
        nextExpectedDate: '2027-01-16',
        tagIds: [],
        account: { id: 'fake-account', name: 'Synthetic account', currencyCode: 'IDR' },
      },
      kindLabelKey: 'planned.subscriptions.typeSubscription',
      formattedAmount: '+Rp125.000',
      currencyFlagFailed: false,
      remindersSummary: 'Day before',
      automationMode: AUTOMATION_MODES.record,
      automationModeLabelKey: 'planned.subscriptions.editors.automation.modeRecordLabel',
      resolvedPayee: null,
      hasResolvedTags: true,
      visibleTags: [
        { id: '00000000-0000-0000-0000-000000000002' as RecordId, name: 'Synthetic tag', color: '#123456' },
      ],
      hiddenTagsCount: 3,
    },
    global: { plugins: [i18n] },
  });

  const cards = Array.from((view.element as HTMLElement).firstElementChild!.children);
  expect(cards).toHaveLength(4);
  expect(cards[0]!.textContent).toContain('+Rp125.000');
  expect(cards[1]!.textContent).toContain('Jan 16, 2027');
  expect(cards[1]!.textContent).toContain('Feb 16, 2027');
  expect(cards[1]!.textContent).toContain('Day before');
  expect(cards[2]!.textContent).toContain('Synthetic account (IDR)');
  expect(cards[3]!.textContent).toContain('Synthetic tag');
  expect(cards[3]!.textContent).toContain('+3 more');

  const buttons = view.findAll('button');
  expect(buttons.map((b) => b.attributes('aria-label'))).toEqual(
    ['basics', 'schedule', 'automation', 'organize'].map((section) => `planned.subscriptions.editors.${section}.edit`),
  );
  expect(buttons.every((b) => b.attributes('aria-haspopup') === 'dialog')).toBe(true);
  expect(view.emitted()).toEqual({});
  for (const button of buttons) await button.trigger('click');
  expect(view.emitted('edit')).toEqual(
    buttons.map((b, index) => [['basics', 'schedule', 'automation', 'organize'][index], b.element]),
  );

  await view.get('img[alt="IDR"]').trigger('error');
  expect(view.emitted('currency-flag-error')).toHaveLength(1);
  // The page, not this component, owns the failed-image state and its reset.
  expect(view.find('img[alt="IDR"]').exists()).toBe(true);
  await view.setProps({ currencyFlagFailed: true });
  expect(view.find('img[alt="IDR"]').exists()).toBe(false);
  expect(cards[0]!.textContent).toContain('IDR');
  view.unmount();
});
