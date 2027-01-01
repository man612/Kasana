import type { RecordId } from '@bt/shared/types';
import { ValidationError } from '@js/errors';
import { findTransactions } from '@models/transactions-query';
import { fullTransactionIncludes } from '@models/transactions.model';
import { serializeTransaction, serializeTransactions } from '@root/serializers/transactions.serializer';
import { installmentParts } from '@services/transactions/reviewed-installments';
import { Op } from 'sequelize';

import { withTransaction } from '../common/with-transaction';

const MAX_IDS = 50;

interface GetTransactionsByIdsParams {
  userId: number;
  ids: RecordId[];
  reviewed?: boolean;
}

/** Returns the requested transactions on accounts the caller can currently access; other ids are omitted. */
export const getTransactionsByIds = withTransaction(async ({ userId, ids, reviewed }: GetTransactionsByIdsParams) => {
  if (ids.length > MAX_IDS) {
    throw new ValidationError({
      message: `Cannot fetch more than ${MAX_IDS} transactions at once`,
    });
  }

  if (ids.length === 0) {
    return [];
  }

  const transactions = await findTransactions({
    planned: { visibleTo: userId },
    access: { accessibleTo: userId },
    balanceAdjustments: 'include',
    completeness: 'all',
    where: { id: { [Op.in]: ids } },
    include: fullTransactionIncludes(),
  });

  if (!reviewed) return serializeTransactions(transactions);

  const parts = await installmentParts([userId], ids);
  // Never compare another author's entries even if the caller has read access.
  return transactions
    .filter((tx) => tx.userId === userId)
    .map((tx) => ({
      ...serializeTransaction(tx, { groupViewerId: userId }),
      installmentPart: parts.has(tx.id),
      reviewVersion: tx.reviewVersion,
      excludeFromStats: tx.excludeFromStats,
    }));
});
