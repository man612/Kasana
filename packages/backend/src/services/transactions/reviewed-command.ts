import {
  TRANSACTION_TRASH_RETENTION_DAYS,
  ACCOUNT_CATEGORIES,
  PAYMENT_TYPES,
  isDedicatedFlowAccountCategory,
  ACCOUNT_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
} from '@bt/shared/types';
import { Money } from '@common/types/money';
import { calendarDay, type IndonesiaZone } from '@common/utils/indonesia-zone';
import { ConflictError, NotFoundError } from '@js/errors';
import Accounts from '@models/accounts.model';
import Categories from '@models/categories.model';
import LoanDetails from '@models/loan-details.model';
import Tags from '@models/tags.model';
import TransactionTags from '@models/transaction-tags.model';
import { findTransactions } from '@models/transactions-query';
import Transactions from '@models/transactions.model';
import { deserializeCreateTransaction } from '@root/serializers';
import { updateAccount } from '@services/accounts.service';
import { adjustAccountBalance } from '@services/accounts/balance-adjustment';
import { withTransaction } from '@services/common/with-transaction';
import { isOnOrAfterAnchorDay } from '@services/loans/anchor-day';
import { updateLoan } from '@services/loans/update-loan.service';
import { findSubscriptionOrThrow } from '@services/subscriptions/helpers';
import { applyPeriod, type PeriodCommand } from '@services/subscriptions/reviewed-period';
import { applySchedule, isScheduleChange, type ScheduleCommand } from '@services/subscriptions/reviewed-schedule';
import { addTransactionsToTag, removeTransactionsFromTag } from '@services/tags/transaction-tags';
import { getOrCreateUserSettings } from '@services/user-settings/get-or-create-user-settings';
import {
  applyVentureReview,
  isVentureCommand,
  ownedVenture,
  type VentureCommand,
} from '@services/venture/events/reviewed-event';
import { addDays } from 'date-fns';
import { createHash } from 'node:crypto';
import { Op, QueryTypes } from 'sequelize';

import { createTransaction } from './create-transaction';
import { deleteTransaction } from './delete-transaction';
import { sameIncomingEntries, type IncomingComparison } from './incoming';
import { checkInstallment, installmentParts } from './reviewed-installments';
import { applyPrincipal, type PrincipalCommand } from './reviewed-principal';
import { deleteTrashed } from './trash/delete-trashed';
import { restoreTrashed } from './trash/restore-trashed';
import { trashTransaction } from './trash/trash-transaction';
import { updateTransaction } from './update-transaction';

type Settings = {
  kind: ACCOUNT_CATEGORIES;
  payment: PAYMENT_TYPES | null;
  credit: number;
  opening: number;
};
type Reviewed = {
  command: string;
  accounts: { id: string; balance: number }[];
  rows: { id: string; version: string }[];
};
export type BookCommand = Reviewed &
  (
    | ScheduleCommand
    | PeriodCommand
    | PrincipalCommand
    | VentureCommand
    | {
        operation: 'voidInstallment' | 'restoreInstallment';
        payload: { original: string };
      }
    | {
        operation: 'loanPlan';
        payload: { before: number | null; after: number | null };
      }
    | { operation: 'loanNote'; payload: { name: string; text: string } }
    | { operation: 'configure'; payload: { before: Settings; after: Settings } }
    | {
        operation: 'tags';
        payload: { tag: string; name: string; add: boolean; prior: string[][] };
      }
    | {
        operation: 'edit';
        payload: { note: string; amount?: number; secondAmount?: number };
      }
    | {
        operation: 'visibility';
        payload: { amount: number; note: string; exclude: boolean };
      }
    | { operation: 'confirm'; payload: { amount: number; note: string } }
    | { operation: 'trashDuplicate'; payload: { keep: string; zone: IndonesiaZone } }
    | {
        operation: 'import';
        payload: {
          reference: string;
          time: string;
          note: string;
          categoryId: string;
          delta: number;
        }[];
      }
    | {
        operation: 'installment';
        payload: {
          principal: number;
          interest: number;
          categoryId: string;
          note: string;
          time: string;
        };
      }
    | {
        operation: 'post';
        payload: Parameters<typeof deserializeCreateTransaction>[0];
        approval?: {
          accountName: string;
          categoryName: string;
          categoryKey: string;
          comparison?: IncomingComparison;
        };
      }
    | {
        operation: 'adjust';
        payload: { targetBalance: number; note?: string; time?: string };
      }
    | { operation: 'trash' | 'restore' | 'purge' }
  );
type Receipt = {
  command: string;
  operation: BookCommand['operation'];
  ids: string[];
};
type Stored = { accounts: string[]; intent: string; receipt: Receipt | null };

function isScheduleChangeCommand(
  input: BookCommand,
): input is Reviewed & Exclude<ScheduleCommand, { operation: 'createBill' }> {
  return isScheduleChange(input.operation);
}

function isVentureReview(input: BookCommand): input is Reviewed & VentureCommand {
  return isVentureCommand(input.operation);
}

const signed = (r: Transactions) =>
  r.transactionType === TRANSACTION_TYPES.expense ? -r.amount.toNumber() : r.amount.toNumber();

const conflict = () => new ConflictError({ message: 'Book changed. Review this operation again.' });
const unavailable = () => new NotFoundError({ message: 'Book command unavailable.' });
const database = () => {
  if (!Transactions.sequelize) throw unavailable();
  return Transactions.sequelize;
};

async function owned(actor: number, ids: string[]) {
  const accounts = await Accounts.findAll({
    where: {
      id: ids,
      userId: actor,
      type: ACCOUNT_TYPES.system,
      currencyCode: 'IDR',
      status: 'active',
    },
    order: [['id', 'ASC']],
    lock: true,
  });
  if (!ids.length || accounts.length !== ids.length) throw unavailable();
  return accounts;
}

async function lookup(actor: number, command: string) {
  const [row] = await database().query<Stored>(
    'SELECT accounts, intent, receipt FROM "BookCommands" WHERE actor=$actor AND command=$command FOR UPDATE',
    { bind: { actor, command }, type: QueryTypes.SELECT },
  );
  if (!row) throw unavailable();
  return row;
}

// Historical acknowledgement only. Always re-authorize, never return old balances or drafts.
export const readBookReceipt = withTransaction(async (actor: number, command: string) => {
  const stored = await lookup(actor, command);
  if (!stored.receipt) throw unavailable();
  if (isScheduleChange(stored.receipt.operation)) {
    const [id] = stored.receipt.ids;
    if (!id || stored.accounts.length) throw unavailable();
    await findSubscriptionOrThrow({ id, userId: actor });
  } else if (isVentureCommand(stored.receipt.operation)) {
    const [id] = stored.receipt.ids;
    if (!id) throw unavailable();
    if (stored.accounts.length) await owned(actor, stored.accounts);
    await ownedVenture(actor, id);
  } else await owned(actor, stored.accounts);
  return stored.receipt;
});

// A read returning 404 cannot rule out a delayed request. Reserve the same
// (actor, command) before reporting that no write occurred. This operation
// never creates a financial entry. The reservation and ownership check commit
// together. A competing writer either wins first or sees the terminal marker.
const cancelledIntent = 'x'.repeat(64); // deliberately outside the hex digest alphabet
export const settleBookCommand = withTransaction(
  async (actor: number, command: string, source: string, schedule = false) => {
    const marker = schedule ? ('s' + source).padEnd(64, 'x') : cancelledIntent;
    await database().query(
      `INSERT INTO "BookCommands" (actor,command,intent,accounts) VALUES ($actor,$command,$intent,$accounts::jsonb)
     ON CONFLICT (actor,command) DO NOTHING`,
      {
        bind: {
          actor,
          command,
          intent: marker,
          accounts: JSON.stringify(schedule ? [] : [source]),
        },
      },
    );
    const stored = await lookup(actor, command);
    if (schedule) {
      // Settlement must still terminate if another client deleted the subject.
      // Only acknowledge this actor's exact command + supplied ID. Never query
      // or disclose whether a target exists, or return any subject fields.
      if (
        stored.accounts.length ||
        (stored.receipt &&
          ((!isScheduleChange(stored.receipt.operation) && !isVentureCommand(stored.receipt.operation)) ||
            stored.receipt.ids.length !== (isVentureCommand(stored.receipt.operation) ? 2 : 1) ||
            stored.receipt.ids[0] !== source))
      )
        throw unavailable();
    } else {
      if (!stored.accounts.includes(source)) throw unavailable();
      await owned(actor, stored.accounts);
      if (stored.receipt && isVentureCommand(stored.receipt.operation)) {
        if (!stored.receipt.ids[0]) throw unavailable();
        await ownedVenture(actor, stored.receipt.ids[0]);
      }
    }
    if (stored.receipt) return stored.receipt;
    if (stored.intent !== marker) throw unavailable();
    return { command, operation: 'cancelled', ids: [], source };
  },
);

// Lock order is command, owned accounts by id, then the reviewed transactions by id.
// Existing services join this transaction through CLS. A failed postcondition rolls back
// the whole change including its reservation. Web requests keep their own contract.
export const runBookCommand = withTransaction(async (actor: number, input: BookCommand): Promise<Receipt> => {
  const { command, operation } = input;
  const intent = createHash('sha256').update(JSON.stringify(input)).digest('hex');
  const ids = input.accounts.map((a) => a.id);
  const bind = { actor, command, intent, accounts: JSON.stringify(ids) };
  const inserted = await database().query<{ actor: number }>(
    `INSERT INTO "BookCommands" (actor,command,intent,accounts) VALUES ($actor,$command,$intent,$accounts::jsonb)
     ON CONFLICT (actor,command) DO NOTHING RETURNING actor`,
    { bind, type: QueryTypes.SELECT },
  );
  const stored = await lookup(actor, command);
  if (stored.intent !== intent) throw conflict();
  const schedule = isScheduleChangeCommand(input);
  const venture = isVentureReview(input);
  const subject = schedule || (venture && !ids.length);
  if (subject && ids.length) throw conflict();
  if (venture) await ownedVenture(actor, input.payload.deal, inserted.length > 0);
  const accounts = subject ? [] : await owned(actor, ids);
  if (!inserted.length) {
    if (!stored.receipt) throw conflict();
    if (schedule)
      await findSubscriptionOrThrow({
        id: input.payload.bill,
        userId: actor,
      });
    return stored.receipt;
  }
  const balances = new Map(input.accounts.map((a) => [a.id, a.balance]));
  for (const account of accounts) {
    if (account.currentBalance.toNumber() !== balances.get(account.id)) throw conflict();
  }
  const shift = (id: string, delta: number) => {
    const initial = balances.get(id);
    if (initial === undefined || !Number.isSafeInteger(initial + delta)) throw conflict();
    balances.set(id, initial + delta);
  };
  const installment =
    operation === 'unlinkPrincipal' || operation === 'voidInstallment' || operation === 'restoreInstallment';
  const trash = operation === 'restoreInstallment' || operation === 'restore' || operation === 'purge';
  const keys = input.rows.map((row) => row.id);
  const policy = {
    planned: 'include' as const,
    balanceAdjustments: 'include' as const,
    completeness: 'all' as const,
    access: { creator: actor },
    paranoid: false,
    order: [['id', 'ASC']] as [string, string][],
    lock: true,
  };
  const rows = keys.length ? await findTransactions({ ...policy, where: { id: keys } }) : [];
  if (rows.length !== keys.length) throw conflict();
  const checked = input.rows.map((review) => {
    const row = rows.find((item) => item.id === review.id);
    if (
      !row ||
      row.reviewVersion !== review.version ||
      !ids.includes(row.accountId) ||
      row.currencyCode !== 'IDR' ||
      row.externalData?.balanceAdjustment ||
      Boolean(row.isPlanned) !== (operation === 'confirm') ||
      Boolean(row.deletedAt) !== trash ||
      (trash && row.deletionReason !== 'trash') ||
      !Number.isSafeInteger(row.amount.toNumber()) ||
      row.amount.toNumber() <= 0 ||
      (row.transferNature !== TRANSACTION_TRANSFER_NATURE.not_transfer &&
        row.transferNature !== TRANSACTION_TRANSFER_NATURE.common_transfer &&
        !(installment && row.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan) &&
        !(operation === 'ventureUnlink' && row.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_venture))
    )
      throw conflict();
    if (trash && row.deletedAt && addDays(row.deletedAt, TRANSACTION_TRASH_RETENTION_DAYS).getTime() <= Date.now())
      throw conflict();
    return row;
  });
  if (input.operation === 'voidInstallment' || input.operation === 'restoreInstallment') {
    await checkInstallment(actor, input.payload.original, ids, accounts, checked);
  } else if (input.operation !== 'unlinkPrincipal' && keys.length && (await installmentParts([actor], keys)).size)
    throw conflict();
  // Editing a manual two-source payment is one command. Require the complete
  // family in main-first order, including both opaque versions and owned balances.
  const parts = keys.length
    ? await findTransactions({
        ...policy,
        access: 'unscoped-internal',
        where: { paymentParentId: { [Op.in]: keys } },
      })
    : [];
  const paymentEdit = input.operation === 'edit' && input.payload.secondAmount !== undefined;
  if (!paymentEdit && (parts.length || checked.some((row) => row.paymentParentId))) throw conflict();
  const pairs = [...new Set(rows.filter((r) => r.transferId).map((r) => r.transferId))];
  if (
    rows.some(
      (r) =>
        (r.transferNature === TRANSACTION_TRANSFER_NATURE.common_transfer ||
          r.transferNature === TRANSACTION_TRANSFER_NATURE.transfer_to_loan) !== Boolean(r.transferId),
    )
  )
    throw conflict();
  if (pairs.length) {
    const peers = await findTransactions({
      ...policy,
      access: 'unscoped-internal',
      where: { transferId: { [Op.in]: pairs } },
    });
    if (peers.length !== pairs.length * 2 || peers.some((r) => !keys.includes(r.id))) throw conflict();
    for (const pair of pairs) {
      const legs = rows.filter((r) => r.transferId === pair);
      const [left, right] = legs;
      if (
        legs.length !== 2 ||
        !left ||
        !right ||
        left.accountId === right.accountId ||
        left.transactionType === right.transactionType ||
        left.amount.toCents() !== right.amount.toCents()
      )
        throw conflict();
    }
  }
  const first = checked[0];
  const accountId = ids[0];
  let result = keys;
  if (input.operation === 'linkPrincipal' || input.operation === 'unlinkPrincipal') {
    result = await applyPrincipal(actor, input, accounts, checked);
    shift(ids[1]!, input.operation === 'linkPrincipal' ? input.payload.principal : -input.payload.principal);
  } else if (input.operation === 'linkBill' || input.operation === 'reopenBill') {
    result = await applyPeriod(actor, input, accounts, checked);
  } else if (input.operation === 'createBill' || schedule) {
    if (keys.length) throw conflict();
    result = await applySchedule(actor, input, accounts);
  } else if (input.operation === 'trashDuplicate') {
    const keepId = input.payload.keep;
    const keep = checked.find((row) => row.id === keepId);
    const remove = checked.find((row) => row.id !== keepId);
    const [settings] = await getOrCreateUserSettings({ userId: actor });
    const zone = settings.settings.timezone ?? 'WIB';
    if (
      ids.length !== 1 ||
      keys.length !== 2 ||
      !accountId ||
      !keep ||
      !remove ||
      checked.some((row) => row.transferNature !== TRANSACTION_TRANSFER_NATURE.not_transfer || row.refundLinked) ||
      keep.transactionType !== remove.transactionType ||
      !keep.amount.equals(remove.amount) ||
      zone !== input.payload.zone ||
      calendarDay(zone, keep.time) !== calendarDay(zone, remove.time)
    )
      throw conflict();
    await deleteTransaction({ id: remove.id, userId: actor });
    shift(accountId, -signed(remove));
    result = [keep.id, remove.id];
  } else if (venture) {
    if (keys.length !== accounts.length) throw conflict();
    result = await applyVentureReview(actor, input, accounts[0], first);
  } else if (input.operation === 'edit' && input.payload.secondAmount !== undefined) {
    const second = checked[1];
    const { note, amount, secondAmount } = input.payload;
    if (
      !first ||
      !second ||
      checked.length !== 2 ||
      ids.length !== 2 ||
      first.accountId === second.accountId ||
      first.paymentParentId ||
      second.paymentParentId !== first.id ||
      parts.length !== 1 ||
      parts[0]?.id !== second.id ||
      amount === undefined ||
      !Number.isSafeInteger(amount) ||
      !Number.isSafeInteger(secondAmount) ||
      amount < 1 ||
      secondAmount < 1 ||
      amount + secondAmount > 999_999_999_999 ||
      checked.some(
        (row) =>
          row.transferId ||
          row.paymentLinkSnapshot ||
          row.refundLinked ||
          row.transactionType !== TRANSACTION_TYPES.expense ||
          (row.paymentAmount && !row.paymentAmount.equals(row.amount)),
      )
    )
      throw conflict();
    shift(first.accountId, first.amount.toNumber() - amount);
    shift(second.accountId, second.amount.toNumber() - secondAmount);
    await updateTransaction({
      id: first.id,
      userId: actor,
      note,
      amount: Money.fromDecimal(amount),
      paymentLegs: [{ transactionId: second.id, amount: Money.fromDecimal(secondAmount) }],
    });
    const updated = await findTransactions({
      ...policy,
      where: { id: keys },
    });
    const main = updated.find((row) => row.id === first.id);
    const leg = updated.find((row) => row.id === second.id);
    if (
      !main ||
      !leg ||
      main.deletedAt ||
      leg.deletedAt ||
      main.paymentParentId ||
      leg.paymentParentId !== first.id ||
      main.accountId !== first.accountId ||
      leg.accountId !== second.accountId ||
      main.amount.toNumber() !== amount ||
      leg.amount.toNumber() !== secondAmount ||
      (leg.paymentAmount && !leg.paymentAmount.equals(leg.amount)) ||
      updated.some((row) => (row.note ?? '') !== note || row.transactionType !== TRANSACTION_TYPES.expense)
    )
      throw conflict();
  } else if (input.operation === 'configure') {
    const [current] = accounts;
    const { before, after } = input.payload;
    if (
      !current ||
      keys.length ||
      accounts.length !== 1 ||
      isDedicatedFlowAccountCategory(before.kind) ||
      isDedicatedFlowAccountCategory(after.kind) ||
      current.accountCategory !== before.kind ||
      current.defaultPaymentType !== before.payment ||
      current.initialBalance.toNumber() !== before.opening ||
      current.creditLimit.toNumber() !== before.credit
    )
      throw conflict();
    shift(current.id, after.opening - before.opening);
    await updateAccount({
      userId: actor,
      id: current.id,
      ...(before.opening !== after.opening ? { initialBalance: Money.fromDecimal(after.opening) } : {}),
      ...(before.payment !== after.payment ? { defaultPaymentType: after.payment } : {}),
      ...(before.kind !== after.kind ? { accountCategory: after.kind } : {}),
      ...(before.credit !== after.credit ? { creditLimit: Money.fromDecimal(after.credit) } : {}),
    });
    await current.reload();
    if (
      current.initialBalance.toNumber() !== after.opening ||
      current.creditLimit.toNumber() !== after.credit ||
      current.accountCategory !== after.kind ||
      current.defaultPaymentType !== after.payment
    )
      throw conflict();
    result = [current.id];
  } else if (input.operation === 'tags') {
    // The row token alone cannot describe membership in the tag join table.
    const { tag, name, add, prior } = input.payload;
    if (
      !keys.length ||
      keys.length > 20 ||
      prior.length !== keys.length ||
      checked.some((row) => row.transferId || row.paymentParentId) ||
      ids.some((id) => !checked.some((row) => row.accountId === id))
    )
      throw conflict();
    const ownedTag = await Tags.findOne({
      where: { id: tag, userId: actor },
      lock: true,
    });
    if (!ownedTag || ownedTag.name !== name) throw conflict();
    const memberships = () =>
      TransactionTags.findAll({
        where: { transactionId: keys },
        order: [
          ['transactionId', 'ASC'],
          ['tagId', 'ASC'],
        ],
        lock: true,
      });
    const previous = await memberships();
    const desired = keys.map((id, index) => {
      const expected = prior[index];
      const actual = previous.filter((link) => link.transactionId === id).map((link) => link.tagId);
      if (
        !expected ||
        new Set(expected).size !== expected.length ||
        actual.length !== expected.length ||
        actual.some((value) => !expected.includes(value))
      )
        throw conflict();
      const next = new Set(actual);
      if (add) next.add(ownedTag.id);
      else next.delete(ownedTag.id);
      if (next.size > 20) throw conflict();
      return next;
    });
    const write = add ? addTransactionsToTag : removeTransactionsFromTag;
    await write({
      userId: actor,
      tagId: ownedTag.id,
      transactionIds: checked.map((row) => row.id),
    });
    const saved = await memberships();
    keys.forEach((id, index) => {
      const next = desired[index];
      const actual = saved.filter((link) => link.transactionId === id);
      if (!next || next.size !== actual.length || actual.some((link) => !next.has(link.tagId))) throw conflict();
    });
  } else if (input.operation === 'loanNote') {
    const { name, text } = input.payload;
    if (
      !accountId ||
      ids.length !== 1 ||
      keys.length ||
      accounts[0]?.accountCategory !== ACCOUNT_CATEGORIES.loan ||
      accounts[0].name !== name
    )
      throw conflict();
    await updateLoan({ accountId, userId: actor, appendNote: text });
    result = [accountId];
  } else if (input.operation === 'loanPlan') {
    const { before, after } = input.payload;
    if (
      !accountId ||
      ids.length !== 1 ||
      keys.length ||
      accounts[0]?.accountCategory !== ACCOUNT_CATEGORIES.loan ||
      accounts[0].currentBalance.toNumber() >= 0 ||
      before === after
    )
      throw conflict();
    const details = await LoanDetails.findOne({
      where: { accountId, userId: actor },
      lock: true,
    });
    if (!details || (details.plannedPayment?.toNumber() ?? null) !== before) throw conflict();
    const updated = await updateLoan({
      accountId,
      userId: actor,
      plannedPayment: after === null ? null : Money.fromDecimal(after),
    });
    if ((updated.plannedPayment?.toNumber() ?? null) !== after) throw conflict();
    result = [accountId];
  } else if (input.operation === 'installment') {
    // The principal is a paired loan transfer. Only interest is spending.
    // Both writes share this reservation, the locked balances and the final balance checks.
    const { principal, interest, categoryId, note } = input.payload;
    const time = new Date(input.payload.time);
    const source = accounts.find((a) => a.id === accountId);
    const loan = accounts.find((a) => a.id === ids[1]);
    if (
      keys.length ||
      ids.length !== 2 ||
      !source ||
      !loan ||
      isDedicatedFlowAccountCategory(source.accountCategory) ||
      source.accountCategory === ACCOUNT_CATEGORIES.investment ||
      loan.accountCategory !== ACCOUNT_CATEGORIES.loan ||
      !Number.isSafeInteger(principal) ||
      !Number.isSafeInteger(interest) ||
      principal <= 0 ||
      interest <= 0 ||
      principal + interest > 999_999_999_999 ||
      loan.currentBalance.toNumber() + principal > 0 ||
      !Number.isFinite(time.getTime()) ||
      time.getTime() > Date.now()
    )
      throw conflict();
    const details = await LoanDetails.findOne({
      where: { accountId: loan.id, userId: actor },
      lock: true,
    });
    if (!details || !isOnOrAfterAnchorDay({ time, anchorDate: details.balanceAnchorDate })) throw conflict();
    shift(source.id, -(principal + interest));
    shift(loan.id, principal);
    const common = {
      userId: actor,
      accountId: source.id,
      time,
      paymentType: PAYMENT_TYPES.bankTransfer,
      transactionType: TRANSACTION_TYPES.expense,
    };
    const amount = Money.fromDecimal(principal);
    const [debit, credit] = await createTransaction({
      ...common,
      note,
      amount,
      destinationAccountId: loan.id,
      destinationAmount: amount,
      transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan,
    });
    if (
      !credit ||
      !debit.transferId ||
      debit.transferId !== credit.transferId ||
      debit.accountId !== source.id ||
      credit.accountId !== loan.id ||
      debit.transferNature !== TRANSACTION_TRANSFER_NATURE.transfer_to_loan ||
      credit.transferNature !== TRANSACTION_TRANSFER_NATURE.transfer_to_loan ||
      debit.transactionType !== TRANSACTION_TYPES.expense ||
      credit.transactionType !== TRANSACTION_TYPES.income ||
      debit.amount.toNumber() !== principal ||
      credit.amount.toNumber() !== principal
    )
      throw conflict();
    const [expense, twin] = await createTransaction({
      ...common,
      note: `Bunga · ${note}`,
      amount: Money.fromDecimal(interest),
      categoryId,
      categoryIdIsExplicit: true,
      transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
    });
    if (
      twin ||
      expense.accountId !== source.id ||
      expense.categoryId !== categoryId ||
      expense.transferNature !== TRANSACTION_TRANSFER_NATURE.not_transfer ||
      expense.transactionType !== TRANSACTION_TYPES.expense ||
      expense.amount.toNumber() !== interest
    )
      throw conflict();
    result = [debit.id, credit.id, expense.id];
  } else if (input.operation === 'import') {
    if (ids.length !== 1 || !accountId || keys.length || !input.payload.length || input.payload.length > 20)
      throw conflict();
    result = [];
    for (const line of input.payload) {
      if (!Number.isSafeInteger(line.delta) || !line.delta || Math.abs(line.delta) > 999_999_999_999) throw conflict();
      // A reference identifies a statement line within this account across all batches.
      // Never persist the raw reference. Conflict rolls back even earlier rows in the batch.
      const digest = createHash('sha256')
        .update(JSON.stringify([accountId.toLowerCase(), line.reference]))
        .digest('hex');
      const reserved = await database().query<{ actor: number }>(
        'INSERT INTO "BookImportReferences" (actor,command,digest) VALUES ($actor,$command,$digest) ON CONFLICT DO NOTHING RETURNING actor',
        { bind: { actor, command, digest }, type: QueryTypes.SELECT },
      );
      if (!reserved.length) throw conflict();
      const [created, twin] = await createTransaction({
        userId: actor,
        accountId,
        categoryIdIsExplicit: true,
        categoryId: line.categoryId,
        note: line.note,
        time: new Date(line.time),
        transactionType: line.delta < 0 ? TRANSACTION_TYPES.expense : TRANSACTION_TYPES.income,
        amount: Money.fromDecimal(Math.abs(line.delta)),
        transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
      });
      if (
        twin ||
        created.accountId !== accountId ||
        created.amount.toNumber() !== Math.abs(line.delta) ||
        created.categoryId !== line.categoryId
      )
        throw conflict();
      result.push(created.id);
      shift(accountId, line.delta);
    }
  } else if (input.operation === 'post') {
    const body = input.payload;
    const primary = body.accountId;
    if (
      !primary ||
      !ids.includes(primary) ||
      body.transferNature !== TRANSACTION_TRANSFER_NATURE.not_transfer ||
      !Number.isSafeInteger(body.amount) ||
      body.amount < 1 ||
      body.amount > 999_999_999_999 ||
      body.applyAutomations ||
      body.commissionRate ||
      body.destinationAccountId ||
      body.destinationTransactionId ||
      body.originalAmount !== undefined ||
      (body.refundForTxId ? keys.length !== 1 || first?.id !== body.refundForTxId : keys.length !== 0)
    )
      throw conflict();
    // An offline approval is bound to the names shown to the person who
    // saved it. Check both under row locks, only for a new command. A replay
    // of an already applied command must still return its historical receipt.
    if (input.approval) {
      const expected = input.approval;
      const source = accounts[0];
      if (
        ids.length !== 1 ||
        !source ||
        source.name !== expected.accountName ||
        isDedicatedFlowAccountCategory(source.accountCategory) ||
        source.accountCategory === ACCOUNT_CATEGORIES.investment ||
        body.isPlanned ||
        body.refundForTxId ||
        body.paymentLegs ||
        !body.categoryId ||
        (body.transactionType === TRANSACTION_TYPES.income) !== (expected.categoryKey === 'income')
      )
        throw conflict();
      const category = await Categories.findOne({
        attributes: ['id', 'key', 'name'],
        where: { id: body.categoryId, userId: actor },
        lock: true,
      });
      if (!category || category.key !== expected.categoryKey || category.name !== expected.categoryName)
        throw conflict();
      if (
        !expected.comparison ||
        !body.time ||
        !body.transactionType ||
        !(await sameIncomingEntries(
          actor,
          primary,
          {
            time: body.time,
            amount: body.amount,
            transactionType: body.transactionType,
          },
          expected.comparison,
        ))
      )
        throw conflict();
    }
    // A reviewed two-source expense may only create a fresh manual leg.
    // Never attach an existing transaction or infer a second currency.
    const leg = body.paymentLegs?.[0];
    if (body.paymentLegs) {
      if (
        ids.length !== 2 ||
        body.paymentLegs.length !== 1 ||
        body.isPlanned ||
        body.refundForTxId ||
        body.transactionType !== TRANSACTION_TYPES.expense ||
        !leg ||
        !('accountId' in leg) ||
        !leg.accountId ||
        leg.accountId === primary ||
        !ids.includes(leg.accountId) ||
        'transactionId' in leg ||
        leg.paymentAmount !== undefined ||
        typeof leg.amount !== 'number' ||
        !Number.isSafeInteger(leg.amount) ||
        leg.amount <= 0 ||
        body.amount + leg.amount > 999_999_999_999
      )
        throw conflict();
      shift(leg.accountId, -leg.amount);
    } else if (ids.length !== 1) throw conflict();
    const [created, twin] = await createTransaction(deserializeCreateTransaction(body, actor));
    if (twin || created.accountId !== primary || created.amount.toNumber() !== body.amount) throw conflict();
    if (!body.isPlanned)
      shift(primary, body.transactionType === TRANSACTION_TYPES.expense ? -body.amount : body.amount);
    if (leg && 'accountId' in leg) {
      const savedParts = await findTransactions({
        ...policy,
        where: { paymentParentId: created.id },
      });
      const part = savedParts[0];
      if (
        savedParts.length !== 1 ||
        !part ||
        part.accountId !== leg.accountId ||
        part.currencyCode !== 'IDR' ||
        part.deletedAt ||
        part.transactionType !== TRANSACTION_TYPES.expense ||
        part.amount.toNumber() !== leg.amount
      )
        throw conflict();
    }
    result = [created.id];
  } else if (input.operation === 'visibility') {
    const { amount, note, exclude } = input.payload;
    if (
      !first ||
      keys.length !== 1 ||
      ids.length !== 1 ||
      first.transferId ||
      (first.refundLinked && first.transactionType !== TRANSACTION_TYPES.expense) ||
      first.amount.toNumber() !== amount ||
      (first.note ?? '') !== note ||
      first.excludeFromStats === exclude
    )
      throw conflict();
    await first.update({ excludeFromStats: exclude });
  } else if (input.operation === 'confirm') {
    if (
      !first ||
      keys.length !== 1 ||
      ids.length !== 1 ||
      first.transferId ||
      first.refundLinked ||
      first.amount.toNumber() !== input.payload.amount ||
      (first.note ?? '') !== input.payload.note
    )
      throw conflict();
    // Settle the existing plan through the transaction service, including any subscription period.
    const now = new Date();
    const [confirmed, other] = await updateTransaction({
      id: first.id,
      userId: actor,
      isPlanned: false,
      ...(first.time > now ? { time: now } : {}),
    });
    if (!confirmed || other || confirmed.id !== first.id || confirmed.isPlanned) throw conflict();
    shift(first.accountId, signed(first));
  } else if (input.operation === 'adjust') {
    if (keys.length || ids.length !== 1 || !accountId) throw conflict();
    const { targetBalance, note, time } = input.payload;
    const changed = await adjustAccountBalance({
      accountId,
      userId: actor,
      targetBalance: Money.fromDecimal(targetBalance),
      note,
      time: time ? new Date(time) : undefined,
    });
    if (!changed.transaction) throw conflict();
    balances.set(accountId, targetBalance);
    result = [changed.transaction.id];
  } else {
    if (!first || ids.some((id) => !rows.some((r) => r.accountId === id))) throw conflict();
    const roots = checked.filter((r) => !r.transferId || signed(r) < 0).map((r) => r.id);
    if (input.operation === 'edit') {
      if (roots.length !== 1 || roots[0] !== first.id) throw conflict();
      const { note, amount } = input.payload;
      if (amount !== undefined && first.refundLinked) throw conflict();
      const money = amount === undefined ? undefined : Money.fromDecimal(amount);
      await updateTransaction({
        id: first.id,
        userId: actor,
        note,
        ...(money
          ? {
              amount: money,
              ...(first.transferId ? { destinationAmount: money } : {}),
            }
          : {}),
      });
      if (amount !== undefined) {
        for (const row of rows) shift(row.accountId, (signed(row) < 0 ? -amount : amount) - signed(row));
      }
    } else {
      if (input.operation === 'voidInstallment') {
        // Already authorized all accounts and rows. Trash the pair and the optional fee together.
        for (const row of checked) if (roots.includes(row.id)) await trashTransaction({ tx: row });
        const after = await findTransactions({
          ...policy,
          where: { id: keys },
        });
        if (after.length !== keys.length || after.some((row) => !row.deletedAt || row.deletionReason !== 'trash'))
          throw conflict();
      } else if (input.operation === 'trash') {
        for (const id of roots.toSorted()) await deleteTransaction({ id, userId: actor });
      } else if (input.operation === 'restore' || input.operation === 'restoreInstallment') {
        const restored = await restoreTrashed({
          userId: actor,
          transactionIds: roots,
        });
        if (
          restored.droppedRefundLinks ||
          restored.restoredIds.length !== keys.length ||
          restored.restoredIds.some((id) => !keys.includes(id))
        )
          throw conflict();
      } else {
        const deleted = await deleteTrashed({
          userId: actor,
          transactionIds: roots,
        });
        if (deleted.deletedIds.length !== keys.length || deleted.deletedIds.some((id) => !keys.includes(id)))
          throw conflict();
      }
      if (input.operation !== 'purge') {
        for (const row of rows) shift(row.accountId, trash ? signed(row) : -signed(row));
      }
    }
  }
  for (const account of subject ? [] : await owned(actor, ids)) {
    if (account.currentBalance.toNumber() !== balances.get(account.id)) throw conflict();
  }
  const receipt = { command, operation, ids: result };
  await database().query('UPDATE "BookCommands" SET receipt=$receipt::jsonb WHERE actor=$actor AND command=$command', {
    bind: { ...bind, receipt: JSON.stringify(receipt) },
  });
  return receipt;
});
