import { booleanQuery, dateBound } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { serializeTransactions } from '@root/serializers';
import {
  hasRecommendationInput,
  recommendationInputIssue,
  recommendationQueryFields,
} from '@services/transactions/transactions-linking/recommendation-schemas';
import { getRefundRecommendations } from '@services/tx-refunds/get-refund-recommendations.service';
import { z } from 'zod';

import { isRefundPivotPaired, refundPivotPairIssue } from '../transaction-filters';

const schema = z.object({
  query: z
    .object({
      // For form data, transactionType describes the requested transaction itself;
      // candidates are always of the opposite type.
      ...recommendationQueryFields,
      includeRefundedAmount: booleanQuery().optional(),
      // Role of the requested transaction relative to the candidates: 'refund' lists rows it
      // could refund, 'original' lists rows that could refund it. Without it the pivot bounds
      // decide per row, and without those too 'refund' is assumed.
      refundRole: z.enum(['refund', 'original']).optional(),
      refundPivotFrom: dateBound({ precision: 'datetime' }).optional(),
      refundPivotTo: dateBound({ precision: 'datetime' }).optional(),
    })
    .refine(hasRecommendationInput, recommendationInputIssue)
    .refine(isRefundPivotPaired, refundPivotPairIssue),
});

export default createController(schema, async ({ user, query }) => {
  const transactions = await getRefundRecommendations({ userId: user.id, ...query });

  return { data: serializeTransactions(transactions) };
});
