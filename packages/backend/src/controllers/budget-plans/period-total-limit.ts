import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { readPeriodTotal, totalLimitReviewSchema, writePeriodTotal } from '@services/budget-plans/period-total-limit';
import { z } from 'zod';

const periodParams = z.object({ planId: recordId(), periodId: recordId() });
export const getPeriodTotalLimit = createController(
  z.object({ params: periodParams }),
  async ({ user, params, res }) => {
    res.set('Cache-Control', 'private, no-store');
    return { data: await readPeriodTotal({ ...params, userId: user.id }) };
  },
);

export const setPeriodTotalLimit = createController(
  z.object({ params: periodParams, body: totalLimitReviewSchema }),
  async ({ user, params, body }) => ({ data: await writePeriodTotal({ ...params, userId: user.id }, body) }),
);
