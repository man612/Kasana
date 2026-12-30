import { recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { listPositions, recordPosition } from '@services/investments/manual-positions';
import { z } from 'zod';

const params = z.object({ portfolioId: recordId() });
const money = z.number().int().min(0).max(999_999_999_999);
const body = z.strictObject({
  version: z.uuid(),
  previous: z.uuid().nullable(),
  symbol: z
    .string()
    .trim()
    .toUpperCase()
    .regex(/^[A-Z0-9][A-Z0-9.-]{0,19}$/),
  name: z.string().trim().min(1).max(80),
  units: z.number().int().positive().max(999_999_999_999_999),
  cost: money,
  price: money,
});
export const getPositions = createController(z.object({ params }), async ({ user, params }) => ({
  data: await listPositions({ userId: user.id, portfolioId: params.portfolioId }),
}));
export const postPosition = createController(z.object({ params, body }), async ({ user, params, body }) => ({
  data: await recordPosition({ userId: user.id, portfolioId: params.portfolioId }, body),
}));
