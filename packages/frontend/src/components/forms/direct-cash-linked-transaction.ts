import { TRANSACTION_TYPES, type TransactionModel } from '@bt/shared/types';
import { type Ref, computed, ref } from 'vue';

import type { DirectCashOperation } from './direct-cash-submission';

/** A picker selection is not active until the nested dialog finishes closing. */
export function useDirectCashLinkedTransaction(operationType: Readonly<Ref<DirectCashOperation>>) {
  // Link existing transaction state
  const linkedTransaction = ref<TransactionModel | null>(null);
  let pendingLinkedTransaction: TransactionModel | undefined;
  const linkedCashAlreadyReflected = ref(false);
  const isPickerOpen = ref(false);
  const isLinkMode = computed(() => !!linkedTransaction.value);

  const clearLinkedTransaction = () => {
    pendingLinkedTransaction = undefined;
    linkedTransaction.value = null;
    linkedCashAlreadyReflected.value = false;
  };
  const setPendingLinkedTransaction = (transaction: TransactionModel) => {
    pendingLinkedTransaction = transaction;
  };

  const acceptPickedTransaction = () => {
    if (!pendingLinkedTransaction) return;
    linkedTransaction.value = pendingLinkedTransaction;
    pendingLinkedTransaction = undefined;
    linkedCashAlreadyReflected.value = false;
  };

  // Transaction type filter for picker
  const pickerTransactionType = computed(() => {
    // Deposit = money coming IN to portfolio = the account transaction is an EXPENSE
    // Withdrawal = money going OUT of portfolio = the account transaction is INCOME
    if (operationType.value === 'deposit') return TRANSACTION_TYPES.expense;
    return TRANSACTION_TYPES.income;
  });

  return {
    linkedTransaction,
    linkedCashAlreadyReflected,
    isPickerOpen,
    isLinkMode,
    clearLinkedTransaction,
    setPendingLinkedTransaction,
    acceptPickedTransaction,
    pickerTransactionType,
  };
}
