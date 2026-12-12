// @vitest-environment jsdom
import type { SubscriptionListItem } from '@/api/subscriptions';
import type { DashboardWidgetConfig } from '@/api/user-settings';
import { SUBSCRIPTION_PERIOD_STATUSES, type RecordId, type TransactionModel } from '@bt/shared/types';
import { buildSystemExpenseTransaction, buildSystemIncomeTransaction } from '@tests/mocks';
import { mount } from '@vue/test-utils';
import { format } from 'date-fns';
import { createPinia } from 'pinia';
import { afterEach, expect, it, vi } from 'vitest';
import { defineComponent, h, nextTick, ref, type MaybeRefOrGetter, toValue } from 'vue';
import { createI18n } from 'vue-i18n';

import LatestRecords from './latest-records.vue';

const now = new Date(2026, 10, 10, 12);
const transactions = ref<TransactionModel[]>();
type SubscriptionFixture = Pick<
  SubscriptionListItem,
  'id' | 'name' | 'expectedAmount' | 'expectedCurrencyCode' | 'accountId' | 'currentPeriod'
>;
const subscriptions = ref<SubscriptionFixture[]>();
const txError = ref(false);
const scheduledError = ref(false);
const isTxFetching = ref(false);
const isScheduledFetching = ref(false);
const baseCurrency = ref<{ currency: { code: string } } | null>({ currency: { code: 'IDR' } });
const refetchTx = vi.fn();
const refetchScheduled = vi.fn();
const receiveTxOptions = vi.fn();
const receiveScheduledOptions = vi.fn();
const { loadTransactions } = vi.hoisted(() => ({ loadTransactions: vi.fn() }));
const pay = vi.fn();

vi.mock('@/api/transactions', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/transactions')>()),
  loadTransactions,
}));
vi.mock('@tanstack/vue-query', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@tanstack/vue-query')>()),
  useQuery: (options: unknown) => {
    receiveTxOptions(options);
    return { data: transactions, isFetching: isTxFetching, isError: txError, refetch: refetchTx };
  },
}));
vi.mock('@/composable/data-queries/subscriptions', () => ({
  useSubscriptionsList: (options: unknown) => {
    receiveScheduledOptions(options);
    return { data: subscriptions, isFetching: isScheduledFetching, isError: scheduledError, refetch: refetchScheduled };
  },
}));
vi.mock('@/stores/root', async () => {
  const { defineStore } = await import('pinia');
  return { useRootStore: defineStore('latest-record-fixture-root', () => ({ isAppInitialized: ref(true) })) };
});
vi.mock('@/stores/currencies', async () => {
  const { defineStore } = await import('pinia');
  return { useCurrenciesStore: defineStore('latest-record-fixture-currency', () => ({ baseCurrency })) };
});
vi.mock('@/composable/use-date-locale', () => ({ useDateLocale: () => ({ format }) }));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({
    formatBaseCurrency: (value: number) => `base-${value}`,
    formatAmountByCurrencyCode: (value: number, code: string) => `${code}-${value}`,
  }),
}));

const id = (key: string) => `synthetic-${key}` as RecordId;
const at = (day: number) => new Date(2026, 10, day, 12);
const periodRow = (
  name: string,
  day: number,
  status: NonNullable<SubscriptionListItem['currentPeriod']>['status'] = SUBSCRIPTION_PERIOD_STATUSES.upcoming,
): SubscriptionFixture => ({
  id: id(name),
  name,
  expectedAmount: 100,
  expectedCurrencyCode: 'IDR',
  accountId: id('wallet'),
  currentPeriod: { id: id(name + '-period'), dueDate: format(at(day), 'yyyy-MM-dd'), status },
});

const disposers: (() => void)[] = [];
afterEach(() => {
  disposers.splice(0).forEach((dispose) => dispose());
  transactions.value = undefined;
  subscriptions.value = undefined;
  baseCurrency.value = { currency: { code: 'IDR' } };
  for (const flag of [txError, scheduledError, isTxFetching, isScheduledFetching]) flag.value = false;
  vi.clearAllMocks();
  vi.useRealTimers();
});

function setup({ includeScheduled = true, attachToDocument = false } = {}) {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(now);
  const config = ref<DashboardWidgetConfig>({
    widgetId: 'latest-transactions',
    colSpan: 1,
    config: { includeScheduled, includePlanned: true },
  });
  const empty = vi.fn();
  const save = vi.fn();
  const view = mount(LatestRecords, {
    attachTo: attachToDocument ? document.body : undefined,
    global: {
      provide: {
        'dashboard-widget-config': config,
        'dashboard-widget-empty-change': empty,
        'dashboard-save-widget-config': save,
      },
      plugins: [
        createPinia(),
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              common: { actions: { retry: 'Retry' } },
              dashboard: { widgets: { common: { staleData: 'Stale data' } } },
              widgets: {
                latestRecords: {
                  overdueBadge: 'Overdue',
                  scheduledBadge: 'Scheduled',
                  payAction: 'Pay',
                  recordsShown: 'Shown records',
                  paymentsDue: 'Due payments',
                },
              },
            },
          },
        }),
      ],
      stubs: {
        LayoutCollapse: { template: '<div><slot/></div>' },
        ScrollArea: { template: '<div><slot/></div>' },
        BrandLogo: true,
        LatestRecordsSettingsPopover: true,
        DesktopOnlyTooltip: { template: '<span><slot/></span>' },
        RouterLink: { template: '<a href="/synthetic-records"><slot/></a>' },
        LoadingState: { template: '<div data-load />' },
        EmptyState: { template: '<div data-empty />' },
        WidgetUnavailable: { template: '<button data-unavailable @click="$emit(\'retry\')">Retry</button>' },
        TransactionsList: {
          props: { transactions: Array, maxDisplay: Number, groupPreviewLimit: Number, rawList: Boolean },
          template:
            '<div data-tx-list :data-ids="transactions.map(({ id }) => id).join(\',\')" :data-max="maxDisplay" :data-preview="groupPreviewLimit" :data-raw="rawList" />',
        },
        SubscriptionMarkPaidDialog: defineComponent({
          setup(_, { expose }) {
            expose({ triggerPay: pay });
            return () => h('div', { 'data-pay-dialog': '' });
          },
        }),
      },
    },
  });
  disposers.push(() => view.unmount());
  const summary = () => view.get('[data-testid="latest-transactions-compact-summary"]');
  return { view, config, empty, save, summary };
}

it('keeps scheduled boundary and order, exact pay intent, and only past records in the list', async () => {
  const earlier = periodRow('Earlier overdue', 6, SUBSCRIPTION_PERIOD_STATUSES.overdue);
  const later = periodRow('Later overdue', 8, SUBSCRIPTION_PERIOD_STATUSES.overdue);
  subscriptions.value = [
    periodRow('Fourth day', 14),
    periodRow('Third day', 13),
    later,
    earlier,
    periodRow('Today due', 10),
    periodRow('Past upcoming', 9),
  ];
  const past = buildSystemExpenseTransaction({ id: id('past'), time: at(9), currencyCode: 'IDR', amount: 12.25 });
  const future = buildSystemExpenseTransaction({ id: id('future'), time: at(11), isPlanned: true });
  transactions.value = [future, past];
  const { view, config } = setup();
  const scheduled = view.findAll('button').filter((button) => button.text() === 'Pay');
  expect(scheduled.map((button) => button.element.parentElement!.parentElement!.textContent)).toEqual([
    expect.stringContaining('Earlier overdue'),
    expect.stringContaining('Later overdue'),
    expect.stringContaining('Today due'),
    expect.stringContaining('Third day'),
  ]);
  await scheduled[0]!.trigger('click');
  expect(pay).toHaveBeenCalledExactlyOnceWith({
    subscription: {
      id: earlier.id,
      name: earlier.name,
      expectedAmount: 100,
      expectedCurrencyCode: 'IDR',
      accountId: id('wallet'),
    },
    periodId: earlier.currentPeriod!.id,
  });
  const list = view.get('[data-tx-list]');
  expect(list.attributes()).toMatchObject({
    'data-ids': past.id,
    'data-max': '16',
    'data-preview': '3',
    'data-raw': 'true',
  });
  const options = receiveTxOptions.mock.calls[0]![0] as { queryFn: () => void };
  options.queryFn();
  expect(loadTransactions).toHaveBeenCalledWith(
    expect.objectContaining({ limit: 40, offset: 0, to: now.toISOString() }),
  );
  const scheduledOptions = receiveScheduledOptions.mock.calls[0]![0] as { enabled: MaybeRefOrGetter<boolean> };
  expect(toValue(scheduledOptions.enabled)).toBe(true);
  config.value.config!.includeScheduled = false;
  await nextTick();
  expect(toValue(scheduledOptions.enabled)).toBe(false);
  expect(view.findAll('button').some((button) => button.text() === 'Pay')).toBe(false);
  expect(list.attributes('data-max')).toBe('20');
});

it('retains native focus, exact due/readout fallbacks and the latest period when a keyed scheduled row is refreshed', async () => {
  const explicit = {
    ...periodRow('Explicit currency', 8, SUBSCRIPTION_PERIOD_STATUSES.overdue),
    expectedAmount: 0,
    expectedCurrencyCode: 'EUR',
  };
  const fallback = { ...periodRow('Base currency', 10), expectedAmount: 79.25, expectedCurrencyCode: null };
  const missing = { ...periodRow('No expected amount', 11), expectedAmount: null, expectedCurrencyCode: null };
  subscriptions.value = [missing, fallback, explicit];
  transactions.value = [];
  const { view, save } = setup({ attachToDocument: true });
  const payments = () => view.findAll<HTMLButtonElement>('button').filter((button) => button.text() === 'Pay');
  const labelFor = (element: HTMLButtonElement) => element.parentElement!.parentElement!.querySelector('p + p')!;
  const amountFor = (element: HTMLButtonElement) => element.parentElement!.querySelector('span')!.textContent!.trim();
  const [first, second, third] = payments();
  expect(labelFor(first!.element).textContent).toMatch(/Overdue.*8 Nov/);
  expect(labelFor(second!.element).textContent).toMatch(/Scheduled.*10 Nov/);
  expect(labelFor(third!.element).textContent).toMatch(/Scheduled.*11 Nov/);
  expect(amountFor(first!.element)).toBe('EUR-0');
  expect(amountFor(second!.element)).toBe('base-79.25');
  expect(amountFor(third!.element)).toBe('');
  expect(pay).not.toHaveBeenCalled();
  const selected = second!.element;
  selected.focus();
  expect(document.activeElement).toBe(selected);

  const refreshed = {
    ...fallback,
    accountId: null,
    currentPeriod: { ...fallback.currentPeriod!, id: id('refreshed-period'), dueDate: '2026-11-12' },
  };
  subscriptions.value = [explicit, refreshed, missing];
  await nextTick();
  expect(payments().map(({ element }) => element)).toEqual([first!.element, third!.element, selected]);
  expect(labelFor(selected).textContent).toMatch(/Scheduled.*12 Nov/);
  expect(document.activeElement).toBe(selected);
  expect(pay).not.toHaveBeenCalled();
  selected.click();
  expect(pay).toHaveBeenCalledExactlyOnceWith({
    subscription: {
      id: refreshed.id,
      name: refreshed.name,
      expectedAmount: 79.25,
      expectedCurrencyCode: null,
      accountId: null,
    },
    periodId: id('refreshed-period'),
  });
  expect(save).not.toHaveBeenCalled();
});

it('retains compact cash-flow math and falls back to record counts for incomparable currency', async () => {
  const rows = [
    buildSystemIncomeTransaction({ id: id('income'), time: at(9), currencyCode: 'IDR', amount: 80, paymentTotal: 100 }),
    buildSystemExpenseTransaction({
      id: id('cross'),
      time: at(9),
      currencyCode: 'EUR',
      refCurrencyCode: 'IDR',
      refAmount: 32.25,
    }),
    buildSystemExpenseTransaction({
      id: id('pending'),
      time: at(9),
      currencyCode: 'IDR',
      amount: 999,
      isPending: true,
    }),
    buildSystemExpenseTransaction({ id: id('plan'), time: at(9), currencyCode: 'IDR', amount: 999, isPlanned: true }),
    buildSystemExpenseTransaction({
      id: id('leg'),
      time: at(9),
      currencyCode: 'IDR',
      amount: 999,
      paymentParentId: id('income'),
    }),
  ];
  transactions.value = rows;
  const { summary } = setup();
  expect(
    summary()
      .findAll('dd')
      .map((node) => node.text()),
  ).toEqual(['base-100', 'base-32.25']);
  transactions.value = [
    ...rows,
    buildSystemExpenseTransaction({
      id: id('unknown-currency'),
      time: at(9),
      currencyCode: 'EUR',
      refCurrencyCode: 'USD',
      paymentTotal: 55,
    }),
  ];
  await nextTick();
  expect(
    summary()
      .findAll('dd')
      .map((node) => node.text()),
  ).toEqual(['6']);
});

it('lets scheduled rows consume the whole display cap without falsely reporting transaction content', () => {
  transactions.value = [buildSystemExpenseTransaction({ id: id('overflow'), time: at(9) })];
  subscriptions.value = Array.from({ length: 22 }, (_, index) =>
    periodRow(`Overdue ${index}`, 8, SUBSCRIPTION_PERIOD_STATUSES.overdue),
  );
  const { view, empty, summary } = setup();
  expect(view.findAll('button').filter((button) => button.text() === 'Pay')).toHaveLength(20);
  expect(view.find('[data-tx-list]').exists()).toBe(false);
  expect(
    summary()
      .findAll('dd')
      .map((node) => node.text()),
  ).toEqual(['0', '22']);
  expect(empty).toHaveBeenLastCalledWith(false);
});

it('keeps pending versus stale content and retries only failed enabled sources', async () => {
  transactions.value = [];
  isTxFetching.value = true;
  isScheduledFetching.value = true;
  const { view, empty, config } = setup();
  expect(view.find('[data-load]').exists()).toBe(true);
  expect(empty).toHaveBeenLastCalledWith(false);
  isTxFetching.value = false;
  isScheduledFetching.value = false;
  scheduledError.value = true;
  await nextTick();
  expect(view.find('[data-unavailable]').exists()).toBe(true);
  await view.get('[data-unavailable]').trigger('click');
  expect(refetchScheduled).toHaveBeenCalledTimes(1);
  expect(refetchTx).not.toHaveBeenCalled();
  transactions.value = [buildSystemExpenseTransaction({ id: id('stale'), time: at(9) })];
  await nextTick();
  expect(view.get('[role=status]').text()).toContain('Stale data');
  config.value.config!.includeScheduled = false;
  await nextTick();
  expect(view.find('[role=status]').exists()).toBe(false);
});
