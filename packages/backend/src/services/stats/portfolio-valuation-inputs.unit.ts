import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import ExchangeRates from '@models/exchange-rates.model';
import InvestmentTransaction from '@models/investments/investment-transaction.model';
import PortfolioBalances from '@models/investments/portfolio-balances.model';
import PortfolioTransfers from '@models/investments/portfolio-transfers.model';
import UserExchangeRates from '@models/user-exchange-rates.model';
import { Op } from 'sequelize';

import { loadDailySecurityPrices } from './get-combined-balance-history/security-price-anchors';
import { loadPortfolioReplayInputs, loadPortfolioValuationMarketInputs } from './portfolio-valuation-inputs';

jest.mock('@models/exchange-rates.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));
jest.mock('@models/investments/investment-transaction.model', () => ({
  __esModule: true,
  default: { findAll: jest.fn() },
}));
jest.mock('@models/investments/portfolio-balances.model', () => ({
  __esModule: true,
  default: { findAll: jest.fn() },
}));
jest.mock('@models/investments/portfolio-transfers.model', () => ({
  __esModule: true,
  default: { findAll: jest.fn() },
}));
jest.mock('@models/user-exchange-rates.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));
jest.mock('./get-combined-balance-history/security-price-anchors', () => ({ loadDailySecurityPrices: jest.fn() }));

beforeEach(() => {
  jest.resetAllMocks();
  jest.mocked(InvestmentTransaction.findAll).mockResolvedValue([]);
  jest.mocked(PortfolioTransfers.findAll).mockResolvedValue([]);
  jest.mocked(PortfolioBalances.findAll).mockResolvedValue([]);
  jest.mocked(loadDailySecurityPrices).mockResolvedValue([]);
  jest.mocked(UserExchangeRates.findAll).mockResolvedValue([]);
  jest.mocked(ExchangeRates.findAll).mockResolvedValue([]);
});

describe('portfolio valuation read inputs', () => {
  it.each([false, true])(
    'retains owner scope, both cash legs and ordered raw replay with fees: %s',
    async (includeFees) => {
      const allInputs = loadPortfolioReplayInputs({
        userId: 41,
        portfolioIds: ['owned-enabled-1', 'owned-enabled-2'],
        cashFetchMaxDate: '2026-05-17',
        includeFees,
      });
      expect(InvestmentTransaction.findAll).toHaveBeenCalledTimes(1);
      expect(PortfolioTransfers.findAll).toHaveBeenCalledTimes(1);
      expect(PortfolioBalances.findAll).toHaveBeenCalledTimes(1);
      await expect(allInputs).resolves.toStrictEqual([[], [], []]);

      expect(InvestmentTransaction.findAll).toHaveBeenCalledWith({
        where: {
          portfolioId: { [Op.in]: ['owned-enabled-1', 'owned-enabled-2'] },
          date: { [Op.lte]: '2026-05-17T23:59:59.999Z' },
        },
        order: [
          ['portfolioId', 'ASC'],
          ['date', 'ASC'],
          ['createdAt', 'ASC'],
        ],
        attributes: [
          'portfolioId',
          'securityId',
          'category',
          'date',
          'quantity',
          'refAmount',
          ...(includeFees ? ['refFees'] : []),
          'currencyCode',
          'settlementAmount',
          'settlementCurrencyCode',
        ],
        raw: true,
      });
      expect(PortfolioTransfers.findAll).toHaveBeenCalledWith({
        where: {
          userId: 41,
          affectsCash: true,
          date: { [Op.lte]: '2026-05-17' },
          [Op.or]: [
            { fromPortfolioId: { [Op.in]: ['owned-enabled-1', 'owned-enabled-2'] } },
            { toPortfolioId: { [Op.in]: ['owned-enabled-1', 'owned-enabled-2'] } },
          ],
        },
        attributes: [
          'fromPortfolioId',
          'toPortfolioId',
          'amount',
          'currencyCode',
          'toCurrencyCode',
          'toAmount',
          'date',
        ],
      });
      expect(PortfolioBalances.findAll).toHaveBeenCalledWith({
        where: { portfolioId: { [Op.in]: ['owned-enabled-1', 'owned-enabled-2'] } },
        attributes: ['portfolioId', 'currencyCode', 'totalCash', 'refTotalCash'],
      });
    },
  );

  it('keeps the caller date window, scoped overrides, USD pivot filter and parallel reads', async () => {
    const marketInputs = loadPortfolioValuationMarketInputs({
      securityIds: ['security'],
      userId: 73,
      currencyCodes: ['EUR', 'USD', 'GBP', 'JPY'],
      userBaseCurrencyCode: 'EUR',
      dataFetchMinDate: '2026-05-03',
      maxDate: '2026-05-20',
    });
    expect(loadDailySecurityPrices).toHaveBeenCalledTimes(1);
    expect(UserExchangeRates.findAll).toHaveBeenCalledTimes(1);
    expect(ExchangeRates.findAll).toHaveBeenCalledTimes(1);
    await expect(marketInputs).resolves.toStrictEqual([[], [], [], ['EUR', 'GBP', 'JPY']]);

    expect(loadDailySecurityPrices).toHaveBeenCalledWith({
      securityIds: ['security'],
      fromDate: '2026-05-03',
      toDate: '2026-05-20',
    });
    expect(UserExchangeRates.findAll).toHaveBeenCalledWith({
      where: {
        userId: 73,
        baseCode: { [Op.in]: ['EUR', 'USD', 'GBP', 'JPY'] },
        quoteCode: 'EUR',
        date: { [Op.between]: ['2026-05-03', '2026-05-20'] },
      },
      attributes: ['baseCode', 'quoteCode', 'date', 'rate'],
      raw: true,
    });
    expect(ExchangeRates.findAll).toHaveBeenCalledWith({
      where: {
        baseCode: 'USD',
        quoteCode: { [Op.in]: ['EUR', 'GBP', 'JPY'] },
        date: { [Op.between]: [new Date(2026, 4, 3), new Date(2026, 4, 20, 23, 59, 59, 999)] },
      },
      order: [
        ['quoteCode', 'ASC'],
        ['date', 'ASC'],
      ],
      raw: true,
    });
  });

  it('propagates the original query error without returning empty financial data', async () => {
    const unavailable = new Error('synthetic cash anchor unavailable');
    jest.mocked(PortfolioBalances.findAll).mockRejectedValue(unavailable);
    await expect(
      loadPortfolioReplayInputs({
        userId: 41,
        portfolioIds: ['owned-enabled-1'],
        cashFetchMaxDate: '2026-05-17',
        includeFees: false,
      }),
    ).rejects.toBe(unavailable);
  });
});
