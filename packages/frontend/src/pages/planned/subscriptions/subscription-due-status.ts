import type { SubscriptionListItem } from '@/api/subscriptions';
import { SUBSCRIPTION_PERIOD_STATUSES } from '@bt/shared/types';
import { differenceInCalendarDays, isValid, parseISO, startOfDay } from 'date-fns';

function readDueDate(dueDate: string | null, now: Date) {
  const parsed = dueDate ? parseISO(dueDate) : null;
  const date = parsed && isValid(parsed) ? parsed : null;
  return { date, days: date ? differenceInCalendarDays(date, startOfDay(now)) : null };
}

/** Null for an unparseable date, so callers branch explicitly instead of comparing NaN. */
export const daysUntilDue = ({ dueDate, now }: { dueDate: string; now: Date }): number | null =>
  readDueDate(dueDate, now).days;

/** False when the subscription is paused or the due date falls after its end date. */
export const hasUpcomingDue = ({
  subscription,
  dueDate,
}: {
  subscription: Pick<SubscriptionListItem, 'isActive' | 'endDate'>;
  dueDate: string;
}): boolean => {
  if (!subscription.isActive) return false;
  return !subscription.endDate || dueDate.slice(0, 10) <= subscription.endDate.slice(0, 10);
};

// Preserve an explicitly overdue period even if its nonempty next date is
// malformed. Callers that display a day label still require a parseable date.
export const readSubscriptionDue = ({
  subscription,
  now,
}: {
  subscription: Pick<SubscriptionListItem, 'nextDueDate' | 'currentPeriod'>;
  now: Date;
}) => {
  const { nextDueDate, currentPeriod } = subscription;
  const { date, days } = readDueDate(nextDueDate, now);
  const isOverdue =
    !!nextDueDate && (currentPeriod?.status === SUBSCRIPTION_PERIOD_STATUSES.overdue || (days !== null && days < 0));
  return { date, days, isOverdue };
};

const DUE_SOON_DAYS = 3;

export type SubscriptionDueStatus = 'overdue' | 'dueSoon' | null;

export const getSubscriptionDueStatus = ({
  subscription,
  now,
}: {
  subscription: SubscriptionListItem;
  now: Date;
}): SubscriptionDueStatus => {
  const { days, isOverdue } = readSubscriptionDue({ subscription, now });
  if (isOverdue) return 'overdue';
  return days !== null && days <= DUE_SOON_DAYS ? 'dueSoon' : null;
};
