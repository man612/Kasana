import { getMaxLoanPayment, isLoanPaymentPreAnchor, wouldOverdrawLoanPaymentSource } from '@/common/utils/loan-payment';
import { useExchangeRates } from '@/composable/data-queries/currencies';
import { useLoans } from '@/composable/data-queries/loans';
import {
  TRANSACTION_TYPES,
  type AccountModel,
  type AccountWithRelinkStatus,
  type TransactionModel,
} from '@bt/shared/types';
import { computed, type Ref } from 'vue';

import type { UI_FORM_STRUCT } from '../types';

/** Loan-side allowance, hints and target prefill; the dialog owns input and watcher timing. */
export function useTransferLoanPayment({
  form,
  accountsRecord,
  transaction,
  oppositeTransaction,
  isLoanDestination,
  isCurrenciesDifferent,
}: {
  form: Ref<UI_FORM_STRUCT>;
  accountsRecord: Readonly<Ref<Record<string, AccountWithRelinkStatus>>>;
  transaction: Readonly<Ref<TransactionModel | undefined>>;
  oppositeTransaction: Readonly<Ref<TransactionModel | undefined>>;
  isLoanDestination: Readonly<Ref<boolean>>;
  isCurrenciesDifferent: Readonly<Ref<boolean>>;
}) {
  const { convert: convertCurrency, data: exchangeRates } = useExchangeRates();

  // Credit only an income leg on the currently selected destination, including edits.
  const existingLoanLegAmount = computed(() => {
    const loanAccountId = form.value.toAccount?.id;
    if (!loanAccountId) return 0;
    const existingLeg = [transaction.value, oppositeTransaction.value].find(
      (tx) => tx?.transactionType === TRANSACTION_TYPES.income && tx.accountId === loanAccountId,
    );
    return existingLeg?.amount ?? 0;
  });

  // Form accounts are snapshots; prefer live balances after a store refresh.
  const liveAccount = ({ account }: { account: AccountModel | null | undefined }) =>
    account ? (accountsRecord.value[account.id] ?? account) : account;

  const loanOverpayMax = computed(() =>
    getMaxLoanPayment({
      loanCurrentBalance: liveAccount({ account: form.value.toAccount })?.currentBalance ?? 0,
      existingLegAmount: existingLoanLegAmount.value,
    }),
  );

  const isLoanOverpayCheckActive = computed(() => isLoanDestination.value && !!form.value.toAccount);

  const wouldOverdrawLoanSource = computed(() => {
    if (!isLoanDestination.value) return false;
    const account = liveAccount({ account: form.value.account });
    if (!account) return false;
    return wouldOverdrawLoanPaymentSource({ account, amount: form.value.amount });
  });

  // Reuse the existing loans query and its cache.
  const { data: loansData } = useLoans();

  const isPreAnchorLoanPayment = computed(() => {
    if (!isLoanDestination.value) return false;
    const toAccountId = form.value.toAccount?.id;
    if (!toAccountId) return false;
    const loan = loansData.value?.find((l) => l.id === toAccountId);
    return isLoanPaymentPreAnchor({
      paymentDate: form.value.time,
      balanceAnchorDate: loan?.loanDetails.balanceAnchorDate,
    });
  });

  const prefillLoanTargetAmount = () => {
    if (!isLoanDestination.value || !isCurrenciesDifferent.value) return;
    if (form.value.amount == null) return;
    const sourceCode = form.value.account?.currencyCode;
    const loanCode = form.value.toAccount?.currencyCode;
    if (!sourceCode || !loanCode) return;
    const converted = convertCurrency({ amount: Number(form.value.amount), from: sourceCode, to: loanCode });
    if (converted == null) return;
    form.value.targetAmount = converted;
  };

  return {
    loanOverpayMax,
    isLoanOverpayCheckActive,
    wouldOverdrawLoanSource,
    isPreAnchorLoanPayment,
    prefillLoanTargetAmount,
    exchangeRates,
  };
}
