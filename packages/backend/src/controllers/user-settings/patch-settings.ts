import { createController } from '@controllers/helpers/controller-factory';
import { ZodSettingsPatchSchema } from '@models/user-settings.model';
import * as userSettingsService from '@services/user-settings/patch-settings';
import { z } from 'zod';

const schema = z.object({
  body: ZodSettingsPatchSchema,
});

export default createController(schema, async ({ user, body }) => {
  const { id: userId } = user;

  const data = await userSettingsService.patchUserSettings({
    userId,
    patch: body,
  });

  return { data };
});

const zone = z.enum(['WIB', 'WITA', 'WIT']);

// Keep the original Expo PATCH contract intact. Return only the field the
// caller reviewed, never other settings or connection metadata.
export const changeBookZone = createController(
  z.object({
    body: z.strictObject({ before: zone, after: zone }).refine(({ before, after }) => before !== after),
  }),
  async ({ user, body }) => {
    const updated = await userSettingsService.patchUserSettings({
      userId: user.id,
      expectedZone: body.before,
      patch: { timezone: body.after },
    });
    return { data: { timezone: updated.timezone } };
  },
);
