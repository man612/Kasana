import { BASE_CURRENCY_CHANGE_STEPS } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { CacheClient } from '@js/utils/cache';
import Accounts from '@models/accounts.model';
import Balances from '@models/balances.model';
import Transactions from '@models/transactions.model';
import { getBaseCurrency, updateCurrencies } from '@models/users-currencies.model';
import { isRevaluedAccount, revalueBalanceHistory } from '@services/balances/revalue-balance-history.service';
import { buildDailyPairRateResolver } from '@services/exchange-rates/build-daily-pair-rate-resolver';
import { getExchangeRate } from '@services/user-exchange-rate';
import type { Transaction as SequelizeTransaction } from 'sequelize';

import { changeBaseCurrencyImpl } from './change-base-currency.service';

jest.mock('@models/accounts.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));
jest.mock('@models/balances.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));
jest.mock('@models/budget-plans.model', () => ({ __esModule: true, default: { count: async () => 0 } }));
jest.mock('@models/resource-shares.model', () => ({ __esModule: true, default: { count: async () => 0 } }));
jest.mock('@models/transactions-query', () => ({ findTransactions: async () => [] }));
jest.mock('@models/transactions.model', () => ({
  __esModule: true,
  default: { sequelize: { transaction: jest.fn(), query: jest.fn() } },
}));
jest.mock('@models/users-currencies.model', () => ({ getBaseCurrency: jest.fn(), updateCurrencies: jest.fn() }));
jest.mock('@models/investments/holdings.model', () => ({ __esModule: true, default: {} }));
jest.mock('@models/investments/investment-transaction.model', () => ({ __esModule: true, default: {} }));
jest.mock('@models/investments/portfolios.model', () => ({ __esModule: true, default: { findAll: async () => [] } }));
jest.mock('@models/investments/portfolio-balances.model', () => ({ __esModule: true, default: {} }));
jest.mock('@models/investments/portfolio-transfers.model', () => ({
  __esModule: true,
  default: { findAll: async () => [] },
}));
jest.mock('@models/loan-details.model', () => ({ __esModule: true, default: { findAll: async () => [] } }));
jest.mock('@models/user-settings.model', () => ({ __esModule: true, default: { findOne: async () => null } }));
jest.mock('@services/user-exchange-rate', () => ({ getExchangeRate: jest.fn() }));
jest.mock('@services/balances/revalue-balance-history.service', () => ({
  isRevaluedAccount: jest.fn(),
  revalueBalanceHistory: jest.fn(),
}));
jest.mock('@services/calculate-ref-amount.service', () =>
  jest.requireActual<typeof import('@services/calculate-ref-amount.utils')>('@services/calculate-ref-amount.utils'),
);
jest.mock('@services/exchange-rates/build-daily-pair-rate-resolver', () => ({
  buildDailyPairRateResolver: jest.fn(),
  toDayKey: (date: string) => date,
}));
jest.mock('@js/utils/cache', () => ({ CacheClient: jest.fn() }));
jest.mock('@js/utils/logger', () => ({ logger: { info: jest.fn(), error: jest.fn() } }));
jest.mock('@js/utils/sentry', () => ({ captureException: jest.fn() }));

const userId = 42;
const transaction = { id: 'fake-transaction' } as unknown as SequelizeTransaction;
const day1 = '2026-01-01';
const day2 = '2026-01-02';
const accounts = [
  { id: 'native-eur', currencyCode: 'EUR' },
  { id: 'foreign-usd', currencyCode: 'USD' },
  { id: 'foreign-idr', currencyCode: 'IDR' },
];
const effects: string[] = [];
const query = jest.mocked(Transactions.sequelize!.query);
const writeDefault = jest.mocked(updateCurrencies);
const revalue = jest.mocked(revalueBalanceHistory);
type OnProgress = NonNullable<Parameters<typeof changeBaseCurrencyImpl>[0]['onProgress']>;
const convert = (onProgress = jest.fn<OnProgress>()) =>
  changeBaseCurrencyImpl({ userId, newCurrencyCode: 'EUR', onProgress });

beforeEach(() => {
  jest.resetAllMocks();
  effects.length = 0;
  jest.mocked(Transactions.sequelize!.transaction).mockImplementation((async (
    run: (value: typeof transaction) => Promise<unknown>,
  ) => {
    effects.push('begin');
    try {
      const result = await run(transaction);
      effects.push('commit');
      return result;
    } catch (error) {
      effects.push('rollback');
      throw error;
    }
  }) as never);
  jest.mocked(getBaseCurrency).mockResolvedValue({ currencyCode: 'USD' } as never);
  jest
    .mocked(Accounts.findAll)
    .mockResolvedValueOnce([])
    .mockResolvedValueOnce(accounts as never);
  jest.mocked(isRevaluedAccount).mockImplementation(({ account }) => account.currencyCode !== 'EUR');
  jest.mocked(buildDailyPairRateResolver).mockResolvedValue((day) => (day === day1 ? 1.5 : null));
  jest.mocked(getExchangeRate).mockResolvedValue({ rate: 0.5 } as never);
  jest.mocked(CacheClient).mockImplementation(
    () =>
      ({
        delete: jest.fn(async () => {
          effects.push('clear-cache');
        }),
      }) as never,
  );
  query.mockImplementation((async () => {
    effects.push('write-balances');
  }) as never);
  writeDefault.mockImplementation(async ({ isDefaultCurrency }) => {
    effects.push(`default:${isDefaultCurrency}`);
    return [];
  });
  revalue.mockImplementation((async ({ accountId }: { accountId: string }) => {
    effects.push(`revalue:${accountId}`);
    if (accountId === 'foreign-usd') throw new Error('synthetic replay failure');
  }) as never);
});

describe('balance histories during a base currency change', () => {
  it('converts native history sequentially, then replays foreign histories only after commit and continues on failure', async () => {
    const balances = Array.from({ length: 501 }, (_, index) => ({
      id: `balance-${index}`,
      date: index === 500 ? day2 : day1,
      amount: Money.fromCents(index === 500 ? -3 : 1),
    }));
    jest.mocked(Balances.findAll).mockResolvedValueOnce(balances as never);
    const onProgress = jest.fn<OnProgress>();

    expect(await convert(onProgress)).toEqual({
      transactionsUpdated: 0,
      accountsUpdated: 0,
      loanDetailsUpdated: 0,
      balancesRebuilt: 501,
      investmentTransactionsUpdated: 0,
      portfolioTransfersUpdated: 0,
      holdingsUpdated: 0,
      portfolioBalancesUpdated: 0,
    });
    expect(onProgress.mock.calls).toEqual(BASE_CURRENCY_CHANGE_STEPS.map((step) => [{ step }]));
    expect(Balances.findAll).toHaveBeenCalledTimes(1);
    expect(Balances.findAll).toHaveBeenCalledWith({ where: { accountId: 'native-eur' }, transaction });
    expect(buildDailyPairRateResolver).toHaveBeenCalledWith({
      baseCode: 'USD',
      quoteCode: 'EUR',
      from: new Date(day1),
      to: new Date(day2),
      transaction,
    });
    expect(getExchangeRate).toHaveBeenCalledTimes(1);
    expect(getExchangeRate).toHaveBeenCalledWith({
      userId,
      baseCode: 'USD',
      quoteCode: 'EUR',
      date: new Date(day2),
    });
    expect(query).toHaveBeenCalledTimes(2);
    expect(query.mock.calls[0]![1]).toMatchObject({
      transaction,
      replacements: { id0: 'balance-0', amount0: 2, id499: 'balance-499', amount499: 2 },
    });
    expect(query.mock.calls[1]).toEqual([
      'UPDATE "Balances" AS b\n          SET "amount" = v.amount, "updatedAt" = NOW()\n         FROM (VALUES (:id0::uuid, :amount0::bigint)) AS v(id, amount)\n        WHERE b."id" = v.id',
      { transaction, replacements: { id0: 'balance-500', amount0: -2 } },
    ]);
    expect(effects).toEqual([
      'begin',
      'write-balances',
      'write-balances',
      'default:false',
      'default:true',
      'clear-cache',
      'commit',
      'revalue:foreign-usd',
      'revalue:foreign-idr',
    ]);
  });

  it('still replays foreign histories after commit when there are no accounts to convert inline', async () => {
    jest
      .mocked(Accounts.findAll)
      .mockReset()
      .mockResolvedValueOnce([])
      .mockResolvedValueOnce(accounts.slice(1) as never);

    expect(await convert()).toMatchObject({ balancesRebuilt: 0 });

    expect(Balances.findAll).not.toHaveBeenCalled();
    expect(buildDailyPairRateResolver).not.toHaveBeenCalled();
    expect(query).not.toHaveBeenCalled();
    expect(effects.slice(-3)).toEqual(['commit', 'revalue:foreign-usd', 'revalue:foreign-idr']);
  });

  it('does not write balances, flip the base, or replay foreign history when a missing rate aborts the conversion', async () => {
    jest
      .mocked(Balances.findAll)
      .mockResolvedValueOnce([{ id: 'balance', date: day2, amount: Money.fromCents(3) }] as never);
    jest.mocked(getExchangeRate).mockRejectedValueOnce(new Error('synthetic rate unavailable'));

    await expect(convert()).rejects.toThrow('synthetic rate unavailable');

    expect(query).not.toHaveBeenCalled();
    expect(writeDefault).not.toHaveBeenCalled();
    expect(revalue).not.toHaveBeenCalled();
    expect(effects).toEqual(['begin', 'rollback']);
  });
});
