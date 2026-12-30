import { ACCOUNT_CATEGORIES, ACCOUNT_TYPES, TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import { ConflictError, NotFoundError, ValidationError } from '@js/errors';
import Accounts from '@models/accounts.model';
import { countTransactions, findTransactions } from '@models/transactions-query';
import Transactions from '@models/transactions.model';
import { deserializeCreateTransaction, serializeTransactionTuple } from '@root/serializers';
import { withTransaction } from '@services/common/with-transaction';
import { createHash } from 'crypto';
import { QueryTypes } from 'sequelize';
import { z } from 'zod';

import { createTransaction } from './create-transaction';

type Body = Parameters<typeof deserializeCreateTransaction>[0];
type Command = { intent: string; debit: string | null; credit: string | null; receipt: string | null };

const digest = (data: unknown) => createHash('sha256').update(JSON.stringify(data)).digest('hex');
const transferRead = (actor: number) => ({
  access: { creator: actor },
  planned: 'exclude' as const,
  balanceAdjustments: 'exclude' as const,
  transfers: { natures: [TRANSACTION_TRANSFER_NATURE.common_transfer, TRANSACTION_TRANSFER_NATURE.transfer_to_loan] },
  completeness: 'all' as const,
});
const conflict = () => new ConflictError({ message: 'Transfer command or receipt has changed. Review the ledger.' });

// Two valid IDs alone do not establish a pair. Reject a third active leg
// even if it is hidden by the posted/common-transfer filters.
async function requireOnlyPair(actor: number, transferId: Transactions['transferId']) {
  const legs = await countTransactions({
    access: { creator: actor },
    planned: 'include',
    balanceAdjustments: 'include',
    where: { transferId },
  });
  if (legs !== 2) throw conflict();
}

// An opt-in, narrow contract. Keys identify intent, never amount + time.
// CLS joins createTransaction and its balance hooks to the reservation.
export const createKeyedTransfer = withTransaction(
  async ({
    actor,
    key,
    body,
    review,
  }: {
    actor: number;
    key: string;
    body: Body;
    review?: { source: number; destination: number };
  }) => {
    const to = body.destinationAccountId;
    const loan = body.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan;
    if (
      !z.string().uuid().safeParse(key).success ||
      (loan ? !review : body.transferNature !== TRANSACTION_TRANSFER_NATURE.common_transfer) ||
      body.transactionType !== TRANSACTION_TYPES.expense ||
      !to ||
      body.accountId === to ||
      !Number.isSafeInteger(body.amount) ||
      body.amount <= 0 ||
      body.amount > 999_999_999_999 ||
      body.destinationAmount !== body.amount ||
      body.destinationTransactionId ||
      body.isPlanned ||
      body.applyAutomations ||
      body.commissionRate ||
      body.paymentLegs ||
      body.splits ||
      body.originalCurrencyCode ||
      body.originalAmount !== undefined
    ) {
      throw new ValidationError({ message: 'Expected a UUID and a direct whole-rupiah transfer.' });
    }

    const db = Transactions.sequelize;
    if (!db) throw new Error('Transfer storage unavailable');
    // The controller passes the validated Zod object in schema order.
    const bind = { actor, key, intent: digest(review ? { body, review } : body) };
    const inserted = await db.query<{ actor: number }>(
      `INSERT INTO "TransferCommands" (actor, command, intent) VALUES ($actor, $key, $intent)
       ON CONFLICT (actor, command) DO NOTHING RETURNING actor`,
      { bind, type: QueryTypes.SELECT },
    );

    // Always recheck both owners, including on replay. Stable order also
    // serializes opposite-direction requests against the same two balances.
    const accounts = await Accounts.findAll({
      where: { id: [body.accountId, to], userId: actor, currencyCode: 'IDR' },
      order: [['id', 'ASC']],
      lock: true,
    });
    if (accounts.length !== 2) throw new NotFoundError({ message: 'Transfer accounts unavailable.' });

    // Separate statement: a conflicting insert may have waited for a
    // transaction invisible to the initial READ COMMITTED snapshot.
    const [record] = await db.query<Command>(
      'SELECT intent, debit, credit, receipt FROM "TransferCommands" WHERE actor = $actor AND command = $key FOR UPDATE',
      { bind, type: QueryTypes.SELECT },
    );
    if (!record || record.intent !== bind.intent) throw conflict();

    // Check the exact balances shown in the review while holding both account
    // locks. A replay validates the stored intent, never the old balances.
    const source = accounts.find((a) => a.id === body.accountId);
    const destination = accounts.find((a) => a.id === to);
    if (
      review &&
      (!source || !destination || accounts.some((a) => a.status !== 'active' || a.type !== ACCOUNT_TYPES.system))
    )
      throw conflict();
    // A loan is a liability. Only its reviewed principal payment may use this route.
    if (
      source?.accountCategory === ACCOUNT_CATEGORIES.loan ||
      loan !== (destination?.accountCategory === ACCOUNT_CATEGORIES.loan) ||
      (loan && (!review || review.destination + body.amount > 0))
    )
      throw conflict();
    let { debit, credit } = record;
    if (inserted.length) {
      if (
        review &&
        (source?.currentBalance.toNumber() !== review.source ||
          destination?.currentBalance.toNumber() !== review.destination ||
          !Number.isSafeInteger(review.source - body.amount) ||
          !Number.isSafeInteger(review.destination + body.amount))
      )
        throw conflict();
      const [first, second] = await createTransaction(deserializeCreateTransaction(body, actor));
      if (!second) throw conflict();
      if (review && source && destination) {
        await source.reload();
        await destination.reload();
        if (
          source.currentBalance.toNumber() !== review.source - body.amount ||
          destination.currentBalance.toNumber() !== review.destination + body.amount
        )
          throw conflict();
      }
      debit = first.id;
      credit = second.id;
    }
    if (!debit || !credit || debit === credit) throw conflict();
    const legs = await findTransactions({
      ...transferRead(actor),
      where: { id: [debit, credit] },
      order: [['id', 'ASC']],
      lock: true,
    });
    const fromRow = legs.find((row) => row.id === debit);
    const toRow = legs.find((row) => row.id === credit);
    if (
      !fromRow ||
      !toRow ||
      fromRow.transferNature !== body.transferNature ||
      toRow.transferNature !== body.transferNature ||
      fromRow.accountId !== body.accountId ||
      toRow.accountId !== to ||
      !fromRow.transferId ||
      fromRow.transferId !== toRow.transferId ||
      fromRow.transactionType !== TRANSACTION_TYPES.expense ||
      toRow.transactionType !== TRANSACTION_TYPES.income ||
      fromRow.amount.toCents() !== body.amount * 100 ||
      toRow.amount.toCents() !== body.amount * 100
    ) {
      throw conflict();
    }
    await requireOnlyPair(actor, fromRow.transferId);
    const data = serializeTransactionTuple([fromRow, toRow]);
    const receipt = digest(data);
    if (inserted.length) {
      const saved = await db.query<{ actor: number }>(
        `UPDATE "TransferCommands" SET debit = $debit, credit = $credit, receipt = $receipt
         WHERE actor = $actor AND command = $key AND receipt IS NULL RETURNING actor`,
        { bind: { ...bind, debit, credit, receipt }, type: QueryTypes.SELECT },
      );
      if (saved.length !== 1) throw conflict();
    } else if (record.receipt !== receipt) {
      throw conflict();
    }
    return data;
  },
);

// Receipt lookup never reserves a command, creates a posting or returns
// historic account metadata. Absence is inconclusive during a concurrent POST.
export const getTransferReceipt = withTransaction(async ({ actor, key }: { actor: number; key: string }) => {
  if (!z.string().uuid().safeParse(key).success) throw new ValidationError({ message: 'Expected a command UUID.' });
  const db = Transactions.sequelize;
  if (!db) throw new Error('Transfer storage unavailable');
  const [record] = await db.query<Command>(
    'SELECT intent, debit, credit, receipt FROM "TransferCommands" WHERE actor = $actor AND command = $key',
    { bind: { actor, key }, type: QueryTypes.SELECT },
  );
  if (!record) throw new NotFoundError({ message: 'Transfer receipt unavailable.' });
  const { debit, credit, receipt } = record;
  if (!debit || !credit || debit === credit || !receipt) throw conflict();

  // Acquire accounts before postings, consistent with the keyed write path.
  // Lock and read both legs again before emitting evidence.
  const where = { id: [debit, credit] };
  const initial = await findTransactions({ ...transferRead(actor), attributes: ['accountId'], where });
  if (initial.length !== 2) throw conflict();
  const accounts = await Accounts.findAll({
    where: { id: initial.map((row) => row.accountId), userId: actor, currencyCode: 'IDR' },
    order: [['id', 'ASC']],
    lock: true,
  });
  if (accounts.length !== 2) throw new NotFoundError({ message: 'Transfer receipt unavailable.' });
  const rows = await findTransactions({ ...transferRead(actor), where, order: [['id', 'ASC']], lock: true });
  const from = rows.find((row) => row.id === debit);
  const to = rows.find((row) => row.id === credit);
  if (
    !from ||
    !to ||
    !from.transferId ||
    from.transferId !== to.transferId ||
    from.accountId === to.accountId ||
    from.transferNature !== to.transferNature ||
    (from.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan) !==
      (accounts.find((account) => account.id === to.accountId)?.accountCategory === ACCOUNT_CATEGORIES.loan) ||
    !rows.every((row) => accounts.some((account) => account.id === row.accountId)) ||
    from.transactionType !== TRANSACTION_TYPES.expense ||
    to.transactionType !== TRANSACTION_TYPES.income ||
    from.amount.toCents() !== to.amount.toCents() ||
    digest(serializeTransactionTuple([from, to])) !== receipt
  ) {
    throw conflict();
  }
  await requireOnlyPair(actor, from.transferId);
  const amount = from.amount.toCents() / 100;
  if (!Number.isSafeInteger(amount) || amount < 1 || amount > 999_999_999_999) throw conflict();
  return {
    actor: String(actor),
    command: key.toLowerCase(),
    legs: [
      { row: from.id, account: from.accountId, signedRupiah: -amount, pair: from.transferId },
      { row: to.id, account: to.accountId, signedRupiah: amount, pair: to.transferId },
    ],
  };
});

// A missing receipt alone says nothing about a delayed POST. Reserve the same
// primary key first. The losing writer can never create either transfer leg.
export const settleTransfer = withTransaction(
  async ({ actor, key, source, destination }: { actor: number; key: string; source: string; destination: string }) => {
    const db = Transactions.sequelize;
    if (!db) throw new Error('Transfer storage unavailable');
    const marker = 'x'.repeat(64);
    const bind = { actor, key, marker };
    await db.query(
      'INSERT INTO "TransferCommands" (actor,command,intent) VALUES ($actor,$key,$marker) ON CONFLICT (actor,command) DO NOTHING',
      { bind },
    );
    const [row] = await db.query<Command>(
      'SELECT intent, debit, credit, receipt FROM "TransferCommands" WHERE actor=$actor AND command=$key FOR UPDATE',
      { bind, type: QueryTypes.SELECT },
    );
    if (!row) throw conflict();
    const accounts = await Accounts.findAll({
      where: { id: [source, destination], userId: actor, currencyCode: 'IDR' },
      order: [['id', 'ASC']],
      lock: true,
    });
    if (accounts.length !== 2) throw new NotFoundError({ message: 'Transfer accounts unavailable.' });
    if (row.intent === marker && !row.receipt) return { command: key, operation: 'cancelled' as const };
    const receipt = await getTransferReceipt({ actor, key });
    if (receipt.legs[0]?.account !== source || receipt.legs[1]?.account !== destination) throw conflict();
    return { ...receipt, operation: 'transfer' as const };
  },
);
