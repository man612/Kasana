import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { trackerPeriodReviewSchema, updateReviewedTrackerPeriod } from '@services/trackers/review-period';
import { z } from 'zod';

export default createController(
  z.object({ params: z.object({ id: recordId() }), body: trackerPeriodReviewSchema }),
  async ({ user, params, body }) => ({ data: await updateReviewedTrackerPeriod(user.id, params.id, body) }),
);
