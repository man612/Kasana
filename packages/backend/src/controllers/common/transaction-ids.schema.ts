import { recordArrayIds } from '@common/lib/zod/custom-types';

/** Add-to-tag/tracker requests share these exact messages and reject repeated IDs. */
export const nonEmptyUniqueTransactionIds = () =>
  recordArrayIds()
    .min(1, { message: 'At least one transaction ID is required' })
    .refine((ids) => new Set(ids).size === ids.length, {
      message: 'Transaction IDs must be unique',
    });
