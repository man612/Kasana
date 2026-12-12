import { OUT_OF_WALLET_ACCOUNT_MOCK, VERBOSE_PAYMENT_TYPES } from '@/common/const';
import type { FormattedCategory } from '@/common/types';
import {
  isTwoLegTransfer,
  type AccountModel,
  type CategoryModel,
  type CurrencyModel,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type TransactionModel,
} from '@bt/shared/types';

import { FORM_TYPES, type FormSplit, type UI_FORM_STRUCT } from '../types';
import { hasPaymentParts, paymentPartsToFormLegs } from './payment-legs';
import { buildFormattedCategoriesMap } from './transaction-form-categories';

export const getFormTypeFromTransaction = (tx: TransactionModel): FORM_TYPES => {
  if (isTwoLegTransfer(tx.transferNature) || tx.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_out_wallet) {
    return FORM_TYPES.transfer;
  }

  return tx.transactionType === TRANSACTION_TYPES.expense ? FORM_TYPES.expense : FORM_TYPES.income;
};

export const prepopulateForm = ({
  transaction,
  oppositeTransaction,
  categories,
  accounts,
  formattedCategories,
  systemCurrencies,
}: {
  transaction: TransactionModel | undefined;
  oppositeTransaction: TransactionModel | undefined;
  categories: Record<string, CategoryModel>;
  accounts: Record<string, AccountModel>;
  formattedCategories: FormattedCategory[];
  /** Resolves `originalCurrencyCode` to the picker's option. Loads async, so it can be empty. */
  systemCurrencies: CurrencyModel[];
}) => {
  if (transaction) {
    // Build a flat map from formattedCategories for split conversion
    const formattedCategoriesMap = buildFormattedCategoriesMap(formattedCategories);

    // Transfers are created without a category (see `prepare-tx-creation-params.ts`), so the
    // source/opposite rows persist with `categoryId === null`. When the user later toggles a
    // transfer back to a regular expense/income, the form needs *some* selected category or
    // `prepareTxUpdationParams` would dereference a null. Fall back to the first available
    // formatted category so the picker starts with a sensible default — same shape any
    // freshly-created expense begins with.
    const resolvedCategory =
      formattedCategoriesMap[transaction.categoryId] ??
      categories[transaction.categoryId] ??
      formattedCategories[0] ??
      null;

    const initialFormValues = {
      type: getFormTypeFromTransaction(transaction),
      category: resolvedCategory,
      time: new Date(transaction.time),
      paymentType: VERBOSE_PAYMENT_TYPES.find((item) => item.value === transaction.paymentType),
      note: transaction.note ?? undefined,
      externalUrl: transaction.externalUrl ?? undefined,
      externalReference: transaction.externalReference ?? undefined,
      latitude: transaction.location?.latitude,
      longitude: transaction.location?.longitude,
      refundedByTxs: undefined,
      refundsTx: undefined,
      // Extract tag IDs from transaction tags if present
      tagIds: transaction.tags?.map((tag) => tag.id as string) ?? [],
      payeeId: transaction.payeeId ?? null,
      // Existing tx has a categoryId already, so treat the picker as user-touched
      // to prevent later Payee selections from silently overwriting it.
      categoryUserTouched: transaction.categoryId !== null && transaction.categoryId !== undefined,
      isPlanned: Boolean(transaction.isPlanned),
      originalAmount: transaction.originalAmount ?? null,
      originalCurrency: transaction.originalCurrencyCode
        ? (systemCurrencies.find((item) => item.code === transaction.originalCurrencyCode) ?? null)
        : null,
    } as UI_FORM_STRUCT;

    // Convert transaction splits to form splits
    if (transaction.splits && transaction.splits.length > 0) {
      initialFormValues.splits = transaction.splits.map(
        (split): FormSplit => ({
          id: split.id,
          category: formattedCategoriesMap[split.categoryId] ?? null,
          amount: split.amount,
          note: split.note,
        }),
      );
    }

    if (hasPaymentParts({ transaction })) {
      initialFormValues.paymentLegs = paymentPartsToFormLegs({
        parts: transaction.paymentParts!,
        mainTransactionId: transaction.id,
        accounts,
      });
    }

    if (transaction.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_out_wallet) {
      if (transaction.transactionType === TRANSACTION_TYPES.income) {
        initialFormValues.account = OUT_OF_WALLET_ACCOUNT_MOCK;
        initialFormValues.targetAmount = transaction.amount;
        initialFormValues.toAccount = accounts[transaction.accountId]!;
      } else if (transaction.transactionType === TRANSACTION_TYPES.expense) {
        initialFormValues.amount = transaction.amount;
        initialFormValues.account = accounts[transaction.accountId]!;
        initialFormValues.toAccount = OUT_OF_WALLET_ACCOUNT_MOCK;
      }
    } else {
      // The form maps "amount/account" to the source (expense) side and
      // "targetAmount/toAccount" to the destination (income) side. When the primary
      // `transaction` is the income side (typical for external income transfers),
      // the source is the opposite transaction — flip the assignment accordingly so
      // the form-data layout doesn't depend on which side the caller treats as primary.
      const isTxIncome = transaction.transactionType === TRANSACTION_TYPES.income;
      const sourceTx = isTxIncome && oppositeTransaction ? oppositeTransaction : transaction;

      initialFormValues.amount = sourceTx.amount;
      initialFormValues.account = accounts[sourceTx.accountId]!;

      if (oppositeTransaction) {
        const destinationTx = isTxIncome ? transaction : oppositeTransaction;
        initialFormValues.toAccount = accounts[destinationTx.accountId]!;
        initialFormValues.targetAmount = destinationTx.amount;
      }
    }
    return initialFormValues;
  }
  return undefined;
};
