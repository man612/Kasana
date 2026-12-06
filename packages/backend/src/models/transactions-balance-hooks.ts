import { ACCOUNT_TYPES, TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import { Money } from '@common/types/money';
import Balances from '@models/balances.model';
import { hasBalanceRelevantChange } from '@models/transactions-balance-relevance';
import type Transactions from '@models/transactions.model';
import { updateAccountBalanceForChangedTx } from '@services/accounts/update-balance-for-changed-tx';

// The model owns hook registration and the surrounding write transaction.
// These effects retain the order: account balance, history, then loan recompute
// where applicable. Do not start a separate transaction or swallow failures.
const applyBalanceEffect = async (data: Transactions): Promise<void> => {
  const { accountType, accountId, amount, transactionType } = data;
  if (accountType === ACCOUNT_TYPES.system) {
    await updateAccountBalanceForChangedTx({ accountId, amount, transactionType });
  }
  await Balances.handleTransactionChange({ data });
};

const withdrawBalanceEffect = async (data: Transactions, removedTransactionId: string): Promise<void> => {
  const { accountType, accountId, amount, transactionType } = data;
  if (accountType === ACCOUNT_TYPES.system) {
    await updateAccountBalanceForChangedTx({
      accountId,
      prevAmount: amount,
      transactionType,
      removedTransactionId,
    });
  }
  await Balances.handleTransactionChange({ data, isDelete: true });
};

// Lazy import avoids the existing model/service cycle.
const triggerLoanBalanceRecompute = async (accountId: string): Promise<void> => {
  const { recomputeLoanBalance } = await import('@services/loans/recompute-loan-balance.service');
  await recomputeLoanBalance({ loanAccountId: accountId });
};

export const recomputeLoanBalanceForTransfer = async (instance: Transactions): Promise<void> => {
  if (instance.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan) {
    await triggerLoanBalanceRecompute(instance.accountId);
  }
};

export const applyTransactionBalanceAfterCreate = async (instance: Transactions): Promise<void> => {
  // A planned row records money that hasn't moved yet.
  if (instance.isPlanned) return;
  await applyBalanceEffect(instance);
  await recomputeLoanBalanceForTransfer(instance);
};

export const withdrawTransactionBalanceBeforeDestroy = async (instance: Transactions): Promise<void> => {
  // A planned row never moved money; a soft-deleted row already reversed it.
  if (!instance.isPlanned && !instance.deletedAt) {
    await withdrawBalanceEffect(instance, instance.id);
  }
};

/**
 * A planned flip applies the new row or withdraws the previous row. Like the
 * original hook, that branch does not run the ordinary-edit loan recompute.
 */
export const applyTransactionBalanceAfterUpdate = async (instance: Transactions): Promise<void> => {
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const newData: Transactions = (instance as any).dataValues;
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const prevData: Transactions = (instance as any)._previousDataValues;

  // Must run while the money fields are still raw cents — the conversion below
  // replaces them with Money instances, which no longer compare by value.
  if (!hasBalanceRelevantChange({ next: newData, prev: prevData })) return;

  // dataValues/previousDataValues are raw DB values (cents integers), not Money.
  // Convert in-place so downstream code that expects Money objects works correctly.
  const MONEY_FIELDS = ['amount', 'refAmount', 'commissionRate', 'refCommissionRate', 'cashbackAmount'] as const;
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const newRaw = newData as any,
    prevRaw = prevData as any;
  for (const field of MONEY_FIELDS) {
    newRaw[field] = Money.fromCents(newRaw[field]);
    prevRaw[field] = Money.fromCents(prevRaw[field]);
  }

  const wasPlanned = Boolean(prevData.isPlanned);
  const isPlanned = Boolean(newData.isPlanned);

  if (wasPlanned !== isPlanned) {
    if (wasPlanned) {
      await applyBalanceEffect(newData);
    } else {
      // The row survives the flip, so exclude it from the ledger-boundary lookup.
      await withdrawBalanceEffect(prevData, newData.id);
    }
    return;
  }

  // Editing a planned row moves nothing: the money still hasn't happened.
  if (isPlanned) return;

  const isAccountChanged = newData.accountId !== prevData.accountId;

  if (newData.accountType === ACCOUNT_TYPES.system) {
    if (isAccountChanged) {
      // Update old tx
      await updateAccountBalanceForChangedTx({
        accountId: prevData.accountId,
        prevAmount: prevData.amount,
        transactionType: prevData.transactionType,
      });

      // Update new tx
      await updateAccountBalanceForChangedTx({
        accountId: newData.accountId,
        amount: newData.amount,
        transactionType: newData.transactionType,
      });
    } else {
      await updateAccountBalanceForChangedTx({
        accountId: newData.accountId,
        amount: newData.amount,
        prevAmount: prevData.amount,
        transactionType: newData.transactionType,
        prevTransactionType: prevData.transactionType,
      });
    }
  }

  const originalData = {
    accountId: prevData.accountId,
    amount: prevData.amount,
    refAmount: prevData.refAmount,
    time: prevData.time,
    transactionType: prevData.transactionType,
    currencyCode: prevData.currencyCode,
  } as Transactions;

  await Balances.handleTransactionChange({
    data: newData,
    prevData: originalData,
  });

  // Either side of the edit may be a loan-transfer leg (amount/date edits, or
  // a leg moving onto/off a loan account). Non-loan edits skip entirely.
  if (
    newData.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan ||
    prevData.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan
  ) {
    await triggerLoanBalanceRecompute(newData.accountId);
    if (newData.accountId !== prevData.accountId) {
      await triggerLoanBalanceRecompute(prevData.accountId);
    }
  }
};
