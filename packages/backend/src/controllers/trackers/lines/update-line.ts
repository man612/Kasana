import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { serializeTrackerLine } from '@root/serializers';
import { updateTrackerLine } from '@services/trackers/lines/update-line';
import { z } from 'zod';

import { updateTrackerLineBodySchema } from './line-body.schema';

const schema = z.object({
  params: z.object({ id: recordId(), lineId: recordId() }),
  body: updateTrackerLineBodySchema,
});

export default createController(schema, async ({ user, params, body }) => {
  const line = await updateTrackerLine({ userId: user.id, trackerId: params.id, lineId: params.lineId, ...body });

  return { data: serializeTrackerLine(line) };
});
