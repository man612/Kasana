import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import * as payeesService from '@services/payees';
import { z } from 'zod';

import { serializePayee } from './serializer';

const schema = z.object({
  params: z.object({
    id: recordId(),
  }),
  body: z.object({
    targetPayeeId: recordId(),
    reviewed: z
      .array(
        z.strictObject({
          id: recordId(),
          name: z.string().min(1),
          aliases: z.array(recordId()),
          tags: z.array(recordId()),
          category: recordId().nullable(),
          mode: z.string(),
        }),
      )
      .length(2)
      .optional(),
  }),
});

export default createController(schema, async ({ user, params, body }) => {
  const target = await payeesService.mergePayees({
    userId: user.id,
    sourceId: params.id,
    targetId: body.targetPayeeId,
    reviewed: body.reviewed,
  });
  return { data: serializePayee(target) };
});
