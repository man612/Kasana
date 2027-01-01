import { commaSeparatedRecordIds } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import * as transactionsService from '@services/transactions';
import { z } from 'zod';

const schema = z.object({
  query: z.object({
    ids: commaSeparatedRecordIds,
  }),
});

export default createController(schema, async ({ user, query, req, res }) => {
  const reviewed = req.get('X-Lajur-Review') === '1';
  if (reviewed) {
    res.set('Cache-Control', 'private, no-store');
  }
  const data = await transactionsService.getTransactionsByIds({
    userId: user.id,
    ids: query.ids,
    reviewed,
  });

  return { data };
});
