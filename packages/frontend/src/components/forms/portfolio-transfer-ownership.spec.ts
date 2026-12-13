import PickTransactionDialog from '@/components/dialogs/pick-transaction-dialog.vue';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import DateField from '@/components/fields/date-field.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import TextareaField from '@/components/fields/textarea-field.vue';
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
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
  type UserCurrencyModel,
} from '@bt/shared/types';
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick } from 'vue';
import { createI18n } from 'vue-i18n';

import PortfolioTransferForm from './portfolio-transfer-form.vue';

const mocks = vi.hoisted(() => ({
  create: vi.fn(),
  deposit: vi.fn(),
  withdrawal: vi.fn(),
  link: vi.fn(),
  format: vi.fn(),
  notify: vi.fn(),
  refetch: vi.fn(),
}));
const at = new Date('2026-01-02T00:15:00.000Z');
const noLogo = { logoDomain: null, logoInitials: null, logoColor: null, logoIcon: null, logoImageId: null };
const bank: AccountModel = {
  ...noLogo,
  id: '00000000-0000-4000-8000-000000000011' as RecordId,
  name: 'Synthetic EUR bank',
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
const model = (currencyCode: string): UserCurrencyModel => ({
  id: NONEXISTENT_ID,
  userId: 1,
  currencyCode,
  exchangeRate: 1,
  liveRateUpdate: false,
  isDefaultCurrency: currencyCode === 'IDR',
  currency: { code: currencyCode, currency: currencyCode, digits: 2, number: 0, isDisabled: false },
});
const idr = model('IDR');
const eur = model('EUR');
const usd = model('USD');
const source: PortfolioModel = {
  ...noLogo,
  id: '00000000-0000-4000-8000-000000000021',
  name: 'Synthetic origin portfolio',
  userId: 1,
  portfolioType: PORTFOLIO_TYPE.investment,
  description: null,
  displayCurrencyCode: 'IDR',
  isEnabled: true,
  createdAt: at,
  updatedAt: at,
  deletedAt: null,
};
const destination: PortfolioModel = {
  ...source,
  id: '00000000-0000-4000-8000-000000000022',
  name: 'Synthetic destination portfolio',
};
const txId = '00000000-0000-4000-8000-000000000091' as RecordId;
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
  return { useCurrenciesStore: () => ({ baseCurrency: ref(idr), currencies: ref([idr, eur, usd]) }) };
});
vi.mock('@/composable/data-queries/portfolios', async () => {
  const { ref } = await import('vue');
  return { usePortfolios: () => ({ data: ref([source, destination]) }) };
});
vi.mock('@/composable/data-queries/use-portfolio-currency-sorting', async () => {
  const { ref } = await import('vue');
  return {
    usePortfolioCurrencySorting: () => ({
      balancesByCurrency: ref(new Map([['USD', 100]])),
      sortedCurrencies: ref([idr, eur, usd]),
      currencyLabel: (currency: UserCurrencyModel) => currency.currencyCode,
    }),
  };
});
vi.mock('@/composable/data-queries/portfolio-transfers', async () => {
  const { ref } = await import('vue');
  const mutation = (mutateAsync: typeof mocks.create) => () => ({ mutateAsync, isPending: ref(false) });
  return {
    useCreatePortfolioTransfer: mutation(mocks.create),
    useAccountToPortfolioTransfer: mutation(mocks.deposit),
    usePortfolioToAccountTransfer: mutation(mocks.withdrawal),
    useLinkTransactionToPortfolio: mutation(mocks.link),
  };
});
vi.mock('@/components/notification-center', () => ({
  NotificationType: { success: 'success', error: 'error' },
  useNotificationCenter: () => ({ addNotification: mocks.notify }),
}));
vi.mock('@/js/helpers', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/js/helpers')>()),
  formatUIAmount: mocks.format,
}));

const mutations = [mocks.create, mocks.deposit, mocks.withdrawal, mocks.link];
const cleanup: Array<() => void> = [];
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));
beforeEach(() => {
  vi.resetAllMocks();
  for (const mutation of mutations) mutation.mockResolvedValue(undefined);
  mocks.format.mockImplementation((value: number, { currency }: { currency: string }) => `${currency}:${value}`);
});

const fixture = (context: 'portfolio' | 'account', { nativeManualFields = false } = {}) => {
  const host = document.createElement('div');
  document.body.append(host);
  const wrapper = mount(PortfolioTransferForm, {
    attachTo: host,
    props: { context, initialPortfolio: source, initialAccount: bank, formId: 'synthetic-transfer-form' },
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
                portfolioTransfer: {
                  linkedTransactionLabel: 'Linked account',
                  amountLabel: 'Amount',
                  amountLabelWithCurrency: 'Amount ({currency})',
                  amountPlaceholder: 'Enter amount',
                  dateLabel: 'Transfer date',
                  descriptionLabel: 'Memo',
                  descriptionPlaceholder: 'Add synthetic memo',
                  confirmDialog: {
                    title: 'Synthetic transfer preview',
                    description: '{action}: {amount} from {from} to {to}',
                    actionTransfer: 'Transfer',
                    actionDeposit: 'Deposit',
                    actionWithdrawal: 'Withdrawal',
                    cancelButton: 'Cancel preview',
                    confirmButton: 'Confirm preview',
                  },
                },
              },
            },
          },
        }),
      ],
      stubs: {
        AccountSelectField: true,
        SelectField: true,
        FormattedAmountField: !nativeManualFields,
        DateField: !nativeManualFields,
        TextareaField: !nativeManualFields,
        PickTransactionDialog: true,
        TransactionRecord: true,
      },
    },
  });
  cleanup.push(() => {
    wrapper.unmount();
    host.remove();
  });
  const select = (suffix: string) =>
    wrapper.findAllComponents({ name: 'SelectField' }).find((field) => field.props('label')?.endsWith(`.${suffix}`))!;
  const submit = async () => {
    await wrapper.get('form').trigger('submit');
    await flushPromises();
  };
  return { wrapper, select, submit };
};

const dialog = () => document.querySelector('[role="alertdialog"][data-state="open"]');
const dialogClick = (label: string) => {
  const button = Array.from(dialog()?.querySelectorAll('button') ?? []).find((b) => b.textContent?.trim() === label);
  expect(button).toBeDefined();
  button!.click();
};

const transaction = (direction: TRANSACTION_TYPES, accountId: RecordId): TransactionModel => ({
  id: txId,
  accountId,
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
  transactionType: direction,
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

describe('portfolio transfer endpoint and confirmation contracts', () => {
  it.each([
    {
      context: 'portfolio',
      kind: 'portfolio-to-portfolio',
      action: 'Transfer',
      from: source,
      to: destination,
      currency: 'USD',
    },
    {
      context: 'portfolio',
      kind: 'portfolio-to-account',
      action: 'Withdrawal',
      from: source,
      to: bank,
      currency: 'USD',
    },
    {
      context: 'account',
      kind: 'account-to-portfolio',
      action: 'Deposit',
      from: bank,
      to: destination,
      currency: 'EUR',
    },
  ] as const)('$kind keeps paired roles and a no-write preview before exact acceptance', async (row) => {
    const { wrapper, select, submit } = fixture(row.context);
    expect(wrapper.get('form').attributes('id')).toBe('synthetic-transfer-form');

    const typeField = select('transferTypeLabel');
    expect(typeField.props('values').map((option: { value: string }) => option.value)).toEqual(
      row.context === 'portfolio' ? ['portfolio-to-portfolio', 'portfolio-to-account'] : ['account-to-portfolio'],
    );
    const chosenType = typeField.props('values').find((option: { value: string }) => option.value === row.kind);
    typeField.vm.$emit('update:modelValue', chosenType);
    await nextTick();

    if (row.context === 'portfolio') {
      expect(select('fromPortfolioLabel').props('disabled')).toBe(true);
      expect(select('fromPortfolioLabel').props('modelValue')).toEqual(source);
    } else {
      const accountField = wrapper.getComponent(AccountSelectField);
      expect(accountField.props('disabled')).toBe(true);
      expect(accountField.props('modelValue')).toEqual(bank);
      expect(select('currencyLabel')).toBeUndefined();
    }

    if (row.kind === 'portfolio-to-account') {
      wrapper.getComponent(AccountSelectField).vm.$emit('update:modelValue', bank);
    } else {
      const to = select('toPortfolioLabel');
      expect(to.props('values').map((p: PortfolioModel) => p.id)).toEqual(
        row.context === 'portfolio' ? [destination.id] : [source.id, destination.id],
      );
      to.vm.$emit('update:modelValue', destination);
    }
    await nextTick();
    if (row.kind === 'portfolio-to-portfolio') {
      expect(
        select('fromPortfolioLabel')
          .props('values')
          .map((p: PortfolioModel) => p.id),
      ).toEqual([source.id]);
    }
    wrapper.getComponent(FormattedAmountField).vm.$emit('update:modelValue', 0.001);
    await nextTick();
    await submit();
    expect(dialog()).toBeNull();

    wrapper.getComponent(FormattedAmountField).vm.$emit('update:modelValue', amount);
    wrapper.getComponent(DateField).vm.$emit('update:modelValue', at);
    wrapper.getComponent(TextareaField).vm.$emit('update:modelValue', 'synthetic memo');
    await nextTick();
    await submit();
    await vi.waitFor(() => expect(dialog()).not.toBeNull());
    expect(dialog()?.textContent).toContain(
      `${row.action}: ${row.currency}:${amount} from ${row.from.name} to ${row.to.name}`,
    );
    for (const mutation of mutations) expect(mutation).not.toHaveBeenCalled();
    await vi.waitFor(() => expect(document.activeElement?.textContent?.trim()).toBe('Cancel preview'));

    dialogClick('Cancel preview');
    await vi.waitFor(() => expect(dialog()).toBeNull());
    for (const mutation of mutations) expect(mutation).not.toHaveBeenCalled();
    expect(wrapper.emitted('success')).toBeUndefined();

    await submit();
    await vi.waitFor(() => expect(dialog()).not.toBeNull());
    dialogClick('Confirm preview');
    await flushPromises();
    const fields = { amount: String(amount), date: '2026-01-02', description: 'synthetic memo' };
    const selectedMutation =
      row.kind === 'portfolio-to-portfolio'
        ? mocks.create
        : row.kind === 'portfolio-to-account'
          ? mocks.withdrawal
          : mocks.deposit;
    const expected =
      row.kind === 'portfolio-to-portfolio'
        ? { ...fields, fromPortfolioId: source.id, toPortfolioId: destination.id, currencyCode: 'USD' }
        : row.kind === 'portfolio-to-account'
          ? { ...fields, portfolioId: source.id, accountId: bank.id, currencyCode: 'USD' }
          : { ...fields, portfolioId: destination.id, accountId: bank.id };
    expect(selectedMutation).toHaveBeenCalledExactlyOnceWith(expected);
    for (const mutation of mutations) if (mutation !== selectedMutation) expect(mutation).not.toHaveBeenCalled();
    expect(mocks.refetch).toHaveBeenCalledTimes(1);
    expect(wrapper.emitted('success')).toHaveLength(1);
  });

  it.each([
    {
      context: 'portfolio',
      kind: 'portfolio-to-account',
      direction: TRANSACTION_TYPES.income,
      account: NONEXISTENT_ID,
    },
    { context: 'account', kind: 'account-to-portfolio', direction: TRANSACTION_TYPES.expense, account: bank.id },
  ] as const)('$kind links existing transfer id (not a new write shape) after preview', async (row) => {
    const { wrapper, select, submit } = fixture(row.context);
    if (row.context === 'portfolio') {
      const kind = select('transferTypeLabel');
      kind.vm.$emit(
        'update:modelValue',
        kind.props('values').find(({ value }: { value: string }) => value === row.kind),
      );
    } else {
      select('toPortfolioLabel').vm.$emit('update:modelValue', destination);
    }
    await nextTick();

    const picker = wrapper.getComponent(PickTransactionDialog);
    const openLink = async () => {
      const launch = wrapper
        .findAll('button')
        .find((button) => button.text() === 'forms.portfolioTransfer.linkExistingTransaction');
      expect(launch).toBeDefined();
      await launch!.trigger('click');
      expect(picker.props('open')).toBe(true);
      expect(picker.props('transactionType')).toBe(row.direction);
    };
    await openLink();
    picker.vm.$emit('select', transaction(row.direction, row.account));
    picker.vm.$emit('update:open', false);
    await nextTick();
    // This form intentionally accepts on select, unlike the separate Direct Cash nested-close flow.
    expect(wrapper.findComponent(FormattedAmountField).exists()).toBe(false);
    expect(picker.props('open')).toBe(false);
    expect(wrapper.getComponent(TransactionRecord).props()).toMatchObject({
      tx: { id: txId, accountId: row.account, amount, currencyCode: 'USD' },
      asButton: false,
    });
    const clearButton = wrapper.findAll('button').find((button) => button.find('svg.lucide-x').exists());
    expect(clearButton).toBeDefined();
    await clearButton!.trigger('click');
    expect(wrapper.findComponent(TransactionRecord).exists()).toBe(false);
    expect(wrapper.findComponent(FormattedAmountField).exists()).toBe(true);
    for (const mutation of mutations) expect(mutation).not.toHaveBeenCalled();
    await openLink();
    picker.vm.$emit('select', transaction(row.direction, row.account));
    picker.vm.$emit('update:open', false);
    await nextTick();
    await submit();
    await vi.waitFor(() => expect(dialog()).not.toBeNull());
    const preview =
      row.context === 'portfolio'
        ? `Withdrawal: USD:${amount} from ${source.name} to Linked account`
        : `Deposit: USD:${amount} from ${bank.name} to ${destination.name}`;
    expect(dialog()?.textContent).toContain(preview);
    for (const mutation of mutations) expect(mutation).not.toHaveBeenCalled();

    if (row.context === 'account') {
      mocks.link.mockRejectedValueOnce(new Error('Synthetic link failure'));
      dialogClick('Confirm preview');
      await flushPromises();
      expect(mocks.notify).toHaveBeenCalledExactlyOnceWith({ text: 'Synthetic link failure', type: 'error' });
      expect(wrapper.emitted('success')).toBeUndefined();
      expect(mocks.refetch).not.toHaveBeenCalled();
      expect(wrapper.findComponent(FormattedAmountField).exists()).toBe(false);
      await submit();
      await vi.waitFor(() => expect(dialog()).not.toBeNull());
    }
    dialogClick('Confirm preview');
    await flushPromises();
    const linkedPayload = {
      transactionId: txId,
      portfolioId: row.context === 'portfolio' ? source.id : destination.id,
    };
    expect(mocks.link.mock.calls).toEqual(
      row.context === 'portfolio' ? [[linkedPayload]] : [[linkedPayload], [linkedPayload]],
    );
    for (const mutation of mutations) if (mutation !== mocks.link) expect(mutation).not.toHaveBeenCalled();
    expect(wrapper.emitted('success')).toHaveLength(1);
  });
});

describe('portfolio transfer manual detail controls', () => {
  it('preserves native amount focus, valid draft, realtime memo height and currency switching without writing', async () => {
    const { wrapper, select, submit } = fixture('portfolio', { nativeManualFields: true });
    select('toPortfolioLabel').vm.$emit('update:modelValue', destination);
    await nextTick();

    const money = wrapper.get<HTMLInputElement>('input[placeholder="Enter amount"]');
    const date = wrapper.get<HTMLInputElement>('input[type="date"]');
    const memo = wrapper.get<HTMLTextAreaElement>('textarea[placeholder="Add synthetic memo"]');
    const currency = select('currencyLabel');
    expect(currency.props('modelValue')).toEqual(usd);
    expect(wrapper.text()).toContain('Amount (USD)');
    expect(money.element.compareDocumentPosition(date.element)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
    expect(date.element.compareDocumentPosition(memo.element)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);

    money.element.focus();
    await money.setValue('-1,25');
    await submit();
    expect(dialog()).toBeNull();
    await money.setValue('1.234,56');
    expect(money.element.value).toBe('1.234,56');
    expect(money.element.selectionStart).toBe(money.element.value.length);
    currency.vm.$emit('update:modelValue', idr);
    await nextTick();
    expect(document.activeElement).toBe(money.element);
    expect(wrapper.text()).toContain('Amount (Rp)');
    expect(money.element.value).toBe('1.234,56');

    const syntheticDate = '2026-01-08';
    await date.setValue(syntheticDate);
    expect(date.element.value).toBe(syntheticDate);
    expect(memo.element.rows).toBe(1);
    memo.element.style.lineHeight = '24px';
    memo.element.style.padding = '2px 0';
    Object.defineProperties(memo.element, {
      scrollHeight: { configurable: true, value: 120 },
      clientHeight: { configurable: true, value: 38 },
      offsetHeight: { configurable: true, value: 40 },
    });
    await memo.setValue('Synthetic notes\nline 2\nline 3\nline 4');
    expect(memo.element.style.height).toBe('78px');
    expect(memo.element.style.overflowY).toBe('auto');

    await wrapper.setProps({ disabled: true });
    expect(currency.props('disabled')).toBe(true);
    expect([money.element.disabled, date.element.disabled, memo.element.disabled]).toEqual([true, true, true]);
    await wrapper.setProps({ disabled: false });
    expect([money.element.disabled, date.element.disabled, memo.element.disabled]).toEqual([false, false, false]);
    expect([money.element.value, date.element.value, memo.element.value]).toEqual([
      '1.234,56',
      syntheticDate,
      'Synthetic notes\nline 2\nline 3\nline 4',
    ]);
    for (const mutation of mutations) expect(mutation).not.toHaveBeenCalled();
  });

  it('unmounts the manual controls while linked, then restores the same native draft when clearing the link', async () => {
    const { wrapper, select } = fixture('portfolio', { nativeManualFields: true });
    const transfer = select('transferTypeLabel');
    transfer.vm.$emit(
      'update:modelValue',
      transfer.props('values').find(({ value }: { value: string }) => value === 'portfolio-to-account'),
    );
    await nextTick();
    wrapper.getComponent(AccountSelectField).vm.$emit('update:modelValue', bank);
    await nextTick();
    const money = () => wrapper.get<HTMLInputElement>('input[placeholder="Enter amount"]');
    const date = () => wrapper.get<HTMLInputElement>('input[type="date"]');
    const memo = () => wrapper.get<HTMLTextAreaElement>('textarea[placeholder="Add synthetic memo"]');
    await money().setValue('15,25');
    await date().setValue('2026-01-08');
    await memo().setValue('Retained unsubmitted memo');
    const originalInput = money().element;

    wrapper.getComponent(PickTransactionDialog).vm.$emit('select', transaction(TRANSACTION_TYPES.income, bank.id));
    await nextTick();
    expect(originalInput.isConnected).toBe(false);
    expect(select('currencyLabel')).toBeUndefined();
    expect(wrapper.find('input[type="date"]').exists()).toBe(false);
    expect(wrapper.find('textarea').exists()).toBe(false);
    const clear = wrapper.findAll('button').find((button) => button.find('svg.lucide-x').exists());
    expect(clear).toBeDefined();
    await clear!.trigger('click');
    expect(wrapper.findComponent(TransactionRecord).exists()).toBe(false);
    expect(select('currencyLabel').props('modelValue')).toEqual(usd);
    expect(money().element).not.toBe(originalInput);
    expect([money().element.value, date().element.value, memo().element.value]).toEqual([
      '15,25',
      '2026-01-08',
      'Retained unsubmitted memo',
    ]);
    for (const mutation of mutations) expect(mutation).not.toHaveBeenCalled();
  });
});
