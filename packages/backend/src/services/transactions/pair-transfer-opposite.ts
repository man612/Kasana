import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_TYPES,
  RESOURCE_TYPES,
  SHARE_PERMISSIONS,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  isTwoLegTransfer,
} from '@bt/shared/types';
import type { UnwrapPromise } from '@common/types';
import type { Money } from '@common/types/money';
import { t } from '@i18n/index';
import { NotFoundError, ValidationError } from '@js/errors';
import * as Accounts from '@models/accounts.model';
import * as Transactions from '@models/transactions.model';
import * as UsersCurrencies from '@models/users-currencies.model';
import { calculateRefAmount } from '@services/calculate-ref-amount.service';
import { assertLoanPaymentAllowed } from '@services/loans/assert-loan-payment-allowed';
import { canUserAccessResource } from '@services/sharing/auth/can-user-access-resource.service';
import { v4 as uuidv4 } from 'uuid';

/**
 * Resolve the destination reference amount using one base currency. If the
 * destination is denominated in that currency and the base leg is not, also
 * persist the corrected source reference amount and return the refreshed row.
 * Cross-owner creation handles each owner's reference currency independently.
 *
 * *ref-transaction - transaction with ref-currency, means user's base currency
 *
 * 1. If source transaction is a ref-transaction, and opposite is non-ref,
 *    then opposite's refAmount should be the same as of source
 * 2. If source tx is a non-ref, and opposite is ref - then source's
 *    refAmount should be the same as opposite. We update its value right in that
 *    helper and return it back
 * 3. If both are ref, then they both should have same refAmount
 * 4. If both are non-ref, then each of them has separate refAmount. So we don't
 *    touch source tx, and calculate refAmount for opposite tx
 *
 */
export const reconcileTransferReferenceAmounts = async ({
  userId,
  baseTransaction,
  destinationAmount,
  oppositeTxCurrencyCode,
  baseCurrency,
  date,
}: {
  userId: number;
  baseTransaction: Transactions.default;
  destinationAmount: Money;
  oppositeTxCurrencyCode: string;
  baseCurrency?: UnwrapPromise<ReturnType<typeof UsersCurrencies.getBaseCurrency>>;
  date: Date;
}) => {
  if (!baseCurrency) {
    baseCurrency = await UsersCurrencies.getBaseCurrency({ userId });
  }

  const isSourceRef = baseTransaction.currencyCode === baseCurrency.currency.code;
  const isOppositeRef = oppositeTxCurrencyCode === baseCurrency.currency.code;

  let oppositeRefAmount: Money = destinationAmount;

  if (isSourceRef && !isOppositeRef) {
    oppositeRefAmount = baseTransaction.refAmount;
  } else if (!isSourceRef && isOppositeRef) {
    baseTransaction = await Transactions.updateTransactionById({
      id: baseTransaction.id,
      userId,
      refAmount: destinationAmount,
    });
    oppositeRefAmount = destinationAmount;
  } else if (isSourceRef && isOppositeRef) {
    oppositeRefAmount = baseTransaction.refAmount;
  } else if (!isSourceRef && !isOppositeRef) {
    oppositeRefAmount = await calculateRefAmount({
      userId,
      amount: destinationAmount,
      baseCode: oppositeTxCurrencyCode,
      quoteCode: baseCurrency.currency.code,
      date,
    });
  }

  return {
    oppositeRefAmount,
    baseTransaction,
  };
};

/**
 * Pair a persisted base row with a new opposite leg. The caller owns the
 * transaction: both creation and editing have already written the base row,
 * and a destination refusal or insert failure must roll back that write too.
 */
export const pairTransferWithNewOppositeLeg = async ({
  baseTransaction,
  destinationAccountId,
  destinationAmount,
  userId,
  transactionType,
  transferNature,
  skipLoanOverpayAssert,
}: {
  baseTransaction: Transactions.default;
  destinationAccountId?: string;
  destinationAmount?: Money;
  userId: number;
  transactionType: TRANSACTION_TYPES;
  transferNature?: TRANSACTION_TRANSFER_NATURE;
  /** Only the caller that locked and checked the whole loan payment batch may set this. */
  skipLoanOverpayAssert?: boolean;
}) => {
  if (!destinationAmount || !destinationAccountId) {
    throw new ValidationError({
      message: t({ key: 'transactions.missingRequiredFields' }),
    });
  }

  // Dest may belong to another user when the caller has a household membership (or per-resource
  // write share) on it. Auth + resolve owner here so opposite-tx fields can be scoped to the
  // *dest owner* — userId on the row, ref-currency, category — instead of leaking source-user
  // context onto someone else's account.
  const destAccess = await canUserAccessResource({
    userId,
    resourceType: RESOURCE_TYPES.account,
    resourceId: destinationAccountId,
    requiredPermission: SHARE_PERMISSIONS.write,
  });
  if (!destAccess.granted) {
    throw new NotFoundError({ message: t({ key: 'accounts.accountNotFoundForTransaction' }) });
  }
  const destOwnerUserId = destAccess.ownerUserId;
  const isCrossUser = destOwnerUserId !== baseTransaction.userId;

  // Loan-payment treatment keys off the destination account's *category*, not
  // the caller-supplied nature: any two-leg transfer into a loan account moves
  // the loan balance, so it must be stamped `transfer_to_loan` and pass the
  // overpay check. A `transfer_to_loan` label on a non-loan destination is a
  // caller bug — fail loudly.
  const destAccount = await Accounts.default.findOne({
    where: { id: destinationAccountId, userId: destOwnerUserId },
    attributes: ['accountCategory', 'type'],
  });
  if (!destAccount) {
    throw new NotFoundError({ message: t({ key: 'accounts.accountNotFoundForTransaction' }) });
  }
  if (destAccount.type !== ACCOUNT_TYPES.system) {
    throw new ValidationError({ message: t({ key: 'transactions.manualOnConnectedAccount' }) });
  }
  const isLoanDestination = destAccount.accountCategory === ACCOUNT_CATEGORIES.loan;
  // A loan payment is an outflow: the base leg is the expense, the auto-created
  // loan-side leg is the income that pays the balance down. An income base
  // would invert both legs and grow the debt — reject it.
  if (isLoanDestination && transactionType === TRANSACTION_TYPES.income) {
    throw new ValidationError({
      message: t({ key: 'transactions.loanPaymentMustBeExpense' }),
    });
  }
  if (!isLoanDestination && transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan) {
    throw new ValidationError({
      message: t({ key: 'transactions.transferToLoanRequiresLoanDestination' }),
    });
  }
  // The nature is stamped onto both legs so loan-payment reporting can filter
  // on the label instead of joining via the destination account.
  const oppositeTransferNature = isLoanDestination
    ? TRANSACTION_TRANSFER_NATURE.transfer_to_loan
    : isTwoLegTransfer(transferNature)
      ? transferNature!
      : TRANSACTION_TRANSFER_NATURE.common_transfer;

  // `linkLoanPayments` validates the whole batch in one aggregate overpay check
  // and sets `skipLoanOverpayAssert` so the per-leg guard here doesn't
  // re-reject mid-batch as each linked leg moves the balance.
  if (isLoanDestination && !skipLoanOverpayAssert) {
    await assertLoanPaymentAllowed({
      ownerUserId: destOwnerUserId,
      loanAccountId: destinationAccountId,
      newLegAmount: destinationAmount,
      // Both legs of a transfer share the date; the base tx carries it.
      paymentDate: baseTransaction.time,
    });
  }

  const transferId = uuidv4();

  let baseTx = await Transactions.updateTransactionById({
    id: baseTransaction.id,
    userId: baseTransaction.userId,
    transferId,
    transferNature: oppositeTransferNature,
  });

  const { currency: oppositeTxCurrency, defaultPaymentType: destDefaultPaymentType } =
    await Accounts.getAccountCurrency({
      userId: destOwnerUserId,
      id: destinationAccountId,
    });

  const sourceUserBaseCurrency = await UsersCurrencies.getBaseCurrency({ userId });
  const destOwnerBaseCurrency = isCrossUser
    ? await UsersCurrencies.getBaseCurrency({ userId: destOwnerUserId })
    : sourceUserBaseCurrency;

  let oppositeRefAmount: Money;

  if (isCrossUser) {
    // Cross-user pairs deliberately *don't* share a refAmount: each leg's refAmount is in
    // its own owner's base currency. The same-user `reconcileTransferReferenceAmounts` would
    // pull one of the two refs back into the other's base currency and corrupt accounting
    // on whichever side it overwrote. Calculate the opposite leg independently using the
    // dest owner's userId so their exchange-rate config drives the conversion.
    if (destOwnerBaseCurrency.currency.code === oppositeTxCurrency.code) {
      oppositeRefAmount = destinationAmount;
    } else {
      oppositeRefAmount = await calculateRefAmount({
        userId: destOwnerUserId,
        amount: destinationAmount,
        baseCode: oppositeTxCurrency.code,
        quoteCode: destOwnerBaseCurrency.currency.code,
        date: new Date(baseTransaction.time),
      });
    }
  } else {
    const result = await reconcileTransferReferenceAmounts({
      userId,
      baseTransaction: baseTx,
      destinationAmount,
      oppositeTxCurrencyCode: oppositeTxCurrency.code,
      baseCurrency: sourceUserBaseCurrency,
      date: new Date(baseTransaction.time),
    });
    oppositeRefAmount = result.oppositeRefAmount;
    baseTx = result.baseTransaction;
  }

  // Categories are per-user — copying the source-side category id onto a row owned by a
  // different user would point at a category the dest owner doesn't own. Drop it on
  // cross-user pairs; same-user transfers keep the existing copy-through behavior.
  const oppositeCategoryId = isCrossUser ? undefined : baseTransaction.categoryId;

  const oppositeTx = await Transactions.createTransaction({
    userId: destOwnerUserId,
    amount: destinationAmount,
    refAmount: oppositeRefAmount,
    note: baseTransaction.note,
    externalUrl: baseTransaction.externalUrl,
    externalReference: baseTransaction.externalReference,
    location: baseTransaction.location,
    time: new Date(baseTransaction.time),
    transactionType:
      transactionType === TRANSACTION_TYPES.income ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income,
    paymentType: destDefaultPaymentType ?? baseTransaction.paymentType,
    accountId: destinationAccountId,
    categoryId: oppositeCategoryId,
    accountType: ACCOUNT_TYPES.system,
    currencyCode: oppositeTxCurrency.code,
    refCurrencyCode: destOwnerBaseCurrency.currency.code,
    transferNature: oppositeTransferNature,
    transferId,
    // `externalData` is a shared namespace, not import-only metadata — a synced row's
    // `balance`/`entryReference` or the balance-adjustment flag must NOT cross to the
    // opposite leg (bank sync reads the newest row's `balance` as authoritative, so
    // copying it here would corrupt the destination account's synced balance). Only
    // `importDetails` is safe to carry over, and only same-user: on a cross-user pair
    // the opposite tx belongs to someone else, who never ran this import.
    externalData:
      !isCrossUser && baseTransaction.externalData?.importDetails
        ? { importDetails: baseTransaction.externalData.importDetails }
        : undefined,
  });

  return { baseTx, oppositeTx: oppositeTx! };
};
