import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import RefundTransactions from '@models/refund-transactions.model';
import { Op } from 'sequelize';

import { findRefundLinksForCountedTransactions } from './find-refund-links-for-counted-transactions';

jest.mock('@models/refund-transactions.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));

const findLinks = jest.mocked(RefundTransactions.findAll);

beforeEach(() => {
  findLinks.mockReset();
});

describe('findRefundLinksForCountedTransactions', () => {
  it('does not query without marked rows in the caller scope', async () => {
    await expect(findRefundLinksForCountedTransactions([])).resolves.toEqual([]);
    await expect(
      findRefundLinksForCountedTransactions([{ id: 'uncounted-link', refundLinked: false }]),
    ).resolves.toEqual([]);
    expect(findLinks).not.toHaveBeenCalled();
  });

  it('looks up both ends for marked rows and leaves returned links intact', async () => {
    const links = [
      { refundTxId: 'first', originalTxId: 'other-period' },
      { refundTxId: 'second', originalTxId: null },
    ] as RefundTransactions[];
    findLinks.mockResolvedValue(links);

    await expect(
      findRefundLinksForCountedTransactions([
        { id: 'first', refundLinked: true },
        { id: 'unmarked', refundLinked: false },
        { id: 'second', refundLinked: true },
      ]),
    ).resolves.toBe(links);
    expect(findLinks).toHaveBeenCalledTimes(1);
    expect(findLinks).toHaveBeenCalledWith({
      where: {
        [Op.or]: [{ refundTxId: { [Op.in]: ['first', 'second'] } }, { originalTxId: { [Op.in]: ['first', 'second'] } }],
      },
    });
  });

  it('propagates a lookup failure rather than treating it as no refunds', async () => {
    const unavailable = new Error('refund links unavailable');
    findLinks.mockRejectedValue(unavailable);
    await expect(findRefundLinksForCountedTransactions([{ id: 'first', refundLinked: true }])).rejects.toBe(
      unavailable,
    );
  });
});
