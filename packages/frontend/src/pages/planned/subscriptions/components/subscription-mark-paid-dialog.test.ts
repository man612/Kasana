import type { LinkedPaymentCandidate, SubscriptionPayPreview } from '@/api/subscriptions';
import { VUE_QUERY_CACHE_KEYS, VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  ACCOUNT_TYPES,
  type AccountModel,
  type RecordId,
} from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { reactive, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import { buildSubscription } from '../subscription-fixtures';
import SubscriptionMarkPaidDialog from './subscription-mark-paid-dialog.vue';

const mocks = vi.hoisted(() => ({
  preview: vi.fn(),
  pay: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
  capture: vi.fn(),
  accounts: vi.fn(),
  route: vi.fn(),
}));

vi.mock('@/api/subscriptions', () => ({
  getSubscriptionPayPreview: mocks.preview,
  markSubscriptionPeriodPaid: mocks.pay,
}));
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: mocks.success, addErrorNotification: mocks.error }),
}));
vi.mock('@/lib/sentry', () => ({ captureException: mocks.capture }));
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({ formatAmountByCurrencyCode: (amount: number, code: string) => `${code}:${amount}` }),
}));
vi.mock('@/composable/use-date-locale', () => ({
  useDateLocale: () => ({ format: (date: string, format: string) => `${format}:${date.slice(0, 10)}` }),
}));
vi.mock('@/composable/use-account-dropdown-prefs', () => ({
  useAccountDropdownPrefs: () => ({ resolveDefaultAccount: () => null }),
}));
vi.mock('@/stores/accounts', () => ({ useAccountsStore: mocks.accounts }));
vi.mock('@/stores/auth', () => ({ useAuthStore: () => ({ isLoggedIn: true }) }));
vi.mock('@/stores/user', () => ({ useUserStore: () => ({ user: { id: 7 } }) }));
vi.mock('vue-router', () => ({ useRoute: mocks.route }));
vi.mock('@/components/common/responsive-dialog.vue', () => ({
  default: {
    props: ['open'],
    emits: ['update:open'],
    template:
      '<div v-if="open" role="dialog"><slot name="title"/><slot name="description"/><slot/><slot name="footer"/></div>',
  },
}));
vi.mock('@/components/fields/date-field.vue', () => ({
  default: {
    name: 'SyntheticDateField',
    props: ['modelValue'],
    emits: ['update:modelValue'],
    template: '<div />',
  },
}));
vi.mock('@/components/fields/account-select-field.vue', () => ({
  default: { props: ['modelValue', 'accounts'], emits: ['update:modelValue'], template: '<div />' },
}));

const id = (n: number): RecordId => `86000000-0000-4000-8000-${String(n).padStart(12, '0')}` as RecordId;
const account: AccountModel = {
  id: id(1),
  name: 'Synthetic IDR account',
  type: ACCOUNT_TYPES.system,
  accountCategory: ACCOUNT_CATEGORIES.general,
  status: ACCOUNT_STATUSES.active,
  currencyCode: 'IDR',
  initialBalance: 0,
  refInitialBalance: 0,
  currentBalance: 0,
  refCurrentBalance: 0,
  creditLimit: 0,
  refCreditLimit: 0,
  defaultPaymentType: null,
  userId: 7,
  excludeFromStats: false,
  logoDomain: null,
  logoInitials: null,
  logoColor: null,
  logoIcon: null,
  logoImageId: null,
};
const sub = buildSubscription({
  id: id(2),
  name: 'Synthetic subscription',
  accountId: account.id,
  expectedAmount: 12.4,
});
const periodId = id(3);
const known: LinkedPaymentCandidate = {
  id: id(4),
  payeeName: 'Synthetic merchant',
  note: 'lower precedence note',
  time: '2026-12-04T00:00:00Z',
  amount: 180000,
  currencyCode: 'IDR',
  accountId: account.id,
};
const byNote: LinkedPaymentCandidate = {
  id: id(5),
  payeeName: null,
  note: 'Synthetic recorded note',
  time: '2026-12-01T00:00:00Z',
  amount: -8.75,
  currencyCode: 'EUR',
  accountId: id(6),
};
const unnamed: LinkedPaymentCandidate = { ...byNote, id: id(7), note: '', amount: 3.25 };
const expectedPreview: SubscriptionPayPreview = {
  linkedPayments: [known, byNote, unnamed],
  isCrossCurrency: true,
  accountCurrencyCode: 'IDR',
  subscriptionCurrencyCode: 'USD',
  expectedAmount: 12.4,
  convertedAmount: 200000,
};

const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));
beforeEach(() => {
  vi.resetAllMocks();
  mocks.preview.mockResolvedValue(expectedPreview);
  mocks.pay.mockResolvedValue({});
});

function fixture() {
  const route = reactive({ fullPath: '/synthetic/subscription' });
  mocks.route.mockReturnValue(route);
  mocks.accounts.mockReturnValue(
    reactive({ accountsRecord: ref({ [account.id]: account }), txTargetableSourceAccountsActiveFirst: ref([account]) }),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  const invalidations = vi.spyOn(client, 'invalidateQueries');
  const host = document.createElement('div');
  document.body.append(host);
  const wrapper = mount(SubscriptionMarkPaidDialog, {
    attachTo: host,
    global: {
      plugins: [
        [VueQueryPlugin, { queryClient: client }],
        createI18n({ legacy: false, locale: 'en-US', missingWarn: false, fallbackWarn: false }),
      ],
    },
  });
  cleanup.push(() => {
    wrapper.unmount();
    client.clear();
    host.remove();
  });
  const options = () => wrapper.get('[role="radiogroup"][aria-label="dialogs.subscriptionMarkPaid.useExistingTitle"]');
  const buttons = () => options().findAll<HTMLButtonElement>('[role="radio"]');
  function action(key: string) {
    const target = wrapper.findAll('button').find((button) => button.text() === key);
    if (!target) throw new Error(`Missing button ${key}`);
    return target;
  }
  return { wrapper, route, invalidations, options, buttons, action };
}

describe('subscription mark-paid dialog: linked candidate intent remains read-only until confirmation', () => {
  it('preserves ordered labels/currencies, radio selection and focus, reopening the booking mode without changing selection', async () => {
    const { wrapper, invalidations, options, buttons, action } = fixture();
    await wrapper.vm.triggerPay({ subscription: sub, periodId });
    await flushPromises();

    expect(mocks.preview).toHaveBeenCalledExactlyOnceWith({ id: sub.id, periodId });
    expect(
      options()
        .findAll('label')
        .map((row) => [
          row.get('span.truncate').text(),
          row.get('span.text-muted-foreground').text().replace(/\s+/g, ' '),
          row.get('span.whitespace-nowrap').text(),
        ]),
    ).toEqual([
      ['Synthetic merchant', 'PP:2026-12-04 · Synthetic IDR account', 'IDR:180000'],
      ['Synthetic recorded note', 'PP:2026-12-01', 'EUR:-8.75'],
      ['Synthetic subscription', 'PP:2026-12-01', 'EUR:3.25'],
    ]);
    expect(buttons().map((button) => button.attributes('aria-checked'))).toEqual(['true', 'false', 'false']);
    const second = buttons()[1]!;
    second.element.focus();
    await second.trigger('click');
    expect(document.activeElement).toBe(second.element);
    expect(buttons().map((button) => button.attributes('aria-checked'))).toEqual(['false', 'true', 'false']);

    const mode = wrapper.findAll('[role="radio"]').slice(0, 2);
    expect(mode).toHaveLength(2);
    await mode[1]!.trigger('click');
    expect(wrapper.find('[aria-label="dialogs.subscriptionMarkPaid.useExistingTitle"]').exists()).toBe(false);
    expect(wrapper.text()).toContain('IDR');
    await mode[0]!.trigger('click');
    expect(buttons().map((button) => button.attributes('aria-checked'))).toEqual(['false', 'true', 'false']);
    expect(mocks.pay).not.toHaveBeenCalled();
    expect(invalidations).not.toHaveBeenCalled();

    const pending = Promise.withResolvers<unknown>();
    mocks.pay.mockReturnValueOnce(pending.promise);
    const confirm = action('dialogs.subscriptionMarkPaid.confirmUseExisting');
    await confirm.trigger('click');
    await flushPromises();
    expect(confirm.attributes('disabled')).toBeDefined();
    expect(action('common.actions.cancel').attributes('disabled')).toBeDefined();
    await confirm.trigger('click');
    expect(mocks.pay.mock.calls.map(([payload]) => payload)).toEqual([
      { id: sub.id, periodId, transactionId: byNote.id },
    ]);

    expect(invalidations).not.toHaveBeenCalled();
    pending.resolve({});
    await flushPromises();
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false);
    expect(wrapper.emitted('paid')).toEqual([[]]);
    expect(invalidations.mock.calls).toEqual([
      [{ queryKey: VUE_QUERY_CACHE_KEYS.subscriptionDetails }],
      [{ queryKey: VUE_QUERY_CACHE_KEYS.subscriptionsList }],
      [{ queryKey: VUE_QUERY_CACHE_KEYS.subscriptionsSummary }],
      [{ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] }],
    ]);
  });

  it('retains cross-currency booking preview, custom date and exact linked-account request; an expired read never pays', async () => {
    const { wrapper, route, action } = fixture();
    const preview = Promise.withResolvers<SubscriptionPayPreview>();
    mocks.preview.mockReturnValueOnce(preview.promise);
    const stale = wrapper.vm.triggerPay({ subscription: sub, periodId });
    await wrapper.vm.triggerPay({ subscription: { ...sub, id: id(40) }, periodId: id(41) });
    expect(mocks.preview).toHaveBeenCalledTimes(1);
    route.fullPath = '/synthetic/other-surface';
    preview.resolve(expectedPreview);
    await stale;
    await flushPromises();
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false);
    expect(mocks.pay).not.toHaveBeenCalled();

    mocks.preview.mockResolvedValueOnce({ ...expectedPreview, linkedPayments: [] });
    await wrapper.vm.triggerPay({ subscription: sub, periodId });
    await flushPromises();
    const amount = wrapper.get<HTMLInputElement>('input[type="number"]');
    expect(amount.element.value).toBe('200000');
    expect(wrapper.text()).toContain('IDR');
    expect(wrapper.text()).toContain(account.name);
    const confirm = action('dialogs.subscriptionMarkPaid.confirm');
    await amount.setValue('');
    expect(confirm.attributes('disabled')).toBeDefined();
    await amount.setValue('203450.25');
    const paidTime = new Date('2026-11-27T21:00:00.000Z');
    wrapper.findComponent({ name: 'SyntheticDateField' }).vm.$emit('update:modelValue', paidTime);
    await flushPromises();
    expect(mocks.pay).not.toHaveBeenCalled();

    await confirm.trigger('click');
    await flushPromises();
    expect(mocks.pay.mock.calls.map(([payload]) => payload)).toEqual([
      { id: sub.id, periodId, createTransaction: true, amount: 203450.25, time: paidTime },
    ]);
  });
});

it('keeps account-less booking fields provisional and forwards only the chosen account on confirm', async () => {
  const { wrapper, action } = fixture();
  const unbound = { ...sub, accountId: null };
  mocks.preview.mockResolvedValueOnce({
    ...expectedPreview,
    linkedPayments: [],
    isCrossCurrency: false,
    accountCurrencyCode: null,
    convertedAmount: null,
  });
  await wrapper.vm.triggerPay({ subscription: unbound, periodId });
  await flushPromises();
  expect(wrapper.find('input[type="number"]').exists()).toBe(false);
  expect(mocks.pay).not.toHaveBeenCalled();

  const modes = wrapper.findAll('[role="radio"]');
  expect(modes).toHaveLength(2);
  await modes[1]!.trigger('click');
  const picker = wrapper.getComponent(AccountSelectField);
  const amount = wrapper.get<HTMLInputElement>('input[type="number"]');
  const confirm = action('dialogs.subscriptionMarkPaid.confirm');
  expect(picker.props('accounts')).toEqual([account]);
  expect(picker.props('modelValue')).toBeNull();
  expect(amount.element.value).toBe('12.4');
  expect(wrapper.text()).toContain('USD');
  expect(confirm.attributes('disabled')).toBeDefined();

  picker.vm.$emit('update:modelValue', account);
  await flushPromises();
  expect(picker.props('modelValue')).toEqual(account);
  expect(wrapper.text()).toContain('IDR');
  await amount.setValue('12345.67');
  const paidTime = new Date('2026-11-28T09:01:00.000Z');
  wrapper.findComponent({ name: 'SyntheticDateField' }).vm.$emit('update:modelValue', paidTime);
  await flushPromises();
  picker.vm.$emit('update:modelValue', null);
  await flushPromises();
  expect(wrapper.text()).toContain('USD');
  expect(confirm.attributes('disabled')).toBeDefined();
  expect(mocks.pay).not.toHaveBeenCalled();

  picker.vm.$emit('update:modelValue', account);
  await flushPromises();
  expect(amount.element.value).toBe('12345.67');
  expect(confirm.attributes('disabled')).toBeUndefined();
  expect(mocks.pay).not.toHaveBeenCalled();
  await confirm.trigger('click');
  await flushPromises();
  expect(mocks.pay.mock.calls.map(([payload]) => payload)).toEqual([
    { id: unbound.id, periodId, createTransaction: true, accountId: account.id, amount: 12345.67, time: paidTime },
  ]);
});
