import type { FormattedCategory } from '@/common/types';
import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  ACCOUNT_TYPES,
  CATEGORY_TYPES,
  type AccountModel,
  PAYMENT_TYPES,
  type RecordId,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type TransactionModel,
} from '@bt/shared/types';
import { mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick, reactive, ref } from 'vue';
import { createI18n } from 'vue-i18n';

import LoanPaymentForm from './loan-payment-form.vue';

const mocks = vi.hoisted(() => ({
  useLoans: vi.fn(),
  useRates: vi.fn(),
  useAccounts: vi.fn(),
  categories: vi.fn(),
  resolveDefault: vi.fn(),
  useSubmit: vi.fn(),
  submit: vi.fn(),
}));
vi.mock('@/stores/accounts', () => ({ useAccountsStore: mocks.useAccounts }));
vi.mock('@/stores/categories/categories', () => ({ useCategoriesStore: mocks.categories }));
vi.mock('@/stores/currencies', async () => {
  const { reactive: state, ref: value } = await import('vue');
  return {
    useCurrenciesStore: () =>
      state({ currenciesMap: value({ IDR: { currency: { code: 'IDR' } }, USD: { currency: { code: 'USD' } } }) }),
  };
});
vi.mock('@/composable/data-queries/loans', async () => {
  const { ref: value } = await import('vue');
  return { useLoans: mocks.useLoans, useUnlinkLoanPayment: () => ({ isPending: value(false), mutate: vi.fn() }) };
});
vi.mock('@/composable/data-queries/currencies', () => ({ useExchangeRates: mocks.useRates }));
vi.mock('@/composable/use-account-dropdown-prefs', () => ({
  useAccountDropdownPrefs: () => ({ resolveDefaultAccount: mocks.resolveDefault }),
}));
vi.mock('@/components/dialogs/manage-transaction/composables', async () => {
  const { ref: value } = await import('vue');
  return {
    useSubmitTransaction: mocks.useSubmit,
    useDeleteTransaction: () => ({ isPending: value(false), mutate: vi.fn() }),
  };
});
vi.mock('@/components/dialogs/manage-transaction/composables/use-default-payment-type', async () => {
  const { ref: value } = await import('vue');
  return { useDefaultPaymentType: () => ({ defaultPaymentType: value(null) }) };
});
vi.mock('@/components/notification-center', () => ({
  useNotificationCenter: () => ({ addSuccessNotification: vi.fn(), addErrorNotification: vi.fn() }),
}));
vi.mock('@/composable/use-date-locale', async () => {
  const { format } = await import('date-fns');
  return { useDateLocale: () => ({ format }) };
});
vi.mock('@/composable/formatters', () => ({
  useFormatCurrency: () => ({ formatAmountByCurrencyCode: (amount: number, code: string) => `${code} ${amount}` }),
}));
vi.mock('@/components/common/hint-icon.vue', () => ({ default: { template: '<i />' } }));
vi.mock('@/components/common/responsive-alert-dialog.vue', () => ({ default: { template: '<div />' } }));
vi.mock('@/components/fields/account-select-field.vue', () => ({ default: { template: '<div />' } }));
vi.mock('@/components/fields/date-field.vue', () => ({
  default: { name: 'SyntheticDate', props: ['modelValue'], emits: ['update:modelValue'], template: '<div />' },
}));
vi.mock('@/components/fields/formatted-amount-field.vue', () => ({
  default: {
    props: ['modelValue', 'label', 'currencyCode', 'disabled', 'errorMessage'],
    emits: ['update:modelValue', 'blur'],
    template: `<div>
      <input type="number" :data-currency="currencyCode" :aria-label="label" :disabled="disabled" :value="modelValue"
        @input="$emit('update:modelValue', $event.target.value === '' ? null : Number($event.target.value))"
        @blur="$emit('blur')"
      />
      <slot name="field-right" /><slot name="label-right" />
      <span v-if="errorMessage" role="alert">{{ errorMessage }}</span>
    </div>`,
  },
}));
vi.mock('./source-account-info-popover.vue', () => ({ default: { template: '<i />' } }));

const id = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}` as RecordId;
const loanAccountId = id(31);
const sourceId = id(32);
const transferId = id(33);
const sourceTxId = id(34);
const targetTxId = id(35);
const categoryId = id(36);
const payeeId = id(37);
const tagId = id(38);

function account(overrides: Partial<AccountModel>): AccountModel {
  return {
    id: sourceId,
    type: ACCOUNT_TYPES.system,
    name: 'Synthetic source',
    initialBalance: 20,
    refInitialBalance: 20,
    currentBalance: 20,
    refCurrentBalance: 20,
    creditLimit: 0,
    refCreditLimit: 0,
    accountCategory: ACCOUNT_CATEGORIES.saving,
    defaultPaymentType: null,
    currencyCode: 'IDR',
    userId: 1,
    status: ACCOUNT_STATUSES.active,
    excludeFromStats: false,
    logoDomain: null,
    logoIcon: null,
    logoInitials: null,
    logoColor: null,
    logoImageId: null,
    ...overrides,
  };
}

const category: FormattedCategory = {
  id: categoryId,
  type: CATEGORY_TYPES.custom,
  key: null,
  name: 'Synthetic fallback',
  color: '#555555',
  icon: null,
  userId: 1,
  parentId: null,
  defaultTagIds: [],
  subCategories: [],
  applyDefaultTagsOnAiCategorization: false,
};

function tx(overrides: Partial<TransactionModel>): TransactionModel {
  return {
    id: sourceTxId,
    amount: 30,
    refAmount: 30,
    note: '',
    externalUrl: null,
    externalReference: null,
    location: null,
    time: new Date('2026-04-01T00:15:00Z'),
    createdAt: new Date('2026-04-01T00:15:00Z'),
    updatedAt: new Date('2026-04-01T00:15:00Z'),
    userId: 1,
    creatorSnapshot: null,
    transactionType: TRANSACTION_TYPES.expense,
    paymentType: PAYMENT_TYPES.autoDebit,
    accountId: sourceId,
    categoryId,
    currencyCode: 'USD',
    accountType: ACCOUNT_TYPES.system,
    refCurrencyCode: 'IDR',
    transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan,
    transferId,
    originalId: 'synthetic',
    externalData: {},
    commissionRate: 0,
    refCommissionRate: 0,
    cashbackAmount: 0,
    originalAmount: null,
    originalCurrencyCode: null,
    refundLinked: false,
    isPlanned: false,
    payeeId,
    tags: [
      {
        id: tagId,
        userId: 1,
        name: 'Synthetic tag',
        color: '#123456',
        icon: null,
        description: null,
        createdAt: new Date('2026-01-01'),
      },
    ],
    ...overrides,
  };
}

const disposers: Array<() => void> = [];
beforeEach(() => vi.resetAllMocks());
afterEach(() => disposers.splice(0).forEach((dispose) => dispose()));

function fixture({ sourceCode = 'IDR', edit = false, anchor = '2026-04-01', hasCategories = true } = {}) {
  const source = account({ currencyCode: sourceCode, defaultPaymentType: PAYMENT_TYPES.cash });
  const loan = account({
    id: loanAccountId,
    name: 'Synthetic Loan',
    accountCategory: ACCOUNT_CATEGORIES.loan,
    currentBalance: edit ? -500 : -100.5,
  });
  const sourceTx = edit ? tx({ currencyCode: sourceCode }) : undefined;
  const targetTx = edit
    ? tx({
        amount: 200,
        id: targetTxId,
        accountId: loanAccountId,
        currencyCode: 'IDR',
        transactionType: TRANSACTION_TYPES.income,
      })
    : undefined;
  const accounts = reactive({
    txTargetableSourceAccountsActiveFirst: ref([source]),
    accountsRecord: ref<Record<string, AccountModel>>({ [sourceId]: source }),
  });
  const categories = reactive({ formattedCategories: ref<FormattedCategory[]>(hasCategories ? [category] : []) });
  const pending = ref(false);
  const dates = ref([{ id: loanAccountId, loanDetails: { balanceAnchorDate: anchor } }]);
  const rates = ref<Record<string, number>>({});
  const convert = vi.fn(() => 350);
  mocks.useLoans.mockReturnValue({ data: dates });
  mocks.useRates.mockReturnValue({ convert, data: rates });
  mocks.useSubmit.mockReturnValue({ isPending: pending, mutate: mocks.submit });
  mocks.useAccounts.mockReturnValue(accounts);
  mocks.categories.mockReturnValue(categories);
  mocks.resolveDefault.mockReturnValue(source);
  const wrapper = mount(LoanPaymentForm, {
    props: { loanAccount: loan, transaction: sourceTx, oppositeTransaction: targetTx },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              dialogs: {
                loanPayment: {
                  preAnchorWarning: 'Before anchor {date}',
                  overpayError: 'Maximum {max}',
                  overdrawWarning: 'Overdraw {account}',
                },
              },
            },
          },
        }),
      ],
      stubs: { DialogTitle: { template: '<h2><slot /></h2>' }, DialogClose: { template: '<slot />' } },
    },
  });
  disposers.push(() => wrapper.unmount());
  const button = (label: string) => {
    const match = wrapper.findAll('button').find((el) => el.text() === label);
    expect(match).toBeDefined();
    return match!;
  };
  const amount = () => wrapper.get('input[aria-label="dialogs.loanPayment.amountLabel"]');
  const targetAmount = () => wrapper.get('input[aria-label="dialogs.loanPayment.targetAmountLabel"]');
  const fill = () => wrapper.get<HTMLButtonElement>('button[aria-label="dialogs.loanPayment.fillRecordedOutstanding"]');
  const setDate = async (value: Date) => {
    wrapper.getComponent({ name: 'SyntheticDate' }).vm.$emit('update:modelValue', value);
    await nextTick();
  };
  return {
    loan,
    source,
    sourceTx,
    targetTx,
    categories,
    pending,
    rates,
    convert,
    wrapper,
    button,
    amount,
    targetAmount,
    fill,
    setDate,
  };
}

describe('Loan Payment form advisory and submit boundaries', () => {
  it('fills recorded outstanding only after readiness, warns without blocking, and emits exact transfer on submit', async () => {
    const s = fixture({ hasCategories: false });
    await s.setDate(new Date('2026-04-01T00:15:00Z'));
    expect(s.button('dialogs.loanPayment.recordButton').element).toHaveProperty('disabled', true);
    s.categories.formattedCategories = [category];
    s.pending.value = true;
    await nextTick();
    expect(s.fill().element).toHaveProperty('disabled', true);
    s.pending.value = false;
    await nextTick();
    await s.fill().trigger('click');
    expect(s.amount().element).toHaveProperty('value', '100.5');
    expect(s.wrapper.get('[role="status"]').text()).toBe('dialogs.loanPayment.fillOutstandingNotice');
    expect(s.wrapper.text()).toContain('Overdraw Synthetic source');
    expect(mocks.submit).not.toHaveBeenCalled();

    await s.button('dialogs.loanPayment.recordButton').trigger('click');
    expect(mocks.useLoans).toHaveBeenCalledTimes(1);
    expect(mocks.submit).toHaveBeenCalledTimes(1);
    expect(mocks.submit.mock.calls[0]?.[0]).toMatchObject({
      form: {
        amount: 100.5,
        targetAmount: 100.5,
        account: { id: sourceId },
        toAccount: { id: loanAccountId },
        paymentType: { value: PAYMENT_TYPES.cash },
        time: new Date('2026-04-01T00:15:00Z'),
      },
      isFormCreation: true,
      isTransferTx: true,
      isCurrenciesDifferent: false,
    });
  });

  it('uses UTC-day anchor semantics: the same oversized amount is allowed before the anchor but rejected on it', async () => {
    const s = fixture();
    await s.setDate(new Date('2026-03-31T23:59:59Z'));
    expect(s.wrapper.text()).toContain('Before anchor Apr 1, 2026');
    expect(s.fill().element).toHaveProperty('disabled', true);
    await s.amount().setValue('150');
    await s.button('dialogs.loanPayment.recordButton').trigger('click');
    expect(mocks.submit).toHaveBeenCalledTimes(1);

    await s.setDate(new Date('2026-04-01T00:00:00Z'));
    expect(s.wrapper.text()).not.toContain('Before anchor');
    expect(s.fill().element).toHaveProperty('disabled', false);
    await s.button('dialogs.loanPayment.recordButton').trigger('click');
    expect(s.wrapper.text()).toContain('Maximum IDR 100.5');
    expect(mocks.submit).toHaveBeenCalledTimes(1);
  });

  it('keeps FX edit quoting, manual target override, existing-leg credit and source identities intact', async () => {
    const s = fixture({ edit: true, sourceCode: 'USD' });
    expect(s.fill().element).toHaveProperty('disabled', true);
    expect(s.wrapper.text()).toContain('dialogs.loanPayment.fillRequiresSameCurrency');
    expect(s.amount().attributes('data-currency')).toBe('USD');
    expect(s.targetAmount().attributes('data-currency')).toBe('IDR');
    expect(s.targetAmount().element).toHaveProperty('value', '200');

    await s.amount().setValue('50');
    await s.amount().trigger('blur');
    expect(s.convert).toHaveBeenCalledExactlyOnceWith({ amount: 50, from: 'USD', to: 'IDR' });
    expect(s.targetAmount().element).toHaveProperty('value', '350');
    await s.targetAmount().setValue('700.01');
    s.rates.value = { IDR: 16000 };
    await nextTick();
    expect(s.targetAmount().element).toHaveProperty('value', '700.01');
    await s.button('dialogs.loanPayment.saveButton').trigger('click');
    expect(s.wrapper.text()).toContain('Maximum IDR 700');
    expect(mocks.submit).not.toHaveBeenCalled();

    await s.targetAmount().setValue('700');
    await s.button('dialogs.loanPayment.saveButton').trigger('click');
    expect(mocks.submit).toHaveBeenCalledTimes(1);
    expect(mocks.submit.mock.calls[0]?.[0]).toMatchObject({
      form: {
        amount: 50,
        targetAmount: 700,
        account: { id: sourceId },
        toAccount: { id: loanAccountId },
        paymentType: { value: PAYMENT_TYPES.autoDebit },
        tagIds: [tagId],
        payeeId,
      },
      isFormCreation: false,
      isTransferTx: true,
      isCurrenciesDifferent: true,
      transaction: { id: sourceTxId, transferId },
      linkedTransaction: null,
    });
  });
});

it('keeps the partial draft and amount control identity while a payment is pending without starting another write', async () => {
  const s = fixture();
  await s.setDate(new Date('2026-04-02T00:15:00Z'));
  const amount = s.amount().element;
  const fill = s.fill().element;
  expect(fill.getAttribute('type')).toBe('button');
  await s.amount().setValue('3.75');
  expect(s.wrapper.find('[role="status"]').exists()).toBe(false);
  expect(s.wrapper.text()).not.toContain('Overdraw Synthetic source');
  expect(mocks.submit).not.toHaveBeenCalled();

  await s.button('dialogs.loanPayment.recordButton').trigger('click');
  expect(mocks.submit).toHaveBeenCalledOnce();
  expect(mocks.submit.mock.calls[0]?.[0]).toMatchObject({
    form: { amount: 3.75, targetAmount: 3.75, account: { id: sourceId }, toAccount: { id: loanAccountId } },
  });

  s.pending.value = true;
  await nextTick();
  expect(s.amount().element).toBe(amount);
  expect(s.fill().element).toBe(fill);
  expect(amount).toHaveProperty('value', '3.75');
  expect(amount).toHaveProperty('disabled', true);
  expect(fill).toHaveProperty('disabled', true);
  const loading = s.button('dialogs.manageTransaction.form.loadingButton');
  expect(loading.element).toHaveProperty('disabled', true);
  loading.element.click();
  fill.click();
  expect(mocks.submit).toHaveBeenCalledOnce();
  expect(s.wrapper.find('[role="status"]').exists()).toBe(false);

  s.pending.value = false;
  await nextTick();
  expect(s.amount().element).toBe(amount);
  expect(amount).toHaveProperty('value', '3.75');
  expect(amount).toHaveProperty('disabled', false);
  expect(s.button('dialogs.loanPayment.recordButton').element).toBe(loading.element);
  expect(mocks.submit).toHaveBeenCalledOnce();
  await s.amount().setValue('4.00');
  expect(s.amount().element).toHaveProperty('value', '4');
  expect(mocks.submit).toHaveBeenCalledOnce();
});
