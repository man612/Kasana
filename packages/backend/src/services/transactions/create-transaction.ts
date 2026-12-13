import { isTwoLegTransfer, ACCOUNT_TYPES, PAYMENT_TYPES, TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { findOrThrowNotFound } from '@common/utils/find-or-throw-not-found';
import { t } from '@i18n/index';
import { NotFoundError, UnexpectedError, ValidationError } from '@js/errors';
import { logger } from '@js/utils/logger';
import * as Accounts from '@models/accounts.model';
import Categories from '@models/categories.model';
import Payees from '@models/payees.model';
import * as Transactions from '@models/transactions.model';
import * as UsersCurrencies from '@models/users-currencies.model';
import { calculateRefAmount } from '@services/calculate-ref-amount.service';
import { applyPayeeCategorization } from '@services/payees/apply-categorization';
import { applyPayeeDefaultLocation } from '@services/payees/apply-default-location';
import { applyPayeeDefaultTags } from '@services/payees/apply-default-tags';
import { resolvePayeeForIncomingRow } from '@services/payees/resolve-payee-for-incoming-row';
import {
  assertSharedWritePhase1Guards,
  authorizeAccountWrite,
} from '@services/sharing/auth/authorize-account-write.service';
import { ensureUserCurrencyConnected } from '@services/sharing/auth/ensure-currency-connected.service';
import { matchTransactionToSubscriptions } from '@services/subscriptions/matching-engine';
import { settlePeriodOnConfirm } from '@services/subscriptions/settle-period-on-match';
import { isAutomationEligible } from '@services/transaction-automations/eligibility';
import { runTransactionAutomations } from '@services/transaction-automations/run-automations';
import { ConnectionError, DatabaseError, UniqueConstraintError } from 'sequelize';

import { withTransaction } from '../common/with-transaction';
import { createSingleRefund } from '../tx-refunds/create-single-refund.service';
import { pairTransferWithNewOppositeLeg } from './pair-transfer-opposite';
import { syncPaymentLegs } from './payment-legs';
import { tryMergeIntoPlanned } from './planned-matching';
import { assertPlannedCreateAllowed } from './planned-matching/assert-planned-invariants';
import { replaceExplicitTransactionTags } from './replace-explicit-transaction-tags';
import { manageSplits } from './splits';
import { linkTransactions } from './transactions-linking';
import type { CreateTransactionParams } from './types';

/**
 * Errors that leave the open Postgres transaction aborted, so swallowing them would turn
 * COMMIT into a silent rollback. `UniqueConstraintError` is server-side but extends
 * `ValidationError`, not `DatabaseError`.
 */
export const abortsTransaction = (error: unknown) =>
  error instanceof DatabaseError || error instanceof UniqueConstraintError || error instanceof ConnectionError;

/**
 * `mergedIntoPlanned` rides along on the tuple so every existing caller keeps destructuring
 * `[baseTx, oppositeTx]` untouched. It is set only when the row confirmed an existing plan,
 * which means no new row was created and post-processing jobs must leave it alone.
 */
type CreateTxResult = [baseTx: Transactions.default, oppositeTx?: Transactions.default] & {
  mergedIntoPlanned?: boolean;
};

/**
 * The account row is the only trustworthy source for `accountType`: a caller-supplied one
 * lets a hand-typed row claim to be bank data, which then drives the balance hooks. Provider
 * and importer code passes its own type explicitly and keeps it; everything reaching this
 * without one is a user typing a transaction, and gets the account's real type.
 *
 * Only a planned row may sit on a provider account without the provider having reported it,
 * because it records an intention the sync is expected to confirm later.
 */
const resolveAccountTypeForManualWrite = async ({
  accountId,
  accountOwnerUserId,
  isPlanned,
}: {
  accountId: string;
  accountOwnerUserId: number;
  isPlanned: boolean;
}): Promise<ACCOUNT_TYPES> => {
  const account = await findOrThrowNotFound({
    query: Accounts.getAccountById({ id: accountId, userId: accountOwnerUserId }),
    message: t({ key: 'accounts.accountNotFoundForTransaction' }),
  });

  if (account.type !== ACCOUNT_TYPES.system && !isPlanned) {
    throw new ValidationError({ message: t({ key: 'transactions.manualOnConnectedAccount' }) });
  }

  return account.type;
};

/**
 * Creates transaction and updates account balance.
 */
export const createTransaction = withTransaction(
  async ({
    amount,
    commissionRate = Money.zero(),
    userId,
    accountId,
    transferNature,
    destinationTransactionId,
    refundsTxId,
    refundsSplitId,
    refundsAmount,
    splits,
    tagIds,
    rawMerchantName,
    payeeId: callerPayeeId,
    payeeLocked: callerPayeeLocked,
    categoryIdIsExplicit = false,
    matchPlanned = false,
    applyAutomations = false,
    paymentLegs,
    ...payload
  }: CreateTransactionParams): Promise<CreateTxResult> => {
    if (applyAutomations) payload.externalData = { ...payload.externalData, applyAutomations: true };
    if (matchPlanned && paymentLegs?.length) {
      throw new ValidationError({ message: t({ key: 'transactions.paymentLegsNotAllowed' }) });
    }

    try {
      // Captured before the coercion below, which would hide a non-positive amount from
      // the planned-row invariants.
      const requestedAmount = amount;

      // Detect negative amounts - this is a bug in the caller code
      // Transaction amounts should ALWAYS be positive, with transactionType determining expense/income
      if (amount.isNegative()) {
        const stack = new Error().stack;
        logger.error('Negative amount detected in createTransaction. This is a bug - amounts must be positive.', {
          amount: amount.toNumber(),
          userId,
          accountId,
          transactionType: payload.transactionType,
          stack,
        });
        amount = amount.abs();
      }

      if (refundsTxId && transferNature !== TRANSACTION_TRANSFER_NATURE.not_transfer) {
        throw new ValidationError({
          message: t({ key: 'transactions.refundAndTransferNotAllowed' }),
        });
      }

      // Account-scoped auth: owners pass; recipients need `write`. The returned
      // `accountOwnerUserId` scopes downstream owner-only lookups (account row, category
      // set) so a shared-account write resolves correctly. Phase-1 guards block recipient
      // flows that need their own follow-up slices.
      const { isOwner, accountOwnerUserId } = await authorizeAccountWrite({
        userId,
        accountId,
      });
      assertSharedWritePhase1Guards({
        isOwner,
        involvesTransfer: isTwoLegTransfer(transferNature),
        involvesRefund: refundsTxId !== undefined && refundsTxId !== null,
      });

      if (payload.isPlanned) {
        await assertPlannedCreateAllowed({
          callerUserId: userId,
          accountId,
          amount: requestedAmount,
          transferNature,
          refundsTxId,
          refundsSplitId,
          originalId: payload.originalId,
          destinationAccountId: payload.destinationAccountId,
          destinationAmount: payload.destinationAmount,
          destinationTransactionId,
        });
      }

      const accountType =
        payload.accountType ??
        (await resolveAccountTypeForManualWrite({
          accountId,
          accountOwnerUserId,
          isPlanned: Boolean(payload.isPlanned),
        }));

      if (payload.categoryId !== undefined && payload.categoryId !== null) {
        await findOrThrowNotFound({
          query: Categories.findOne({ where: { id: payload.categoryId, userId: accountOwnerUserId } }),
          message: 'Category not found or does not belong to user.',
        });
      }

      const { currency: defaultUserCurrency } = await UsersCurrencies.getCurrency({
        userId,
        isDefaultCurrency: true,
      });

      const { currency: generalTxCurrency, defaultPaymentType } = await Accounts.getAccountCurrency({
        userId: accountOwnerUserId,
        id: accountId,
      });
      const paymentType = payload.paymentType ?? defaultPaymentType ?? PAYMENT_TYPES.bankTransfer;

      // Recipients writing on a shared account whose currency they haven't connected
      // would otherwise trip `currencyNotConnected` inside the ref-amount lookup.
      // Auto-connect so the guard stays internal and not user-facing.
      if (!isOwner && generalTxCurrency.code !== defaultUserCurrency.code) {
        await ensureUserCurrencyConnected({ userId, currencyCode: generalTxCurrency.code });
      }

      if (matchPlanned && transferNature === TRANSACTION_TRANSFER_NATURE.not_transfer && !payload.isPlanned) {
        const merged = await tryMergeIntoPlanned({
          accountId,
          amount,
          transactionType: payload.transactionType,
          currencyCode: generalTxCurrency.code,
          incoming: {
            time: payload.time ?? new Date(),
            note: payload.note,
            originalId: payload.originalId,
            externalData: payload.externalData,
            commissionRate,
            cashbackAmount: payload.cashbackAmount,
            originalAmount: payload.originalAmount,
            originalCurrencyCode: payload.originalCurrencyCode,
            accountType,
            rawMerchantName,
            externalUrl: payload.externalUrl,
            externalReference: payload.externalReference,
            location: payload.location,
          },
        });

        if (merged) {
          // The plan may already be linked to a subscription; confirming it is the payment.
          await settlePeriodOnConfirm({ transaction: merged, userId: accountOwnerUserId });

          const mergedResult: CreateTxResult = [merged];
          mergedResult.mergedIntoPlanned = true;
          return mergedResult;
        }
      }

      // Resolve Payee for provider-sync rows. Caller-supplied `payeeId` wins
      // (manual UI assignment); otherwise extract from `rawMerchantName` only
      // when the row isn't locked. Transfers skip extraction entirely — they
      // model internal account moves, not merchant interactions.
      //
      // Both the caller-supplied id and the extraction are scoped to
      // `accountOwnerUserId`, not the caller — Payees belong to the account
      // owner just like Categories. On a shared-account write the recipient
      // must pick from the owner's payee list; their own private payees are
      // out of scope for rows that live on someone else's account.
      let resolvedPayeeId: string | null = null;
      if (callerPayeeId) {
        const ownedPayee = await Payees.findOne({
          where: { id: callerPayeeId, userId: accountOwnerUserId },
          attributes: ['id'],
        });
        if (!ownedPayee) {
          throw new NotFoundError({ message: t({ key: 'payees.notFound' }) });
        }
        resolvedPayeeId = callerPayeeId;
      }
      if (!callerPayeeLocked && !resolvedPayeeId && !isTwoLegTransfer(transferNature)) {
        resolvedPayeeId = await resolvePayeeForIncomingRow({
          ownerUserId: accountOwnerUserId,
          rawMerchantName,
          note: payload.note,
          failureLogMessage: 'Failed to resolve Payee during createTransaction; continuing without link',
        });
      }

      const generalTxParams: Transactions.CreateTransactionPayload & {
        time: Date;
      } = {
        ...payload,
        paymentType,
        time: payload.time ?? new Date(),
        amount,
        refAmount: amount,
        commissionRate,
        refCommissionRate: commissionRate,
        userId,
        accountId,
        accountType,
        transferNature,
        currencyCode: generalTxCurrency.code,
        transferId: undefined,
        refCurrencyCode: defaultUserCurrency.code,
        payeeId: resolvedPayeeId,
        payeeLocked: callerPayeeLocked ?? false,
      };

      if (defaultUserCurrency.code !== generalTxCurrency.code) {
        generalTxParams.refAmount = await calculateRefAmount({
          userId,
          amount: generalTxParams.amount,
          baseCode: generalTxCurrency.code,
          quoteCode: defaultUserCurrency.code,
          date: generalTxParams.time,
        });
        generalTxParams.refCommissionRate = await calculateRefAmount({
          userId,
          amount: generalTxParams.commissionRate || Money.zero(),
          baseCode: generalTxCurrency.code,
          quoteCode: defaultUserCurrency.code,
          date: generalTxParams.time,
        });
      }

      const baseTransaction = await Transactions.createTransaction(generalTxParams);

      let transactions: CreateTxResult = [baseTransaction!];

      if (refundsTxId && !isTwoLegTransfer(transferNature)) {
        await createSingleRefund({
          userId,
          originalTxId: refundsTxId,
          refundTxId: baseTransaction!.id,
          splitId: refundsSplitId,
          amount: refundsAmount,
        });
      } else if (isTwoLegTransfer(transferNature)) {
        logger.info('Transfer transaction creation');
        /**
         * If transaction is transfer between two accounts, add transferId to both
         * transactions to connect them, and use destinationAmount and destinationAccountId
         * for the second transaction.
         */

        if (destinationTransactionId) {
          /**
           * When "destinationTransactionId" is provided, we don't need to create an
           * opposite transaction, since it's expected to use the existing one.
           * We need to update the existing one, or fail the whole creation if it
           * doesn't exist
           */
          const result = await linkTransactions({
            userId,
            ids: [[baseTransaction!.id, destinationTransactionId]],
            ignoreBaseTxTypeValidation: true,
          });
          if (result[0]) {
            const [baseTx, oppositeTx] = result[0];
            transactions = [baseTx, oppositeTx];
          } else {
            logger.info('Cannot create transaction with provided params', {
              ids: [[baseTransaction!.id, destinationTransactionId]],
              result,
            });
            throw new UnexpectedError({ message: t({ key: 'transactions.cannotCreateWithParams' }) });
          }
        } else {
          const res = await pairTransferWithNewOppositeLeg({
            baseTransaction: baseTransaction!,
            destinationAccountId: payload.destinationAccountId,
            destinationAmount: payload.destinationAmount,
            userId,
            transactionType: payload.transactionType,
            transferNature,
          });
          transactions = [res.baseTx, res.oppositeTx];
        }
      }

      // Handle splits for non-transfer transactions
      if (splits && splits.length > 0 && !isTwoLegTransfer(transferNature)) {
        await manageSplits({
          transactionId: baseTransaction!.id,
          userId,
          categoryOwnerUserId: accountOwnerUserId,
          splits,
          transactionAmount: amount,
          transactionCurrencyCode: generalTxCurrency.code,
          transactionTime: generalTxParams.time,
          transferNature,
        });
      }

      // Creation treats omitted and empty tags as no explicit join-table write.
      if (tagIds && tagIds.length > 0) {
        await replaceExplicitTransactionTags({ transaction: baseTransaction!, userId, tagIds });
      }

      if (!isTwoLegTransfer(transferNature)) {
        try {
          await matchTransactionToSubscriptions({ transaction: baseTransaction!, userId });
        } catch (error) {
          if (abortsTransaction(error)) throw error;

          logger.error({
            message: `Failed to match transaction ${baseTransaction!.id} to subscriptions`,
            error: error as Error,
          });
        }
      }

      // An `enforce`-mode Payee's `defaultCategoryId` normally overrides even a
      // passed `categoryId` (the point of enforce mode; manual/bank-sync callers
      // rely on it). CSV/Wallet import opts out via `categoryIdIsExplicit`, where
      // the mapped-column category is authoritative. Inert without a `categoryId`,
      // so import rows with no mapped category still get enforce/hint.
      const skipPayeeCategorization =
        categoryIdIsExplicit && payload.categoryId !== undefined && payload.categoryId !== null;

      // User automations — after subscription matching (whose category wins) and before
      // payee categorization (which refuses to override `user_rule`). `isPlanned` is
      // load-bearing: `resolveAccountTypeForManualWrite` reports the provider type for a
      // manually created planned row on a connected account, which would read as eligible.
      if (
        isOwner &&
        isAutomationEligible({
          accountType,
          externalData: payload.externalData,
          transferNature,
          isPlanned: Boolean(payload.isPlanned),
        })
      ) {
        try {
          const applied = await runTransactionAutomations({
            transactionId: baseTransaction!.id,
            userId: accountOwnerUserId,
            skipSetCategory: skipPayeeCategorization,
          });
          if (applied) {
            transactions[0] = applied;
            // A set_payee action must drive the payee defaults below, not the extraction's payee.
            resolvedPayeeId = applied.payeeId;
          }
        } catch (error) {
          if (abortsTransaction(error)) throw error;

          logger.error({
            message: `Automations failed for tx ${baseTransaction!.id} (user ${accountOwnerUserId}); kept as-is`,
            error: error as Error,
          });
        }
      }

      // Auto-categorize via `payee_rule` — runs AFTER subscription matching so
      // subscription_rule wins on conflict. The helper itself handles the
      // mode-based meta stamping and the overridable-source precedence; we
      // just hand it the linked payeeId.
      //
      // Gated on `isOwner`: when a recipient writes on the owner's shared
      // account we resolve the payee from the owner's namespace but skip
      // categorization here. The row's account belongs to the owner, so the
      // owner's post-sync note fuzzy backfill (or a manual re-categorize) is
      // the appropriate actor for applying their categorization rules.
      // `applyPayeeCategorization` itself filters by `userId` against both
      // the Payee and the Transaction row, which doesn't fit a recipient
      // caller — short-circuiting here also keeps that helper's contract
      // narrow.
      if (isOwner && resolvedPayeeId && !isTwoLegTransfer(transferNature)) {
        if (!skipPayeeCategorization) {
          try {
            const updated = await applyPayeeCategorization({
              accountOwnerUserId,
              transactionId: baseTransaction!.id,
              payeeId: resolvedPayeeId,
            });
            if (updated) {
              transactions[0] = updated;
            }
          } catch (error) {
            logger.error({
              message: 'Failed to apply payee_rule categorization; leaving transaction uncategorized',
              error: error as Error,
            });
          }
        }

        // Payee default tags, add-only. An explicit `tagIds` (even `[]`) is the
        // final tag set only when the caller also picked the payee. A payee
        // resolved here was unknown to the caller, so its defaults merge on top.
        //
        // No catch-and-continue here: `applyPayeeDefaultTags` joins this
        // create's transaction via `withTransaction`, and a failed SQL
        // statement aborts the whole Postgres transaction — swallowing the
        // error would just poison every subsequent query before commit.
        // Letting it propagate keeps the create atomic and surfaces a real
        // error to the caller instead of silently dropping tags.
        if (tagIds === undefined || !callerPayeeId) {
          await applyPayeeDefaultTags({
            accountOwnerUserId,
            transactionId: baseTransaction!.id,
            payeeId: resolvedPayeeId,
          });
        }

        // Same "caller didn't mention it" contract as tags: an explicit `location`
        // (even null, the form's cleared state) is the client's final answer.
        if (payload.location === undefined) {
          const appliedLocation = await applyPayeeDefaultLocation({
            accountOwnerUserId,
            transactionId: baseTransaction!.id,
            payeeId: resolvedPayeeId,
          });
          if (appliedLocation) transactions[0]!.location = appliedLocation;
        }
      }

      // Last, so the linked rows copy the category and payee the steps above settled on.
      if (paymentLegs?.length) {
        await syncPaymentLegs({ userId, mainTxId: baseTransaction!.id, legs: paymentLegs });
      }

      return transactions;
    } catch (e) {
      if (process.env.NODE_ENV !== 'test') {
        logger.error(e as Error);
      }
      throw e;
    }
  },
);
