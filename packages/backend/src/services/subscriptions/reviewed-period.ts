import {
  ACCOUNT_CATEGORIES,
  isDedicatedFlowAccountCategory,
  SUBSCRIPTION_PERIOD_STATUSES as Status,
  SUBSCRIPTION_TYPES,
  TRANSACTION_TYPES,
  TRANSACTION_TRANSFER_NATURE,
  SUBSCRIPTION_LINK_STATUS,
} from '@bt/shared/types';
import { ConflictError } from '@js/errors';
import type Accounts from '@models/accounts.model';
import SubscriptionPeriodNotifications from '@models/subscription-period-notifications.model';
import SubscriptionPeriods from '@models/subscription-periods.model';
import SubscriptionTransactions from '@models/subscription-transactions.model';
import TransactionSplits from '@models/transaction-splits.model';
import type Transactions from '@models/transactions.model';
import { isPreBookingRow } from '@services/bank-data-providers/utils/stored-transaction-metadata';
import { Op } from 'sequelize';

import { calculateNextDueDate } from './calculate-next-due-date';
import { ensureNextPeriodExists, OPEN_STATUSES } from './ensure-next-period';
import { findSubscriptionOrThrow } from './helpers';
import { paymentVersion } from './payment-version';
import { resolveOpenPeriodStatus } from './resolve-period-status';
import { getSubscriptionTagIds } from './subscription-tags';

export type PeriodCommand = {
  operation: 'linkBill' | 'reopenBill';
  payload: {
    bill: string;
    version: string;
    sourceName: string;
    period: string;
    due: string;
    status: string;
    changedAt: string;
    auto: boolean;
    next: { id: string; due: string; changedAt: string } | null;
  };
};

const changed = () => new ConflictError({ message: 'Periksa kembali periode dan pengeluaran.' });

// Only called inside runBookCommand, with the command, account and reviewed
// journal row already locked. Neither operation owns or mutates that row.
export async function applyPeriod(
  actor: number,
  command: PeriodCommand,
  accounts: Accounts[],
  checked: Transactions[],
) {
  const { bill, version, sourceName, period, due, status, changedAt, auto, next } = command.payload;
  const [source] = accounts;
  const [tx] = checked;
  const schedule = await findSubscriptionOrThrow({ id: bill, userId: actor, lock: true });
  const amount = schedule.expectedAmount?.toNumber();
  const link = command.operation === 'linkBill';
  const cap = schedule.maxOccurrences;
  const finite = schedule.type === SUBSCRIPTION_TYPES.installment && cap != null && cap > 0;
  const finished = finite && !schedule.isActive && schedule.completedAt != null;
  const active = schedule.isActive && schedule.completedAt == null;
  if (
    !source ||
    accounts.length !== 1 ||
    source.name !== sourceName ||
    source.id !== schedule.accountId ||
    isDedicatedFlowAccountCategory(source.accountCategory) ||
    source.accountCategory === ACCOUNT_CATEGORIES.investment ||
    (!active && (link || !finished)) ||
    schedule.autoRecord ||
    schedule.notifyEmail ||
    schedule.endDate ||
    schedule.matchingRules?.rules?.length ||
    (!finite && (schedule.type !== SUBSCRIPTION_TYPES.subscription || cap != null)) ||
    schedule.transactionType !== TRANSACTION_TYPES.expense ||
    schedule.expectedCurrencyCode !== 'IDR' ||
    !amount ||
    !Number.isSafeInteger(amount) ||
    amount < 1 ||
    paymentVersion(schedule, await getSubscriptionTagIds({ subscriptionId: bill })) !== version ||
    checked.length > 1
  )
    throw changed();
  if (
    tx &&
    (tx.accountId !== source.id ||
      tx.userId !== actor ||
      isPreBookingRow({ tx }) ||
      tx.transactionType !== TRANSACTION_TYPES.expense ||
      tx.transferNature !== TRANSACTION_TRANSFER_NATURE.not_transfer ||
      tx.refundLinked ||
      tx.paymentLinkSnapshot ||
      (tx.paymentAmount && !tx.paymentAmount.equals(tx.amount)) ||
      (await TransactionSplits.findOne({ where: { transactionId: tx.id } })))
  )
    throw changed();

  const latest = await SubscriptionPeriods.findAll({
    where: { subscriptionId: bill },
    order: [['dueDate', 'DESC']],
    limit: 2,
    lock: true,
  });
  const current = finished ? undefined : latest[0];
  const target = link || finished ? latest[0] : latest[1];
  const count = finite ? await SubscriptionPeriods.count({ where: { subscriptionId: bill } }) : 0;
  if (
    (!finished &&
      (!current ||
        (current.status !== Status.upcoming && current.status !== Status.overdue) ||
        current.transactionId ||
        current.paidAt ||
        current.transactionAutoCreated)) ||
    (finite && (finished ? count !== cap : count > cap!)) ||
    !target ||
    target.id !== period ||
    target.dueDate !== due ||
    target.status !== status ||
    target.updatedAt.toISOString() !== changedAt ||
    target.transactionAutoCreated !== auto ||
    (await SubscriptionPeriods.count({ where: { subscriptionId: bill, status: OPEN_STATUSES } })) !== (finished ? 0 : 1)
  )
    throw changed();
  const successor = calculateNextDueDate({
    currentDueDate: due,
    frequency: schedule.frequency,
    anchorDay: schedule.anchorDay ?? Number(due.slice(-2)),
  });
  if (link) {
    if (
      next ||
      !tx ||
      tx.amount.toNumber() !== amount ||
      (await SubscriptionPeriods.findOne({ where: { transactionId: tx.id } })) ||
      (await SubscriptionTransactions.findOne({
        where: { transactionId: tx.id, status: SUBSCRIPTION_LINK_STATUS.active, subscriptionId: { [Op.ne]: bill } },
      }))
    )
      throw changed();
    // Keep the existing payee, category and tags, even when the bill has its own.
    await target.update({ status: Status.paid, paidAt: tx.time, transactionId: tx.id, transactionAutoCreated: false });
    await ensureNextPeriodExists({ subscription: schedule });
  } else {
    if (
      (current
        ? !next ||
          next.id !== current.id ||
          next.due !== current.dueDate ||
          next.due !== successor ||
          next.changedAt !== current.updatedAt.toISOString() ||
          current.notes != null ||
          (await SubscriptionPeriodNotifications.findOne({ where: { periodId: current.id } })) != null
        : next !== null) ||
      (target.status !== Status.paid && target.status !== Status.skipped) ||
      (target.status === Status.skipped && (target.paidAt || auto || tx)) ||
      (tx?.id ?? null) !== target.transactionId
    )
      throw changed();
    // Only the reviewed, empty successor may disappear. Never call the
    // destructive legacy revert path, even for a generated payment.
    await current?.destroy();
    await target.update({
      status: await resolveOpenPeriodStatus({ userId: actor, dueDate: due }),
      paidAt: null,
      transactionId: null,
      transactionAutoCreated: false,
    });
    if (finished) await schedule.update({ isActive: true, completedAt: null });
  }
  const open = await SubscriptionPeriods.findAll({ where: { subscriptionId: bill, status: OPEN_STATUSES }, limit: 2 });
  if (link && finite && count === cap) {
    if (open.length || schedule.isActive || schedule.completedAt == null) throw changed();
  } else if (open.length !== 1 || open[0]?.dueDate !== (link ? successor : due)) {
    throw changed();
  }
  return [bill, period, ...checked.map((t) => t.id)];
}
