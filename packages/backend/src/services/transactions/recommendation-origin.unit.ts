import { TRANSACTION_TYPES } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { afterEach, beforeEach, describe, expect, it, jest } from '@jest/globals';
import Accounts from '@models/accounts.model';
import { getTransactionById } from '@models/transactions.model';
import { calculateRefAmount } from '@services/calculate-ref-amount.service';
import { getRefundRecommendations } from '@services/tx-refunds/get-refund-recommendations.service';

import { getTransactions } from './get-transactions';
import { getTransferRecommendations } from './transactions-linking/get-transfer-recommendations.service';

jest.mock('@models/accounts.model', () => ({ __esModule: true, default: { findOne: jest.fn() } }));
jest.mock('@models/transactions.model', () => ({ getTransactionById: jest.fn() }));
jest.mock('@services/calculate-ref-amount.service', () => ({ calculateRefAmount: jest.fn() }));
jest.mock('./get-transactions', () => ({ getTransactions: jest.fn() }));

const accountLookup = jest.mocked(Accounts.findOne);
const transactionLookup = jest.mocked(getTransactionById);
const convert = jest.mocked(calculateRefAmount);
const candidates = jest.mocked(getTransactions);
const now = new Date('2026-12-10T02:00:00.000Z');
const savedDate = new Date('2026-06-15T12:00:00.000Z');
const form = { userId: 42, accountId: 'source', transactionType: TRANSACTION_TYPES.expense, originAmount: 123.45 };
const saved = { userId: 42, transactionId: 'saved' };
const services = [getTransferRecommendations, getRefundRecommendations];

const savedTransaction = {
  accountId: 'saved-account',
  currencyCode: 'EUR',
  transactionType: TRANSACTION_TYPES.income,
  refAmount: Money.fromCents(12345),
  time: savedDate,
};

beforeEach(() => {
  jest.resetAllMocks();
  jest.useFakeTimers().setSystemTime(now);
  accountLookup.mockResolvedValue({ currencyCode: 'EUR' } as never);
  transactionLookup.mockResolvedValue(savedTransaction as never);
  convert.mockResolvedValue(Money.fromCents(1001));
  candidates.mockResolvedValue([]);
});

afterEach(() => {
  jest.useRealTimers();
});

describe('transfer and refund recommendation origin boundaries', () => {
  it('prefers a saved transaction and its reference Money over conflicting form fields', async () => {
    for (const service of services) {
      await service({ ...form, ...saved });
    }
    expect(transactionLookup.mock.calls).toEqual([[{ id: 'saved', userId: 42 }], [{ id: 'saved', userId: 42 }]]);
    expect(accountLookup).not.toHaveBeenCalled();
    expect(convert).not.toHaveBeenCalled();
    expect(candidates.mock.calls[0]![0]).toEqual({
      userId: 42,
      from: 0,
      limit: 21,
      transactionType: TRANSACTION_TYPES.expense,
      excludeTransfer: true,
      excludeRefunds: true,
      isPlanned: false,
      startDate: '2026-06-01T00:00:00.000Z',
      endDate: '2026-06-29T23:59:59.999Z',
      refAmountGte: Money.fromCents(11110),
      refAmountLte: Money.fromCents(13580),
      excludeAccountIds: ['saved-account'],
    });
    expect(candidates.mock.calls[1]![0]).toEqual({
      userId: 42,
      from: 0,
      limit: 5,
      transactionType: TRANSACTION_TYPES.expense,
      excludeTransfer: true,
      isPlanned: false,
      includeRefundedAmount: undefined,
      startDate: '2026-06-10T02:00:00.000Z',
      endDate: '2026-12-10T02:00:00.000Z',
      refAmountGte: Money.fromCents(7345),
      refAmountLte: Money.fromCents(17345),
      excludeRefundTxs: true,
      keepRefundsForTxId: 'saved',
    });
  });

  it('looks up only the requested owned account, converts native cents, and keeps each clock boundary', async () => {
    const beforeMidnight = new Date('2026-12-09T23:59:59.999Z');
    const afterMidnight = new Date('2026-12-10T00:00:00.001Z');
    accountLookup.mockImplementation(async () => {
      jest.setSystemTime(afterMidnight);
      return { currencyCode: 'EUR' } as never;
    });
    for (const service of services) {
      jest.setSystemTime(beforeMidnight);
      await service(form);
    }
    expect(transactionLookup).not.toHaveBeenCalled();
    expect(accountLookup.mock.calls).toEqual([
      [{ where: { id: 'source', userId: 42 }, attributes: ['currencyCode'], raw: true }],
      [{ where: { id: 'source', userId: 42 }, attributes: ['currencyCode'], raw: true }],
    ]);
    for (const [params] of convert.mock.calls) {
      expect(params).toEqual({ amount: Money.fromCents(12345), userId: 42, baseCode: 'EUR', date: afterMidnight });
      expect(params.amount.toCents()).toBe(12345);
    }
    expect(convert).toHaveBeenCalledTimes(2);
    expect(candidates.mock.calls[0]![0]).toMatchObject({
      transactionType: TRANSACTION_TYPES.income,
      startDate: '2026-11-25T00:00:00.000Z',
      endDate: '2026-12-09T23:59:59.999Z',
      refAmountGte: Money.fromCents(900),
      refAmountLte: Money.fromCents(1102),
      excludeAccountIds: ['source'],
    });
    expect(candidates.mock.calls[1]![0]).toMatchObject({
      transactionType: TRANSACTION_TYPES.income,
      startDate: '2026-06-10T00:00:00.001Z',
      endDate: '2026-12-10T00:00:00.001Z',
      refAmountGte: Money.zero(),
      refAmountLte: Money.fromCents(6001),
    });
    expect(candidates.mock.calls[1]![0]).not.toHaveProperty('excludeAccountIds');
  });

  it('does not fall back to form data on a missing saved row or convert for a missing account', async () => {
    transactionLookup.mockResolvedValue(null);
    accountLookup.mockResolvedValue(null);
    for (const service of services) {
      expect(await service({ ...form, ...saved })).toEqual([]);
      expect(await service({ userId: 42, accountId: 'missing' })).toEqual([]);
    }
    expect(transactionLookup).toHaveBeenCalledTimes(2);
    expect(accountLookup).toHaveBeenCalledTimes(2);
    expect(convert).not.toHaveBeenCalled();
    expect(candidates).not.toHaveBeenCalled();
  });

  it('preserves missing-id lookup errors, missing-amount conversion errors, and FX errors', async () => {
    const accountError = new Error('fixture account lookup failed');
    accountLookup.mockRejectedValue(accountError);
    for (const service of services) {
      await expect(service({ userId: 42 })).rejects.toBe(accountError);
      expect(accountLookup).toHaveBeenLastCalledWith({
        where: { id: undefined, userId: 42 },
        attributes: ['currencyCode'],
        raw: true,
      });
    }
    accountLookup.mockResolvedValue({ currencyCode: 'EUR' } as never);
    for (const service of services) {
      await expect(service({ userId: 42, accountId: 'source' })).rejects.toThrow(/Money.fromDecimal/);
    }
    expect(convert).not.toHaveBeenCalled();
    const fxError = new Error('fixture FX failed');
    convert.mockRejectedValue(fxError);
    for (const service of services) {
      await expect(service(form)).rejects.toBe(fxError);
    }
    expect(candidates).not.toHaveBeenCalled();
  });

  it('retains signed and zero reference amounts and the non-income fallback on direct service calls', async () => {
    for (const cents of [0, -1000]) {
      convert.mockResolvedValue(Money.fromCents(cents));
      await getTransferRecommendations({ ...form, transactionType: undefined, originAmount: cents / 100 });
      expect(candidates).toHaveBeenLastCalledWith(
        expect.objectContaining({
          transactionType: TRANSACTION_TYPES.income,
          refAmountGte: Money.zero(),
          refAmountLte: Money.fromCents(cents === 0 ? 0 : -1100),
        }),
      );
      await getRefundRecommendations({ ...form, transactionType: undefined, originAmount: cents / 100 });
      expect(candidates).toHaveBeenLastCalledWith(
        expect.objectContaining({
          transactionType: TRANSACTION_TYPES.income,
          refAmountGte: Money.zero(),
          refAmountLte: Money.fromCents(cents + 5000),
        }),
      );
    }
  });

  it('retains transfer split filtering and currency/amount/date sorting, but leaves refund rows in query order', async () => {
    const row = (id: string, currencyCode: string, cents: number, time: Date, splits: unknown[] = []) => ({
      id,
      currencyCode,
      refAmount: Money.fromCents(cents),
      time,
      splits,
    });
    const rows = [
      row('foreign', 'USD', 12345, savedDate),
      row('far', 'EUR', 12346, new Date('2026-06-18T12:00:00Z')),
      row('split', 'EUR', 12345, savedDate, [{}]),
      row('near', 'EUR', 12346, new Date('2026-06-16T12:00:00Z')),
      row('exact', 'EUR', 12345, new Date('2026-06-20T12:00:00Z')),
    ];
    candidates.mockResolvedValue(rows as never);
    expect((await getTransferRecommendations(saved)).map((tx) => tx.id)).toEqual(['exact', 'near', 'far', 'foreign']);
    expect(await getRefundRecommendations(saved)).toBe(rows);
    expect(rows.map((tx) => tx.id)).toEqual(['foreign', 'far', 'split', 'near', 'exact']);
  });

  it('leaves refund role and pivot filters outside the shared origin functions', async () => {
    await getRefundRecommendations({ ...saved, refundRole: 'original', includeRefundedAmount: true });
    expect(candidates).toHaveBeenLastCalledWith(
      expect.objectContaining({
        excludeRefundTxs: true,
        excludeRefundedTxs: true,
        keepRefundsForTxId: 'saved',
        includeRefundedAmount: true,
      }),
    );
    const pivot = { refundPivotFrom: '2026-06-15T00:00:00Z', refundPivotTo: '2026-06-16T00:00:00Z' };
    await getRefundRecommendations({ ...form, ...pivot });
    expect(candidates).toHaveBeenLastCalledWith(expect.objectContaining({ ...pivot, keepRefundsForTxId: undefined }));
    expect(candidates.mock.calls.at(-1)![0]).not.toHaveProperty('excludeRefundTxs');
    await getRefundRecommendations({ ...saved, ...pivot, refundRole: 'refund' });
    expect(candidates).toHaveBeenLastCalledWith(
      expect.objectContaining({ excludeRefundTxs: true, keepRefundsForTxId: 'saved' }),
    );
    expect(candidates.mock.calls.at(-1)![0]).not.toHaveProperty('refundPivotFrom');
  });
});
