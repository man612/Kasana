import ExchangeRates from '@models/exchange-rates.model';
import InvestmentTransaction from '@models/investments/investment-transaction.model';
import PortfolioBalances from '@models/investments/portfolio-balances.model';
import PortfolioTransfers from '@models/investments/portfolio-transfers.model';
import UserExchangeRates from '@models/user-exchange-rates.model';
import { API_LAYER_BASE_CURRENCY_CODE } from '@services/exchange-rates/constants';
import { endOfDay, format, parseISO, startOfDay, subDays } from 'date-fns';
import { Op } from 'sequelize';

import { buildUsdRateLookup } from './build-usd-rate-lookup';
import {
  buildUserRatesMap,
  createFindLatestUsdRate,
  createGetExchangeRate,
} from './get-combined-balance-history/exchange-rate-lookup';
import { collectPortfolioValuationCurrencyCodes } from './get-combined-balance-history/portfolio-valuation-currencies';
import {
  buildPriceLookupWithPreWindowAnchors,
  loadDailySecurityPrices,
} from './get-combined-balance-history/security-price-anchors';
import { createFindPriceForDate } from './get-combined-balance-history/security-price-lookup';
import type { TransactionRow } from './get-combined-balance-history/types';

/** Read inputs for replay; every caller first resolves the user's enabled portfolio scope. */
export const loadPortfolioReplayInputs = async <IncludeFees extends boolean>({
  userId,
  portfolioIds,
  maxDate,
  includeFees,
}: {
  userId: number;
  portfolioIds: string[];
  maxDate: string;
  includeFees: IncludeFees;
}) => {
  type ReplayRow = IncludeFees extends true ? TransactionRow & { refFees: string } : TransactionRow;

  // Stored cash anchors the replay today. Fetch through that day even for a
  // historical window and return the same key to the replay, including across midnight.
  const todayKey = format(new Date(), 'yyyy-MM-dd');
  const cashFetchMaxDate = maxDate > todayKey ? maxDate : todayKey;
  const [transactions, portfolioTransfers, currentBalances] = await Promise.all([
    // Opening positions require pre-window trades. The forward replay depends on ordered raw
    // DECIMAL strings; materializing a Money object per column across the full history is costly.
    InvestmentTransaction.findAll({
      where: {
        portfolioId: { [Op.in]: portfolioIds },
        date: { [Op.lte]: `${cashFetchMaxDate}T23:59:59.999Z` },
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
    }) as unknown as Promise<ReplayRow[]>,
    // DATEONLY uses a date key. Both legs and the owning user constrain cash transfers.
    PortfolioTransfers.findAll({
      where: {
        userId,
        affectsCash: true,
        date: { [Op.lte]: cashFetchMaxDate },
        [Op.or]: [{ fromPortfolioId: { [Op.in]: portfolioIds } }, { toPortfolioId: { [Op.in]: portfolioIds } }],
      },
      attributes: ['fromPortfolioId', 'toPortfolioId', 'amount', 'currencyCode', 'toCurrencyCode', 'toAmount', 'date'],
    }),
    // Stored cash anchors also cover writers that do not emit a trade or transfer.
    PortfolioBalances.findAll({
      where: { portfolioId: { [Op.in]: portfolioIds } },
      attributes: ['portfolioId', 'currencyCode', 'totalCash', 'refTotalCash'],
    }),
  ]);
  return { transactions, portfolioTransfers, currentBalances, todayKey };
};

const loadPortfolioValuationMarketInputs = ({
  securityIds,
  userId,
  currencyCodes,
  userBaseCurrencyCode,
  dataFetchMinDate,
  maxDate,
}: {
  securityIds: string[];
  userId: number;
  currencyCodes: string[];
  userBaseCurrencyCode: string;
  dataFetchMinDate: string;
  maxDate: string;
}) => {
  const usdRateQuoteCodes = [...new Set([userBaseCurrencyCode, ...currencyCodes])].filter(
    (code) => code !== API_LAYER_BASE_CURRENCY_CODE,
  );

  return Promise.all([
    loadDailySecurityPrices({ securityIds, fromDate: dataFetchMinDate, toDate: maxDate }),
    UserExchangeRates.findAll({
      where: {
        userId,
        baseCode: { [Op.in]: currencyCodes },
        quoteCode: userBaseCurrencyCode,
        date: { [Op.between]: [dataFetchMinDate, maxDate] },
      },
      attributes: ['baseCode', 'quoteCode', 'date', 'rate'],
      raw: true,
    }),
    ExchangeRates.findAll({
      where: {
        baseCode: API_LAYER_BASE_CURRENCY_CODE,
        quoteCode: { [Op.in]: usdRateQuoteCodes },
        date: { [Op.between]: [startOfDay(parseISO(dataFetchMinDate)), endOfDay(parseISO(maxDate))] },
      },
      order: [
        ['quoteCode', 'ASC'],
        ['date', 'ASC'],
      ],
      raw: true,
    }),
    usdRateQuoteCodes,
  ]);
};

/**
 * Assemble the market lookups shared by the three portfolio reports. The
 * caller owns portfolio scope, its projection of security metadata, and how
 * to report an FX fallback. Preserve load order on the ambient connection:
 * market window reads, then price anchors, then USD anchors.
 */
export const loadPortfolioMarketLookups = async ({
  userId,
  userBaseCurrencyCode,
  securityIds,
  rows,
  minDate,
  maxDate,
  onMissingRate,
}: {
  userId: number;
  userBaseCurrencyCode: string;
  securityIds: string[];
  rows: Parameters<typeof collectPortfolioValuationCurrencyCodes>[0];
  minDate: string;
  maxDate: string;
  onMissingRate: Parameters<typeof createGetExchangeRate>[0]['onMissingRate'];
}) => {
  const currencyCodes = collectPortfolioValuationCurrencyCodes(rows);
  // Include the prior trading week so weekends and holidays have a recent
  // price/rate; truly earlier values use the pre-window anchors below.
  const windowStart = format(subDays(parseISO(minDate), 7), 'yyyy-MM-dd');

  const [securityPrices, userCustomExchangeRates, systemExchangeRates, usdRateQuoteCodes] =
    await loadPortfolioValuationMarketInputs({
      securityIds,
      userId,
      currencyCodes,
      userBaseCurrencyCode,
      dataFetchMinDate: windowStart,
      maxDate,
    });

  const findPriceForDate = createFindPriceForDate(
    await buildPriceLookupWithPreWindowAnchors({
      windowPrices: securityPrices,
      securityIds,
      windowStart,
    }),
  );
  const userRatesMap = buildUserRatesMap(userCustomExchangeRates);
  const { usdRatesMap, usdRateDatesByQuote } = await buildUsdRateLookup({
    systemRates: systemExchangeRates,
    quoteCodes: usdRateQuoteCodes,
    windowStart,
  });

  return {
    findPriceForDate,
    getExchangeRate: createGetExchangeRate({
      userBaseCurrencyCode,
      userRatesMap,
      findLatestUsdRate: createFindLatestUsdRate({ usdRatesMap, usdRateDatesByQuote }),
      onMissingRate,
    }),
  };
};
