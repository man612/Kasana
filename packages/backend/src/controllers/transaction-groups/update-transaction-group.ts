import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { serializeTransactionGroup } from '@root/serializers/transaction-groups.serializer';
import * as transactionGroupsService from '@services/transaction-groups';
import { z } from 'zod';

import { updateTransactionGroupBodySchema } from './body-schemas';

const schema = z.object({
  params: z.object({
    id: recordId(),
  }),
  body: updateTransactionGroupBodySchema,
});

export default createController(schema, async ({ user, params, body }) => {
  const result = await transactionGroupsService.updateTransactionGroup({
    id: params.id,
    userId: user.id,
    name: body.name,
    icon: body.icon,
    iconColor: body.iconColor,
    note: body.note,
  });

  return { data: serializeTransactionGroup(result) };
});
