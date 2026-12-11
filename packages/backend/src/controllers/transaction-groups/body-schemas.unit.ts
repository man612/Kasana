import { describe, expect, it, jest } from '@jest/globals';

import { createTransactionGroupBodySchema, updateTransactionGroupBodySchema } from './body-schemas';

jest.mock('@i18n/index', () => ({ t: ({ key }: { key: string }) => key }));

const ids = Array.from({ length: 51 }, (_, index) => `00000000-0000-4000-8000-${String(index + 1).padStart(12, '0')}`);
const transactionIds = ids.slice(0, 2);

describe('transaction group HTTP body schemas', () => {
  it('normalizes matching metadata without trimming notes or altering explicit nulls', () => {
    const input = { name: '  Trip  ', note: '  note  ', icon: 'cart-20-filled', iconColor: '#FD9312' };
    const expected = { name: 'Trip', note: '  note  ', icon: 'cart-20-filled', iconColor: '#fd9312' };
    expect(createTransactionGroupBodySchema.parse({ ...input, transactionIds })).toEqual({
      ...expected,
      transactionIds,
    });
    expect(updateTransactionGroupBodySchema.parse(input)).toEqual(expected);
    const cleared = { note: null, icon: null, iconColor: null };
    expect(updateTransactionGroupBodySchema.parse(cleared)).toEqual(cleared);
    expect(createTransactionGroupBodySchema.parse({ name: 'Trip', transactionIds, ...cleared })).toEqual({
      name: 'Trip',
      transactionIds,
      ...cleared,
    });
  });

  it('keeps create required fields and update omissions distinct', () => {
    expect(createTransactionGroupBodySchema.safeParse({ transactionIds }).success).toBe(false);
    expect(createTransactionGroupBodySchema.safeParse({ name: 'Trip' }).success).toBe(false);
    expect(updateTransactionGroupBodySchema.parse({})).toEqual({});
    expect(updateTransactionGroupBodySchema.parse({ transactionIds, unknown: true })).toEqual({});
    expect(updateTransactionGroupBodySchema.safeParse({ name: null }).success).toBe(false);
  });

  it.each([
    { name: '   ' },
    { name: 'x'.repeat(101) },
    { note: 'x'.repeat(501) },
    { icon: 'cart' },
    { icon: 'a'.repeat(100) + '-filled' },
    { iconColor: '#123' },
  ])('rejects invalid metadata in both operations: %j', (metadata) => {
    expect(createTransactionGroupBodySchema.safeParse({ name: 'Trip', transactionIds, ...metadata }).success).toBe(
      false,
    );
    expect(updateTransactionGroupBodySchema.safeParse(metadata).success).toBe(false);
  });

  it('retains create membership limits and UUID uniqueness', () => {
    const input = { name: 'x'.repeat(100), note: 'x'.repeat(500), icon: 'a'.repeat(93) + '-filled' };
    expect(createTransactionGroupBodySchema.safeParse({ ...input, transactionIds: ids.slice(0, 50) }).success).toBe(
      true,
    );
    expect(updateTransactionGroupBodySchema.safeParse(input).success).toBe(true);
    for (const invalid of [[], ids.slice(0, 1), ids, [ids[0], ids[0]], ['invalid', ids[1]]]) {
      expect(createTransactionGroupBodySchema.safeParse({ name: 'Trip', transactionIds: invalid }).success).toBe(false);
    }
  });
});
