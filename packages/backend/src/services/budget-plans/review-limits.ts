import { type RecordId } from '@bt/shared/types';
import { recordId, uniqueRecordIds } from '@common/lib/zod/custom-types';
import { ConflictError } from '@js/errors';
import Categories from '@models/categories.model';
import { withTransaction } from '@services/common/with-transaction';
import { Op } from 'sequelize';
import { z } from 'zod';

import { findPlan } from './find-plan';
import { getPeriodView } from './get-period-view';
import { getPlan } from './get-plan';
import { setAssignment } from './set-assignment';

const memberSchema = z.strictObject({
  categoryId: recordId(),
  key: z.enum(['food', 'transportation', 'shopping']),
});
const changeFields = {
  lineId: recordId(),
  name: z.string().min(1).max(200),
  before: z.number().int().nonnegative(),
  source: z.enum(['none', 'baseline', 'override']),
  amount: z.number().int().positive().max(999999999999),
};

export const limitsSchema = z.strictObject({
  name: z.string().min(1).max(200),
  start: z.iso.date(),
  zone: z.enum(['WIB', 'WITA', 'WIT']),
  accounts: uniqueRecordIds({ min: 1 }),
  changes: z
    .array(
      z.union([
        z.strictObject({ ...changeFields, ...memberSchema.shape }),
        z.strictObject({ ...changeFields, members: z.array(memberSchema).min(2).max(3) }),
      ]),
    )
    .min(1)
    .max(3),
});

const conflict = () => new ConflictError({ message: 'Anggaran berubah. Periksa ulang periode dan batas kategori.' });

// The same plan lock is used by web, mobile and other assignment writers.
// Validate every row against one snapshot before changing any overrides.
export const reviewLimits = withTransaction(
  async ({
    userId,
    planId,
    periodId,
    review,
  }: {
    userId: number;
    planId: RecordId;
    periodId: RecordId;
    review: z.infer<typeof limitsSchema>;
  }) => {
    const plan = await findPlan({ userId, planId, lock: true });
    if (
      plan.currencyCode !== 'IDR' ||
      plan.type !== 'category_caps' ||
      plan.cadence !== 'months' ||
      plan.intervalN !== 1 ||
      plan.zone !== review.zone ||
      plan.name !== review.name ||
      !review.start.endsWith('-01')
    )
      throw conflict();
    const details = await getPlan({ userId, planId });
    if (
      details.accountIds.length !== review.accounts.length ||
      review.accounts.some((id) => !details.accountIds.includes(id))
    )
      throw conflict();
    const view = await getPeriodView({ userId, planId, periodId });
    const end = new Date(review.start);
    end.setUTCMonth(end.getUTCMonth() + 1);
    if (view.period.startDate !== review.start || view.period.endDate !== end.toISOString().slice(0, 10))
      throw conflict();
    const { changes } = review;
    const rows = changes.map((change) => ({
      change,
      members: 'members' in change ? change.members : [{ categoryId: change.categoryId, key: change.key }],
    }));
    const allMembers = rows.flatMap((row) => row.members);
    if (
      new Set(allMembers.map((c) => c.key)).size !== allMembers.length ||
      new Set(allMembers.map((c) => c.categoryId)).size !== allMembers.length ||
      new Set(changes.map((c) => c.lineId)).size !== changes.length
    )
      throw conflict();
    const categories = await Categories.findAll({
      where: { userId, id: { [Op.in]: allMembers.map((c) => c.categoryId) } },
      attributes: ['id', 'key'],
      order: [['id', 'ASC']],
      lock: true,
    });
    for (const { change, members } of rows) {
      const line = view.lines.find((item) => item.lineId === change.lineId);
      if (
        !line ||
        line.name !== change.name ||
        line.categoryIds.length !== members.length ||
        !members.every(
          (member) =>
            line.categoryIds.includes(member.categoryId) &&
            categories.some((c) => c.id === member.categoryId && c.key === member.key),
        ) ||
        line.assigned !== change.before ||
        line.assignedSource !== change.source ||
        change.before === change.amount
      )
        throw conflict();
    }
    let result = view;
    for (const change of changes) {
      result = await setAssignment({
        userId,
        planId,
        periodId,
        lineId: change.lineId,
        scope: 'this_period',
        amount: change.amount,
      });
    }
    return result;
  },
);
