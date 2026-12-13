import { OUT_OF_WALLET_ACCOUNT_MOCK } from '@/common/const';
import { ACCOUNT_TYPES, AccountModel, TRANSACTION_TYPES, TransactionModel } from '@bt/shared/types';

import type { TransferDestinationType } from './composables/transfer-form';
import { FORM_TYPES, UI_FORM_STRUCT } from './types';
import { hasPaymentParts } from './utils/payment-legs';

/** Presentation-only missing-field hint; linked records already provide the destination. */
export function hasMissingRequiredTransactionFields({
  form,
  isMultiAccount,
  hasLinkedTransaction,
}: {
  form: UI_FORM_STRUCT;
  isMultiAccount: boolean;
  hasLinkedTransaction: boolean;
}): boolean {
  if (isMultiAccount)
    return (
      !form.account || !form.paymentLegs?.length || form.paymentLegs.some((leg) => !leg.account || leg.amount == null)
    );
  if (!form.account || form.amount == null) return true;
  if (form.type !== FORM_TYPES.transfer) return !form.category;
  return !hasLinkedTransaction && !form.toAccount && !form.toPortfolio;
}

export const getDestinationAccount = ({
  isRecordExternal,
  sourceTransaction,
  account,
  toAccount,
}: {
  isRecordExternal: boolean;
  sourceTransaction: TransactionModel;
  account: AccountModel;
  toAccount: AccountModel;
}) => {
  if (isRecordExternal) {
    const isIncome = sourceTransaction.transactionType === TRANSACTION_TYPES.income;
    return isIncome ? account : toAccount;
  }
  return toAccount;
};

export const getDestinationAmount = ({
  fromAmount,
  toAmount,
  isCurrenciesDifferent,
  isRecordExternal,
  sourceTransaction,
}: {
  fromAmount: number;
  toAmount: number;
  isCurrenciesDifferent: boolean;
  isRecordExternal: boolean;
  sourceTransaction: TransactionModel;
}) => {
  if (isRecordExternal) {
    const isIncome = sourceTransaction.transactionType === TRANSACTION_TYPES.income;
    return isIncome ? fromAmount : toAmount;
  }
  return isCurrenciesDifferent ? toAmount : fromAmount;
};

export const getTxTypeFromFormType = (formType: FORM_TYPES): TRANSACTION_TYPES => {
  // When user creates a brand-new "transfer" transaction, it's always should be
  // considered as "expense"
  if (formType === FORM_TYPES.transfer) return TRANSACTION_TYPES.expense;

  return formType === FORM_TYPES.expense ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income;
};

/**
 * A refund and the transaction it refunds always sit on opposite sides — an
 * expense is refunded by income and vice versa. The backend enforces this pairing,
 * so this mirrors it client-side: given a transaction type, return the type its
 * refund counterpart must have.
 */
export const getOppositeTxType = (type: TRANSACTION_TYPES): TRANSACTION_TYPES =>
  type === TRANSACTION_TYPES.expense ? TRANSACTION_TYPES.income : TRANSACTION_TYPES.expense;

export const isOutOfWalletAccount = (account: typeof OUT_OF_WALLET_ACCOUNT_MOCK) => account._isOutOfWallet;

// Real rows on a bank-connected account come from the sync, so the Create form makes them plans.
export const isConnectedAccount = ({ account }: { account: Pick<AccountModel, 'type'> }): boolean =>
  !!account.type && account.type !== ACCOUNT_TYPES.system;

/**
 * Transfer destinations for a given base transaction type. A loan payment is an
 * outflow (backend rejects transfer_to_loan on an income base), so income can
 * only target account/portfolio, never a loan.
 */
export const getAvailableTransferDestinationTypes = (transactionType: TRANSACTION_TYPES): TransferDestinationType[] => {
  const types: TransferDestinationType[] = ['account', 'portfolio'];
  if (transactionType !== TRANSACTION_TYPES.income) {
    types.push('loan');
  }
  return types;
};

// A planned row is user-entered data the bank hasn't confirmed yet, so amount and date
// stay editable even on a provider-linked account.
export const isTxEditableAsManual = ({
  transaction,
  isRecordExternal,
}: {
  transaction: TransactionModel | undefined | null;
  isRecordExternal: boolean;
}): boolean => !isRecordExternal || !!transaction?.isPlanned;

/** The source amount is editable only when it is not a protected or linked leg. */
export function isTransactionSourceAmountDisabled({
  isEditableAsManual,
  isTransferTx,
  transactionType,
  sourceAccountId,
  hasLinkedTransaction,
}: {
  isEditableAsManual: boolean;
  isTransferTx: boolean;
  transactionType: TRANSACTION_TYPES | undefined;
  sourceAccountId: AccountModel['id'] | undefined;
  hasLinkedTransaction: boolean;
}): boolean {
  if (!isEditableAsManual) {
    if (!isTransferTx) return true;
    if (transactionType === TRANSACTION_TYPES.expense) return true;
  }
  if (sourceAccountId === OUT_OF_WALLET_ACCOUNT_MOCK.id) return true;
  if (isTransferTx && hasLinkedTransaction) return true;
  return false;
}

// Transfers can't be planned, so a flag left over from a type switch must never reach
// the payload.
export const resolveFormIsPlanned = ({ form }: { form: UI_FORM_STRUCT }): boolean =>
  form.type !== FORM_TYPES.transfer && !!form.isPlanned;

type OriginalCurrencyPairResolution =
  | { state: 'untouched' }
  | { state: 'clear' }
  | { state: 'pair'; originalAmount: number; originalCurrencyCode: string };

/**
 * What the form says the original-amount pair should become. A half-filled form resolves to
 * `untouched`, never `clear`: a currency the store has not resolved yet must not wipe the
 * stored amount.
 */
export const resolveOriginalCurrencyPair = ({ form }: { form: UI_FORM_STRUCT }): OriginalCurrencyPairResolution => {
  const originalAmount = form.originalAmount ?? null;
  const originalCurrencyCode = form.originalCurrency?.code ?? null;

  if (originalAmount !== null && originalCurrencyCode !== null) {
    return { state: 'pair', originalAmount, originalCurrencyCode };
  }
  if (originalAmount === null && originalCurrencyCode === null) return { state: 'clear' };
  return { state: 'untouched' };
};

/**
 * Payment rows can't go to Trash until unlinked. Portfolio and venture rows are left to the
 * backend, which decides by the link row rather than `transferNature`.
 */
export const isPaymentTransaction = ({ transaction }: { transaction: TransactionModel }): boolean =>
  !!transaction.paymentParentId || hasPaymentParts({ transaction });

// The backend cascades a transfer delete across both legs, so an external-bank
// partner (which can't be removed) would orphan the call — hide the button instead.
export const canDeleteTransaction = ({
  transaction,
  oppositeTransaction,
  accounts,
  canMutate,
}: {
  transaction: TransactionModel | undefined | null;
  oppositeTransaction: TransactionModel | undefined | null;
  accounts: Record<string, AccountModel>;
  canMutate: boolean;
}): boolean => {
  if (!transaction || !canMutate || isPaymentTransaction({ transaction })) return false;
  // A planned row is never a transfer leg and stays `accountType: system` until it
  // merges, so the backend deletes it whatever account it sits on.
  if (transaction.isPlanned) return true;
  const primaryAccount = accounts[transaction.accountId];
  if (!primaryAccount || primaryAccount.type !== ACCOUNT_TYPES.system) return false;
  if (oppositeTransaction) {
    const oppositeAccount = accounts[oppositeTransaction.accountId];
    if (!oppositeAccount || oppositeAccount.type !== ACCOUNT_TYPES.system) return false;
  }
  return true;
};
