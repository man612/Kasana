import { TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';

import { createTransactionBodySchema, updateTransactionBodySchema } from './schemas';

const accountId = '00000000-0000-4000-8000-000000000001';
const destinationAccountId = '00000000-0000-4000-8000-000000000002';
const destinationTransactionId = '00000000-0000-4000-8000-000000000003';
const base = { accountId, amount: 12.5, transactionType: TRANSACTION_TYPES.expense };
const destinationPath = ['destinationAccountId', 'destinationAmount', 'destinationTransactionId'];

const loanMessage = `"${TRANSACTION_TRANSFER_NATURE.transfer_to_loan}" cannot be combined with "destinationTransactionId" - loan payments are created via "destinationAccountId" only`;
const linkedMessage = `When "destinationTransactionId" is provided for a two-leg transfer (${TRANSACTION_TRANSFER_NATURE.common_transfer} / ${TRANSACTION_TRANSFER_NATURE.transfer_to_loan}), other fields should not be present`;
const newMessage = `For two-leg transfers (${TRANSACTION_TRANSFER_NATURE.common_transfer} / ${TRANSACTION_TRANSFER_NATURE.transfer_to_loan}) without "destinationTransactionId" - "destinationAccountId" and "destinationAmount" must be provided`;

describe.each([
  { mode: 'create', schema: createTransactionBodySchema, seed: base },
  { mode: 'update', schema: updateTransactionBodySchema, seed: {} },
])('$mode transaction destination rules', ({ schema, seed }) => {
  it('accepts existing regular destinations and new regular or loan destinations', () => {
    expect(
      schema.safeParse({
        ...seed,
        transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
        destinationTransactionId,
      }).success,
    ).toBe(true);
    for (const transferNature of [
      TRANSACTION_TRANSFER_NATURE.common_transfer,
      TRANSACTION_TRANSFER_NATURE.transfer_to_loan,
    ]) {
      expect(schema.safeParse({ ...seed, transferNature, destinationAccountId, destinationAmount: 12.5 }).success).toBe(
        true,
      );
    }
  });

  it('retains both ordered errors for a loan with an existing destination and new-leg fields', () => {
    const result = schema.safeParse({
      ...seed,
      transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan,
      destinationTransactionId,
      destinationAccountId,
      destinationAmount: 12.5,
    });
    expect(result.error?.issues.map(({ message, path }) => ({ message, path }))).toEqual([
      { message: loanMessage, path: ['transferNature', 'destinationTransactionId'] },
      { message: linkedMessage, path: destinationPath },
    ]);
  });

  it('requires both new-leg fields without a linked destination', () => {
    const result = schema.safeParse({
      ...seed,
      transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
      destinationAccountId,
    });
    expect(result.error?.issues.map(({ message, path }) => ({ message, path }))).toEqual([
      { message: newMessage, path: destinationPath },
    ]);
  });
});

it('does not infer a transfer from a sparse update or add create defaults', () => {
  expect(updateTransactionBodySchema.parse({})).toEqual({});
  expect(updateTransactionBodySchema.parse({ destinationAccountId })).toEqual({ destinationAccountId });
});
