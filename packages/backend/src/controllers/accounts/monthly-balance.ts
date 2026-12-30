import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { monthlyBalance } from '@services/accounts/monthly-balance';
import { z } from 'zod';

const schema = z.object({
  params: z.object({ id: recordId() }),
  query: z.object({
    month: z.string().regex(/^20\d\d-(0[1-9]|1[0-2])$/),
    zone: z.enum(['WIB', 'WITA', 'WIT']),
  }),
});

export default createController(schema, async ({ user, params, query }) => ({
  data: await monthlyBalance({ userId: user.id, accountId: params.id, ...query }),
}));
