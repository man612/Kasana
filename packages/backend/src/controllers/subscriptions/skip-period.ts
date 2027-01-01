import { dateBound, recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { skipPeriod } from '@services/subscriptions/skip-period';
import { z } from 'zod';

const schema = z.object({
  body: z
    .object({
      review: z
        .strictObject({
          dueDate: dateBound(),
          periodChangedAt: z.string().datetime().optional(),
          paymentVersion: z.string().regex(/^[a-f0-9]{64}$/),
        })
        .optional(),
    })
    .optional(),
  params: z.object({
    id: recordId(),
    periodId: recordId(),
  }),
});

export default createController(schema, async ({ user, params, body }) => {
  const period = await skipPeriod({
    userId: user.id,
    review: body?.review,
    subscriptionId: params.id,
    periodId: params.periodId,
  });

  return { data: period };
});
