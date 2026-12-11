import { recordId } from '@common/lib/zod/custom-types';
import { describe, expect, it } from '@jest/globals';
import { z } from 'zod';

import { nonEmptyUniqueTransactionIds } from './transaction-ids.schema';

const first = '00000000-0000-4000-8000-000000000001';
const second = '00000000-0000-4000-8000-000000000002';

// The original add-to-tag/tracker boundary, retained as a test oracle only.
const original = z
  .array(recordId())
  .min(1, { message: 'At least one transaction ID is required' })
  .refine((ids) => new Set(ids).size === ids.length, { message: 'Transaction IDs must be unique' });

const inputs: unknown[] = [
  undefined,
  null,
  '',
  {},
  [],
  [first],
  [second, first],
  [first, first],
  [first, second, first],
  ['not-a-uuid'],
  [first, null],
  [123],
];

describe('nonEmptyUniqueTransactionIds', () => {
  it.each(inputs.map((input) => ({ input })))('preserves the original parse result for $input', ({ input }) => {
    const before = original.safeParse(input);
    const after = nonEmptyUniqueTransactionIds().safeParse(input);
    expect(after.success).toBe(before.success);
    if (after.success && before.success) expect(after.data).toEqual(before.data);
    if (!after.success && !before.success) expect(after.error.issues).toEqual(before.error.issues);
  });

  it('does not reorder or deduplicate accepted IDs', () => {
    expect(nonEmptyUniqueTransactionIds().parse([second, first])).toEqual([second, first]);
  });

  it('preserves the controller error paths and messages', () => {
    const body = z.object({ transactionIds: nonEmptyUniqueTransactionIds() });
    const empty = body.safeParse({ transactionIds: [] });
    const duplicate = body.safeParse({ transactionIds: [first, first] });
    expect(empty.success).toBe(false);
    expect(duplicate.success).toBe(false);
    if (!empty.success) {
      expect(empty.error.issues).toEqual([
        expect.objectContaining({ path: ['transactionIds'], message: 'At least one transaction ID is required' }),
      ]);
    }
    if (!duplicate.success) {
      expect(duplicate.error.issues).toEqual([
        expect.objectContaining({ path: ['transactionIds'], message: 'Transaction IDs must be unique' }),
      ]);
    }
  });
});
