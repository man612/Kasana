import { SUBSCRIPTION_FREQUENCIES, SUBSCRIPTION_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';

import { createSubscriptionBodySchema, updateSubscriptionBodySchema } from './shared-schemas';

const CREATE_FIELDS = {
  name: 'Synthetic installment',
  frequency: SUBSCRIPTION_FREQUENCIES.monthly,
  startDate: '2026-01-01',
};

describe.each([
  { mode: 'create', schema: createSubscriptionBodySchema, base: CREATE_FIELDS },
  { mode: 'update', schema: updateSubscriptionBodySchema, base: {} },
])('$mode subscription installment validation', ({ schema, base }) => {
  it.each([{ fields: {} }, { fields: { maxOccurrences: null, dueDate: null } }])(
    'requires both scheduling fields for an explicit installment (%j)',
    ({ fields }) => {
      const result = schema.safeParse({ ...base, ...fields, type: SUBSCRIPTION_TYPES.installment });
      expect(result.error?.issues).toEqual([
        {
          code: 'custom',
          path: ['maxOccurrences'],
          message: 'Installments require maxOccurrences (the number of payments).',
        },
        {
          code: 'custom',
          path: ['dueDate'],
          message: 'Installments require a payment schedule date (dueDate).',
        },
      ]);
    },
  );

  it('accepts an installment with a schedule and no fixed amount', () => {
    const result = schema.parse({
      ...base,
      type: SUBSCRIPTION_TYPES.installment,
      maxOccurrences: 3,
      dueDate: '2026-02-01',
    });
    expect(result).toMatchObject({ type: SUBSCRIPTION_TYPES.installment, maxOccurrences: 3, dueDate: '2026-02-01' });
    expect(result).not.toHaveProperty('expectedAmount');
  });
});

it('preserves required create fields and sparse updates', () => {
  expect(createSubscriptionBodySchema.safeParse({ notes: 'Note' }).success).toBe(false);
  expect(updateSubscriptionBodySchema.parse({ notes: 'Note' })).toStrictEqual({ notes: 'Note' });
});

it('validates paired amount and currency while preserving fields omitted in a patch', () => {
  const creation = createSubscriptionBodySchema.safeParse({ ...CREATE_FIELDS, expectedAmount: 0 });
  expect(creation.error?.issues.map(({ path }) => path)).toEqual([['expectedCurrencyCode']]);
  const partial = updateSubscriptionBodySchema.parse({ expectedAmount: 0 });
  expect(partial).toStrictEqual({ expectedAmount: 0 });
  const inconsistent = updateSubscriptionBodySchema.safeParse({ expectedAmount: null, expectedCurrencyCode: 'USD' });
  expect(inconsistent.error?.issues.map(({ path }) => path)).toEqual([['expectedAmount']]);
  expect(updateSubscriptionBodySchema.parse({ expectedAmount: null, expectedCurrencyCode: null })).toStrictEqual({
    expectedAmount: null,
    expectedCurrencyCode: null,
  });
});

it('requires booking inputs on create, but passes omitted patch inputs through to the stored-row check', () => {
  const matchingRules = { rules: [{ field: 'note', operator: 'contains_any', value: ['synthetic'] }] };
  const creation = createSubscriptionBodySchema.safeParse({
    ...CREATE_FIELDS,
    type: SUBSCRIPTION_TYPES.installment,
    dueDate: '2026-02-01',
    maxOccurrences: 3,
    autoRecord: true,
    matchingRules,
  });
  expect(creation.error?.issues.map(({ path }) => path)).toEqual([
    ['accountId'],
    ['expectedAmount'],
    ['matchingRules'],
  ]);
  expect(updateSubscriptionBodySchema.parse({ autoRecord: true })).toStrictEqual({ autoRecord: true });
  const explicitClear = updateSubscriptionBodySchema.safeParse({
    autoRecord: true,
    accountId: null,
    expectedAmount: null,
    matchingRules,
  });
  expect(explicitClear.error?.issues.map(({ path }) => path)).toEqual([
    ['accountId'],
    ['expectedAmount'],
    ['matchingRules'],
  ]);
});
