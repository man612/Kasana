import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD } from '@bt/shared/types';
import { booleanQuery, withDateOrder } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { serializeTransactions } from '@root/serializers';
import * as transactionsService from '@services/transactions';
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

  // Serialize: convert cents to decimal for API response
  const data = serializeTransactions(transactions, { groupViewerId: user.id });
  if (req.get('X-Lajur-Review') !== '1') return { data };
  return { data: data.map((row, index) => ({ ...row, reviewVersion: transactions[index].reviewVersion })) };
});
