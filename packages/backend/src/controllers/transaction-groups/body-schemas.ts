import { uniqueRecordIds } from '@common/lib/zod/custom-types';
import { t } from '@i18n/index';
import { z } from 'zod';

const metadataShape = {
  name: z
    .string()
    .trim()
    .min(1, { error: () => t({ key: 'transactionGroups.nameRequired' }) })
    .max(100, { error: () => t({ key: 'transactionGroups.nameTooLong' }) }),
  note: z
    .string()
    .max(500, { error: () => t({ key: 'transactionGroups.noteTooLong' }) })
    .nullish(),
  icon: z
    .string()
    .max(100)
    .regex(/^[a-z0-9]+(?:-[a-z0-9]+)*-filled$/, { error: () => t({ key: 'transactionGroups.invalidIcon' }) })
    .nullish(),
  iconColor: z
    .string()
    .regex(/^#[0-9a-f]{6}$/i)
    .toLowerCase()
    .nullish(),
};

export const createTransactionGroupBodySchema = z.object({
  ...metadataShape,
  transactionIds: uniqueRecordIds({ min: 2, max: 50 }),
});

export const updateTransactionGroupBodySchema = z.object({
  ...metadataShape,
  name: metadataShape.name.optional(),
});
