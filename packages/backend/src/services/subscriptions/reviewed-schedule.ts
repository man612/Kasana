import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_TYPES,
  SUBSCRIPTION_FREQUENCIES,
  SUBSCRIPTION_PERIOD_STATUSES,
  SUBSCRIPTION_TYPES,
  TRANSACTION_TYPES,
  isDedicatedFlowAccountCategory,
} from '@bt/shared/types';
import { ConflictError } from '@js/errors';
import Accounts from '@models/accounts.model';
import SubscriptionPeriods from '@models/subscription-periods.model';

import { createSubscription } from './create-subscription';
import { findSubscriptionOrThrow } from './helpers';
import { paymentVersion } from './payment-version';
import { getSubscriptionTagIds } from './subscription-tags';
import { toggleSubscriptionActive } from './toggle-active';

export type ScheduleCommand =
  | {
      operation: 'createBill';
      payload: { name: string; amount: number; frequency: SUBSCRIPTION_FREQUENCIES; due: string };
    }
  | {
      operation: 'stopBill' | 'resumeBill';
      payload: { bill: string; version: string; updatedAt: string; period: string | null; due: string | null };
    };

const changed = () => new ConflictError({ message: 'Periksa kembali jadwal tagihan.' });

async function firstOpen(subscriptionId: string) {
  return SubscriptionPeriods.findOne({
    where: { subscriptionId, status: [SUBSCRIPTION_PERIOD_STATUSES.upcoming, SUBSCRIPTION_PERIOD_STATUSES.overdue] },
    order: [['dueDate', 'ASC']],
    lock: true,
  });
}

// The caller owns the command reservation. Period creation and the receipt commit together.
export async function applySchedule(actor: number, command: ScheduleCommand, accounts: Accounts[]) {
  if (command.operation === 'createBill') {
    const [source] = accounts;
    const { name, amount, frequency, due } = command.payload;
    if (
      accounts.length !== 1 ||
      !source ||
      isDedicatedFlowAccountCategory(source.accountCategory) ||
      source.accountCategory === ACCOUNT_CATEGORIES.investment ||
      !Number.isSafeInteger(amount) ||
      amount <= 0
    )
      throw changed();
    const bill = await createSubscription({
      userId: actor,
      accountId: source.id,
      name,
      frequency,
      expectedAmount: amount,
      expectedCurrencyCode: 'IDR',
      startDate: due,
      dueDate: due,
      transactionType: TRANSACTION_TYPES.expense,
      type: SUBSCRIPTION_TYPES.subscription,
      autoRecord: false,
      notifyEmail: false,
    });
    const first = await firstOpen(bill.id);
    if (
      !first ||
      first.dueDate !== due ||
      bill.accountId !== source.id ||
      bill.expectedAmount !== amount ||
      !bill.isActive ||
      bill.autoRecord ||
      bill.notifyEmail
    )
      throw changed();
    return [bill.id, first.id];
  }

  // Old schedules can lack an account. Scope the transition to the owner's
  // subscription itself, never to an unrelated account or its current balance.
  const { bill, version, updatedAt, period, due } = command.payload;
  const prior = command.operation === 'resumeBill' ? await findSubscriptionOrThrow({ id: bill, userId: actor }) : null;
  const source = prior?.accountId
    ? await Accounts.findOne({
        where: {
          id: prior.accountId,
          userId: actor,
          type: ACCOUNT_TYPES.system,
          currencyCode: 'IDR',
          status: 'active',
        },
        lock: true,
      })
    : null;
  const row = await findSubscriptionOrThrow({ id: bill, userId: actor, lock: true });
  const active = command.operation === 'resumeBill';
  const current = await firstOpen(bill);
  if (
    accounts.length ||
    row.isActive === active ||
    row.updatedAt.toISOString() !== updatedAt ||
    paymentVersion(row, await getSubscriptionTagIds({ subscriptionId: bill })) !== version ||
    (current?.id ?? null) !== period ||
    (current?.dueDate ?? null) !== due ||
    (active &&
      (!source ||
        source.id !== row.accountId ||
        isDedicatedFlowAccountCategory(source.accountCategory) ||
        source.accountCategory === ACCOUNT_CATEGORIES.investment ||
        row.autoRecord ||
        row.notifyEmail ||
        row.type !== SUBSCRIPTION_TYPES.subscription ||
        row.transactionType !== TRANSACTION_TYPES.expense ||
        row.expectedCurrencyCode !== 'IDR' ||
        !current ||
        !row.accountId ||
        !row.expectedAmount ||
        row.expectedAmount.toNumber() <= 0 ||
        !Number.isSafeInteger(row.expectedAmount.toNumber()) ||
        row.endDate ||
        row.matchingRules?.rules?.length))
  )
    throw changed();
  const updated = await toggleSubscriptionActive({ id: bill, userId: actor, isActive: active });
  if (updated.isActive !== active) throw changed();
  return [bill];
}
