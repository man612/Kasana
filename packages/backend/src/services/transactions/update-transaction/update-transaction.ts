import { ACCOUNT_TYPES, TRANSACTION_TRANSFER_NATURE, isTwoLegTransfer } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { findOrThrowNotFound } from '@common/utils/find-or-throw-not-found';
import { t } from '@i18n/index';
import { NotFoundError, ValidationError } from '@js/errors';
import { logger } from '@js/utils/logger';
import * as Accounts from '@models/accounts.model';
import Categories from '@models/categories.model';
import Payees from '@models/payees.model';
import { deleteSplitsForTransaction } from '@models/transaction-splits.model';
import * as Transactions from '@models/transactions.model';
import * as UsersCurrencies from '@models/users-currencies.model';
import { getUserDefaultCategory } from '@models/users.model';
import { calculateRefAmount } from '@services/calculate-ref-amount.service';
import { assertLoanEditAllowed } from '@services/loans/assert-loan-edit-allowed';
import { assertSharedWritePhase1Guards } from '@services/sharing/auth/authorize-account-write.service';
import { ensureUserCurrencyConnected } from '@services/sharing/auth/ensure-currency-connected.service';
import { settlePeriodOnConfirm } from '@services/subscriptions/settle-period-on-match';
import { validateRefundLinks } from '@services/tx-refunds/validate-refund-links';

import { withTransaction } from '../../common/with-transaction';
import { getWritableTransactionById } from '../get-by-id';
import { buildManualCategorizationMeta } from '../manual-categorization-meta';
import { syncPaymentLegs } from '../payment-legs';
import {
  assertAccountCanHoldPlans,
  assertPlannedFlipAllowed,
  assertPlannedStandalone,
  assertPlannedWriteAllowed,
} from '../planned-matching/assert-planned-invariants';
import { replaceExplicitTransactionTags } from '../replace-explicit-transaction-tags';
import { manageSplits } from '../splits';
import { type UpdateTransactionParams } from '../types';
import { matchEditedTransactionToSubscriptions } from './match-edited-transaction-to-subscriptions';
import { prepareRefundReconciliation, relinkRefunds } from './refund-reconciliation';
import { touchesRefundState } from './refund-state-change';
import { isTransferMetadataOnlyUpdate } from './transfer-metadata-only';
import {
  clearOriginalSourceProvider,
  isCreatingTransfer,
  isDiscardingTransfer,
  mutateTransferPair,
} from './transfer-pair-mutation';

/**
 * Resolved auth context computed once at the top of `updateTransaction`. Threaded into
 * helpers so that account/category lookups go against the *owner* and DB writes filter
 * by the *creator* (`prevData.userId`) — not the caller — when a recipient is editing
 * a shared-account transaction.
 */
interface UpdateAuthContext {
  callerUserId: number;
  accountOwnerUserId: number;
  txCreatorUserId: number;
  isOwner: boolean;
}

export const EXTERNAL_ACCOUNT_RESTRICTED_UPDATION_FIELDS = ['amount', 'time', 'transactionType', 'accountId'];

/**
 * 1. Do not allow editing specified fields
 * 2. Do now allow editing non-source transaction (TODO: except it's an external one)
 */
const validateTransaction = async (
  newData: UpdateTransactionParams,
  prevData: Transactions.default,
  ctx: UpdateAuthContext,
) => {
  if (newData.id !== prevData.id) throw new ValidationError({ message: t({ key: 'transactions.idCannotBeChanged' }) });

  // Check the account type, not the transaction type
  // A system transaction in a monobank account should be treated as external.
  // Auth has already been gated by the parent `updateTransaction`, so we look up the
  // account against the *owner's* userId (which equals the caller for owned txs).
  const account = await findOrThrowNotFound({
    query: Accounts.getAccountById({
      userId: ctx.accountOwnerUserId,
      id: prevData.accountId,
    }),
    message: t({ key: 'accounts.accountNotFoundForTransaction' }),
  });

  // A planned row holds user-entered intent, not provider data, so the provider-account
  // field locks stay off until it merges into a real transaction.
  const isExternalAccount = account.type !== ACCOUNT_TYPES.system && !prevData.isPlanned;

  if (isExternalAccount) {
    if (EXTERNAL_ACCOUNT_RESTRICTED_UPDATION_FIELDS.some((field) => newData[field] !== undefined)) {
      throw new ValidationError({
        message: t({ key: 'transactions.editReadonlyFields' }),
      });
    }
  }

  if (newData.transactionType && isExternalAccount && newData.transactionType !== prevData.transactionType) {
    throw new ValidationError({
      message: t({ key: 'transactions.changeTypeNotAllowed' }),
    });
  }

  // Unchecking Planned claims the money has already moved. On a provider account only the
  // provider gets to make that claim, by syncing the real transaction into this row. A
  // request that also moves the row elsewhere is judged on where it lands instead, which
  // the destination check in `updateTransaction` owns.
  const isMovingToAnotherAccount = Boolean(newData.accountId && newData.accountId !== prevData.accountId);

  if (
    newData.isPlanned === false &&
    prevData.isPlanned &&
    account.type !== ACCOUNT_TYPES.system &&
    !isMovingToAnotherAccount
  ) {
    throw new ValidationError({
      message: t({ key: 'transactions.plannedUnflipOnConnectedAccount' }),
    });
  }

  if (newData.refundedByTxIds !== undefined && newData.refundsTargets !== undefined) {
    throw new ValidationError({
      message: t({ key: 'transactions.bothRefundFieldsNotAllowed' }),
    });
  }

  if (
    prevData.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_portfolio ||
    prevData.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_venture
  ) {
    throw new ValidationError({
      message: t({ key: 'transactions.cannotEditPortfolioLinkedTransaction' }),
    });
  }

  await assertLoanEditAllowed({
    newData,
    prevData,
    callerUserId: ctx.callerUserId,
    accountOwnerUserId: ctx.accountOwnerUserId,
  });

  // We doesn't allow users to change non-source trasnaction for several reasons:
  // 1. Most importantly – to make things simpler. For now there's no case that
  //    exactly non-source tx should be changed, so it's just easier to not
  //    code that logic
  // 2. To keep `refAmount` calculation correct abd be tied exactly to source tx.
  //    Otherwise we will need to code additional logic to handle that
  // For now keep that logic only for system transactions
  // if (
  //   prevData.accountType === ACCOUNT_TYPES.system &&
  //   prevData.transferNature === TRANSACTION_TRANSFER_NATURE.common_transfer &&
  //   prevData.transactionType !== TRANSACTION_TYPES.expense
  // ) {
  //   throw new ValidationError({
  //     message: 'You cannot edit non-primary transfer transaction',
  //   });
  // }
};

const makeBasicBaseTxUpdation = async (
  newData: UpdateTransactionParams,
  prevData: Transactions.default,
  ctx: UpdateAuthContext,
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

  const reconciliation = await prepareRefundReconciliation({
    payload: newData,
    previouslyLinked: prevData.refundLinked,
  });

  if (reconciliation.kind !== 'unchanged') {
    baseTransactionUpdateParams.refundLinked = reconciliation.kind === 'replace';
  }

  // Links must be recreated against the updated amount and currency, inside
  // the same outer transaction as unlinking and the remaining write steps.
  const baseTransaction = await Transactions.updateTransactionById(baseTransactionUpdateParams);
  if (reconciliation.kind === 'replace') {
    await relinkRefunds(reconciliation.links);
  }

  return baseTransaction;
};

/**
 * Updates transaction and updates account balance.
 */
export const updateTransaction = withTransaction(
  async (
    payload: UpdateTransactionParams,
  ): Promise<[baseTx: Transactions.default, oppositeTx?: Transactions.default]> => {
    try {
      // Single fetch + write-authorization gate. `getWritableTransactionById` throws 404
      // when the caller has no claim, 401 when scope: 'own' is violated. Returns a
      // pre-resolved `authCtx` so this service doesn't reassemble auth primitives.
      const { tx: prevData, ctx: authCtx } = await getWritableTransactionById({
        id: payload.id,
        userId: payload.userId,
        include: Transactions.prepareTXInclude({ includeSplits: true }),
      });

      const ctx: UpdateAuthContext = {
        callerUserId: payload.userId,
        accountOwnerUserId: authCtx.accountOwnerUserId,
        txCreatorUserId: prevData.userId,
        isOwner: authCtx.isOwner,
      };

      assertPlannedWriteAllowed({ transaction: prevData, callerUserId: payload.userId });

      // A leg copies its main row, so an edit made here would be overwritten.
      if (prevData.paymentParentId) {
        throw new ValidationError({ message: t({ key: 'transactions.paymentLegEditThroughMain' }) });
      }

      if (payload.isPlanned === true && !prevData.isPlanned) {
        await assertPlannedFlipAllowed({ transaction: prevData, callerUserId: payload.userId });
      }

      // A row that ends up planned must satisfy the create-time invariants, whether it was
      // planned before or flips in this request: the same edit can move it onto an account
      // whose balance is replayed from its transactions, or pair it with another row
      // (loan linking reaches this path with transfer fields).
      const endsPlanned = payload.isPlanned ?? prevData.isPlanned;

      if (endsPlanned) {
        if (payload.accountId && payload.accountId !== prevData.accountId) {
          await assertAccountCanHoldPlans({ accountId: payload.accountId, callerUserId: payload.userId });
        }

        await assertPlannedStandalone({
          transaction: prevData,
          update: payload,
          message: t({ key: 'transactions.plannedMustBeStandalone' }),
        });
      }

      // Only an explicit nature change — promoting a non-transfer to a transfer, or
      // explicitly discarding a transfer link — has its own broken cross-user
      // opposite-tx handling and stays blocked for recipients.
      assertSharedWritePhase1Guards({
        isOwner: authCtx.isOwner,
        involvesTransfer: isCreatingTransfer(payload, prevData) || isDiscardingTransfer(payload, prevData),
        involvesRefund: payload.refundedByTxIds !== undefined || payload.refundsTargets !== undefined,
        changesAccountId: payload.accountId !== undefined && payload.accountId !== prevData.accountId,
      });

      // Recipients editing a shared-account tx whose currency they haven't connected
      // would otherwise trip `currencyNotConnected` inside the ref-amount lookup.
      // Auto-connect so the guard stays internal and not user-facing.
      if (!authCtx.isOwner) {
        const { currency: callerDefaultCurrency } = await UsersCurrencies.getCurrency({
          userId: ctx.callerUserId,
          isDefaultCurrency: true,
        });
        if (prevData.currencyCode !== callerDefaultCurrency.code) {
          await ensureUserCurrencyConnected({
            userId: ctx.callerUserId,
            currencyCode: prevData.currencyCode,
          });
        }
      }

      // Validate that passed parameters are not breaking anything
      await validateTransaction(payload, prevData, ctx);

      if (payload.categoryId !== undefined && payload.categoryId !== null) {
        await findOrThrowNotFound({
          query: Categories.findOne({
            where: { id: payload.categoryId, userId: ctx.accountOwnerUserId },
          }),
          message: 'Category not found or does not belong to user.',
        });
      }

      // Make basic updation to the base transaction. "Transfer" transactions
      // handled down in the code
      const baseTransaction = await makeBasicBaseTxUpdation(payload, prevData, ctx);

      const updatedTransactions = await mutateTransferPair({ payload, prevData, baseTransaction });

      // Handle splits
      const isTransfer = isTwoLegTransfer(baseTransaction.transferNature) || isTwoLegTransfer(payload.transferNature);

      if (payload.splits !== undefined) {
        if (isTransfer) {
          // If transaction is or becomes a transfer, delete any existing splits.
          // Auth on the parent transaction has already passed, so split deletion is
          // keyed by transactionId only — recipient writers can clear owner-authored
          // splits when permitted by `transactionsWriteScope`.
          await deleteSplitsForTransaction({ transactionId: baseTransaction.id });
        } else if (payload.splits === null || payload.splits.length === 0) {
          // Explicitly clearing splits
          await deleteSplitsForTransaction({ transactionId: baseTransaction.id });
        } else {
          // Update splits. `userId` here is creator metadata stamped on newly
          // inserted split rows — internal lookups inside `manageSplits` are keyed
          // by `transactionId` only. `categoryOwnerUserId` scopes the category-existence
          // check so recipients on shared accounts validate against the owner's set.
          await manageSplits({
            transactionId: baseTransaction.id,
            userId: ctx.callerUserId,
            categoryOwnerUserId: ctx.accountOwnerUserId,
            splits: payload.splits,
            transactionAmount: baseTransaction.amount,
            transactionCurrencyCode: baseTransaction.currencyCode,
            transactionTime: baseTransaction.time,
            transferNature: baseTransaction.transferNature,
          });
        }
      } else if (isCreatingTransfer(payload, prevData)) {
        // If transaction is becoming a transfer, clear any existing splits
        await deleteSplitsForTransaction({ transactionId: baseTransaction.id });
      }

      // Omitted keeps the associations; null and [] explicitly clear them.
      if (payload.tagIds !== undefined) {
        await replaceExplicitTransactionTags({
          transaction: baseTransaction,
          userId: payload.userId,
          tagIds: payload.tagIds ?? [],
        });
      }

      await matchEditedTransactionToSubscriptions({
        transaction: updatedTransactions[0],
        payload,
        prevData,
        accountOwnerUserId: ctx.accountOwnerUserId,
      });

      // Confirming a plan is the moment its money moves, so a subscription it is linked to
      // can settle its period now.
      if (prevData.isPlanned && !baseTransaction.isPlanned) {
        await settlePeriodOnConfirm({ transaction: baseTransaction, userId: ctx.accountOwnerUserId });
      }

      await syncPaymentLegs({
        userId: payload.userId,
        mainTxId: baseTransaction.id,
        legs: payload.paymentLegs,
        mainCurrencyChanged: baseTransaction.currencyCode !== prevData.currencyCode,
      });

      if (touchesRefundState({ payload, prevData, baseTransaction })) {
        await validateRefundLinks({ userId: ctx.txCreatorUserId, txId: payload.id });
      }

      return updatedTransactions;
    } catch (e) {
      logger.error(e as Error);
      throw e;
    }
  },
);
