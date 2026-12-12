// @vitest-environment jsdom
import type { SubscriptionListItem } from '@/api/subscriptions';
import commonEn from '@/i18n/locales/chunks/en/common.json';
import recordsEn from '@/i18n/locales/chunks/en/pages/transactions.json';
import { formatUIAmount, toLocalCurrencyNumber } from '@/js/helpers';
import {
  ACCOUNT_TYPES,
  type RecordId,
  SUBSCRIPTION_FREQUENCIES,
  SUBSCRIPTION_TYPES,
  TRANSACTION_TYPES,
  type TransactionModel,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { buildSystemExpenseTransaction, buildSystemIncomeTransaction } from '@tests/mocks';
import { flushPromises, mount } from '@vue/test-utils';
import { defineComponent, h, nextTick, ref, shallowRef } from 'vue';
import { createI18n } from 'vue-i18n';

import UpcomingSection from './upcoming-section.vue';

const spies = vi.hoisted(() => ({
  editApi: vi.fn(),
  deleteCommit: vi.fn(),
  retry: vi.fn(),
  markPaid: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));
const plans = shallowRef<TransactionModel[]>([]);
const subscriptions = shallowRef<SubscriptionListItem[]>([]);
const plansError = ref(false);
const no = ref(false);
const categoryId = 'synthetic-category' as RecordId;
const id = (label: string) => `synthetic-${label}` as RecordId;

vi.mock('@/api/transactions', async (original) => ({
  ...(await original<typeof import('@/api/transactions')>()),
  editTransaction: spies.editApi,
}));
vi.mock('@/composable/data-queries/planned-transactions', () => ({
  PENDING_PLANNED_LIMIT: 20,
  usePendingPlannedTransactions: () => ({
    plans,
    isPending: no,
    isError: plansError,
    refetch: spies.retry,
  }),
}));
vi.mock('@/composable/data-queries/subscriptions', () => ({
  useSubscriptionsList: () => ({ data: subscriptions, isLoading: no }),
}));
vi.mock('@/components/dialogs/manage-transaction/composables/use-delete-transaction', () => ({
  useDeleteTransaction: () => ({ mutate: spies.deleteCommit, isPending: no }),
}));
vi.mock('@/components/notification-center', async (original) => ({
  ...(await original<typeof import('@/components/notification-center')>()),
  useNotificationCenter: () => ({ addSuccessNotification: spies.success, addErrorNotification: spies.error }),
}));
vi.mock('@/stores/categories/categories', async () => {
  const { defineStore } = await import('pinia');
  return {
    useCategoriesStore: defineStore('synthetic-upcoming-categories', () => ({
      categoriesMap: ref({ [categoryId]: { name: 'Synthetic category' } }),
    })),
  };
});

it('preserves pending plan rows, controlled native intents, and controller-owned mutation', async () => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-10-16T05:00:00.000Z'));
  const incomingUse = buildSystemIncomeTransaction({
    id: id('income'),
    note: '  Synthetic income  ',
    amount: 17000,
    currencyCode: 'IDR',
    isPlanned: true,
    time: new Date('2026-10-04T12:00:00.000Z'),
  });
  const futureDate = new Date('2026-10-18T05:00:00.000Z');
  const outgoingUse = buildSystemExpenseTransaction({
    id: id('expense'),
    note: '  ',
    categoryId,
    amount: 21.25,
    currencyCode: 'USD',
    time: futureDate,
    isPlanned: true,
  });
  const accountWithoutConfirm = buildSystemExpenseTransaction({
    id: id('other-type'),
    note: 'Synthetic limited display',
    currencyCode: 'IDR',
    time: futureDate,
    accountType: ACCOUNT_TYPES.lunchflow,
    isPlanned: true,
  });

  subscriptions.value = [];
  plans.value = [incomingUse, outgoingUse, accountWithoutConfirm];
  const pending = Promise.withResolvers<void>();
  spies.editApi.mockReturnValue(pending.promise);
  const { createPinia } = await import('pinia');
  const queryClient = new QueryClient();
  const view = mount(UpcomingSection, {
    attachTo: document.body,
    global: {
      plugins: [
        createPinia(),
        [VueQueryPlugin, { queryClient }],
        createI18n({ legacy: false, locale: 'en', messages: { en: { ...commonEn, ...recordsEn } } }),
      ],
      stubs: {
        CategoryCircle: true,
        SubscriptionMarkPaidDialog: true,
        TransactionDetailsModal: {
          props: ['transaction', 'open'],
          template: '<div data-test-editor :data-transaction-id="transaction?.id" :data-open="open" />',
        },
        ResponsiveAlertDialog: {
          props: ['open'],
          emits: ['confirm'],
          template: '<div data-test-confirm-delete :data-open="open" />',
        },
        DesktopOnlyTooltip: {
          props: ['content'],
          template: '<span :data-test-tooltip="content"><slot /></span>',
        },
      },
    },
  });

  const row = (copy: string) =>
    view
      .findAll('div')
      .find((entry) => entry.classes().join(' ') === 'flex min-w-0 items-center gap-3' && entry.text().includes(copy))!;
  const confirm = () => view.findAll<HTMLButtonElement>('button[aria-label="Confirm"]');
  try {
    expect(row('Synthetic income').text()).toContain('Unconfirmed');
    expect(row('Synthetic income').text()).toContain('4 Oct');
    expect(row('Synthetic income').get('[data-test-tooltip^="Expected 12 days"]').attributes('data-test-tooltip')).toBe(
      'Expected 12 days ago, no matching bank transaction',
    );
    expect(row('Synthetic income').get('.text-app-income-color.text-amount').text()).toBe(
      formatUIAmount(17000, { currency: 'IDR' }),
    );
    expect(row('Synthetic category').text()).toContain('Expected');
    expect(row('Synthetic category').get('.text-app-expense-color.text-amount').text()).toBe(
      formatUIAmount(-21.25, { currency: 'USD' }),
    );
    expect(row('Synthetic limited display').find('[aria-label="Confirm"]').exists()).toBe(false);
    expect(confirm()).toHaveLength(2);
    expect(spies.editApi).not.toHaveBeenCalled();

    await row('Synthetic category').get('button[aria-label="Edit"]').trigger('click');
    expect(view.get('[data-test-editor]').attributes('data-transaction-id')).toBe(outgoingUse.id);
    expect(view.get('[data-test-editor]').attributes('data-open')).toBe('true');
    await row('Synthetic limited display').get('button[aria-label="Delete"]').trigger('click');
    expect(spies.deleteCommit).not.toHaveBeenCalled();
    expect(view.get('[data-test-confirm-delete]').attributes('data-open')).toBe('true');

    const nativeConfirm = confirm()[1]!.element;
    nativeConfirm.focus();
    plansError.value = true;
    await nextTick();
    expect(confirm()[1]!.element).toBe(nativeConfirm);
    expect(document.activeElement).toBe(nativeConfirm);
    expect(view.text()).toContain("Couldn't load planned transactions");
    expect(spies.retry).not.toHaveBeenCalled();

    await confirm()[1]!.trigger('click');
    await flushPromises();
    expect(spies.editApi).toHaveBeenCalledExactlyOnceWith({
      txId: outgoingUse.id,
      isPlanned: false,
      time: '2026-10-16T05:00:00.000Z',
    });
    expect(confirm().every((button) => button.element.disabled)).toBe(true);
    pending.resolve();
    await flushPromises();
    expect(confirm().every((button) => !button.element.disabled)).toBe(true);
    expect(spies.deleteCommit).not.toHaveBeenCalled();
  } finally {
    pending.resolve();
    view.unmount();
    queryClient.clear();
    vi.useRealTimers();
  }
});

function subscription({
  name,
  due,
  key,
  details = {},
}: {
  name: string;
  due: string | null;
  key: string;
  details?: Partial<SubscriptionListItem>;
}): SubscriptionListItem {
  return {
    id: id(key),
    userId: 1,
    name,
    type: SUBSCRIPTION_TYPES.bill,
    transactionType: TRANSACTION_TYPES.expense,
    expectedAmount: null,
    expectedCurrencyCode: null,
    frequency: SUBSCRIPTION_FREQUENCIES.monthly,
    startDate: '2026-10-01',
    endDate: null,
    accountId: null,
    categoryId: null,
    payeeId: null,
    matchingRules: { rules: [] },
    isActive: true,
    notes: null,
    dueDate: due,
    anchorDay: null,
    maxOccurrences: null,
    completedAt: null,
    showInWidget: true,
    autoRecord: false,
    remindBefore: [],
    notifyEmail: false,
    logoSource: 'manual',
    logoDomain: null,
    logoIcon: null,
    logoImageId: null,
    createdAt: new Date('2026-10-01T00:00:00.000Z'),
    updatedAt: new Date('2026-10-01T00:00:00.000Z'),
    logoInitials: 'AB',
    logoColor: '#7355be',
    linkedTransactionsCount: 0,
    currentPeriod: due ? { id: `synthetic-period-${key}`, dueDate: due, status: 'upcoming' } : null,
    nextDueDate: due,
    paidPeriodsCount: 0,
    ...details,
  };
}

it('preserves due buckets and tie order, optional amount and the current period of the one mark-paid dialog', async () => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-10-16T05:00:00.000Z'));
  plans.value = [];
  plansError.value = false;
  const tiedZ = subscription({
    key: 'same-z',
    name: 'Same date Z',
    due: '2026-10-18',
    details: { expectedAmount: 0, expectedCurrencyCode: 'USD', accountId: id('billing') },
  });
  const tiedA = subscription({ key: 'same-a', name: 'Same date A', due: '2026-10-18' });
  const overdue = subscription({ key: 'older', name: 'Earlier due', due: '2026-10-12' });
  const boundary = subscription({ key: 'boundary', name: 'Final included day', due: '2026-10-19' });
  const outside = subscription({ key: 'outside', name: 'One day beyond', due: '2026-10-20' });
  const noPeriod = subscription({
    key: 'no-period',
    name: 'Without open period',
    due: null,
    details: { nextDueDate: '2026-10-17' },
  });
  subscriptions.value = [tiedZ, outside, tiedA, overdue, noPeriod, boundary];
  const MarkPaidStub = defineComponent({
    setup(_, { expose }) {
      expose({ triggerPay: spies.markPaid });
      return () => h('div', { 'data-test-pay-dialog': '' });
    },
  });
  const { createPinia } = await import('pinia');
  const queryClient = new QueryClient();
  const view = mount(UpcomingSection, {
    attachTo: document.body,
    global: {
      plugins: [
        createPinia(),
        [VueQueryPlugin, { queryClient }],
        createI18n({ legacy: false, locale: 'en', messages: { en: { ...commonEn, ...recordsEn } } }),
      ],
      stubs: {
        SubscriptionMarkPaidDialog: MarkPaidStub,
        TransactionDetailsModal: true,
        ResponsiveAlertDialog: true,
        DesktopOnlyTooltip: { template: '<span><slot /></span>' },
      },
    },
  });
  const markButtons = () => view.findAll<HTMLButtonElement>('button').filter((button) => button.text() === 'Mark paid');
  const markRows = () => markButtons().map((button) => button.element.parentElement!);
  try {
    expect(markRows().map((row) => row.querySelector('.truncate')?.textContent)).toEqual([
      'Earlier due',
      'Same date Z',
      'Same date A',
      'Final included day',
    ]);
    expect(markRows()[0]?.textContent).toContain('Overdue');
    expect(markRows()[1]?.textContent).toContain('Scheduled');
    expect(markRows()[1]?.textContent).toContain(`USD ${toLocalCurrencyNumber(0, { currency: 'USD' })}`);
    expect(markRows()[1]?.textContent).toContain('AB');
    expect(markRows()[2]?.textContent).not.toContain('USD');
    expect(view.findAll('[data-test-pay-dialog]')).toHaveLength(1);
    expect(spies.markPaid).not.toHaveBeenCalled();

    const originalButton = markButtons()[1]!.element;
    originalButton.focus();
    const updated = {
      ...tiedZ,
      currentPeriod: { id: 'synthetic-period-replacement', dueDate: '2026-10-18', status: 'upcoming' as const },
    };
    subscriptions.value = subscriptions.value.map((item) => (item.id === tiedZ.id ? updated : item));
    await nextTick();
    expect(markButtons()[1]!.element).toBe(originalButton);
    expect(document.activeElement).toBe(originalButton);
    await markButtons()[1]!.trigger('click');
    expect(spies.markPaid).toHaveBeenCalledExactlyOnceWith({
      subscription: {
        id: tiedZ.id,
        name: tiedZ.name,
        expectedAmount: 0,
        expectedCurrencyCode: 'USD',
        accountId: id('billing'),
      },
      periodId: 'synthetic-period-replacement',
    });
  } finally {
    view.unmount();
    queryClient.clear();
    vi.useRealTimers();
  }
});
