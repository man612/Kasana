import type { RecordId } from '@bt/shared/types';

import { findLine, findPlan } from './find-plan';
import { ensureCurrentPeriods } from './periods/ensure-periods';

/** Inside the caller's write transaction, lock the owned plan before materializing periods or loading its line. */
export const loadLinePeriodContext = async ({
  userId,
  planId,
  lineId,
}: {
  userId: number;
  planId: RecordId;
  lineId: RecordId;
}) => {
  const plan = await findPlan({ planId, userId, lock: true });
  const { periods, currentStart } = await ensureCurrentPeriods({ plan });
  const line = await findLine({ planId: plan.id, lineId });

  return { plan, periods, currentStart, line };
};
