import { ACCOUNT_TYPES, isTwoLegTransfer } from '@bt/shared/types';
import type { Money } from '@common/types/money';
import { findOrThrowNotFound } from '@common/utils/find-or-throw-not-found';
import { t } from '@i18n/index';
import { NotFoundError, ValidationError } from '@js/errors';
import * as Accounts from '@models/accounts.model';
import Payees from '@models/payees.model';
import type * as Transactions from '@models/transactions.model';
import * as UsersCurrencies from '@models/users-currencies.model';
import { getUserDefaultCategory } from '@models/users.model';
import { calculateRefAmount } from '@services/calculate-ref-amount.service';

import { buildManualCategorizationMeta } from '../manual-categorization-meta';
import type { UpdateTransactionParams } from '../types';
import { isTransferMetadataOnlyUpdate } from './transfer-metadata-only';
import { clearOriginalSourceProvider } from './transfer-pair-mutation';

/** Resolve the base row's update fields inside the caller's transaction, without writing it or its links. */
export const prepareBaseTransactionUpdate = async (
  newData: UpdateTransactionParams,
  prevData: Transactions.default,
  ctx: { callerUserId: number; accountOwnerUserId: number; txCreatorUserId: number },
) => {
  const { currency: defaultUserCurrency } = await UsersCurrencies.getCurrency({
    userId: ctx.callerUserId,
    isDefaultCurrency: true,
  });

  // Check the account type, not the transaction type
  const account = await Accounts.getAccountById({
    userId: ctx.accountOwnerUserId,
    id: prevData.accountId,
  });

  // Planned rows stay editable like manual ones until they merge — see `validateTransaction`.
  const isSystemAccount = account?.type === ACCOUNT_TYPES.system || prevData.isPlanned;

  // Never update "transactionType" of non-system transactions. Just an additional guard
  const transactionType = isSystemAccount ? newData.transactionType : prevData.transactionType;

  const baseTransactionUpdateParams: Transactions.UpdateTransactionByIdParams & {
    amount: Money;
    refAmount: Money;
    currencyCode: string;
    time: Date;
  } = {
    id: newData.id,
    amount: newData.amount !== undefined ? newData.amount : prevData.amount,
    refAmount: newData.amount !== undefined ? newData.amount : prevData.refAmount,
    note: newData.note,
    externalUrl: newData.externalUrl,
    externalReference: newData.externalReference,
    location: newData.location,
    time: newData.time ?? prevData.time,
    // The where-clause filter on Transactions.update needs the *creator's* userId
    // (the row's actual `userId`), not the caller. They differ when a recipient
    // edits an owner-created transaction with `transactionsWriteScope: 'all'`.
    userId: ctx.txCreatorUserId,
    transactionType,
    paymentType: newData.paymentType,
    accountId: newData.accountId,
    categoryId: newData.categoryId,
    transferNature: newData.transferNature,
    currencyCode: prevData.currencyCode,
    refundLinked: prevData.refundLinked,
    isPlanned: newData.isPlanned,
    originalAmount: newData.originalAmount,
    originalCurrencyCode: newData.originalCurrencyCode,
  };

  // Only a real category change restamps the row — re-sending the same category, or
  // editing anything else, must keep whatever source already categorized it.
  if (newData.categoryId !== undefined && newData.categoryId !== prevData.categoryId) {
    baseTransactionUpdateParams.categorizationMeta = buildManualCategorizationMeta({
      categoryId: newData.categoryId,
      defaultCategoryId: await getUserDefaultCategory({ id: ctx.accountOwnerUserId }),
    });
  }

  // Manual Payee assign/clear from the UI also implicitly locks the row so
  // future provider syncs won't revert it. The controller can still pass
  // `payeeLocked` explicitly for transfer-conversion flows.
  //
  // Validate non-null payeeId against the *account owner*, mirroring the
  // category-scoping pattern (see `categoryId` lookup above). Payees are
  // owned by the account holder, so on a shared-account write the recipient
  // must pick from the owner's payee list. The DB FK only references
  // `Payees(id)` — without this scope check a caller could stamp a foreign
  // Payee onto an owner's row.
  if (newData.payeeId !== undefined) {
    if (newData.payeeId !== null) {
      const ownedPayee = await Payees.findOne({
        where: { id: newData.payeeId, userId: ctx.accountOwnerUserId },
        attributes: ['id'],
      });
      if (!ownedPayee) {
        throw new NotFoundError({ message: t({ key: 'payees.notFound' }) });
      }
    }
    baseTransactionUpdateParams.payeeId = newData.payeeId;
    baseTransactionUpdateParams.payeeLocked = true;
  }
  if (newData.payeeLocked !== undefined) {
    baseTransactionUpdateParams.payeeLocked = newData.payeeLocked;
  }

  const isBaseTxAccountChanged = newData.accountId && newData.accountId !== prevData.accountId;

  if (isBaseTxAccountChanged) {
    // Since accountId is changed, we need to change currency too. The destination
    // account's owner equals the caller in the owner case (the only case where
    // changing accountId is allowed in Phase 1; recipients are blocked at the entry).
    const destinationAccount = await findOrThrowNotFound({
      query: Accounts.getAccountCurrency({
        userId: ctx.callerUserId,
        id: newData.accountId!,
      }),
      message: t({ key: 'accounts.accountNotFoundForTransaction' }),
    });

    baseTransactionUpdateParams.currencyCode = destinationAccount.currency.code;

    const staysPlanned = newData.isPlanned ?? prevData.isPlanned;

    if (destinationAccount.type !== ACCOUNT_TYPES.system && !staysPlanned) {
      throw new ValidationError({ message: t({ key: 'transactions.manualOnConnectedAccount' }) });
    }

    baseTransactionUpdateParams.accountType = destinationAccount.type;

    baseTransactionUpdateParams.externalData = clearOriginalSourceProvider({ externalData: prevData.externalData });
  }

  // Moving a standalone row into the reference currency makes its native
  // amount the reference amount, even when PATCH omits amount. Transfer pairs
  // keep their own shared-reference calculation in mutateTransferPair.
  if (
    isBaseTxAccountChanged &&
    prevData.currencyCode !== baseTransactionUpdateParams.currencyCode &&
    defaultUserCurrency.code === baseTransactionUpdateParams.currencyCode &&
    !isTwoLegTransfer(newData.transferNature ?? prevData.transferNature)
  ) {
    baseTransactionUpdateParams.refAmount = baseTransactionUpdateParams.amount;
  }

  if (
    !isTransferMetadataOnlyUpdate(newData, prevData) &&
    defaultUserCurrency.code !== baseTransactionUpdateParams.currencyCode
  ) {
    baseTransactionUpdateParams.refAmount = await calculateRefAmount({
      userId: newData.userId,
      amount: baseTransactionUpdateParams.amount,
      baseCode: baseTransactionUpdateParams.currencyCode,
      quoteCode: defaultUserCurrency.code,
      date: baseTransactionUpdateParams.time,
    });
  }

  return baseTransactionUpdateParams;
};
