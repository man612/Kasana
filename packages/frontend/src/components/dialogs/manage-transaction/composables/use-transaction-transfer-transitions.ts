import { OUT_OF_WALLET_ACCOUNT_MOCK } from '@/common/const';
import {
  ACCOUNT_CATEGORIES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type AccountModel,
  type TransactionModel,
} from '@bt/shared/types';
import { type Ref, watch } from 'vue';

import { FORM_TYPES, type UI_FORM_STRUCT } from '../types';
import type { TransferDestinationType } from './transfer-form';

export function useTransactionTransferTransitions({
  form,
  transaction,
  oppositeTransaction,
  linkedTransaction,
  accountsRecord,
  transferDestinationType,
  loanDestinationAccounts,
  currentTxType,
  isTransferTx,
}: {
  form: Ref<UI_FORM_STRUCT>;
  transaction: Readonly<Ref<TransactionModel | undefined>>;
  oppositeTransaction: Readonly<Ref<TransactionModel | undefined>>;
  linkedTransaction: Readonly<Ref<TransactionModel | null>>;
  accountsRecord: Readonly<Ref<Record<string, AccountModel>>>;
  transferDestinationType: Ref<TransferDestinationType>;
  loanDestinationAccounts: Readonly<Ref<readonly AccountModel[]>>;
  currentTxType: Readonly<Ref<FORM_TYPES>>;
  isTransferTx: Readonly<Ref<boolean>>;
}) {
  watch(transferDestinationType, (type, prev) => {
    if (type === 'portfolio') {
      form.value.toAccount = null;
      return;
    }
    // Auto-pick first loan on switch to 'loan' unless already selected (edit prepop runs first).
    // Clear toAccount on exit so a loan selection doesn't leak into the account picker.
    form.value.toPortfolio = null;
    form.value.portfolioCashAlreadyReflected = false;
    if (type === 'loan' && prev !== 'loan') {
      if (form.value.toAccount?.accountCategory !== ACCOUNT_CATEGORIES.loan) {
        form.value.toAccount = loanDestinationAccounts.value[0] ?? null;
      }
    } else if (prev === 'loan' && type !== 'loan') {
      form.value.toAccount = null;
    }
  });

  watch(
    () => [currentTxType.value, linkedTransaction.value],
    ([txType, isLinked], [prevTxType]) => {
      if (txType !== FORM_TYPES.transfer) {
        transferDestinationType.value = 'account';
        form.value.toPortfolio = null;
        form.value.portfolioCashAlreadyReflected = false;
      }
      if (transaction.value) {
        // If it's a transaction coming from props it means user currectly edits the form.
        // When switching between transfer type and others we need to keep consistent fields
        // fulfillment
        const { amount, transactionType, accountId, transferNature } = transaction.value;

        if (isLinked) {
          form.value.amount = amount;
          form.value.account = accountsRecord.value[accountId] ?? null;
        } else if (txType === FORM_TYPES.transfer) {
          if (transactionType === TRANSACTION_TYPES.income) {
            form.value.targetAmount = amount;
            form.value.amount = null;

            form.value.toAccount = accountsRecord.value[accountId] ?? null;
            form.value.account = null;

            if (transferNature === TRANSACTION_TRANSFER_NATURE.transfer_out_wallet) {
              form.value.account = OUT_OF_WALLET_ACCOUNT_MOCK;
            } else if (oppositeTransaction.value) {
              // Restore the source (expense) side from the opposite transaction so the
              // form keeps the previously known source values (e.g. when re-entering
              // transfer mode after toggling income → transfer for an external income tx).
              form.value.amount = oppositeTransaction.value.amount;
              form.value.account = accountsRecord.value[oppositeTransaction.value.accountId] ?? null;
            }
          }
        } else if (prevTxType === FORM_TYPES.transfer) {
          if (transactionType === TRANSACTION_TYPES.income) {
            form.value.amount = amount;
            form.value.targetAmount = null;

            form.value.account = accountsRecord.value[accountId] ?? null;
            form.value.toAccount = null;
          }
        }
      }
    },
  );

  // In transfer mode, when source and destination accounts share the same currency,
  // mirror the missing side from the populated one. Covers the income → transfer
  // edit flow where `amount` starts empty after the user picks a source account.
  watch(
    () => [form.value.account?.currencyCode, form.value.toAccount?.currencyCode] as const,
    ([fromCurrency, toCurrency]) => {
      if (!isTransferTx.value) return;
      if (!fromCurrency || !toCurrency) return;
      if (fromCurrency !== toCurrency) return;

      if (form.value.amount == null && form.value.targetAmount != null) {
        form.value.amount = form.value.targetAmount;
      } else if (form.value.targetAmount == null && form.value.amount != null) {
        form.value.targetAmount = form.value.amount;
      }
    },
  );
}
