import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';

import { createFindLatestUsdRate, createGetExchangeRate } from './exchange-rate-lookup';
import { computePortfolioCashByDate } from './portfolio-cash-replay';
import { collectPortfolioValuationCurrencyCodes } from './portfolio-valuation-currencies';
import type { CurrentBalanceRow } from './types';

const balance = (currencyCode: string, nativeCents: number, refCents: number): CurrentBalanceRow =>
  ({
    portfolioId: 'synthetic-p1',
    currencyCode,
    totalCash: Money.fromCents(nativeCents),
    refTotalCash: Money.fromCents(refCents),
  }) as unknown as CurrentBalanceRow;

describe('collectPortfolioValuationCurrencyCodes', () => {
  it('keeps first-seen security, settlement, both transfer legs and balance-only currencies', () => {
    const transactions = [{ currencyCode: 'AUD', settlementCurrencyCode: 'GBP' }];
    expect(
      collectPortfolioValuationCurrencyCodes({
        securities: [{ currencyCode: 'EUR' }, { currencyCode: 'EUR' }],
        transactions,
        portfolioTransfers: [
          { currencyCode: 'USD', toCurrencyCode: 'JPY' },
          { currencyCode: 'GBP', toCurrencyCode: null },
          { currencyCode: 'EUR', toCurrencyCode: '' },
        ],
        currentBalances: [balance('CAD', 1250, 731), balance('CHF', 0, 0)],
      }),
    ).toEqual(['EUR', 'GBP', 'USD', 'JPY', 'CAD', 'CHF']);
  });

  it('returns no codes for no rows and does not invent a base currency', () => {
    expect(
      collectPortfolioValuationCurrencyCodes({
        securities: [],
        transactions: [],
        portfolioTransfers: [],
        currentBalances: [],
      }),
    ).toEqual([]);
  });

  it('preserves historical native FX, today reference cents, and zero versus missing keys', () => {
    const currentBalances = [balance('CAD', 1250, 731), balance('CHF', 0, 0)];
    const currencyCodes = collectPortfolioValuationCurrencyCodes({
      securities: [],
      transactions: [],
      portfolioTransfers: [],
      currentBalances,
    });
    const missing: string[] = [];
    const getExchangeRate = createGetExchangeRate({
      userBaseCurrencyCode: 'USD',
      userRatesMap: new Map(),
      findLatestUsdRate: createFindLatestUsdRate({
        usdRatesMap: new Map(currencyCodes.includes('CAD') ? [['CAD_2024-05-01', 2]] : []),
        usdRateDatesByQuote: new Map(currencyCodes.includes('CAD') ? [['CAD', ['2024-05-01']]] : []),
      }),
      onMissingRate: ({ currencyCode }) => missing.push(currencyCode),
    });
    const args = {
      cashDeltaByCurrencyDay: new Map([['CAD', new Map([['2024-05-12', 2.5]])]]),
      currentBalances,
      todayKey: '2024-05-12',
      getExchangeRate,
    };
    const past = computePortfolioCashByDate({
      ...args,
      uniqueDates: ['2024-05-10', '2024-05-11'],
      maxDate: '2024-05-11',
    });
    // 1250 native cents less 250 later native cents, at USD/CAD = 1/2.
    expect([...past.values()].map((value) => Money.fromDecimal(value).toCents())).toEqual([500, 500]);
    const throughToday = computePortfolioCashByDate({
      ...args,
      uniqueDates: ['2024-05-10', '2024-05-11', '2024-05-12', '2024-05-13'],
      maxDate: '2024-05-13',
    });
    expect([...throughToday.values()].map((value) => Money.fromDecimal(value).toCents())).toEqual([500, 500, 731, 625]);
    expect(missing).toEqual([]);
    const zero = computePortfolioCashByDate({
      ...args,
      currentBalances: [balance('CHF', 0, 0)],
      cashDeltaByCurrencyDay: new Map(),
      uniqueDates: ['2024-05-11', '2024-05-12'],
      maxDate: '2024-05-12',
    });
    expect(zero.has('2024-05-11')).toBe(false);
    expect(zero.get('2024-05-12')).toBe(0);
    expect(missing).toEqual([]);
  });

  it('does not hide an unavailable rate, a negative balance, or a thrown lookup failure', () => {
    const currentBalances = [balance('CHF', -125, -140)];
    expect(
      collectPortfolioValuationCurrencyCodes({
        securities: [],
        transactions: [],
        portfolioTransfers: [],
        currentBalances,
      }),
    ).toEqual(['CHF']);
    const missing: { currencyCode: string; approximated: boolean }[] = [];
    const args = {
      cashDeltaByCurrencyDay: new Map(),
      currentBalances,
      uniqueDates: ['2024-05-11'],
      maxDate: '2024-05-11',
      todayKey: '2024-05-12',
    };
    const result = computePortfolioCashByDate({
      ...args,
      getExchangeRate: createGetExchangeRate({
        userBaseCurrencyCode: 'USD',
        userRatesMap: new Map(),
        findLatestUsdRate: createFindLatestUsdRate({ usdRatesMap: new Map(), usdRateDatesByQuote: new Map() }),
        onMissingRate: (event) => missing.push(event),
      }),
    });
    expect(Money.fromDecimal(result.get('2024-05-11')!).toCents()).toBe(-125);
    expect(missing).toEqual([{ currencyCode: 'CHF', approximated: false }]);
    expect(() =>
      computePortfolioCashByDate({
        ...args,
        getExchangeRate: () => {
          throw new Error('synthetic lookup failure');
        },
      }),
    ).toThrow('synthetic lookup failure');
  });
});
