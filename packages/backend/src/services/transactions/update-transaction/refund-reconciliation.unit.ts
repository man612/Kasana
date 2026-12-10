import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { Money } from '@common/types/money';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import type RefundTransactions from '@models/refund-transactions.model';
import * as refundsService from '@services/tx-refunds';

import type { UpdateTransactionParams } from '../types';
import { prepareRefundReconciliation, relinkRefunds } from './refund-reconciliation';

jest.mock('@services/tx-refunds', () => ({
  getRefundsForTransactionById: jest.fn(),
  removeRefundLink: jest.fn(),
  createSingleRefund: jest.fn(),
}));

const getRefunds = jest.mocked(refundsService.getRefundsForTransactionById);
const removeLink = jest.mocked(refundsService.removeRefundLink);
const createLink = jest.mocked(refundsService.createSingleRefund);
const identity = { id: generateRandomRecordId(), userId: 7 };
const ids = {
  a: generateRandomRecordId(),
  b: generateRandomRecordId(),
  c: generateRandomRecordId(),
  kept: generateRandomRecordId(),
  reset: generateRandomRecordId(),
  zero: generateRandomRecordId(),
  removed: generateRandomRecordId(),
  newRefund: generateRandomRecordId(),
  splitA: generateRandomRecordId(),
  splitB: generateRandomRecordId(),
  oldSplit: generateRandomRecordId(),
  newSplit: generateRandomRecordId(),
};
type RefundFields = Pick<UpdateTransactionParams, 'refundedByTxIds' | 'refundsTargets'>;

const existingLink = (fields: Pick<RefundTransactions, 'originalTxId' | 'refundTxId' | 'splitId' | 'amount'>) =>
  fields as RefundTransactions;

const prepare = (fields: RefundFields, previouslyLinked = true) =>
  prepareRefundReconciliation({ payload: { ...identity, ...fields }, previouslyLinked });

beforeEach(() => {
  jest.resetAllMocks();
  getRefunds.mockResolvedValue([]);
  removeLink.mockResolvedValue(undefined);
  createLink.mockResolvedValue({} as RefundTransactions);
});

describe('refund reconciliation write phases', () => {
  const unchanged: { label: string; fields: RefundFields; linked: boolean }[] = [
    { label: 'omitted linked', fields: {}, linked: true },
    { label: 'omitted unlinked', fields: {}, linked: false },
    { label: 'empty original', fields: { refundedByTxIds: [] }, linked: true },
    { label: 'empty refund', fields: { refundsTargets: [] }, linked: true },
    { label: 'null original without flag', fields: { refundedByTxIds: null }, linked: false },
    { label: 'null refund without flag', fields: { refundsTargets: null }, linked: false },
  ];

  it.each(unchanged)('does not read or mutate links for $label', async ({ fields, linked }) => {
    expect(await prepare(fields, linked)).toEqual({ kind: 'unchanged' });
    expect(getRefunds).not.toHaveBeenCalled();
    expect(removeLink).not.toHaveBeenCalled();
    expect(createLink).not.toHaveBeenCalled();
  });

  it.each<RefundFields>([{ refundedByTxIds: null }, { refundsTargets: null }])(
    'unlinks all touching rows for explicit null (%j)',
    async (fields) => {
      getRefunds.mockResolvedValue([
        existingLink({ originalTxId: identity.id, refundTxId: ids.a, splitId: null, amount: null }),
        existingLink({ originalTxId: null, refundTxId: identity.id, splitId: null, amount: null }),
      ]);
      expect(await prepare(fields)).toEqual({ kind: 'clear' });
      expect(getRefunds).toHaveBeenCalledTimes(1);
      expect(getRefunds).toHaveBeenCalledWith({ userId: identity.userId, transactionId: identity.id });
      expect(removeLink).toHaveBeenCalledTimes(2);
      expect(removeLink).toHaveBeenCalledWith({
        originalTxId: identity.id,
        refundTxId: ids.a,
        userId: identity.userId,
      });
      expect(removeLink).toHaveBeenCalledWith({ originalTxId: null, refundTxId: identity.id, userId: identity.userId });
      expect(createLink).not.toHaveBeenCalled();
    },
  );

  it('prepares original-direction replacement without coercing absent, null or zero shares', async () => {
    const share = Money.fromDecimal('125.01');
    const zero = Money.zero();
    getRefunds.mockResolvedValue([
      existingLink({ originalTxId: identity.id, refundTxId: ids.kept, splitId: ids.splitA, amount: share }),
      existingLink({ originalTxId: identity.id, refundTxId: ids.reset, splitId: ids.splitB, amount: share }),
      existingLink({ originalTxId: identity.id, refundTxId: ids.zero, splitId: null, amount: share }),
      existingLink({ originalTxId: identity.id, refundTxId: ids.removed, splitId: null, amount: null }),
    ]);
    const result = await prepare({
      refundedByTxIds: [
        { txId: ids.kept },
        { txId: ids.reset, amount: null },
        { txId: ids.zero, amount: zero },
        { txId: ids.newRefund },
      ],
    });

    expect(result).toStrictEqual({
      kind: 'replace',
      direction: 'original',
      links: [
        {
          originalTxId: identity.id,
          refundTxId: ids.kept,
          userId: identity.userId,
          splitId: ids.splitA,
          amount: share,
        },
        {
          originalTxId: identity.id,
          refundTxId: ids.reset,
          userId: identity.userId,
          splitId: ids.splitB,
          amount: null,
        },
        { originalTxId: identity.id, refundTxId: ids.zero, userId: identity.userId, splitId: undefined, amount: zero },
        {
          originalTxId: identity.id,
          refundTxId: ids.newRefund,
          userId: identity.userId,
          splitId: undefined,
          amount: null,
        },
      ],
    });
    expect(removeLink).toHaveBeenCalledTimes(4);
    expect(createLink).not.toHaveBeenCalled();
    if (result.kind !== 'replace') throw new Error('expected replacement');
    expect(result.links[0]!.amount).toBe(share);
    expect(result.links[2]!.amount).toBe(zero);
  });

  it('uses the supplied target fields in refund-direction replacement, without inheriting old shares or splits', async () => {
    const zero = Money.zero();
    getRefunds.mockResolvedValue([
      existingLink({
        originalTxId: ids.a,
        refundTxId: identity.id,
        splitId: ids.oldSplit,
        amount: Money.fromDecimal('50.01'),
      }),
    ]);
    const result = await prepare({
      refundsTargets: [
        { txId: ids.a },
        { txId: ids.b, splitId: null, amount: null },
        { txId: ids.c, splitId: ids.newSplit, amount: zero },
      ],
    });

    expect(result).toStrictEqual({
      kind: 'replace',
      direction: 'refund',
      links: [
        {
          originalTxId: ids.a,
          refundTxId: identity.id,
          userId: identity.userId,
          splitId: undefined,
          amount: undefined,
        },
        { originalTxId: ids.b, refundTxId: identity.id, userId: identity.userId, splitId: undefined, amount: null },
        { originalTxId: ids.c, refundTxId: identity.id, userId: identity.userId, splitId: ids.newSplit, amount: zero },
      ],
    });
    expect(removeLink).toHaveBeenCalledWith({ originalTxId: ids.a, refundTxId: identity.id, userId: identity.userId });
    expect(createLink).not.toHaveBeenCalled();
    if (result.kind !== 'replace') throw new Error('expected replacement');
    expect(result.links[2]!.amount).toBe(zero);
  });

  it('does not start the next link before the prior link settles, and propagates the original failure', async () => {
    const result = await prepare({
      refundsTargets: [
        { txId: ids.a, amount: Money.fromDecimal(10) },
        { txId: ids.b, amount: Money.fromDecimal(20) },
        { txId: ids.c, amount: Money.fromDecimal(30) },
      ],
    });
    if (result.kind !== 'replace') throw new Error('expected replacement');
    const first = Promise.withResolvers<RefundTransactions>();
    const failure = new Error('synthetic link validation failure');
    createLink.mockReturnValueOnce(first.promise).mockRejectedValueOnce(failure);
    const [firstLink, secondLink] = result.links;
    if (!firstLink || !secondLink) throw new Error('expected two candidate links');
    const processing = relinkRefunds(result.links);
    const rejection = expect(processing).rejects.toBe(failure);

    expect(createLink).toHaveBeenCalledTimes(1);
    expect(createLink).toHaveBeenNthCalledWith(1, firstLink);
    first.resolve({} as RefundTransactions);
    await rejection;
    expect(createLink).toHaveBeenCalledTimes(2);
    expect(createLink).toHaveBeenNthCalledWith(2, secondLink);
  });

  it('propagates an unlink failure before a replacement is returned', async () => {
    getRefunds.mockResolvedValue([
      existingLink({ originalTxId: identity.id, refundTxId: ids.a, splitId: null, amount: null }),
    ]);
    const failure = new Error('synthetic unlink failure');
    removeLink.mockRejectedValueOnce(failure);
    await expect(prepare({ refundedByTxIds: [{ txId: ids.b }] })).rejects.toBe(failure);
    expect(createLink).not.toHaveBeenCalled();
  });
});
