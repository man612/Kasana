import { TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';

import type { UpdateTransactionParams } from '../types';
import { type RefundStateSnapshot, touchesRefundState } from './refund-state-change';

const categoryA = generateRandomRecordId();
const categoryB = generateRandomRecordId();
const categoryC = generateRandomRecordId();

const previous = (): RefundStateSnapshot => ({
  amount: Money.fromDecimal('125000.12'),
  currencyCode: 'IDR',
  transactionType: TRANSACTION_TYPES.expense,
  transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
  isPlanned: false,
  splits: [
    { categoryId: categoryA, amount: Money.fromDecimal('40000.01') },
    { categoryId: categoryB, amount: Money.fromDecimal('50000.02') },
  ],
});

const touches = ({
  patch = {},
  prevData = previous(),
  currencyCode = prevData.currencyCode,
}: {
  patch?: Partial<UpdateTransactionParams>;
  prevData?: RefundStateSnapshot;
  currencyCode?: string;
} = {}) =>
  touchesRefundState({
    payload: { id: 'tx-fixture', userId: 7, ...patch },
    prevData,
    baseTransaction: { currencyCode },
  });

describe('touchesRefundState', () => {
  it('does not revalidate legacy links for omitted or unrelated edits', () => {
    expect(touches()).toBe(false);
    expect(
      touches({
        patch: {
          note: 'edited note',
          time: new Date('2026-12-06T00:00:00.000Z'),
          categoryId: categoryC,
          accountId: 'another-account',
          tagIds: ['tag-1'],
          originalAmount: Money.fromDecimal('10'),
          originalCurrencyCode: 'USD',
        },
      }),
    ).toBe(false);
  });

  it('preserves explicit refund link requests, even empty and null payloads', () => {
    expect(touches({ patch: { refundedByTxIds: null } })).toBe(true);
    expect(touches({ patch: { refundedByTxIds: [] } })).toBe(true);
    expect(touches({ patch: { refundedByTxIds: [{ txId: 'refund-1' }] } })).toBe(true);
    expect(touches({ patch: { refundsTargets: null } })).toBe(true);
    expect(touches({ patch: { refundsTargets: [] } })).toBe(true);
    expect(touches({ patch: { refundsTargets: [{ txId: 'original-1', amount: Money.zero() }] } })).toBe(true);
    expect(touches({ patch: { refundedByTxIds: undefined, refundsTargets: undefined } })).toBe(false);
  });

  it('compares Money values rather than object identity, including one-cent and zero changes', () => {
    expect(touches({ patch: { amount: Money.fromDecimal('125000.12') } })).toBe(false);
    expect(touches({ patch: { amount: Money.fromDecimal('125000.13') } })).toBe(true);
    expect(touches({ patch: { amount: Money.zero() } })).toBe(true);
    expect(touches({ prevData: { ...previous(), amount: Money.zero() }, patch: { amount: Money.zero() } })).toBe(
      false,
    );
  });

  it('uses the resulting currency, not just the presence of an account edit', () => {
    expect(touches({ patch: { accountId: 'another-account' }, currencyCode: 'IDR' })).toBe(false);
    expect(touches({ patch: { accountId: 'another-account' }, currencyCode: 'USD' })).toBe(true);
  });

  it('detects changed transaction type, transfer nature and planned state but not repeated values', () => {
    expect(
      touches({
        patch: {
          transactionType: TRANSACTION_TYPES.expense,
          transferNature: TRANSACTION_TRANSFER_NATURE.not_transfer,
          isPlanned: false,
        },
      }),
    ).toBe(false);
    expect(touches({ patch: { transactionType: TRANSACTION_TYPES.income } })).toBe(true);
    expect(touches({ patch: { transferNature: TRANSACTION_TRANSFER_NATURE.transfer_to_loan } })).toBe(true);
    expect(touches({ patch: { isPlanned: true } })).toBe(true);
    expect(touches({ prevData: { ...previous(), isPlanned: true }, patch: { isPlanned: false } })).toBe(true);
  });

  it('ignores split order and non-financial split metadata when categories and amounts match', () => {
    expect(
      touches({
        patch: {
          splits: [
            { categoryId: categoryB, amount: Money.fromDecimal('50000.02'), note: 'changed' },
            { categoryId: categoryA, amount: Money.fromDecimal('40000.01'), refAmount: Money.fromDecimal('1') },
          ],
        },
      }),
    ).toBe(false);
  });

  it('detects added, cleared, replaced and amount-changed splits', () => {
    expect(touches({ patch: { splits: null } })).toBe(true);
    expect(touches({ patch: { splits: [] } })).toBe(true);
    expect(
      touches({ patch: { splits: [{ categoryId: categoryA, amount: Money.fromDecimal('40000.01') }] } }),
    ).toBe(true);
    expect(
      touches({
        patch: {
          splits: [
            { categoryId: categoryA, amount: Money.fromDecimal('40000.01') },
            { categoryId: categoryC, amount: Money.fromDecimal('50000.02') },
          ],
        },
      }),
    ).toBe(true);
    expect(
      touches({
        patch: {
          splits: [
            { categoryId: categoryA, amount: Money.fromDecimal('40000.02') },
            { categoryId: categoryB, amount: Money.fromDecimal('50000.02') },
          ],
        },
      }),
    ).toBe(true);
    expect(
      touches({
        prevData: { ...previous(), splits: [] },
        patch: { splits: [{ categoryId: categoryA, amount: Money.fromDecimal('1') }] },
      }),
    ).toBe(true);
  });

  it('preserves null, undefined and empty split semantics', () => {
    expect(touches({ patch: { splits: undefined } })).toBe(false);
    for (const splits of [null, undefined, []]) {
      const prevData = { ...previous(), splits };
      expect(touches({ prevData, patch: { splits: null } })).toBe(false);
      expect(touches({ prevData, patch: { splits: [] } })).toBe(false);
    }
  });
});
