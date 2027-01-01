import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { limitsSchema, reviewLimits } from '@services/budget-plans/review-limits';
import { z } from 'zod';

const schema = z.object({ params: z.object({ planId: recordId(), periodId: recordId() }), body: limitsSchema });
export default createController(schema, async ({ user, params, body }) => ({
  data: await reviewLimits({ ...params, userId: user.id, review: body }),
}));
