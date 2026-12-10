import type { LoanApi } from '@/api/loans';
import type { useExchangeRates } from '@/composable/data-queries/currencies';
import {
  ACCOUNT_CATEGORIES,
  type AccountWithRelinkStatus,
  type TransactionModel,
  type UserExchangeRatesModel,
} from '@bt/shared/types';
import { ACCOUNTS, buildSystemExpenseTransaction, buildSystemIncomeTransaction } from '@tests/mocks';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { computed, effectScope, nextTick, ref, watch } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import { useTransferLoanPayment } from './use-transfer-loan-payment';

const rates = ref<UserExchangeRatesModel[] | undefined>(undefined);
const loans = ref<
  Array<Pick<LoanApi, 'id'> & { loanDetails: Pick<LoanApi['loanDetails'], 'balanceAnchorDate'> }> | undefined
>(undefined);
const convert = vi.fn<ReturnType<typeof useExchangeRates>['convert']>();
const calls: string[] = [];

vi.mock('@/composable/data-queries/currencies', () => ({
  useExchangeRates: () => {
    calls.push('rates');
    return { data: rates, convert };
  },
}));
vi.mock('@/composable/data-queries/loans', () => ({
  useLoans: () => {
    calls.push('loans');
    return { data: loans };
  },
}));

let scope = effectScope();
beforeEach(() => {
  scope = effectScope();
  rates.value = undefined;
  loans.value = undefined;
  convert.mockReset();
  convert.mockReturnValue(null);
  calls.length = 0;
});
afterEach(() => scope.stop());

function setup() {
  const [sourceFixture, loanFixture, redirectedFixture] = ACCOUNTS;
  if (!sourceFixture || !loanFixture || !redirectedFixture) throw new Error('Missing synthetic account fixtures');
  const source = { ...sourceFixture, currencyCode: 'USD', currentBalance: 100 };
  const loan = { ...loanFixture, currencyCode: 'IDR', currentBalance: -500, accountCategory: ACCOUNT_CATEGORIES.loan };
  const redirected = {
    ...redirectedFixture,
    currencyCode: 'IDR',
    currentBalance: -200,
    accountCategory: ACCOUNT_CATEGORIES.loan,
  };
  const form = ref<UI_FORM_STRUCT>({
    type: FORM_TYPES.transfer,
    account: source,
    toAccount: loan,
    amount: 120,
    targetAmount: null,
    category: null,
    paymentType: null,
    time: new Date('2026-01-14T23:00:00Z'),
    refundedByTxs: undefined,
    refundsTx: undefined,
  });
  const accountsRecord = ref<Record<string, AccountWithRelinkStatus>>({});
  const transaction = ref<TransactionModel>();
  const oppositeTransaction = ref<TransactionModel>();
  const isLoanDestination = ref(true);
  const isCurrenciesDifferent = computed(
    () =>
      !!form.value.account &&
      !!form.value.toAccount &&
      form.value.account.currencyCode !== form.value.toAccount.currencyCode,
  );
  const state = scope.run(() => {
    const payment = useTransferLoanPayment({
      form,
      accountsRecord,
      transaction,
      oppositeTransaction,
      isLoanDestination,
      isCurrenciesDifferent,
    });
    // Same guard as the unchanged dialog watcher; test the returned rate ref and action together.
    watch(payment.exchangeRates, () => {
      if (form.value.targetAmount != null) return;
      payment.prefillLoanTargetAmount();
    });
    return payment;
  });
  if (!state) throw new Error('Inactive fixture scope');
  return { state, source, loan, redirected, form, accountsRecord, transaction, oppositeTransaction, isLoanDestination };
}

function publishRate(rate: number) {
  rates.value = [{ baseCode: 'USD', quoteCode: 'IDR', rate, userId: 1 }];
}

describe('useTransferLoanPayment', () => {
  it('credits only a matching income leg, in either transaction ref, and drops credit on redirect', () => {
    const s = setup();
    expect(calls).toEqual(['rates', 'loans']);
    expect(s.state.loanOverpayMax.value).toBe(500);
    s.transaction.value = buildSystemExpenseTransaction({ accountId: s.loan.id, amount: 999 });
    expect(s.state.loanOverpayMax.value).toBe(500);
    s.oppositeTransaction.value = buildSystemIncomeTransaction({ accountId: s.loan.id, amount: 75 });
    expect(s.state.loanOverpayMax.value).toBe(575);
    s.transaction.value = s.oppositeTransaction.value;
    s.oppositeTransaction.value = undefined;
    expect(s.state.loanOverpayMax.value).toBe(575);
    s.form.value.toAccount = s.redirected;
    expect(s.state.loanOverpayMax.value).toBe(200);
    s.form.value.toAccount = null;
    expect(s.state.loanOverpayMax.value).toBe(0);
    expect(s.state.isLoanOverpayCheckActive.value).toBe(false);
  });

  it('prefers refreshed account balances including zero, then falls back to snapshots', () => {
    const s = setup();
    expect(s.state.loanOverpayMax.value).toBe(500);
    expect(s.state.wouldOverdrawLoanSource.value).toBe(true);
    s.accountsRecord.value = {
      [s.source.id]: { ...s.source, currentBalance: 150 },
      [s.loan.id]: { ...s.loan, currentBalance: -250 },
    };
    expect(s.state.loanOverpayMax.value).toBe(250);
    expect(s.state.wouldOverdrawLoanSource.value).toBe(false);
    s.accountsRecord.value[s.source.id] = { ...s.source, currentBalance: -10 };
    s.accountsRecord.value[s.loan.id] = { ...s.loan, currentBalance: 0 };
    expect(s.state.wouldOverdrawLoanSource.value).toBe(false);
    expect(s.state.loanOverpayMax.value).toBe(0);
    s.accountsRecord.value = {};
    expect(s.state.loanOverpayMax.value).toBe(500);
    expect(s.state.wouldOverdrawLoanSource.value).toBe(true);
    s.isLoanDestination.value = false;
    expect(s.state.wouldOverdrawLoanSource.value).toBe(false);
    expect(s.state.isLoanOverpayCheckActive.value).toBe(false);
  });

  it('reacts to matching anchor data and clears the hint on equality, redirect or missing data', () => {
    const s = setup();
    expect(s.state.isPreAnchorLoanPayment.value).toBe(false);
    loans.value = [{ id: s.loan.id, loanDetails: { balanceAnchorDate: '2026-01-15' } }];
    expect(s.state.isPreAnchorLoanPayment.value).toBe(true);
    s.form.value.time = new Date('2026-01-15T00:00:00Z');
    expect(s.state.isPreAnchorLoanPayment.value).toBe(false);
    s.form.value.time = new Date('2026-01-14T23:00:00Z');
    s.form.value.toAccount = s.redirected;
    expect(s.state.isPreAnchorLoanPayment.value).toBe(false);
    s.form.value.toAccount = s.loan;
    expect(s.state.isPreAnchorLoanPayment.value).toBe(true);
    loans.value = undefined;
    expect(s.state.isPreAnchorLoanPayment.value).toBe(false);
  });

  it('fills only when rates become usable, preserves manual and zero targets, and allows explicit blur prefill', async () => {
    const s = setup();
    s.state.prefillLoanTargetAmount();
    expect(s.form.value.targetAmount).toBeNull();
    expect(convert).toHaveBeenLastCalledWith({ amount: 120, from: 'USD', to: 'IDR' });
    convert.mockReturnValue(180);
    publishRate(1.5);
    await nextTick();
    expect(s.form.value.targetAmount).toBe(180);
    s.form.value.targetAmount = 190;
    convert.mockReturnValue(200);
    publishRate(2);
    await nextTick();
    expect(s.form.value.targetAmount).toBe(190);
    s.form.value.targetAmount = 0;
    publishRate(3);
    await nextTick();
    expect(s.form.value.targetAmount).toBe(0);
    s.state.prefillLoanTargetAmount();
    expect(s.form.value.targetAmount).toBe(200);
    convert.mockReturnValue(0);
    s.form.value.amount = 0;
    s.state.prefillLoanTargetAmount();
    expect(convert).toHaveBeenLastCalledWith({ amount: 0, from: 'USD', to: 'IDR' });
    expect(s.form.value.targetAmount).toBe(0);
    convert.mockClear();
    s.form.value.amount = null;
    s.state.prefillLoanTargetAmount();
    s.form.value.amount = 120;
    s.form.value.toAccount = s.source;
    s.state.prefillLoanTargetAmount();
    s.form.value.toAccount = null;
    s.state.prefillLoanTargetAmount();
    s.form.value.toAccount = s.loan;
    s.isLoanDestination.value = false;
    s.state.prefillLoanTargetAmount();
    expect(convert).not.toHaveBeenCalled();
    expect(s.form.value.targetAmount).toBe(0);
  });
});
