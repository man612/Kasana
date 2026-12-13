import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { afterEach, beforeEach, describe, expect, it, jest } from '@jest/globals';
import ExchangeRates from '@models/exchange-rates.model';
import InvestmentTransaction from '@models/investments/investment-transaction.model';
import PortfolioBalances from '@models/investments/portfolio-balances.model';
import PortfolioTransfers from '@models/investments/portfolio-transfers.model';
import UserExchangeRates from '@models/user-exchange-rates.model';
import { Op } from 'sequelize';

import { buildUsdRateLookup } from './build-usd-rate-lookup';
import {
  buildPriceLookupWithPreWindowAnchors,
  loadDailySecurityPrices,
} from './get-combined-balance-history/security-price-anchors';
import { buildPriceLookup } from './get-combined-balance-history/security-price-lookup';
import { loadPortfolioMarketLookups, loadPortfolioReplayInputs } from './portfolio-valuation-inputs';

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
jest.mock('./build-usd-rate-lookup', () => ({ buildUsdRateLookup: jest.fn() }));
jest.mock('./get-combined-balance-history/security-price-anchors', () => ({
  loadDailySecurityPrices: jest.fn(),
  buildPriceLookupWithPreWindowAnchors: jest.fn(),
}));

beforeEach(() => {
  jest.resetAllMocks();
  jest.useFakeTimers({ now: new Date(2026, 4, 17, 23, 59, 59) });
  jest.mocked(InvestmentTransaction.findAll).mockResolvedValue([]);
  jest.mocked(PortfolioTransfers.findAll).mockResolvedValue([]);
  jest.mocked(PortfolioBalances.findAll).mockResolvedValue([]);
  jest.mocked(loadDailySecurityPrices).mockResolvedValue([]);
  jest.mocked(UserExchangeRates.findAll).mockResolvedValue([]);
  jest.mocked(ExchangeRates.findAll).mockResolvedValue([]);
});

afterEach(() => {
  jest.useRealTimers();
});

describe('portfolio valuation read inputs', () => {
  it.each([false, true])(
    'retains owner scope, both cash legs and ordered raw replay with fees: %s',
    async (includeFees) => {
      const allInputs = loadPortfolioReplayInputs({
        userId: 41,
        portfolioIds: ['owned-enabled-1', 'owned-enabled-2'],
        maxDate: '2026-05-13',
        includeFees,
      });
      expect(InvestmentTransaction.findAll).toHaveBeenCalledTimes(1);
      expect(PortfolioTransfers.findAll).toHaveBeenCalledTimes(1);
      expect(PortfolioBalances.findAll).toHaveBeenCalledTimes(1);
      jest.setSystemTime(new Date(2026, 4, 18, 0, 0, 1));
      await expect(allInputs).resolves.toStrictEqual({
        transactions: [],
        portfolioTransfers: [],
        currentBalances: [],
        todayKey: '2026-05-17',
      });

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

  it('extends replay through the requested future date without changing the current cash anchor', async () => {
    const inputs = await loadPortfolioReplayInputs({
      userId: 41,
      portfolioIds: ['owned-enabled-1'],
      maxDate: '2026-05-21',
      includeFees: false,
    });

    expect(inputs.todayKey).toBe('2026-05-17');
    expect(InvestmentTransaction.findAll).toHaveBeenCalledWith(
      expect.objectContaining({ where: expect.objectContaining({ date: { [Op.lte]: '2026-05-21T23:59:59.999Z' } }) }),
    );
    expect(PortfolioTransfers.findAll).toHaveBeenCalledWith(
      expect.objectContaining({ where: expect.objectContaining({ date: { [Op.lte]: '2026-05-21' } }) }),
    );
  });

  it('uses the shared seven-day window, scoped parallel reads, price then FX anchors, and fallback precedence', async () => {
    const securityId = generateRandomRecordId();
    const prices = buildPriceLookup([{ securityId, date: new Date(2026, 4, 2), priceClose: '123.45' }]);
    const priceAnchor = Promise.withResolvers<typeof prices>();
    const onMissingRate = jest.fn();
    jest.mocked(buildPriceLookupWithPreWindowAnchors).mockReturnValue(priceAnchor.promise);
    jest
      .mocked(UserExchangeRates.findAll)
      .mockResolvedValue([{ baseCode: 'GBP', quoteCode: 'EUR', date: '2026-05-10', rate: 1.8 } as never]);
    jest.mocked(buildUsdRateLookup).mockResolvedValue({
      usdRatesMap: new Map([
        ['EUR_2026-05-03', 2],
        ['JPY_2026-05-18', 200],
      ]),
      usdRateDatesByQuote: new Map([
        ['EUR', ['2026-05-03']],
        ['JPY', ['2026-05-18']],
      ]),
    });

    const marketInputs = loadPortfolioMarketLookups({
      securityIds: [securityId],
      userId: 73,
      rows: {
        securities: [{ currencyCode: 'EUR' }],
        transactions: [{ settlementCurrencyCode: 'USD' }],
        portfolioTransfers: [{ currencyCode: 'GBP', toCurrencyCode: 'JPY' }],
        currentBalances: [{ currencyCode: 'JPY' }],
      },
      userBaseCurrencyCode: 'EUR',
      minDate: '2026-05-10',
      maxDate: '2026-05-20',
      onMissingRate,
    });
    expect(loadDailySecurityPrices).toHaveBeenCalledTimes(1);
    expect(UserExchangeRates.findAll).toHaveBeenCalledTimes(1);
    expect(ExchangeRates.findAll).toHaveBeenCalledTimes(1);
    expect(buildPriceLookupWithPreWindowAnchors).not.toHaveBeenCalled();
    await Promise.resolve();
    await Promise.resolve();
    expect(buildPriceLookupWithPreWindowAnchors).toHaveBeenCalledWith({
      securityIds: [securityId],
      windowPrices: [],
      windowStart: '2026-05-03',
    });
    expect(buildUsdRateLookup).not.toHaveBeenCalled();
    priceAnchor.resolve(prices);
    const { findPriceForDate, getExchangeRate } = await marketInputs;
    expect(buildUsdRateLookup).toHaveBeenCalledWith({
      systemRates: [],
      quoteCodes: ['EUR', 'GBP', 'JPY'],
      windowStart: '2026-05-03',
    });
    expect(findPriceForDate(securityId, '2026-05-10')).toBe(123.45);
    expect(getExchangeRate('GBP', '2026-05-10')).toBe(1.8);
    expect(getExchangeRate('USD', '2026-05-10')).toBe(2);
    expect(getExchangeRate('JPY', '2026-05-10')).toBe(0.01);
    expect(getExchangeRate('CHF', '2026-05-10')).toBe(1);
    expect(onMissingRate.mock.calls).toEqual([
      [{ currencyCode: 'JPY', approximated: true }],
      [{ currencyCode: 'CHF', approximated: false }],
    ]);

    expect(loadDailySecurityPrices).toHaveBeenCalledWith({
      securityIds: [securityId],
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
        maxDate: '2026-05-17',
        includeFees: false,
      }),
    ).rejects.toBe(unavailable);
  });
});
