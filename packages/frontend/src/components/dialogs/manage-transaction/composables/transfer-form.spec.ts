import { OUT_OF_WALLET_ACCOUNT_MOCK } from '@/common/const';
import { TRANSACTION_TYPES } from '@bt/shared/types';
import {
  ACCOUNTS,
  USER_CURRENCIES,
  buildExternalIncomeTransaction,
  buildExternalExpenseTransaction,
} from '@tests/mocks';
import { createPinia, defineStore, setActivePinia } from 'pinia';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { effectScope, nextTick, ref } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { useTransferFormLogic, type TransferDestinationType } from './transfer-form';

vi.mock('@/stores/accounts', () => ({
  useAccountsStore: defineStore('accounts', () => ({
    txTargetableAccountsActiveFirst: ref([ACCOUNTS[2]!, ACCOUNTS[3]!, ACCOUNTS[0]!]),
  })),
}));
vi.mock('@/stores/currencies', () => ({
  useCurrenciesStore: defineStore('currencies', () => ({
    currenciesMap: ref(Object.fromEntries(USER_CURRENCIES.map((currency) => [currency.currencyCode, currency]))),
  })),
}));

const scopes: ReturnType<typeof effectScope>[] = [];
afterEach(() => scopes.splice(0).forEach((scope) => scope.stop()));

function setup(options: { external?: boolean; income?: boolean; oppositeExternal?: boolean } = {}) {
  setActivePinia(createPinia());
  const account = ACCOUNTS[2]!;
  const other = ACCOUNTS[3]!;
  const euro = ACCOUNTS[0]!;
  const transaction = options.external
    ? options.income
      ? buildExternalIncomeTransaction()
      : buildExternalExpenseTransaction()
    : undefined;
  const oppositeTransaction = options.oppositeExternal ? buildExternalIncomeTransaction() : undefined;
  const form = ref<UI_FORM_STRUCT>({
    type: FORM_TYPES.transfer,
    account,
    toAccount: other,
    amount: 100,
    targetAmount: 100,
    category: null,
    time: new Date(2026, 0, 1),
    paymentType: null,
    refundedByTxs: undefined,
    refundsTx: undefined,
  });
  const isTransferTx = ref(true);
  const isRecordExternal = ref(!!options.external);
  const isOppositeTxExternal = ref(!!options.oppositeExternal);
  const linkedTransaction = ref<ReturnType<typeof buildExternalIncomeTransaction> | null>(null);
  const transferDestinationType = ref<TransferDestinationType>('account');
  const scope = effectScope();
  scopes.push(scope);
  const state = scope.run(() =>
    useTransferFormLogic({
      form,
      isTransferTx,
      isRecordExternal,
      isOppositeTxExternal,
      transaction,
      oppositeTransaction,
      linkedTransaction,
      transferDestinationType,
    }),
  )!;
  return { form, account, other, euro, isTransferTx, linkedTransaction, transferDestinationType, ...state };
}

describe('transfer form permissions and destination state', () => {
  it('keeps manual source and destination editable and resolves target currency', () => {
    const s = setup();
    expect(s.isTargetFieldVisible.value).toBe(true);
    expect(s.isTargetAmountFieldDisabled.value).toBe(false);
    expect(s.fromAccountFieldDisabled.value).toBe(false);
    expect(s.toAccountFieldDisabled.value).toBe(false);
    expect(s.targetCurrency.value?.currencyCode).toBe('UAH');
    expect(s.transferDestinationAccounts.value.map((a) => a.id)).not.toContain(s.account.id);
    s.form.value.toAccount = s.euro;
    expect(s.targetCurrency.value?.currencyCode).toBe('EUR');
  });
  it('clears the destination when the source changes to the same account', async () => {
    const s = setup();
    s.form.value.account = s.other;
    await nextTick();
    expect(s.form.value.toAccount).toBeUndefined();
    expect(s.transferDestinationAccounts.value.map((a) => a.id)).not.toContain(s.other.id);
  });
  it('locks the original source for an external expense, not the new destination', () => {
    const s = setup({ external: true });
    expect(s.fromAccountFieldDisabled.value).toBe(true);
    expect(s.toAccountFieldDisabled.value).toBe(false);
    expect(s.isTargetAmountFieldDisabled.value).toBe(false);
    s.isTransferTx.value = false;
    expect(s.isTargetFieldVisible.value).toBe(false);
    expect(s.fromAccountFieldDisabled.value).toBe(true);
    expect(s.toAccountFieldDisabled.value).toBe(true);
    expect(s.isTargetAmountFieldDisabled.value).toBe(true);
  });
  it('locks the original destination and amount for an external income', () => {
    const s = setup({ external: true, income: true });
    expect(s.fromAccountFieldDisabled.value).toBe(false);
    expect(s.toAccountFieldDisabled.value).toBe(true);
    expect(s.isTargetAmountFieldDisabled.value).toBe(true);
  });
  it('protects the external income leg of a saved pair', () => {
    const s = setup({ oppositeExternal: true });
    expect(s.toAccountFieldDisabled.value).toBe(true);
    expect(s.isTargetAmountFieldDisabled.value).toBe(true);
  });
  it('disables the out-of-wallet destination amount', () => {
    const s = setup();
    s.form.value.toAccount = OUT_OF_WALLET_ACCOUNT_MOCK;
    expect(s.isTargetAmountFieldDisabled.value).toBe(true);
  });
  it('hides and locks target inputs when an existing transaction is selected', () => {
    const s = setup();
    s.linkedTransaction.value = buildExternalIncomeTransaction({ transactionType: TRANSACTION_TYPES.income });
    expect(s.isTargetFieldVisible.value).toBe(false);
    expect(s.isTargetAmountFieldDisabled.value).toBe(true);
    expect(s.fromAccountFieldDisabled.value).toBe(true);
    expect(s.toAccountFieldDisabled.value).toBe(true);
    s.linkedTransaction.value = null;
    expect(s.isTargetFieldVisible.value).toBe(true);
  });
  it('shows a loan target amount only for a cross-currency loan, and hides it for portfolio', () => {
    const s = setup();
    s.transferDestinationType.value = 'loan';
    expect(s.isTargetFieldVisible.value).toBe(false);
    s.form.value.toAccount = s.euro;
    expect(s.isTargetFieldVisible.value).toBe(true);
    s.transferDestinationType.value = 'portfolio';
    expect(s.isTargetFieldVisible.value).toBe(false);
  });
});
