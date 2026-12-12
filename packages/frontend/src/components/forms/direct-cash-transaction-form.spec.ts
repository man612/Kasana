import PickTransactionDialog from '@/components/dialogs/pick-transaction-dialog.vue';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import DateField from '@/components/fields/date-field.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import { Checkbox } from '@/components/lib/ui/checkbox';
import { PillTabs } from '@/components/lib/ui/pill-tabs';
import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_STATUSES,
  ACCOUNT_TYPES,
  NONEXISTENT_ID,
  PAYMENT_TYPES,
  PORTFOLIO_TYPE,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type AccountModel,
  type PortfolioModel,
  type RecordId,
  type TransactionModel,
} from '@bt/shared/types';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import DirectCashTransactionForm from './direct-cash-transaction-form.vue';

const mocks = vi.hoisted(() => ({
  direct: vi.fn(),
  deposit: vi.fn(),
  withdrawal: vi.fn(),
  link: vi.fn(),
  format: vi.fn(),
  notify: vi.fn(),
  refetch: vi.fn(),
}));
const at = new Date('2026-01-01T12:00:00.000Z');
const noLogo = { logoDomain: null, logoInitials: null, logoColor: null, logoIcon: null, logoImageId: null };
const bank: AccountModel = {
  ...noLogo,
  id: '00000000-0000-4000-8000-000000000011' as RecordId,
  name: 'Synthetic bank',
  currencyCode: 'EUR',
  userId: 1,
  type: ACCOUNT_TYPES.system,
  initialBalance: 0,
  refInitialBalance: 0,
  currentBalance: 0,
  refCurrentBalance: 0,
  creditLimit: 0,
  refCreditLimit: 0,
  accountCategory: ACCOUNT_CATEGORIES.general,
  defaultPaymentType: null,
  status: ACCOUNT_STATUSES.active,
  excludeFromStats: false,
};
const txId = '00000000-0000-4000-8000-000000000091' as RecordId;
const idr = { currencyCode: 'IDR', currency: { code: 'IDR' } };
const usd = { currencyCode: 'USD', currency: { code: 'USD' } };
const portfolio: PortfolioModel = {
  ...noLogo,
  id: '00000000-0000-4000-8000-000000000021',
  name: 'Synthetic portfolio',
  userId: 1,
  portfolioType: PORTFOLIO_TYPE.investment,
  description: null,
  displayCurrencyCode: 'IDR',
  isEnabled: true,
  createdAt: at,
  updatedAt: at,
  deletedAt: null,
};
const amount = 1234.56;

vi.mock('pinia', async (importOriginal) => ({
  ...(await importOriginal<typeof import('pinia')>()),
  storeToRefs: (store: Record<string, unknown>) => store,
}));
vi.mock('@/stores/accounts', async () => {
  const { ref } = await import('vue');
  return {
    useAccountsStore: () => ({
      txTargetableSourceAccountsActiveFirst: ref([bank]),
      accountsRecord: ref({ [bank.id]: bank }),
      refetchAccounts: mocks.refetch,
    }),
  };
});
vi.mock('@/stores/currencies', async () => {
  const { ref } = await import('vue');
  return { useCurrenciesStore: () => ({ baseCurrency: ref(idr), currencies: ref([idr, usd]) }) };
});
vi.mock('@/composable', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/composable')>()),
  useFormatCurrency: () => ({ formatAmountByCurrencyCode: mocks.format }),
}));
vi.mock('@/composable/use-account-dropdown-prefs', () => ({
  useAccountDropdownPrefs: () => ({ resolveDefaultAccount: () => null }),
}));
vi.mock('@/composable/data-queries/use-portfolio-currency-sorting', async () => {
  const { ref } = await import('vue');
  return {
    usePortfolioCurrencySorting: () => ({
      balancesByCurrency: ref(new Map([['USD', 100]])),
      sortedCurrencies: ref([idr, usd]),
      currencyLabel: (currency: typeof idr) => currency.currencyCode,
    }),
  };
});
vi.mock('@/composable/data-queries/portfolio-transfers', async () => {
  const { ref } = await import('vue');
  const mutation = (mutateAsync: typeof mocks.direct) => () => ({ mutateAsync, isPending: ref(false) });
  return {
    useCreateDirectCashTransaction: mutation(mocks.direct),
    useAccountToPortfolioTransfer: mutation(mocks.deposit),
    usePortfolioToAccountTransfer: mutation(mocks.withdrawal),
    useLinkTransactionToPortfolio: mutation(mocks.link),
  };
});
vi.mock('@/components/notification-center', () => ({
  NotificationType: { success: 'success', error: 'error' },
  useNotificationCenter: () => ({ addNotification: mocks.notify }),
}));

const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));
beforeEach(() => {
  vi.clearAllMocks();
  for (const mutation of [mocks.direct, mocks.deposit, mocks.withdrawal, mocks.link]) {
    mutation.mockResolvedValue(undefined);
  }
  mocks.format.mockImplementation((value: number, currency: string) => `${currency}:${value}`);
});

const mountForm = () => {
  const host = document.createElement('div');
  document.body.append(host);
  const wrapper = mount(DirectCashTransactionForm, {
    attachTo: host,
    props: { portfolioId: portfolio.id, portfolio },
    global: {
      plugins: [
        createI18n({
          legacy: false,
          locale: 'en',
          missingWarn: false,
          fallbackWarn: false,
          messages: {
            en: {
              forms: {
                directCashTransaction: {
                  linkedTransactionLabel: 'Linked account',
                  linkExistingTransaction: 'Link existing transaction',
                  confirmDialog: {
                    title: 'Transfer preview',
                    description: '{action}: {amount} from {from} to {to}',
                    actionDeposit: 'Deposit',
                    actionWithdrawal: 'Withdraw',
                    cancelButton: 'Cancel preview',
                    confirmButton: 'Confirm preview',
                  },
                },
              },
            },
          },
        }),
      ],
      // Stub input widgets, not the form, validation, i18n or alert dialog.
      stubs: {
        PillTabs: true,
        AccountSelectField: true,
        SelectField: true,
        FormattedAmountField: true,
        DateField: true,
        TextareaField: true,
        PickTransactionDialog: true,
        TransactionRecord: true,
        HintIcon: true,
        Checkbox: true,
        Separator: true,
      },
    },
  });
  cleanup.push(() => {
    wrapper.unmount();
    host.remove();
  });
  return wrapper;
};

type Wrapper = ReturnType<typeof mountForm>;
const dialog = () => document.querySelector('[role="alertdialog"][data-state="open"]');
const clickDialog = (label: string) => {
  const button = Array.from(dialog()?.querySelectorAll('button') ?? []).find((b) => b.textContent?.trim() === label);
  expect(button).toBeDefined();
  button!.click();
};
const noMutations = () => {
  for (const mutation of [mocks.direct, mocks.deposit, mocks.withdrawal, mocks.link])
    expect(mutation).not.toHaveBeenCalled();
};
const setOperation = async (wrapper: Wrapper, operation: 'deposit' | 'withdrawal') => {
  wrapper.findAllComponents(PillTabs)[0]!.vm.$emit('update:modelValue', operation);
  await nextTick();
};
const setTransfer = async (wrapper: Wrapper) => {
  wrapper.findAllComponents(PillTabs)[1]!.vm.$emit('update:modelValue', 'transfer');
  await nextTick();
};
const submit = async (wrapper: Wrapper) => {
  await wrapper.get('form').trigger('submit');
  await flushPromises();
};

const linkedExample = (operation: 'deposit' | 'withdrawal'): TransactionModel => ({
  id: txId,
  accountId: operation === 'deposit' ? bank.id : NONEXISTENT_ID,
  amount,
  currencyCode: 'USD',
  refAmount: amount,
  note: '',
  externalUrl: null,
  externalReference: null,
  location: null,
  time: at,
  userId: 1,
  creatorSnapshot: null,
  transactionType: operation === 'deposit' ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income,
  paymentType: PAYMENT_TYPES.bankTransfer,
  categoryId: NONEXISTENT_ID,
  accountType: bank.type,
  refCurrencyCode: 'USD',
  transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
  transferId: NONEXISTENT_ID,
  originalId: '',
  externalData: {},
  commissionRate: 0,
  refCommissionRate: 0,
  cashbackAmount: 0,
  originalAmount: null,
  originalCurrencyCode: null,
  refundLinked: false,
  isPlanned: false,
  createdAt: at,
  updatedAt: at,
});

describe('direct cash transaction confirmation ownership', () => {
  it.each([
    { operation: 'deposit', linked: true, account: 'Synthetic bank', currency: 'USD' },
    { operation: 'withdrawal', linked: true, account: 'Linked account', currency: 'USD' },
    { operation: 'deposit', linked: false, account: 'Synthetic bank', currency: 'EUR' },
    { operation: 'withdrawal', linked: false, account: 'Synthetic bank', currency: 'USD' },
  ] as const)('$operation linked=$linked previews, cancels and confirms only the intended mutation', async (row) => {
    const wrapper = mountForm();
    await setOperation(wrapper, row.operation);
    await setTransfer(wrapper);
    if (row.linked) {
      const picker = wrapper.getComponent(PickTransactionDialog);
      const tx = linkedExample(row.operation);
      picker.vm.$emit('select', tx);
      picker.vm.$emit('update:open', false);
      picker.vm.$emit('closed');
      await nextTick();
    } else {
      wrapper.getComponent(AccountSelectField).vm.$emit('update:modelValue', bank);
      await nextTick();
      if (row.operation === 'withdrawal') {
        wrapper.getComponent({ name: 'SelectField' }).vm.$emit('update:modelValue', usd);
        await nextTick();
      }
      wrapper.getComponent(FormattedAmountField).vm.$emit('update:modelValue', amount);
      await nextTick();
    }
    await submit(wrapper);
    await vi.waitFor(() => expect(dialog()).not.toBeNull());
    noMutations();
    expect(mocks.format).toHaveBeenLastCalledWith(amount, row.currency);
    const from = row.operation === 'deposit' ? row.account : portfolio.name;
    const to = row.operation === 'deposit' ? portfolio.name : row.account;
    const action = row.operation === 'deposit' ? 'Deposit' : 'Withdraw';
    expect(dialog()?.textContent).toContain(`${action}: ${row.currency}:${amount} from ${from} to ${to}`);
    clickDialog('Cancel preview');
    await vi.waitFor(() => expect(dialog()).toBeNull());
    noMutations();
    expect(wrapper.emitted('success')).toBeUndefined();
    await submit(wrapper);
    await vi.waitFor(() => expect(dialog()).not.toBeNull());
    clickDialog('Confirm preview');
    await flushPromises();
    const expected = row.linked ? mocks.link : row.operation === 'deposit' ? mocks.deposit : mocks.withdrawal;
    expect(expected).toHaveBeenCalledTimes(1);
    if (row.linked) {
      expect(expected).toHaveBeenCalledWith({ transactionId: txId, portfolioId: portfolio.id, affectsCash: true });
    } else {
      expect(expected).toHaveBeenCalledWith({
        portfolioId: portfolio.id,
        accountId: bank.id,
        amount: String(amount),
        date: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
        description: undefined,
        ...(row.operation === 'withdrawal' ? { currencyCode: 'USD' } : {}),
      });
    }
    for (const mutation of [mocks.direct, mocks.deposit, mocks.withdrawal, mocks.link]) {
      if (mutation !== expected) expect(mutation).not.toHaveBeenCalled();
    }
    expect(wrapper.emitted('success')).toHaveLength(1);
  });

  it.each(['deposit', 'withdrawal'] as const)('direct %s bypasses transfer confirmation', async (operation) => {
    const wrapper = mountForm();
    await setOperation(wrapper, operation);
    wrapper.getComponent(FormattedAmountField).vm.$emit('update:modelValue', amount);
    await nextTick();
    await submit(wrapper);
    expect(dialog()).toBeNull();
    expect(mocks.format).not.toHaveBeenCalled();
    expect(mocks.direct).toHaveBeenCalledExactlyOnceWith({
      portfolioId: portfolio.id,
      type: operation,
      amount: String(amount),
      currencyCode: 'IDR',
      date: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
      description: undefined,
      isAdjustment: false,
    });
    for (const mutation of [mocks.deposit, mocks.withdrawal, mocks.link]) expect(mutation).not.toHaveBeenCalled();
    expect(wrapper.emitted('success')).toHaveLength(1);
  });

  it('defers picked identity until close, clears stale intent on mode reset, and preserves the cash-reflection flag', async () => {
    const wrapper = mountForm();
    await setTransfer(wrapper);
    let picker = wrapper.getComponent(PickTransactionDialog);
    expect(picker.props('transactionType')).toBe(TRANSACTION_TYPES.expense);
    picker.vm.$emit('select', linkedExample('deposit'));
    await nextTick();
    expect(wrapper.findComponent({ name: 'TransactionRecord' }).exists()).toBe(false);
    await submit(wrapper);
    expect(dialog()).toBeNull();
    noMutations();

    await setOperation(wrapper, 'withdrawal');
    await setTransfer(wrapper);
    picker = wrapper.getComponent(PickTransactionDialog);
    expect(picker.props('transactionType')).toBe(TRANSACTION_TYPES.income);
    picker.vm.$emit('closed');
    await nextTick();
    expect(wrapper.findComponent({ name: 'TransactionRecord' }).exists()).toBe(false);

    picker.vm.$emit('select', linkedExample('withdrawal'));
    picker.vm.$emit('update:open', false);
    await nextTick();
    expect(wrapper.findComponent({ name: 'TransactionRecord' }).exists()).toBe(false);
    picker.vm.$emit('closed');
    await nextTick();
    expect(wrapper.findComponent({ name: 'TransactionRecord' }).exists()).toBe(true);
    wrapper.getComponent(Checkbox).vm.$emit('update:modelValue', true);
    await nextTick();
    await submit(wrapper);
    await vi.waitFor(() => expect(dialog()).not.toBeNull());
    expect(dialog()?.textContent).toContain('Withdraw: USD:1234.56 from Synthetic portfolio to Linked account');
    noMutations();
    clickDialog('Confirm preview');
    await flushPromises();
    expect(mocks.link).toHaveBeenCalledExactlyOnceWith({
      transactionId: txId,
      portfolioId: portfolio.id,
      affectsCash: false,
    });
    expect(mocks.refetch).toHaveBeenCalledTimes(1);
  });

  it('keeps the direct minimum and UTC day; an error does not clear the retained input or emit success', async () => {
    const wrapper = mountForm();
    wrapper.getComponent(DateField).vm.$emit('update:modelValue', new Date('2026-01-04T00:05:00.000Z'));
    const field = wrapper.getComponent(FormattedAmountField);
    field.vm.$emit('update:modelValue', 0.001);
    await nextTick();
    await submit(wrapper);
    expect(dialog()).toBeNull();
    noMutations();
    expect(wrapper.emitted('success')).toBeUndefined();

    field.vm.$emit('update:modelValue', 0.01);
    await nextTick();
    mocks.direct.mockRejectedValueOnce(new Error('Synthetic request rejection'));
    await submit(wrapper);
    expect(mocks.direct).toHaveBeenCalledExactlyOnceWith({
      portfolioId: portfolio.id,
      type: 'deposit',
      amount: '0.01',
      currencyCode: 'IDR',
      date: '2026-01-04',
      description: undefined,
      isAdjustment: false,
    });
    expect(mocks.notify).toHaveBeenCalledExactlyOnceWith({ text: 'Synthetic request rejection', type: 'error' });
    expect(field.props('modelValue')).toBe(0.01);
    expect(wrapper.emitted('success')).toBeUndefined();
    expect(dialog()).toBeNull();

    await submit(wrapper);
    expect(mocks.direct).toHaveBeenCalledTimes(2);
    expect(mocks.direct.mock.calls[0]).toEqual(mocks.direct.mock.calls[1]);
    expect(wrapper.emitted('success')).toHaveLength(1);
    expect(field.props('modelValue')).toBeNull();
    expect(mocks.refetch).not.toHaveBeenCalled();
  });

  it('preserves the manual transfer draft until close, swaps only the visible row, and restores the same controls on clear', async () => {
    const wrapper = mountForm();
    await setTransfer(wrapper);
    const form = wrapper.get('form');
    const picker = wrapper.getComponent(PickTransactionDialog);
    const opener = () =>
      form.findAll<HTMLButtonElement>('button').find((b) => b.text() === 'Link existing transaction')!;
    expect(opener().element.type).toBe('button');
    expect(picker.props('open')).toBe(false);

    const manualField = wrapper.getComponent(FormattedAmountField);
    expect(manualField.props('disabled')).toBe(true);
    wrapper.getComponent(AccountSelectField).vm.$emit('update:modelValue', bank);
    await nextTick();
    expect(manualField.props('disabled')).toBe(false);
    expect(manualField.props('currencyCode')).toBe('EUR');
    manualField.vm.$emit('update:modelValue', 15.25);
    await nextTick();
    expect(manualField.props('modelValue')).toBe(15.25);

    const originalOpener = opener().element;
    originalOpener.focus();
    await opener().trigger('click');
    expect(picker.props('open')).toBe(true);
    expect(document.activeElement).toBe(originalOpener);
    expect(wrapper.find('.lajur-flow-row .lajur-flow-row').exists()).toBe(false);
    expect(form.findAll('.lajur-flow-row')).toHaveLength(1);

    const tx = linkedExample('deposit');
    picker.vm.$emit('select', tx);
    picker.vm.$emit('update:open', false);
    await nextTick();
    expect(picker.props('open')).toBe(false);
    expect(opener().element).toBe(originalOpener);
    expect(manualField.props('modelValue')).toBe(15.25);
    expect(wrapper.findComponent({ name: 'TransactionRecord' }).exists()).toBe(false);
    noMutations();

    picker.vm.$emit('closed');
    await nextTick();
    expect(originalOpener.isConnected).toBe(false);
    expect(form.findAll('.lajur-flow-row')).toHaveLength(1);
    expect(wrapper.getComponent({ name: 'TransactionRecord' }).props('tx')).toEqual(tx);
    expect(wrapper.getComponent(Checkbox).props('modelValue')).toBe(false);
    const clear = form.get<HTMLButtonElement>('.lajur-flow-row button');
    expect(clear.element.type).toBe('button');
    await clear.trigger('click');
    expect(wrapper.findComponent({ name: 'TransactionRecord' }).exists()).toBe(false);
    const restored = wrapper.getComponent(FormattedAmountField);
    expect(restored.props('modelValue')).toBe(15.25);
    expect(restored.props('currencyCode')).toBe('EUR');
    noMutations();

    await wrapper.setProps({ disabled: true });
    expect(opener().element.disabled).toBe(true);
    expect(restored.props('disabled')).toBe(true);
  });
});
