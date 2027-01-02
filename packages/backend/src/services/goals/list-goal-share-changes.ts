import type { RecordId } from '@bt/shared/types';
import { NotFoundError } from '@js/errors';
import GoalShareChanges from '@models/goal-share-changes.model';
import { Op } from 'sequelize';

import { findGoal } from './get-goals';

const pageSize = 20;

export async function listGoalShareChanges(userId: number, goalId: RecordId, cursor?: string) {
  const goal = await findGoal({ userId, goalId });
  if (goal.currencyCode !== 'IDR') throw new NotFoundError({ message: 'Target tidak tersedia.' });
  const rows = await GoalShareChanges.findAll({
    where: { goalId, ...(cursor && { id: { [Op.lt]: cursor } }) },
    order: [['id', 'DESC']],
    limit: pageSize + 1,
  });
  const page = rows.slice(0, pageSize);
  return {
    changes: page.map(({ changedAt, before, after }) => ({ changedAt, before, after })),
    next: rows.length > pageSize ? String(page.at(-1)!.id) : null,
  };
}
