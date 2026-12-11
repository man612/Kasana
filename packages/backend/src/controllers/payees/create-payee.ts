import { createController } from '@controllers/helpers/controller-factory';
import * as payeesService from '@services/payees';
import { z } from 'zod';

import { serializePayee } from './serializer';
import { createPayeeBodySchema } from './shared-schemas';

const schema = z.object({
  body: createPayeeBodySchema,
});

export default createController(schema, async ({ user, body }) => {
  const payee = await payeesService.createPayee({
    userId: user.id,
    name: body.name,
    defaultCategoryId: body.defaultCategoryId ?? null,
    categorizationMode: body.categorizationMode,
    defaultTagIds: body.defaultTagIds,
    defaultLocation: body.defaultLocation,
    logoDomain: body.logoDomain,
    logoInitials: body.logoInitials,
    logoColor: body.logoColor,
    logoIcon: body.logoIcon,
  });
  return { data: serializePayee(payee), statusCode: 201 };
});
