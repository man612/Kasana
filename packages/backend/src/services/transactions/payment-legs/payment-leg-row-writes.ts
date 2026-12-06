import { ACCOUNT_TYPES, TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { t } from '@i18n/index';
import { ValidationError } from '@js/errors';
import Accounts from '@models/accounts.model';
import TransactionSplits from '@models/transaction-splits.model';
import TransactionTags from '@models/transaction-tags.model';
import { findOneTransaction } from '@models/transactions-query';
import * as Transactions from '@models/transactions.model';
import { isPreBookingRow } from '@services/bank-data-providers/enablebanking/utils/transaction-metadata';
import { calculateRefAmount } from '@services/calculate-ref-amount.service';
import { Op } from 'sequelize';

import { findIdsInPayments, isLinkedLeg } from './in-payment';
import { pickLinkFields } from './unlink-payment-legs';

// Internal write primitives: syncPaymentLegs owns authorization of the main,
// replacement sequencing and the transaction. These retain the per-row checks.
export const invalidPaymentLeg = ({ key }: { key: string }) => new ValidationError({ message: t({ key }) });

const getTagIds = async ({ transactionId }: { transactionId: string }) =>
  (await TransactionTags.findAll({ where: { transactionId }, attributes: ['tagId'], raw: true })).map(
    (row) => row.tagId,
  );

const resolvePaymentAmount = ({
  main,
  currencyCode,
  paymentAmount,
}: {
  main: Transactions.default;
  currencyCode: string;
  paymentAmount: Money | null | undefined;
}) => {
  if (currencyCode === main.currencyCode) return null;
  if (!paymentAmount) throw invalidPaymentLeg({ key: 'transactions.paymentAmountRequired' });
  return paymentAmount;
};

const legRefAmount = ({
  ownerId,
  main,
  amount,
  currencyCode,
}: {
  ownerId: number;
  main: Transactions.default;
  amount: Money;
  currencyCode: string;
}) =>
  calculateRefAmount({
    userId: ownerId,
    amount,
    baseCode: currencyCode,
    quoteCode: main.refCurrencyCode,
    date: main.time,
  });

const createdLegFields = ({ main, amount }: { main: Transactions.default; amount: Money }) => ({
  amount,
  transactionType: main.transactionType,
  categoryId: main.categoryId,
  note: main.note,
  time: main.time,
  location: main.location,
  externalUrl: main.externalUrl,
  externalReference: main.externalReference,
  payeeId: main.payeeId,
  // Keeps background payee linking off the copy, so it can't drift from the main row.
  payeeLocked: true,
  categorizationMeta: main.categorizationMeta,
});

export const createLeg = async ({
  userId,
  main,
  accountId,
  amount,
  paymentAmount,
}: {
  userId: number;
  main: Transactions.default;
  accountId: string;
  amount: Money;
  paymentAmount?: Money;
}) => {
  const account = await Accounts.findOne({
    where: { id: accountId, userId },
    attributes: ['id', 'type', 'currencyCode', 'defaultPaymentType'],
  });
  if (!account || account.type !== ACCOUNT_TYPES.system || account.id === main.accountId) {
    throw invalidPaymentLeg({ key: 'transactions.paymentLegInvalidAccount' });
  }

  const leg = await Transactions.createTransaction({
    ...createdLegFields({ main, amount }),
    paymentType: account.defaultPaymentType ?? main.paymentType,
    refAmount: await legRefAmount({ ownerId: userId, main, amount, currencyCode: account.currencyCode }),
    userId,
    accountId,
    currencyCode: account.currencyCode,
    refCurrencyCode: main.refCurrencyCode,
    accountType: account.type,
    transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
    paymentParentId: main.id,
    paymentAmount: resolvePaymentAmount({ main, currencyCode: account.currencyCode, paymentAmount }),
  });
  await leg!.$set('tags', await getTagIds({ transactionId: main.id }));
};

export const linkLeg = async ({
  userId,
  main,
  transactionId,
}: {
  userId: number;
  main: Transactions.default;
  transactionId: string;
}) => {
  // The policies exclude planned rows, transfers, balance adjustments, and soft-deleted or merged rows.
  // The row lock makes a concurrent link of the same row wait, then miss on `paymentParentId: null`.
  const row = await findOneTransaction({
    planned: 'exclude',
    access: { accountOwner: userId },
    balanceAdjustments: 'exclude',
    transfers: 'exclude',
    where: {
      id: { [Op.eq]: transactionId, [Op.ne]: main.id },
      accountId: { [Op.ne]: main.accountId },
      refundLinked: false,
      paymentParentId: null,
      transactionType: main.transactionType,
    },
    lock: true,
  });
  if (!row) throw invalidPaymentLeg({ key: 'transactions.paymentLinkNotAllowed' });

  const [splitsCount, idsInPayments] = await Promise.all([
    TransactionSplits.count({ where: { transactionId } }),
    findIdsInPayments({ transactionIds: [transactionId] }),
  ]);
  if (splitsCount || idsInPayments.length || isPreBookingRow({ tx: row })) {
    throw invalidPaymentLeg({ key: 'transactions.paymentLinkNotAllowed' });
  }

  return Transactions.updateTransactionById({
    id: row.id,
    userId: row.userId,
    paymentParentId: main.id,
    paymentLinkSnapshot: { ...pickLinkFields({ row }), tagIds: await getTagIds({ transactionId: row.id }) },
  });
};

/** The main row may have moved, so every leg is rechecked against the main account's owner. */
const assertLegAccounts = async ({ main, legs }: { main: Transactions.default; legs: Transactions.default[] }) => {
  const accounts = await Accounts.findAll({
    where: { id: { [Op.in]: [...new Set([main.accountId, ...legs.map((leg) => leg.accountId)])] } },
    attributes: ['id', 'userId'],
  });
  const ownerId = accounts.find((account) => account.id === main.accountId)?.userId;
  if (legs.some((leg) => leg.accountId === main.accountId) || accounts.some((account) => account.userId !== ownerId)) {
    throw invalidPaymentLeg({ key: 'transactions.paymentLegInvalidAccount' });
  }
};

/**
 * Writes the main row's shared fields to existing legs. A created leg takes the full set; a
 * linked leg takes only `PAYMENT_LINK_FIELDS`, so its own amount, time and bank fields stay.
 */
export const copyToLegs = async ({
  main,
  legs,
  staleConversions,
}: {
  main: Transactions.default;
  legs: { row: Transactions.default; amount?: Money; paymentAmount?: Money }[];
  /** The main's currency changed, so a stored `paymentAmount` is in the wrong currency and must be resent. */
  staleConversions: boolean;
}) => {
  if (!legs.length) return;
  await assertLegAccounts({ main, legs: legs.map(({ row }) => row) });
  const tagIds = await getTagIds({ transactionId: main.id });

  for (const { row, amount = row.amount, paymentAmount } of legs) {
    const isLinked = isLinkedLeg(row);
    if (isLinked && row.transactionType !== main.transactionType) {
      throw invalidPaymentLeg({ key: 'transactions.paymentLinkedTypeMismatch' });
    }
    // Recomputed only when its inputs changed, so an unrelated edit never needs a rate lookup.
    const refInputsChanged =
      !amount.equals(row.amount) ||
      row.time.getTime() !== main.time.getTime() ||
      row.refCurrencyCode !== main.refCurrencyCode;

    // A new amount makes the stored share stale too, so a cross-currency leg must resend it.
    const storedShare = staleConversions || !amount.equals(row.amount) ? null : row.paymentAmount;

    const updated = await Transactions.updateTransactionById({
      id: row.id,
      userId: row.userId,
      paymentAmount: resolvePaymentAmount({
        main,
        currencyCode: row.currencyCode,
        paymentAmount: paymentAmount ?? storedShare,
      }),
      ...(isLinked ? { ...pickLinkFields({ row: main }), payeeLocked: true } : createdLegFields({ main, amount })),
      ...(!isLinked &&
        refInputsChanged && {
          refAmount: await legRefAmount({ ownerId: row.userId, main, amount, currencyCode: row.currencyCode }),
          refCurrencyCode: main.refCurrencyCode,
        }),
    });
    await updated.$set('tags', tagIds);
  }
};
