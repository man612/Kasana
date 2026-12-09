import { CATEGORIZATION_MODE } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';

import {
  addIgnoredNameBodySchema,
  createPayeeAliasBodySchema,
  createPayeeBodySchema,
  updatePayeeBodySchema,
} from './shared-schemas';

const id = '00000000-0000-4000-8000-000000000001';

const metadata = {
  defaultCategoryId: id,
  categorizationMode: CATEGORIZATION_MODE.hint,
  defaultTagIds: [id, id],
  defaultLocation: { latitude: -7.8, longitude: 110.4 },
  logoInitials: 'AB',
  logoColor: '#123456',
};

describe('payee create and update metadata contracts', () => {
  it('parses the same metadata, including duplicate tag IDs and explicit empty arrays', () => {
    expect(createPayeeBodySchema.parse({ name: '  Synthetic  ', ...metadata })).toEqual({
      name: 'Synthetic',
      ...metadata,
    });
    expect(updatePayeeBodySchema.parse(metadata)).toEqual(metadata);
    const cleared = { defaultCategoryId: null, defaultTagIds: [], defaultLocation: null, logoInitials: null };
    expect(createPayeeBodySchema.parse({ name: 'Synthetic', ...cleared })).toEqual({ name: 'Synthetic', ...cleared });
    expect(updatePayeeBodySchema.parse(cleared)).toEqual(cleared);
  });

  it('preserves required create name, original create messages, and sparse updates', () => {
    expect(createPayeeBodySchema.safeParse({}).success).toBe(false);
    expect(createPayeeBodySchema.safeParse({ name: '  ' }).error?.issues[0]?.message).toBe('Name is required');
    expect(createPayeeBodySchema.safeParse({ name: 'x'.repeat(201) }).error?.issues[0]?.message).toBe(
      'Name must not exceed 200 characters',
    );
    expect(createPayeeBodySchema.parse({ name: 'Synthetic', unknown: true })).toEqual({ name: 'Synthetic' });
    expect(updatePayeeBodySchema.parse({ unknown: true })).toEqual({});
    expect(updatePayeeBodySchema.safeParse({ name: null }).success).toBe(false);
  });

  it.each([
    { defaultCategoryId: 'invalid' },
    { categorizationMode: 'invalid' },
    { defaultTagIds: ['invalid'] },
    { defaultLocation: { latitude: 91, longitude: 0 } },
    { logoInitials: 'AB', logoIcon: 'food-24-regular' },
  ])('rejects invalid metadata in both bodies (%j)', (input) => {
    expect(createPayeeBodySchema.safeParse({ name: 'Synthetic', ...input }).success).toBe(false);
    expect(updatePayeeBodySchema.safeParse(input).success).toBe(false);
  });

  it('retains raw-name limits and the ignore-only force field', () => {
    const rawName = 'x'.repeat(500);
    expect(addIgnoredNameBodySchema.parse({ rawName: ` ${rawName} `, force: true })).toEqual({ rawName, force: true });
    expect(createPayeeAliasBodySchema.parse({ rawName: ` ${rawName} `, force: true })).toEqual({ rawName });
    for (const invalid of [' ', 'x'.repeat(501)]) {
      expect(addIgnoredNameBodySchema.safeParse({ rawName: invalid }).success).toBe(false);
      expect(createPayeeAliasBodySchema.safeParse({ rawName: invalid }).success).toBe(false);
    }
    expect(addIgnoredNameBodySchema.safeParse({ rawName, force: 'true' }).success).toBe(false);
  });
});
