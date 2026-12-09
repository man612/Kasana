import { createController } from '@controllers/helpers/controller-factory';
import { serializeTransactionGroup } from '@root/serializers/transaction-groups.serializer';
import * as transactionGroupsService from '@services/transaction-groups';
import { z } from 'zod';

import { createTransactionGroupBodySchema } from './body-schemas';

const schema = z.object({
  body: createTransactionGroupBodySchema,
});

export default createController(schema, async ({ user, body }) => {
  const result = await transactionGroupsService.createTransactionGroup({
    userId: user.id,
    name: body.name,
    icon: body.icon,
    iconColor: body.iconColor,
    note: body.note ?? null,
    transactionIds: body.transactionIds,
  });

  return { data: serializeTransactionGroup(result) };
});
