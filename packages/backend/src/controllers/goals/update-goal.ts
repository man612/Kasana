import { GOAL_STATUSES } from '@bt/shared/types';
import { boundedDecimalAmount, recordId } from '@common/lib/zod/custom-types';
import { refineLogoFields } from '@controllers/common/logo-fields.schema';
import { createController } from '@controllers/helpers/controller-factory';
import { updateGoal } from '@services/goals/update-goal';
import { z } from 'zod';

import { goalFieldsShape } from './goal-fields.schema';

const reviewedShares = z.array(
  z.strictObject({
    accountId: recordId(),
    sharePercent: boundedDecimalAmount({ positive: true }).max(100),
  }),
);

const schema = z.object({
  params: z.object({ goalId: recordId() }),
  body: z
    .strictObject({
      ...goalFieldsShape,
      status: z.enum(GOAL_STATUSES),
      shareReview: z.strictObject({ updatedAt: z.string().datetime(), before: reviewedShares }),
    })
    .partial()
    .superRefine((data, ctx) => {
      refineLogoFields({ data, ctx });
      if (
        data.shareReview &&
        (Object.keys(data).length !== 2 ||
          !data.accounts ||
          !reviewedShares.safeParse(data.accounts).success ||
          new Set(data.shareReview.before.map((share) => share.accountId)).size !== data.shareReview.before.length)
      ) {
        ctx.addIssue({ code: 'custom', path: ['shareReview'], message: 'Periksa pembagian rekening.' });
      }
    }),
});

export default createController(schema, async ({ user, params, body }) => {
  const data = await updateGoal({ userId: user.id, goalId: params.goalId, ...body });

  return { data };
});
