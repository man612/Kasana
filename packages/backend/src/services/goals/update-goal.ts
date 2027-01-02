import {
  ACCOUNT_TYPES,
  GOAL_STATUSES_HOLDING_SHARES,
  type GoalAccountShareInput,
  type GoalModel,
  type RecordId,
  type UpdateGoalPayload,
} from '@bt/shared/types';
import { Money } from '@common/types/money';
import { ConflictError } from '@js/errors';
import { removeUndefinedKeys } from '@js/helpers';
import GoalAccounts from '@models/goal-accounts.model';
import GoalShareChanges, { type GoalShareSnapshot } from '@models/goal-share-changes.model';
import type Goals from '@models/goals.model';
import { lockAccountRow } from '@services/accounts/lock-account-row';
import { applyLogoWrite } from '@services/brand-logos';
import { withTransaction } from '@services/common/with-transaction';

import { syncSavedGoal } from './check-goals-reached';
import { findGoal } from './get-goals';
import { assertGoalCurrencyConvertible } from './goal-insights';
import { writeGoalShares } from './share-capacity';

type ShareReview = { updatedAt: string; before: { accountId: RecordId; sharePercent: number }[] };
type UpdateGoalParams = UpdateGoalPayload & { userId: number; goalId: RecordId; shareReview?: ShareReview };

const shareConflict = () => new ConflictError({ message: 'Periksa kembali pembagian rekening.' });

async function saveReviewedShares(goal: Goals, review: ShareReview, next: GoalAccountShareInput[]) {
  if (goal.currencyCode !== 'IDR' || !GOAL_STATUSES_HOLDING_SHARES.includes(goal.status)) throw shareConflict();
  const nextIds = new Set(next.map(({ accountId }) => accountId));
  const accountIds = [...new Set([...nextIds, ...review.before.map(({ accountId }) => accountId)])].toSorted();
  const names = new Map<RecordId, string>();
  for (const accountId of accountIds) {
    const account = await lockAccountRow({ accountId, userId: goal.userId, noKey: true });
    if (
      nextIds.has(accountId) &&
      (!account ||
        account.status !== 'active' ||
        account.currencyCode !== 'IDR' ||
        account.type !== ACCOUNT_TYPES.system)
    )
      throw shareConflict();
    if (account) names.set(accountId, account.name);
  }
  const current = await GoalAccounts.findAll({ where: { goalId: goal.id } });
  const matches = (other: typeof next) =>
    current.length === other.length &&
    current.every(
      ({ accountId, sharePercent }) =>
        sharePercent !== null &&
        other.some((share) => share.accountId === accountId && share.sharePercent === sharePercent),
    );
  if (matches(next)) return;
  if (goal.updatedAt.toISOString() !== review.updatedAt || !matches(review.before)) throw shareConflict();

  await writeGoalShares({
    userId: goal.userId,
    goalId: goal.id,
    status: goal.status,
    target: { amount: goal.targetAmount, currencyCode: goal.currencyCode },
    shares: next,
  });
  goal.changed('updatedAt', true);
  await goal.save({ fields: ['updatedAt'] });
  const snapshot = (shares: GoalAccountShareInput[]): GoalShareSnapshot[] =>
    shares.map(({ accountId, sharePercent }) => {
      if (sharePercent == null) throw shareConflict();
      return { accountId, accountName: names.get(accountId) ?? null, sharePercent };
    });
  await GoalShareChanges.create({
    goalId: goal.id,
    changedAt: goal.updatedAt,
    before: snapshot(review.before),
    after: snapshot(next),
  });
}

/** Pause, archive and unarchive are status changes here. Archiving releases the shares; unarchiving re-checks and re-places them. */
const updateGoalImpl = withTransaction(
  async ({
    userId,
    goalId,
    accounts,
    shareReview,
    status,
    currencyCode,
    targetAmount,
    plannedMonthly,
    logoDomain,
    logoInitials,
    logoColor,
    logoIcon,
    logoImage,
    ...fields
  }: UpdateGoalParams): Promise<void> => {
    const goal = await findGoal({ userId, goalId, lock: true });
    if (shareReview) {
      if (!accounts?.length) throw shareConflict();
      await saveReviewedShares(goal, shareReview, accounts);
      return;
    }
    const currencyChanged = currencyCode !== undefined && currencyCode !== goal.currencyCode;

    if (currencyChanged) {
      await assertGoalCurrencyConvertible({ userId, currencyCode });
    }

    const nextStatus = status ?? goal.status;
    const unarchiving =
      !GOAL_STATUSES_HOLDING_SHARES.includes(goal.status) && GOAL_STATUSES_HOLDING_SHARES.includes(nextStatus);

    const completionChanged =
      currencyChanged || (targetAmount !== undefined && !Money.fromDecimal(targetAmount).equals(goal.targetAmount));

    if (accounts !== undefined || unarchiving || completionChanged) {
      await writeGoalShares({
        userId,
        goalId,
        status: nextStatus,
        target: {
          amount: targetAmount === undefined ? goal.targetAmount : Money.fromDecimal(targetAmount),
          currencyCode: currencyCode ?? goal.currencyCode,
        },
        shares: accounts,
      });
    }

    const logoPatch = await applyLogoWrite({
      write: { logoDomain, logoInitials, logoColor, logoIcon, logoImage },
      stored: goal,
    });

    await goal.update({
      ...removeUndefinedKeys({
        ...fields,
        status,
        currencyCode,
        targetAmount: targetAmount === undefined ? undefined : Money.fromDecimal(targetAmount),
        plannedMonthly: plannedMonthly == null ? plannedMonthly : Money.fromDecimal(plannedMonthly),
      }),
      ...(completionChanged && { achievedAt: null, achievedAmount: null }),
      ...logoPatch,
    });
  },
);

/** The response is read after commit, so a rate gap in the insights can't roll back the write. */
export const updateGoal = async (params: UpdateGoalParams): Promise<GoalModel> => {
  await updateGoalImpl(params);
  return syncSavedGoal({ userId: params.userId, goalId: params.goalId });
};
