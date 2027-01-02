import type { RecordId } from '@bt/shared/types';
import { dateBound, uniqueRecordIds } from '@common/lib/zod/custom-types';
import { Money } from '@common/types/money';
import { ConflictError, NotFoundError } from '@js/errors';
import BudgetPeriods from '@models/budget-periods.model';
import BudgetPlanAccounts from '@models/budget-plan-accounts.model';
import { withTransaction } from '@services/common/with-transaction';
import { z } from 'zod';

import { findPlan } from './find-plan';

const rupiah = z.number().int().nonnegative().max(999_999_999_999);
export const totalLimitReviewSchema = z.strictObject({
  before: rupiah,
  value: rupiah,
  version: z.string().datetime(),
  name: z.string().min(1).max(200),
  zone: z.enum(['WIB', 'WITA', 'WIT']),
  start: dateBound(),
  accounts: uniqueRecordIds({ min: 1 }),
});
type PeriodKey = { userId: number; planId: RecordId; periodId: RecordId };
const changed = () => new ConflictError({ message: 'Periksa kembali batas total dan periode anggaran.' });

async function loadTotal({ userId, planId, periodId }: PeriodKey) {
  const plan = await findPlan({ userId, planId, lock: true });
  const period = await BudgetPeriods.findOne({ where: { id: periodId, planId }, lock: true });
  if (!period) throw new NotFoundError({ message: 'Periode anggaran tidak tersedia.' });
  const end = new Date(period.startDate);
  end.setUTCMonth(end.getUTCMonth() + 1);
  if (
    plan.currencyCode !== 'IDR' ||
    plan.type !== 'category_caps' ||
    plan.cadence !== 'months' ||
    plan.intervalN !== 1 ||
    !period.startDate.endsWith('-01') ||
    end.toISOString().slice(0, 10) !== period.endDate
  )
    throw changed();

  const accounts = await BudgetPlanAccounts.findAll({ where: { planId }, order: [['accountId', 'ASC']] });
  const scope = {
    planId,
    periodId,
    name: plan.name,
    zone: plan.zone,
    start: period.startDate,
    accounts: accounts.map(({ accountId }) => accountId),
  };
  return { period, scope };
}

const result = (period: BudgetPeriods) => ({
  value: period.totalLimit?.toNumber() ?? 0,
  version: period.updatedAt.toISOString(),
});

export const readPeriodTotal = withTransaction(async (key: PeriodKey) => {
  const { period, scope } = await loadTotal(key);
  return { ...scope, ...result(period) };
});

export const writePeriodTotal = withTransaction(
  async (key: PeriodKey, review: z.infer<typeof totalLimitReviewSchema>) => {
    const { period, scope } = await loadTotal(key);
    if (
      review.name !== scope.name ||
      review.zone !== scope.zone ||
      review.start !== scope.start ||
      review.accounts.length !== scope.accounts.length ||
      review.accounts.some((account) => !scope.accounts.includes(account))
    )
      throw changed();

    const prior = result(period);
    if (prior.value === review.value) return { ...scope, ...prior };
    if (prior.value !== review.before || prior.version !== review.version) throw changed();
    await period.update({ totalLimit: review.value === 0 ? null : Money.fromDecimal(review.value) });
    return { ...scope, ...result(period) };
  },
);
