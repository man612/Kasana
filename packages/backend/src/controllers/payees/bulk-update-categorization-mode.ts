import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import * as payeesService from '@services/payees';
import { z } from 'zod';

import { bulkUpdateCategorizationModeBodySchema } from './shared-schemas';

const schema = z.object({
  body: bulkUpdateCategorizationModeBodySchema.extend({
    reviewed: z
      .array(z.strictObject({ id: recordId(), name: z.string().min(1), mode: z.string() }))
      .min(1)
      .optional(),
  }),
});

/**
 * PATCH /payees/bulk-categorization-mode
 *
 * "Apply to all Payees" quick action — flips every Payee owned by the user to
 * the supplied mode. Returns `updatedCount` so the UI can show a precise
 * confirmation toast.
 */
export default createController(schema, async ({ user, body }) => {
  const result = await payeesService.bulkUpdateCategorizationMode({
    userId: user.id,
    mode: body.mode,
    reviewed: body.reviewed,
  });
  return { data: result };
});
