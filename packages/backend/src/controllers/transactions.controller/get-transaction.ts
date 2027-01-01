import { SUBSCRIPTION_LINK_STATUS, SORT_DIRECTIONS, TRANSACTION_SORT_FIELD } from '@bt/shared/types';
import { booleanQuery, withDateOrder } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import SubscriptionPeriods from '@models/subscription-periods.model';
import SubscriptionTransactions from '@models/subscription-transactions.model';
import { serializeTransaction } from '@root/serializers/transactions.serializer';
import { findSubscriptionOrThrow } from '@services/subscriptions/helpers';
import * as transactionsService from '@services/transactions';
import { installmentParts } from '@services/transactions/reviewed-installments';
import { Op } from 'sequelize';
import { z } from 'zod';

import {
  amountRangeIssue,
  isAmountRangeOrdered,
  isRefundPivotPaired,
  refundPivotPairIssue,
  toServiceFilters,
  transactionFilterFields,
} from './transaction-filters';

const schema = z.object({
  query: withDateOrder(
    z
      .object({
        order: z.nativeEnum(SORT_DIRECTIONS).optional().default(SORT_DIRECTIONS.desc),
        sortBy: z.nativeEnum(TRANSACTION_SORT_FIELD).optional(),
        limit: z.preprocess((val) => Number(val), z.number().int().positive().max(1000)).optional(),
        // Pagination row offset. Named `offset` to match the shared pagination vocabulary;
        // the model still calls this `from` internally (mapped in the handler below).
        offset: z
          .preprocess((val) => Number(val), z.number().int().nonnegative())
          .optional()
          .default(0),
        billCandidateFor: z.string().uuid().optional(),
        includeRefundedAmount: booleanQuery().optional(),
        ...transactionFilterFields,
      })
      .refine(isAmountRangeOrdered, amountRangeIssue)
      .refine(isRefundPivotPaired, refundPivotPairIssue),
  ),
});

export default createController(schema, async ({ user, query, req }) => {
  const { offset, billCandidateFor, ...filters } = query;

  const transactions = await transactionsService.getTransactions({
    ...toServiceFilters(filters),
    from: offset,
    userId: user.id,
  });

  // Keep the review token attached to the same row as its ID and amount.
  const reviewed = req.get('X-Lajur-Review') === '1';
  const parts = reviewed
    ? await installmentParts(
        [user.id],
        transactions.map((r) => r.id),
      )
    : null;
  // Only expose eligibility on the caller's own journal, never IDs of
  // linked schedules or data about another creator on a shared account.
  const blocked = new Set<string>();
  if (reviewed && billCandidateFor) {
    await findSubscriptionOrThrow({ id: billCandidateFor, userId: user.id });
    const ids = transactions.filter((t) => t.userId === user.id).map((t) => t.id);
    if (ids.length) {
      const [paid, assigned] = await Promise.all([
        SubscriptionPeriods.findAll({ attributes: ['transactionId'], where: { transactionId: ids } }),
        SubscriptionTransactions.findAll({
          attributes: ['transactionId'],
          where: {
            transactionId: ids,
            status: SUBSCRIPTION_LINK_STATUS.active,
            subscriptionId: { [Op.ne]: billCandidateFor },
          },
        }),
      ]);
      for (const r of [...paid, ...assigned]) if (r.transactionId) blocked.add(r.transactionId);
    }
  }
  const data = transactions.map((transaction) => {
    const row = serializeTransaction(transaction, { groupViewerId: user.id });
    return reviewed
      ? {
          ...row,
          installmentPart: parts?.has(transaction.id),
          ...(billCandidateFor
            ? { availableForPeriod: transaction.userId === user.id && !blocked.has(transaction.id) }
            : {}),
          reviewVersion: transaction.reviewVersion,
          excludeFromStats: transaction.excludeFromStats,
        }
      : row;
  });
  return { data };
});
