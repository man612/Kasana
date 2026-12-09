import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { serializeTrackerLine } from '@root/serializers';
import { createTrackerLine } from '@services/trackers/lines/create-line';
import { z } from 'zod';

import { createTrackerLineBodySchema } from './line-body.schema';

const schema = z.object({
  params: z.object({ id: recordId() }),
  body: createTrackerLineBodySchema,
});

export default createController(schema, async ({ user, params, body }) => {
  const line = await createTrackerLine({ userId: user.id, trackerId: params.id, ...body });

  return { data: serializeTrackerLine(line) };
});
