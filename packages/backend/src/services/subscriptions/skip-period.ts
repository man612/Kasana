import { SUBSCRIPTION_PERIOD_STATUSES } from '@bt/shared/types';
import { findOrThrowNotFound } from '@common/utils/find-or-throw-not-found';
import { ConflictError } from '@js/errors';
import SubscriptionPeriods from '@models/subscription-periods.model';
import { withTransaction } from '@services/common/with-transaction';

import { ensureNextPeriodExists } from './ensure-next-period';
import { findSubscriptionOrThrow } from './helpers';
import { paymentVersion } from './payment-version';
import { getSubscriptionTagIds } from './subscription-tags';

interface SkipPeriodParams {
  userId: number;
  subscriptionId: string;
  periodId: string;
  review?: { dueDate: string; periodChangedAt?: string; paymentVersion: string };
}

export const skipPeriod = withTransaction(async ({ userId, subscriptionId, periodId, review }: SkipPeriodParams) => {
  const subscription = await findSubscriptionOrThrow({ id: subscriptionId, userId, lock: true });

  const period = await findOrThrowNotFound({
    query: SubscriptionPeriods.findOne({
      where: { id: periodId, subscriptionId },
      lock: true,
    }),
    message: 'Subscription period not found.',
  });

  if (
    review &&
    (!subscription.isActive ||
      subscription.autoRecord ||
      period.dueDate !== review.dueDate ||
      (review.periodChangedAt != null && period.updatedAt.toISOString() !== review.periodChangedAt) ||
      paymentVersion(subscription, await getSubscriptionTagIds({ subscriptionId })) !== review.paymentVersion)
  )
    throw new ConflictError({ message: 'Periksa kembali jadwal tagihan.' });
  if (period.status === SUBSCRIPTION_PERIOD_STATUSES.paid) {
    throw new ConflictError({ message: 'Cannot skip a paid period — revert it first.' });
  }

  if (period.status === SUBSCRIPTION_PERIOD_STATUSES.skipped) {
    throw new ConflictError({ message: 'This period is already skipped.' });
  }

  await period.update({
    status: SUBSCRIPTION_PERIOD_STATUSES.skipped,
  });

  // Ensure the next upcoming period exists so the schedule doesn't stall after a skip.
  await ensureNextPeriodExists({ subscription });

  return period.reload();
});
