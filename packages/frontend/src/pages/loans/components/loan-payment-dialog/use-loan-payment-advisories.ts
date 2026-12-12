import { getMaxLoanPayment, isLoanPaymentPreAnchor, wouldOverdrawLoanPaymentSource } from '@/common/utils/loan-payment';
import type { AccountModel } from '@bt/shared/types';
import { parseISO } from 'date-fns';
import { computed, type Ref } from 'vue';

type SourceAccount = Pick<AccountModel, 'currencyCode' | 'currentBalance'>;
type PaymentDraft = { account: SourceAccount | null; amount: number | null; time: Date };

/** Read-only limits and notices for the same draft validated and saved by the form. Does not fetch or mutate. */
export function useLoanPaymentAdvisories({
  draft,
  loanAccount,
  existingLegAmount,
  balanceAnchorDate,
  pending,
  formatDate,
}: {
  draft: Readonly<Ref<PaymentDraft>>;
  loanAccount: () => SourceAccount;
  existingLegAmount: () => number | undefined;
  balanceAnchorDate: () => string | null | undefined;
  pending: Readonly<Ref<boolean>>;
  formatDate: (date: Date, pattern: string) => string;
}) {
  const anchor = computed(balanceAnchorDate);
  const isCurrenciesDifferent = computed(
    () => !!draft.value.account && draft.value.account.currencyCode !== loanAccount().currencyCode,
  );
  // Credit the existing loan-side leg back when editing rather than double-counting it.
  const maxLoanPaymentAllowed = computed(() =>
    getMaxLoanPayment({
      loanCurrentBalance: loanAccount().currentBalance,
      existingLegAmount: existingLegAmount() ?? 0,
    }),
  );
  // Before the UTC balance anchor, a payment is already represented by the opening snapshot.
  const isPreAnchorPayment = computed(() =>
    isLoanPaymentPreAnchor({ paymentDate: draft.value.time, balanceAnchorDate: anchor.value }),
  );
  const canFillRecordedOutstanding = computed(
    () =>
      !pending.value &&
      !!draft.value.account &&
      !isCurrenciesDifferent.value &&
      !isPreAnchorPayment.value &&
      maxLoanPaymentAllowed.value > 0,
  );
  const anchorDateDisplay = computed(() => (anchor.value ? formatDate(parseISO(anchor.value), 'MMM d, yyyy') : ''));

  // A heads-up, not a validator; source accounts may legitimately have negative balances.
  const wouldOverdrawSource = computed(() => {
    const account = draft.value.account;
    return !!account && wouldOverdrawLoanPaymentSource({ account, amount: draft.value.amount });
  });

  return {
    isCurrenciesDifferent,
    maxLoanPaymentAllowed,
    isPreAnchorPayment,
    canFillRecordedOutstanding,
    anchorDateDisplay,
    wouldOverdrawSource,
  };
}
