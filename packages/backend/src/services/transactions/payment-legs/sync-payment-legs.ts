import { MAX_PAYMENT_LEGS, TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import type { Money } from '@common/types/money';
import { findOrThrowNotFound } from '@common/utils/find-or-throw-not-found';
import { t } from '@i18n/index';
import Accounts from '@models/accounts.model';
import TransactionSplits from '@models/transaction-splits.model';
import * as Transactions from '@models/transactions.model';
import { isPreBookingRow } from '@services/bank-data-providers/enablebanking/utils/transaction-metadata';
import { withTransaction } from '@services/common/with-transaction';
import { Op } from 'sequelize';

import { findPaymentRows } from './find-payment-rows';
import { isLinkedLeg } from './in-payment';
import { copyToLegs, createLeg, invalidPaymentLeg, linkLeg } from './payment-leg-row-writes';
import { unlinkPaymentLeg } from './unlink-payment-legs';

export type PaymentLegParam =
  | { transactionId: string; accountId?: undefined; amount?: Money; paymentAmount?: Money }
  | { transactionId?: undefined; accountId: string; amount: Money; paymentAmount?: Money };

const ownsAccount = ({ accountId, userId }: { accountId: string; userId: number }) =>
  Accounts.count({ where: { id: accountId, userId } });

const assertMainCanHoldLegs = async ({ main, ownerId }: { main: Transactions.default; ownerId: number | null }) => {
  const [splitsCount, ownsMainAccount] = await Promise.all([
    TransactionSplits.count({ where: { transactionId: main.id } }),
    ownerId === null || ownsAccount({ accountId: main.accountId, userId: ownerId }),
  ]);

  if (
    main.transferNature !== TRANSACTION_TRANSFER_NATURE.not_transfer ||
    main.isPlanned ||
    (ownerId !== null && main.refundLinked) ||
    main.paymentParentId ||
    isPreBookingRow({ tx: main }) ||
    splitsCount > 0 ||
    !ownsMainAccount
  ) {
    throw invalidPaymentLeg({ key: 'transactions.paymentLegsNotAllowed' });
  }
};

/**
 * Brings the other rows of a multi-account payment in line with its main row. `legs` undefined
 * re-copies the shared fields to the current legs; `null` or `[]` removes them all; an array is
 * the full new set, matched to the current legs by `transactionId`. A removed leg the payment
 * created is deleted, a linked one is restored to a standalone row.
 */
export const syncPaymentLegs = withTransaction(
  async ({
    userId,
    mainTxId,
    legs,
    mainCurrencyChanged = false,
  }: {
    userId: number;
    mainTxId: string;
    legs?: PaymentLegParam[] | null;
    mainCurrencyChanged?: boolean;
  }) => {
    const findLegs = ({ ids }: { ids?: string[] } = {}) =>
      findPaymentRows({ where: { paymentParentId: mainTxId, ...(ids && { id: { [Op.in]: ids } }) } });
    const findMain = () =>
      findOrThrowNotFound({
        query: Transactions.default.findByPk(mainTxId),
        message: t({ key: 'transactions.notFound' }),
      });

    const current = await findLegs();

    if (legs === undefined) {
      if (!current.length) return;
      const main = await findMain();
      // A plain re-copy runs on any edit of the main, including a share recipient's.
      await assertMainCanHoldLegs({ main, ownerId: null });
      await copyToLegs({ main, staleConversions: mainCurrencyChanged, legs: current.map((row) => ({ row })) });
      return;
    }

    const desired = legs ?? [];
    if (!current.length && !desired.length) return;
    const keptIds = desired.flatMap((leg) => (leg.transactionId ? [leg.transactionId] : []));

    // Checked before any removal, so only the main account's owner can drop the payment's rows.
    const main = await findMain();
    if (desired.length) {
      await assertMainCanHoldLegs({ main, ownerId: userId });
    } else if (!(await ownsAccount({ accountId: main.accountId, userId }))) {
      throw invalidPaymentLeg({ key: 'transactions.paymentLegsNotAllowed' });
    }
    if (desired.length > MAX_PAYMENT_LEGS || new Set(keptIds).size !== keptIds.length) {
      throw invalidPaymentLeg({ key: 'transactions.paymentLinkNotAllowed' });
    }
    const createdAccountIds = desired.flatMap((leg) => {
      if (leg.accountId) return [leg.accountId];
      const row = current.find((item) => item.id === leg.transactionId);
      return row && !isLinkedLeg(row) ? [row.accountId] : [];
    });
    if (new Set(createdAccountIds).size !== createdAccountIds.length) {
      throw invalidPaymentLeg({ key: 'transactions.paymentLegDuplicateAccount' });
    }

    for (const leg of current) {
      if (keptIds.includes(leg.id)) continue;
      if (isLinkedLeg(leg)) await unlinkPaymentLeg({ leg });
      else await Transactions.deleteTransactionById({ id: leg.id, userId: leg.userId });
    }
    if (!desired.length) return;

    for (const leg of desired) {
      if (leg.transactionId && !current.some((row) => row.id === leg.transactionId)) {
        await linkLeg({ userId, main, transactionId: leg.transactionId });
      }
    }

    const rows = keptIds.length ? await findLegs({ ids: keptIds }) : [];
    await copyToLegs({
      main,
      staleConversions: mainCurrencyChanged,
      legs: rows.map((row) => {
        const input = desired.find((leg) => leg.transactionId === row.id)!;
        if (isLinkedLeg(row) && input.amount && !input.amount.equals(row.amount)) {
          throw invalidPaymentLeg({ key: 'transactions.paymentLinkedAmountFixed' });
        }
        return { row, amount: input.amount, paymentAmount: input.paymentAmount };
      }),
    });

    for (const leg of desired) {
      if (leg.accountId) {
        await createLeg({
          userId,
          main,
          accountId: leg.accountId,
          amount: leg.amount,
          paymentAmount: leg.paymentAmount,
        });
      }
    }
  },
);

/** Re-copies the shared fields of each payment among `mainIds`, for writers that change a main row in bulk. */
export const syncLegsOfMains = async ({ mainIds }: { mainIds: string[] }) => {
  if (!mainIds.length) return;
  const legs = await findPaymentRows({
    where: { paymentParentId: { [Op.in]: mainIds } },
    attributes: ['userId', 'paymentParentId'],
  });
  const userIdByMainId = new Map(legs.map((leg) => [leg.paymentParentId!, leg.userId]));
  for (const [mainTxId, userId] of userIdByMainId) {
    await syncPaymentLegs({ userId, mainTxId });
  }
};
