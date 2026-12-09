import { decimalMoney, recordArrayIds } from '@common/lib/zod/custom-types';
import { z } from 'zod';

// REST bodies transform decimal limits into Money. MCP keeps its own raw input shape.
const lineBodyFields = {
  name: z.string().trim().min(1, 'Name is required').max(200, 'Name must not exceed 200 characters'),
  limitAmount: decimalMoney()
    .refine((m) => m.isPositive(), { message: 'Limit amount must be positive' })
    .nullable()
    .optional(),
  categoryIds: recordArrayIds().min(1, 'At least one category is required'),
  position: z.number().int().min(0).optional(),
};

export const createTrackerLineBodySchema = z.object(lineBodyFields);

export const updateTrackerLineBodySchema = z.object({
  name: lineBodyFields.name.optional(),
  limitAmount: lineBodyFields.limitAmount,
  categoryIds: lineBodyFields.categoryIds.optional(),
  position: lineBodyFields.position,
});
