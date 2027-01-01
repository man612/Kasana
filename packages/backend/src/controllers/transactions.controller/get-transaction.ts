import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD } from '@bt/shared/types';
import { booleanQuery, withDateOrder } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { serializeTransaction } from '@root/serializers/transactions.serializer';
import * as transactionsService from '@services/transactions';
import { installmentParts } from '@services/transactions/reviewed-installments';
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
        includeRefundedAmount: booleanQuery().optional(),
        ...transactionFilterFields,
      })
      .refine(isAmountRangeOrdered, amountRangeIssue)
      .refine(isRefundPivotPaired, refundPivotPairIssue),
  ),
});

export default createController(schema, async ({ user, query, req }) => {
  const { offset, ...filters } = query;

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
  const data = transactions.map((transaction) => {
    const row = serializeTransaction(transaction, { groupViewerId: user.id });
    return reviewed
      ? {
          ...row,
          installmentPart: parts?.has(transaction.id),
          reviewVersion: transaction.reviewVersion,
          excludeFromStats: transaction.excludeFromStats,
        }
      : row;
  });
  return { data };
});
