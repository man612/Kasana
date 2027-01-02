import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { getGoal as getGoalService, listGoals as listGoalsService } from '@services/goals/get-goals';
import { listGoalShareChanges } from '@services/goals/list-goal-share-changes';
import { z } from 'zod';

export const listGoals = createController(z.object({}), async ({ user }) => ({
  data: await listGoalsService({ userId: user.id }),
}));

export const getGoal = createController(
  z.object({ params: z.object({ goalId: recordId() }) }),
  async ({ user, params }) => ({ data: await getGoalService({ userId: user.id, goalId: params.goalId }) }),
);

export const getGoalShareChanges = createController(
  z.object({
    params: z.object({ goalId: recordId() }),
    query: z.object({
      cursor: z
        .string()
        .regex(/^[1-9]\d{0,18}$/)
        .refine((value) => value.length < 19 || value <= '9223372036854775807')
        .optional(),
    }),
  }),
  async ({ user, params, query, res }) => {
    res.set('Cache-Control', 'private, no-store');
    return { data: await listGoalShareChanges(user.id, params.goalId, query.cursor) };
  },
);
