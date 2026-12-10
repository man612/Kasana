import '@controllers/transactions.controller/refunds/get-refund-recommendations';

import { TRANSACTION_TYPES } from '@bt/shared/types';
import { booleanQuery, dateBound, recordId } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import { isRefundPivotPaired, refundPivotPairIssue } from '@controllers/transactions.controller/transaction-filters';
import { describe, expect, it, jest } from '@jest/globals';
import { z } from 'zod';

import { recommendationQuerySchema } from './recommendation-schemas';

jest.mock('@controllers/helpers/controller-factory', () => ({ createController: jest.fn() }));
jest.mock('@root/serializers', () => ({ serializeTransactions: jest.fn() }));
jest.mock('@services/tx-refunds/get-refund-recommendations.service', () => ({ getRefundRecommendations: jest.fn() }));

const legacyFields = {
  transactionId: recordId().optional(),
  transactionType: z.enum(Object.values(TRANSACTION_TYPES) as [string, ...string[]]).optional(),
  originAmount: z.preprocess((val) => (val ? Number(val) : undefined), z.number().positive().optional()),
  accountId: recordId().optional(),
};
const legacyHasInput = (data: z.infer<z.ZodObject<typeof legacyFields>>) =>
  data.transactionId !== undefined ||
  (data.transactionType !== undefined && data.originAmount !== undefined && data.accountId !== undefined);
const legacyIssue = { message: 'Either transactionId OR (transactionType, originAmount, accountId) must be provided' };
const legacyQuery = z.object(legacyFields).refine(legacyHasInput, legacyIssue);
const legacyRefund = z.object({
  query: z
    .object({
      ...legacyFields,
      includeRefundedAmount: booleanQuery().optional(),
      refundRole: z.enum(['refund', 'original']).optional(),
      refundPivotFrom: dateBound({ precision: 'datetime' }).optional(),
      refundPivotTo: dateBound({ precision: 'datetime' }).optional(),
    })
    .refine(legacyHasInput, legacyIssue)
    .refine(isRefundPivotPaired, refundPivotPairIssue),
});

const id = '123e4567-e89b-42d3-a456-426614174000';
const form = { transactionType: TRANSACTION_TYPES.expense, originAmount: '12.34', accountId: id };
const pivot = '2024-01-02T00:00:00.000Z';
const cases = [
  {},
  { transactionId: id },
  { transactionId: 'invalid' },
  form,
  { ...form, transactionId: id },
  { ...form, originAmount: 0 },
  { ...form, originAmount: '0' },
  { ...form, originAmount: false },
  { ...form, originAmount: null },
  { ...form, originAmount: '' },
  { ...form, originAmount: 'bad' },
  { ...form, originAmount: '-1' },
  { ...form, transactionType: 'invalid', accountId: 'invalid' },
  { refundPivotFrom: pivot },
  { ...form, refundPivotFrom: pivot },
  { ...form, refundPivotTo: pivot },
  { ...form, refundPivotFrom: pivot, refundPivotTo: '2024-01-01T00:00:00.000Z', refundRole: 'original' },
  { ...form, includeRefundedAmount: '0', refundRole: 'refund' },
  { ...form, includeRefundedAmount: 'invalid', refundRole: 'invalid', refundPivotFrom: 'bad' },
];

const outcome = (result: z.ZodSafeParseResult<unknown>) =>
  result.success ? { data: result.data } : { issues: result.error.issues };

describe('recommendation validation parity', () => {
  it('keeps transfer preprocessing, output and ordered issues', () => {
    for (const input of cases) {
      expect(outcome(recommendationQuerySchema.safeParse(input))).toEqual(outcome(legacyQuery.safeParse(input)));
    }
  });

  it('keeps refund controller schema output and ordered issues, including nested pivot paths', () => {
    const actual = jest.mocked(createController).mock.calls[0]![0];
    for (const query of cases) {
      expect(outcome(actual.safeParse({ query }))).toEqual(outcome(legacyRefund.safeParse({ query })));
    }
  });
});
