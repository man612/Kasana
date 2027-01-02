import {
  ACCOUNT_CATEGORIES,
  ACCOUNT_TYPES,
  SUBSCRIPTION_FREQUENCIES,
  SUBSCRIPTION_PERIOD_STATUSES,
  SUBSCRIPTION_TYPES,
  TRANSACTION_TYPES,
  isDedicatedFlowAccountCategory,
} from '@bt/shared/types';
import { calendarDay, type IndonesiaZone } from '@common/utils/indonesia-zone';
import { ConflictError } from '@js/errors';
import Accounts from '@models/accounts.model';
import SubscriptionPeriods from '@models/subscription-periods.model';
import type Subscriptions from '@models/subscriptions.model';
import { getOrCreateUserSettings } from '@services/user-settings/get-or-create-user-settings';

import { createSubscription } from './create-subscription';
import { OPEN_STATUSES, successorDueDate } from './ensure-next-period';
import { findSubscriptionOrThrow } from './helpers';
import { paymentVersion } from './payment-version';
import { getSubscriptionTagIds } from './subscription-tags';
import { toggleSubscriptionActive } from './toggle-active';
import { updateSubscription } from './update-subscription';

type ScheduleReview = { bill: string; version: string; updatedAt: string; period: string | null; due: string | null };
const scheduleOperations = ['stopBill', 'resumeBill', 'setBillAuto', 'editBill', 'extendBill'] as const;
export function isScheduleChange(operation: string): operation is (typeof scheduleOperations)[number] {
  return scheduleOperations.some((value) => value === operation);
}

export type ScheduleCommand =
  | {
      operation: 'createBill';
      payload: {
        name: string;
        amount: number;
        frequency: SUBSCRIPTION_FREQUENCIES;
        due: string;
        maxOccurrences?: number;
      };
    }
  | {
      operation: 'stopBill' | 'resumeBill';
      payload: ScheduleReview;
    }
  | {
      operation: 'setBillAuto';
      payload: ScheduleReview & { enabled: boolean; zone: IndonesiaZone; sourceName: string | null };
    }
  | {
      operation: 'editBill';
      payload: ScheduleReview & {
        name: string;
        amount: number;
        frequency: SUBSCRIPTION_FREQUENCIES;
        newDue: string;
        zone: IndonesiaZone;
        occurrences?: { total: number; used: number };
      };
    }
  | {
      operation: 'extendBill';
      payload: ScheduleReview & { total: number; used: number; nextDue: string; zone: IndonesiaZone };
    };

const changed = () => new ConflictError({ message: 'Periksa kembali jadwal tagihan.' });

async function firstOpen(subscriptionId: string) {
  return SubscriptionPeriods.findOne({
    where: { subscriptionId, status: OPEN_STATUSES },
    order: [['dueDate', 'ASC']],
    lock: true,
  });
}

async function matchesReview(row: Subscriptions, current: SubscriptionPeriods | null, review: ScheduleReview) {
  return (
    row.updatedAt.toISOString() === review.updatedAt &&
    (current?.id ?? null) === review.period &&
    (current?.dueDate ?? null) === review.due &&
    paymentVersion(row, await getSubscriptionTagIds({ subscriptionId: row.id })) === review.version
  );
}

async function manualTerms(actor: number, row: Subscriptions, zone: IndonesiaZone) {
  const source =
    row.accountId &&
    (await Accounts.findOne({
      where: {
        id: row.accountId,
        userId: actor,
        type: ACCOUNT_TYPES.system,
        currencyCode: 'IDR',
        status: 'active',
      },
    }));
  const [settings] = await getOrCreateUserSettings({ userId: actor });
  return (
    source &&
    !isDedicatedFlowAccountCategory(source.accountCategory) &&
    source.accountCategory !== ACCOUNT_CATEGORIES.investment &&
    !row.autoRecord &&
    !row.notifyEmail &&
    !row.endDate &&
    !row.matchingRules?.rules?.length &&
    row.transactionType === TRANSACTION_TYPES.expense &&
    row.expectedCurrencyCode === 'IDR' &&
    row.expectedAmount &&
    Number.isSafeInteger(row.expectedAmount.toNumber()) &&
    row.expectedAmount.toNumber() > 0 &&
    (settings.settings.timezone ?? 'WIB') === zone
  );
}

const consumedStatuses = [SUBSCRIPTION_PERIOD_STATUSES.paid, SUBSCRIPTION_PERIOD_STATUSES.skipped];

async function editSchedule(actor: number, review: Extract<ScheduleCommand, { operation: 'editBill' }>['payload']) {
  const row = await findSubscriptionOrThrow({ id: review.bill, userId: actor, lock: true });
  const current = await firstOpen(row.id);
  const zone = review.zone;
  if (
    !current ||
    !row.isActive ||
    row.completedAt ||
    !row.expectedAmount ||
    (row.type !== SUBSCRIPTION_TYPES.subscription && row.type !== SUBSCRIPTION_TYPES.installment) ||
    !(await manualTerms(actor, row, zone)) ||
    !(await matchesReview(row, current, review))
  )
    throw changed();

  const dueChanged = current.dueDate !== review.newDue;
  const occurrences = review.occurrences;
  if (occurrences) {
    if (row.type !== SUBSCRIPTION_TYPES.installment || row.maxOccurrences == null) throw changed();
    const used = await SubscriptionPeriods.count({
      where: {
        subscriptionId: row.id,
        status: consumedStatuses,
      },
    });
    if (occurrences.used !== used || occurrences.total <= used) throw changed();
  }
  if (dueChanged) {
    const consumed = await SubscriptionPeriods.findOne({
      where: {
        subscriptionId: row.id,
        status: consumedStatuses,
      },
      order: [['dueDate', 'DESC']],
    });
    if (review.newDue < calendarDay(zone) || (consumed && review.newDue <= consumed.dueDate)) throw changed();
  } else if (
    row.name === review.name &&
    row.expectedAmount.toNumber() === review.amount &&
    row.frequency === review.frequency &&
    (!occurrences || occurrences.total === row.maxOccurrences)
  ) {
    throw changed();
  }
  const updated = await updateSubscription({
    id: row.id,
    userId: actor,
    name: review.name,
    expectedAmount: review.amount,
    frequency: review.frequency,
    ...(occurrences ? { maxOccurrences: occurrences.total } : {}),
    ...(dueChanged
      ? {
          dueDate: review.newDue,
          ...(row.startDate && review.newDue < row.startDate ? { startDate: review.newDue } : {}),
        }
      : {}),
  });
  const next = await firstOpen(row.id);
  if (
    next?.id !== current.id ||
    next.dueDate !== review.newDue ||
    updated.name !== review.name ||
    updated.expectedAmount !== review.amount ||
    updated.frequency !== review.frequency ||
    (updated.maxOccurrences ?? null) !== (occurrences?.total ?? row.maxOccurrences ?? null)
  )
    throw changed();
  return [row.id];
}

async function extendSchedule(actor: number, review: Extract<ScheduleCommand, { operation: 'extendBill' }>['payload']) {
  const row = await findSubscriptionOrThrow({ id: review.bill, userId: actor, lock: true });
  if (
    row.type !== SUBSCRIPTION_TYPES.installment ||
    row.isActive ||
    !row.completedAt ||
    row.maxOccurrences !== review.used ||
    review.total <= review.used ||
    (await firstOpen(row.id)) ||
    !(await manualTerms(actor, row, review.zone)) ||
    !(await matchesReview(row, null, review))
  )
    throw changed();

  const where = { subscriptionId: row.id, status: consumedStatuses };
  const used = await SubscriptionPeriods.count({ where });
  const last = await SubscriptionPeriods.findOne({ where, order: [['dueDate', 'DESC']], lock: true });
  if (used !== review.used || !last || successorDueDate(row, last.dueDate) !== review.nextDue) throw changed();

  const updated = await updateSubscription({ id: row.id, userId: actor, maxOccurrences: review.total });
  const next = await firstOpen(row.id);
  if (
    !updated.isActive ||
    updated.completedAt ||
    updated.maxOccurrences !== review.total ||
    next?.dueDate !== review.nextDue
  )
    throw changed();
  return [row.id];
}

// The caller owns the command reservation. Period creation and the receipt commit together.
export async function applySchedule(actor: number, command: ScheduleCommand, accounts: Accounts[]) {
  if (command.operation === 'createBill') {
    const [source] = accounts;
    const { name, amount, frequency, due, maxOccurrences } = command.payload;
    if (
      accounts.length !== 1 ||
      !source ||
      isDedicatedFlowAccountCategory(source.accountCategory) ||
      source.accountCategory === ACCOUNT_CATEGORIES.investment ||
      !Number.isSafeInteger(amount) ||
      amount <= 0 ||
      (maxOccurrences != null &&
        (!Number.isSafeInteger(maxOccurrences) || maxOccurrences < 1 || maxOccurrences > 2_147_483_647))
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
      type: maxOccurrences == null ? SUBSCRIPTION_TYPES.subscription : SUBSCRIPTION_TYPES.installment,
      maxOccurrences,
      autoRecord: false,
      notifyEmail: false,
    });
    const first = await firstOpen(bill.id);
    if (
      !first ||
      first.dueDate !== due ||
      bill.accountId !== source.id ||
      bill.expectedAmount !== amount ||
      (bill.maxOccurrences ?? null) !== (maxOccurrences ?? null) ||
      !bill.isActive ||
      bill.autoRecord ||
      bill.notifyEmail
    )
      throw changed();
    return [bill.id, first.id];
  }

  // Old schedules can lack an account. Scope the transition to the owner's
  // subscription itself, never to an unrelated account or its current balance.
  const { bill } = command.payload;
  if (command.operation === 'editBill') {
    if (accounts.length) throw changed();
    return editSchedule(actor, command.payload);
  }
  if (command.operation === 'extendBill') {
    if (accounts.length) throw changed();
    return extendSchedule(actor, command.payload);
  }
  if (command.operation === 'setBillAuto') {
    const { enabled, zone, sourceName } = command.payload;
    const row = await findSubscriptionOrThrow({ id: bill, userId: actor, lock: true });
    const current = await firstOpen(bill);
    if (accounts.length || row.autoRecord === enabled || !(await matchesReview(row, current, command.payload)))
      throw changed();
    if (enabled) {
      const [settings] = await getOrCreateUserSettings({ userId: actor });
      const source =
        row.accountId &&
        (await Accounts.findOne({
          where: {
            id: row.accountId,
            userId: actor,
            type: ACCOUNT_TYPES.system,
            currencyCode: 'IDR',
            status: 'active',
          },
        }));
      if (
        (settings.settings.timezone ?? 'WIB') !== zone ||
        !source ||
        source.name !== sourceName ||
        isDedicatedFlowAccountCategory(source.accountCategory) ||
        source.accountCategory === ACCOUNT_CATEGORIES.investment ||
        !row.isActive ||
        row.completedAt ||
        row.notifyEmail ||
        row.endDate ||
        (row.type !== SUBSCRIPTION_TYPES.subscription && row.type !== SUBSCRIPTION_TYPES.installment) ||
        row.transactionType !== TRANSACTION_TYPES.expense ||
        row.expectedCurrencyCode !== 'IDR' ||
        !row.expectedAmount ||
        row.expectedAmount.toNumber() <= 0 ||
        !Number.isSafeInteger(row.expectedAmount.toNumber()) ||
        row.matchingRules?.rules?.length ||
        current?.status !== SUBSCRIPTION_PERIOD_STATUSES.upcoming ||
        current.dueDate <= calendarDay(zone)
      )
        throw changed();
    }
    await row.update({ autoRecord: enabled });
    return [bill];
  }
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
    !(await matchesReview(row, current, command.payload)) ||
    (active &&
      (!source ||
        source.id !== row.accountId ||
        isDedicatedFlowAccountCategory(source.accountCategory) ||
        source.accountCategory === ACCOUNT_CATEGORIES.investment ||
        row.autoRecord ||
        row.notifyEmail ||
        (row.type !== SUBSCRIPTION_TYPES.subscription && row.type !== SUBSCRIPTION_TYPES.installment) ||
        row.completedAt ||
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
