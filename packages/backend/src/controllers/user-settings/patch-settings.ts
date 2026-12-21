import { createController } from '@controllers/helpers/controller-factory';
import { ZodSettingsPatchSchema } from '@models/user-settings.model';
import * as userSettingsService from '@services/user-settings/patch-settings';
import { z } from 'zod';

const schema = z.object({
  body: ZodSettingsPatchSchema.extend({
    mobileReview: z
      .strictObject({
        widgets: ZodSettingsPatchSchema.shape.dashboard.unwrap().shape.mobileWidgets,
        categoryOrder: ZodSettingsPatchSchema.shape.categoryOrder,
      })
      .optional(),
  }),
});

export default createController(schema, async ({ user, body }) => {
  const { id: userId } = user;

  const { mobileReview, ...patch } = body;
  const data = await userSettingsService.patchUserSettings({
    userId,
    patch,
    mobileReview,
  });

  return { data };
});
