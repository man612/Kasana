import { decimalMoney, recordArrayIds, recordId } from '@common/lib/zod/custom-types';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';
import { z } from 'zod';

import { createTrackerLineBodySchema, updateTrackerLineBodySchema } from './line-body.schema';

const trackerId = '00000000-0000-4000-8000-000000000001';
const lineId = '00000000-0000-4000-8000-000000000002';
const categoryId = '00000000-0000-4000-8000-000000000003';

// Frozen characterization of the two original controller body declarations.
const originalFields = {
  name: z.string().trim().min(1, 'Name is required').max(200, 'Name must not exceed 200 characters'),
  limitAmount: decimalMoney()
    .refine((m) => m.isPositive(), { message: 'Limit amount must be positive' })
    .nullable()
    .optional(),
  categoryIds: recordArrayIds().min(1, 'At least one category is required'),
  position: z.number().int().min(0).optional(),
};
const originalCreate = z.object({ params: z.object({ id: recordId() }), body: z.object(originalFields) });
const originalUpdate = z.object({
  params: z.object({ id: recordId(), lineId: recordId() }),
  body: z.object({
    name: originalFields.name.optional(),
    limitAmount: originalFields.limitAmount,
    categoryIds: originalFields.categoryIds.optional(),
    position: originalFields.position,
  }),
});
const candidateCreate = z.object({ params: z.object({ id: recordId() }), body: createTrackerLineBodySchema });
const candidateUpdate = z.object({
  params: z.object({ id: recordId(), lineId: recordId() }),
  body: updateTrackerLineBodySchema,
});

describe('tracker line REST body ownership', () => {
  it('preserves create required fields, sparse update, and field order', () => {
    const fields = ['name', 'limitAmount', 'categoryIds', 'position'];
    expect(Object.keys(createTrackerLineBodySchema.shape)).toEqual(fields);
    expect(Object.keys(updateTrackerLineBodySchema.shape)).toEqual(fields);
    expect(createTrackerLineBodySchema.safeParse({}).success).toBe(false);
    expect(createTrackerLineBodySchema.safeParse({ name: 'Food' }).success).toBe(false);
    expect(createTrackerLineBodySchema.safeParse({ categoryIds: [categoryId] }).success).toBe(false);
    expect(updateTrackerLineBodySchema.parse({})).toEqual({});
    expect(updateTrackerLineBodySchema.parse({ position: 0 })).toEqual({ position: 0 });
    expect(updateTrackerLineBodySchema.parse({ limitAmount: null })).toEqual({ limitAmount: null });
    expect(updateTrackerLineBodySchema.parse({ limitAmount: undefined })).toStrictEqual({ limitAmount: undefined });
    expect(createTrackerLineBodySchema.parse({ name: 'Food', categoryIds: [categoryId] })).toEqual({
      name: 'Food',
      categoryIds: [categoryId],
    });
  });

  it('trims before min/max, rejects blank and overlong names, and strips unknown fields', () => {
    for (const schema of [createTrackerLineBodySchema, updateTrackerLineBodySchema]) {
      const parsed = schema.parse({ name: ` ${'x'.repeat(200)} `, categoryIds: [categoryId], userId: 99 });
      expect(parsed).toEqual({ name: 'x'.repeat(200), categoryIds: [categoryId] });
      for (const [name, message] of [
        ['   ', 'Name is required'],
        ['x'.repeat(201), 'Name must not exceed 200 characters'],
      ]) {
        const result = schema.safeParse({ name, categoryIds: [categoryId] });
        expect(result.success).toBe(false);
        if (!result.success) expect(result.error.issues[0]).toMatchObject({ path: ['name'], message });
      }
    }
  });

  it('keeps exact Money conversion and rejects nonpositive/non-numeric values', () => {
    for (const schema of [createTrackerLineBodySchema, updateTrackerLineBodySchema]) {
      const body = { name: 'Food', categoryIds: [categoryId] };
      const limit = schema.parse({ ...body, limitAmount: 12.345 }).limitAmount;
      expect(limit).toBeInstanceOf(Money);
      expect(limit?.toDecimalString(3)).toBe('12.345');
      expect(limit?.toCents()).toBe(1235);
      expect(schema.parse({ ...body, limitAmount: 0.001 }).limitAmount?.toCents()).toBe(0);
      expect(schema.parse({ ...body, limitAmount: null }).limitAmount).toBeNull();
      for (const limitAmount of [0, -1, '12.34', NaN, Infinity, -Infinity]) {
        expect(schema.safeParse({ ...body, limitAmount }).success).toBe(false);
      }
    }
  });

  it('preserves category validation and position zero without imposing uniqueness', () => {
    for (const schema of [createTrackerLineBodySchema, updateTrackerLineBodySchema]) {
      const body = { name: 'Food', categoryIds: [categoryId, categoryId], position: 0 };
      expect(schema.parse(body)).toEqual(body);
      for (const categoryIds of [[], ['bad-id'], null]) {
        expect(schema.safeParse({ ...body, categoryIds }).success).toBe(false);
      }
      for (const position of [-1, 1.5, '0', null]) {
        expect(schema.safeParse({ ...body, position }).success).toBe(false);
      }
    }
  });

  it('matches the original envelope parse result and exact issues on valid and invalid inputs', () => {
    const bodies: unknown[] = [
      {},
      undefined,
      null,
      { name: 'Food' },
      { categoryIds: [categoryId] },
      { name: ' Food ', categoryIds: [categoryId], limitAmount: 12.345, position: 0, unknown: true },
      { name: 'Food', categoryIds: [categoryId, categoryId], limitAmount: null },
      { name: '   ', categoryIds: [], limitAmount: 0, position: -1 },
      { name: null, categoryIds: ['bad'], limitAmount: '1', position: 1.5 },
      { name: undefined, categoryIds: undefined, limitAmount: undefined, position: undefined },
    ];
    for (const [original, candidate, validParams] of [
      [originalCreate, candidateCreate, { id: trackerId }],
      [originalUpdate, candidateUpdate, { id: trackerId, lineId }],
    ] as const) {
      for (const params of [validParams, {}, { id: 'bad', lineId: 'bad' }]) {
        for (const body of bodies) {
          const expected = original.safeParse({ params, body });
          const actual = candidate.safeParse({ params, body });
          expect(actual.success).toBe(expected.success);
          if (actual.success && expected.success) expect(actual.data).toStrictEqual(expected.data);
          if (!actual.success && !expected.success) expect(actual.error.issues).toEqual(expected.error.issues);
        }
      }
    }
  });
});
