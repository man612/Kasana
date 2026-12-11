import { recordId } from '@common/lib/zod/custom-types';
import { nonEmptyUniqueTransactionIds } from '@controllers/common/transaction-ids.schema';
import { createController } from '@controllers/helpers/controller-factory';
import { addTransactionsToTracker as addTransactionsToTrackerService } from '@services/trackers/add-transactions-to-tracker';
import { z } from 'zod';

const schema = z.object({
  params: z.object({
    id: recordId(),
  }),
  body: z.object({
    transactionIds: nonEmptyUniqueTransactionIds(),
  }),
});

export default createController(schema, async ({ user, params, body }) => {
  const data = await addTransactionsToTrackerService({
    trackerId: params.id,
    userId: user.id,
    transactionIds: body.transactionIds,
  });

  return { data };
});
