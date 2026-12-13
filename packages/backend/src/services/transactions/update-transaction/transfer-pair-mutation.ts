import { ACCOUNT_TYPES, TRANSACTION_TRANSFER_NATURE, isTwoLegTransfer } from '@bt/shared/types';
import { t } from '@i18n/index';
import { NotFoundError, ValidationError } from '@js/errors';
import { removeUndefinedKeys } from '@js/helpers';
import * as Accounts from '@models/accounts.model';
import { findTransactions } from '@models/transactions-query';
import * as Transactions from '@models/transactions.model';
import { deriveImpliedDestinationAmount } from '@services/loans/implied-destination-amount';
import { assertTxWriteAccess } from '@services/sharing/auth/authorize-account-write.service';

import { pairTransferWithNewOppositeLeg, reconcileTransferReferenceAmounts } from '../pair-transfer-opposite';
import { linkTransactions } from '../transactions-linking';
import type { UpdateTransactionParams } from '../types';
import { isTransferMetadataOnlyUpdate } from './transfer-metadata-only';

// Clears `importedFrom` on a row that changes account: a relink of the new account
// must not type it as a bank row. `originalId` stays, provider sync dedups on it.
export const clearOriginalSourceProvider = ({ externalData }: { externalData: Transactions.default['externalData'] }) =>
  externalData?.originalSource
    ? { ...externalData, originalSource: { ...externalData.originalSource, importedFrom: null } }
    : undefined;

// Do not scope by creator: an authorized shared-account pair can span users.
// Null IDs must never select unrelated non-transfer rows. A caller decides whether
// a missing opposite is an error (update) or an already-cleared pair (unlink).
const findWritableOpposite = async ({
  transferId,
  baseId,
  userId,
}: {
  transferId: string | null | undefined;
  baseId: string;
  userId: number;
}): Promise<Transactions.default | undefined> => {
  if (!transferId) return undefined;
  const rows = await findTransactions({
    where: { transferId },
    planned: 'include',
    access: 'unscoped-internal',
    balanceAdjustments: 'include',
    transfers: 'include',
    completeness: 'all',
  });
  const opposite = rows.find((row) => row.id !== baseId);
  if (opposite) {
    await assertTxWriteAccess({ userId, tx: opposite, notFoundKey: 'transactions.oppositeTransactionNotFound' });
  }
  return opposite;
};

type HelperFunctionsArgs = [UpdateTransactionParams, Transactions.default, Transactions.default];

/**
 * If previously the base tx was transfer, we need to:
 *
 * 1. Find opposite tx to get access to old tx data
 * 2. Update opposite tx data
 */
const updateTransferTransaction = async (params: HelperFunctionsArgs) => {
  const [newData, prevData] = params;
  let [, , baseTransaction] = params;

  const {
    userId,
    amount,
    destinationAmount,
    note,
    externalUrl,
    externalReference,
    location,
    time,
    paymentType,
    destinationAccountId,
    categoryId,
  } = newData;

  // Orphaned transfer leg: flagged as a transfer but `transferId` was cleared, so it has
  // no pair to update. Querying `findAll({ transferId: null })` would match every other
  // null-transferId row in the DB and pick a bogus "opposite" (which then trips the auth
  // gate below and surfaces as a misleading "opposite not found"). Skip opposite handling
  // and keep just the base update that already ran upstream.
  if (!prevData.transferId) {
    return { baseTx: baseTransaction, oppositeTx: undefined };
  }

  const oppositeTx = await findWritableOpposite({ transferId: prevData.transferId, baseId: newData.id, userId });
  if (!oppositeTx) {
    throw new NotFoundError({
      message: t({ key: 'transactions.oppositeTransactionNotFound' }),
    });
  }

  const isDestinationAccountChanged = Boolean(destinationAccountId) && destinationAccountId !== oppositeTx.accountId;

  let updateOppositeTxParams = removeUndefinedKeys({
    id: oppositeTx.id,
    // Use the opposite tx's actual creator userId — the underlying model layer scopes its
    // UPDATE by `(id, userId)`, and for cross-user transfers the caller doesn't own the
    // opposite row. Auth on this account has already been verified above.
    userId: oppositeTx.userId,
    amount: destinationAmount !== undefined ? destinationAmount : undefined,
    refAmount: baseTransaction.refAmount,
    accountId: destinationAccountId,
    note,
    externalUrl,
    externalReference,
    location,
    time,
    paymentType,
    categoryId,
    currencyCode: oppositeTx.currencyCode,
    externalData: isDestinationAccountChanged
      ? clearOriginalSourceProvider({ externalData: oppositeTx.externalData })
      : undefined,
  });

  if (destinationAccountId && isDestinationAccountChanged) {
    // Since destinationAccountId is changed, we need to change currency too
    const { currency: oppositeTxCurrency, type: destinationAccountType } = await Accounts.getAccountCurrency({
      userId,
      id: destinationAccountId,
    });

    // Both ends are judged by the account's current type: the opposite leg may neither
    // leave a bank-linked account nor land on one.
    if (await Accounts.isBankLinkedAccount({ id: oppositeTx.accountId })) {
      throw new ValidationError({ message: t({ key: 'transactions.editReadonlyFields' }) });
    }
    if (destinationAccountType !== ACCOUNT_TYPES.system) {
      throw new ValidationError({ message: t({ key: 'transactions.manualOnConnectedAccount' }) });
    }

    updateOppositeTxParams = {
      ...updateOppositeTxParams,
      currencyCode: oppositeTxCurrency.code,
    };
  }

  // A base-amount edit must keep the pair in sync. Same-currency legs of a
  // transfer are always equal, so the destination leg mirrors the base amount
  // 1:1; with different currencies there is no exchange rate to assume, so
  // the caller must provide destinationAmount explicitly.
  if (amount !== undefined && destinationAmount === undefined) {
    const impliedDestinationAmount = deriveImpliedDestinationAmount({
      baseAmount: amount,
      destinationAmount,
      baseLegCurrencyCode: baseTransaction.currencyCode,
      destinationLegCurrencyCode: updateOppositeTxParams.currencyCode,
    });
    if (impliedDestinationAmount === undefined) {
      throw new ValidationError({
        message: t({ key: 'transactions.destinationAmountRequiredCrossCurrency' }),
      });
    }
    updateOppositeTxParams.amount = impliedDestinationAmount;
  }

  if (isTransferMetadataOnlyUpdate(newData, prevData)) {
    // A cross-owner pair may have different reference currencies. A metadata
    // edit must not reprice either leg or copy one owner's reference to the other.
    updateOppositeTxParams.refAmount = oppositeTx.refAmount;
  } else {
    // Other edits may omit destinationAmount (for example, a date edit).
    const effectiveDestinationAmount = updateOppositeTxParams.amount ?? oppositeTx.amount;

    const { oppositeRefAmount, baseTransaction: updatedBaseTransaction } = await reconcileTransferReferenceAmounts({
      userId,
      baseTransaction,
      destinationAmount: effectiveDestinationAmount,
      oppositeTxCurrencyCode: updateOppositeTxParams.currencyCode,
      date: baseTransaction.time,
    });

    updateOppositeTxParams.refAmount = oppositeRefAmount;
    baseTransaction = updatedBaseTransaction;
  }

  const destinationTransaction = await Transactions.updateTransactionById(updateOppositeTxParams);

  return { baseTx: baseTransaction, oppositeTx: destinationTransaction };
};

/**
 * If right now base tx is not transfer, but previously it was one, we need to:
 *
 * 1. unlink old opposite tx (remove transferId and set transferNature to not_transfer)
 * 2. remove "transferId" from base tx
 */
const unlinkOppositeTransaction = async (params: HelperFunctionsArgs) => {
  const [newData, prevData, baseTransaction] = params;

  const opposite = await findWritableOpposite({
    transferId: prevData.transferId,
    baseId: newData.id,
    userId: newData.userId,
  });
  if (opposite) {
    await Transactions.updateTransactionById({
      id: opposite.id,
      userId: opposite.userId,
      transferId: null,
      transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
    });
  }

  // Return the refreshed row — callers hold a stale `baseTransaction` snapshot
  // and need the cleared transferId/transferNature for the API response.
  return Transactions.updateTransactionById({
    id: baseTransaction.id,
    userId: baseTransaction.userId,
    transferId: null,
    transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
  });
};

const isUpdatingTransferTx = (payload: UpdateTransactionParams, prevData: Transactions.default) => {
  // nature label only affects reporting; the bookkeeping path is identical for both transfer kinds.
  const stillTransfer = payload.transferNature === undefined && isTwoLegTransfer(prevData.transferNature);

  // Previously was transfer, now also transfer
  const updatingTransfer = isTwoLegTransfer(payload.transferNature) && isTwoLegTransfer(prevData.transferNature);

  return stillTransfer || updatingTransfer;
};

export const isCreatingTransfer = (payload: UpdateTransactionParams, prevData: Transactions.default) => {
  return (
    isTwoLegTransfer(payload.transferNature) && prevData.transferNature === TRANSACTION_TRANSFER_NATURE.not_transfer
  );
};

export const isDiscardingTransfer = (payload: UpdateTransactionParams, prevData: Transactions.default) => {
  return (
    payload.transferNature !== undefined &&
    !isTwoLegTransfer(payload.transferNature) &&
    isTwoLegTransfer(prevData.transferNature)
  );
};

/**
 * Runs after the authorized base-row write, inside updateTransaction's existing
 * transaction. Keep the original base snapshot available to its later association
 * writes; the returned tuple is the refreshed API result. No independent transaction.
 */
export const mutateTransferPair = async ({
  payload,
  prevData,
  baseTransaction,
}: {
  payload: UpdateTransactionParams;
  prevData: Transactions.default;
  baseTransaction: Transactions.default;
}): Promise<[Transactions.default, Transactions.default?]> => {
  let updatedTransactions: [Transactions.default, Transactions.default?] = [baseTransaction];

  const helperFunctionsArgs: HelperFunctionsArgs = [payload, prevData, baseTransaction];

  if (isUpdatingTransferTx(payload, prevData)) {
    // Handle the case when initially tx was "expense", became "transfer",
    // but now user wants to unmark it from transfer and make "income"
    if (payload.transactionType !== undefined && payload.transactionType !== prevData.transactionType) {
      await unlinkOppositeTransaction(helperFunctionsArgs);
    }

    const { baseTx, oppositeTx } = await updateTransferTransaction(helperFunctionsArgs);

    updatedTransactions = [baseTx, oppositeTx];
  } else if (isCreatingTransfer(payload, prevData)) {
    if (payload.destinationTransactionId) {
      const result = await linkTransactions({
        userId: payload.userId,
        ids: [[updatedTransactions[0].id, payload.destinationTransactionId]],
        ignoreBaseTxTypeValidation: true,
      });
      const [baseTx, oppositeTx] = result[0]!;

      updatedTransactions = [baseTx, oppositeTx];
    } else {
      const { baseTx, oppositeTx } = await pairTransferWithNewOppositeLeg({
        baseTransaction,
        destinationAccountId: payload.destinationAccountId,
        destinationAmount: payload.destinationAmount,
        userId: payload.userId,
        // Edits usually omit the direction; the previous leg supplies it.
        transactionType: payload.transactionType ?? prevData.transactionType,
        transferNature: payload.transferNature,
        skipLoanOverpayAssert: payload.skipLoanOverpayAssert,
      });
      updatedTransactions = [baseTx, oppositeTx];
    }
  } else if (isDiscardingTransfer(payload, prevData)) {
    const unlinkedBaseTx = await unlinkOppositeTransaction(helperFunctionsArgs);
    if (unlinkedBaseTx) updatedTransactions = [unlinkedBaseTx];
  }

  return updatedTransactions;
};
