import { boundedDecimalAmount, dateBound, recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { createInventoryItem, listInventory, readInventoryItem, setInventoryValue } from '@services/inventory';
import { z } from 'zod';

const item = z.object({ itemId: recordId() });
const pagination = z.object({ offset: z.coerce.number().int().min(0).max(2_147_483_627).default(0) });

export const inventoryList = createController(z.object({ query: pagination }), async ({ user, query, res }) => {
  res.set('Cache-Control', 'private, no-store');
  return { data: await listInventory(user.id, query.offset) };
});

export const inventoryDetail = createController(
  z.object({ params: item, query: pagination }),
  async ({ user, params, query, res }) => {
    res.set('Cache-Control', 'private, no-store');
    return { data: await readInventoryItem(user.id, params.itemId, query.offset) };
  },
);

export const inventoryCreate = createController(
  z.object({
    body: z.strictObject({
      id: recordId(),
      name: z.string().trim().min(1).max(100),
      purchaseDate: dateBound(),
      purchasePrice: boundedDecimalAmount(),
    }),
  }),
  async ({ user, body }) => ({ data: await createInventoryItem(user.id, body) }),
);

export const inventoryValue = createController(
  z.object({
    params: item,
    body: z.strictObject({
      command: recordId(),
      revision: recordId(),
      before: boundedDecimalAmount(),
      value: boundedDecimalAmount(),
    }),
  }),
  async ({ user, params, body }) => ({ data: await setInventoryValue(user.id, params.itemId, body) }),
);
