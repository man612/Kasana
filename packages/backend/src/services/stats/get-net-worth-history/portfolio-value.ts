import type { Cents, NetWorthHistoryUnpricedSecurity } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { calendarDay, type IndonesiaZone } from '@common/utils/indonesia-zone';
import { logger } from '@js/utils';
import Securities from '@models/investments/securities.model';
import UsersCurrencies from '@models/users-currencies.model';
import { manualHistory } from '@services/investments/manual-history';
import { buildUsdRateLookup } from '@services/stats/build-usd-rate-lookup';
import { getScopedEnabledPortfolios } from '@services/stats/utils';
import { format, parseISO, subDays } from 'date-fns';
import { Op } from 'sequelize';

// The holdings/cash replays and their price + FX lookups are shared with
// `get-combined-balance-history`, deliberately: the net-worth history's portfolio
// values must agree with the combined balance chart, and forking the replay would
// let the two drift apart on every future fix.
import { buildUnpricedSecurityLabels } from '../build-valuation-degraded';
import {
  buildUserRatesMap,
  createFindLatestUsdRate,
  createGetExchangeRate,
} from '../get-combined-balance-history/exchange-rate-lookup';
import { computeHoldingsValueByDate } from '../get-combined-balance-history/holdings-replay';
import {
  accumulateCashDeltas,
  computePortfolioCashByDate,
} from '../get-combined-balance-history/portfolio-cash-replay';
import { collectPortfolioValuationCurrencyCodes } from '../get-combined-balance-history/portfolio-valuation-currencies';
import { buildPriceLookupWithPreWindowAnchors } from '../get-combined-balance-history/security-price-anchors';
import { createFindPriceForDate } from '../get-combined-balance-history/security-price-lookup';
import type { SecurityRow } from '../get-combined-balance-history/types';
import { loadPortfolioReplayInputs, loadPortfolioValuationMarketInputs } from '../portfolio-valuation-inputs';

/**
 * Portfolio valuation for the net-worth history report: a per-snapshot-date map of
 * value in base-currency cents, plus the data-quality failures that made any value
 * approximate (so the caller can forward them to the client as `degraded`).
 */
interface PortfolioValuation {
  /**
   * Value (holdings market value + uninvested cash) per snapshot date, or null when
   * the user has nothing to value (no enabled portfolios, no investment data, or no
   * base currency to convert into) — the caller treats a missing map as zero,
   * matching the combined balance chart.
   */
  valuesByDate: Map<string, Cents> | null;
  /** Holdings carried at cost basis for lack of a price; empty when every holding priced. */
  unpricedSecurities: NetWorthHistoryUnpricedSecurity[];
  /**
   * ISO codes converted without a real rate for the day: at the currency's earliest
   * stored rate for earlier dates, or 1:1 when none is stored. Empty when all resolved.
   */
  fxFallbackCurrencies: string[];
}

const NOTHING_TO_VALUE: PortfolioValuation = { valuesByDate: null, unpricedSecurities: [], fxFallbackCurrencies: [] };

/**
 * Portfolio value (holdings market value + uninvested cash) in base-currency cents
 * for each snapshot date. Holdings are valued on the sparse `snapshotDates` only —
 * the replay folds every transaction dated on or before each day, so skipping the
 * days in between changes nothing and keeps an all-time range cheap. Cash, by
 * contrast, only adds deltas landing exactly on a listed day, so it replays over
 * `denseDates` and the caller reads the snapshot days back out.
 */
export const calculatePortfolioValueByDate = async ({
  zone = 'WIB',
  userId,
  snapshotDates,
  denseDates,
  userBaseCurrencyPromise,
}: {
  zone?: IndonesiaZone;
  userId: number;
  snapshotDates: string[];
  denseDates: string[];
  userBaseCurrencyPromise: Promise<Pick<UsersCurrencies, 'currencyCode'> | null>;
}): Promise<PortfolioValuation> => {
  const minDate = snapshotDates[0]!;
  const maxDate = snapshotDates[snapshotDates.length - 1]!;

  const [userBaseCurrency, portfolios] = await Promise.all([
    userBaseCurrencyPromise,
    getScopedEnabledPortfolios({ userId }),
  ]);

  if (portfolios.length === 0) {
    return NOTHING_TO_VALUE;
  }

  // No base currency means there is nothing to convert into, but it should
  // never happen — every user has one. Log it so the silent zero-out is visible.
  if (!userBaseCurrency?.currencyCode) {
    logger.error('Net-worth history: user has no base currency', { userId });
    return NOTHING_TO_VALUE;
  }

  const portfolioIds = portfolios.map((portfolio) => portfolio.id);

  // Cash rows must reach through end-of-TODAY even when the window ends earlier:
  // `computePortfolioCashByDate` anchors on stored cash and back-subtracts every
  // delta through today (see its doc), so a narrower fetch offsets every day.
  const todayKey = calendarDay(zone);
  const cashFetchMaxDate = maxDate > todayKey ? maxDate : todayKey;

  const [transactions, portfolioTransfers, currentBalances] = await loadPortfolioReplayInputs({
    userId,
    portfolioIds,
    cashFetchMaxDate,
    includeFees: false,
  });

  const manual =
    userBaseCurrency.currencyCode === 'IDR' ? await manualHistory({ userId, zone, dates: snapshotDates }) : null;
  if (transactions.length === 0 && portfolioTransfers.length === 0 && currentBalances.length === 0) {
    if (manual?.size) return { ...NOTHING_TO_VALUE, valuesByDate: manual };
    return NOTHING_TO_VALUE;
  }

  const securityIds = [...new Set(transactions.map((tx) => tx.securityId))];

  // Prices are quoted in the security's own currency, which is not necessarily
  // the transaction's cash-leg currency (a USD-settled ASML.AS buy, say). `symbol`
  // and `name` are carried only to label any holding the report can't price when
  // building the `degraded` warning — the replay itself reads neither.
  type SecurityWithLabel = SecurityRow & Pick<Securities, 'symbol' | 'name'>;
  const securities = (await Securities.findAll({
    where: { id: { [Op.in]: securityIds } },
    attributes: ['id', 'currencyCode', 'assetClass', 'symbol', 'name'],
    raw: true,
  })) as SecurityWithLabel[];
  const securitiesById = new Map<string, SecurityRow>(securities.map((security) => [security.id, security]));
  const securityLabelById = new Map<string, { symbol: string | null; name: string | null }>(
    securities.map((security) => [security.id, { symbol: security.symbol, name: security.name }]),
  );

  const currencyCodes = collectPortfolioValuationCurrencyCodes({
    securities,
    transactions,
    portfolioTransfers,
    currentBalances,
  });

  // Reach back a week so a snapshot landing on a weekend or holiday still finds
  // the prior trading day's price and rate.
  const dataFetchMinDate = format(subDays(parseISO(minDate), 7), 'yyyy-MM-dd');

  const [securityPrices, userCustomExchangeRates, systemExchangeRates, usdRateQuoteCodes] =
    await loadPortfolioValuationMarketInputs({
      securityIds,
      userId,
      currencyCodes,
      userBaseCurrencyCode: userBaseCurrency.currencyCode,
      dataFetchMinDate,
      maxDate,
    });

  // Seed the lookup with one pre-window anchor per security so a holding whose
  // last stored price predates the fetched window still values at that price
  // instead of collapsing to cost basis and fabricating a price move.
  const findPriceForDate = createFindPriceForDate(
    await buildPriceLookupWithPreWindowAnchors({
      windowPrices: securityPrices,
      securityIds,
      windowStart: dataFetchMinDate,
    }),
  );
  const userRatesMap = buildUserRatesMap(userCustomExchangeRates);

  const { usdRatesMap, usdRateDatesByQuote } = await buildUsdRateLookup({
    systemRates: systemExchangeRates,
    quoteCodes: usdRateQuoteCodes,
    windowStart: dataFetchMinDate,
  });

  const missingRateCurrencies = new Set<string>();
  const approximatedRateCurrencies = new Set<string>();
  const getExchangeRate = createGetExchangeRate({
    userBaseCurrencyCode: userBaseCurrency.currencyCode,
    userRatesMap,
    findLatestUsdRate: createFindLatestUsdRate({ usdRatesMap, usdRateDatesByQuote }),
    onMissingRate: ({ currencyCode, approximated }) =>
      (approximated ? approximatedRateCurrencies : missingRateCurrencies).add(currencyCode),
  });

  // A holding with no price on a snapshot day is carried at cost basis by the
  // replay, understating its price movement; collect which securities and which
  // days so the degraded valuation is logged.
  const unpricedSecurityIds = new Set<string>();
  const unpricedDates = new Set<string>();

  const holdingsValueByDate = computeHoldingsValueByDate({
    uniqueDates: snapshotDates,
    portfolioIds,
    transactionsByPortfolio: Map.groupBy(transactions, (tx) => tx.portfolioId),
    securitiesById,
    findPriceForDate,
    getExchangeRate,
    onMissingPrice: ({ securityId, dateStr }) => {
      unpricedSecurityIds.add(securityId);
      unpricedDates.add(dateStr);
    },
  });

  const cashInBaseByDate = computePortfolioCashByDate({
    cashDeltaByCurrencyDay: accumulateCashDeltas({
      transactions,
      portfolioTransfers,
      portfolioIdSet: new Set(portfolioIds),
    }),
    currentBalances,
    uniqueDates: denseDates,
    maxDate,
    getExchangeRate,
    // Same key the cash-row fetch was bounded with — avoids a midnight-boundary disagreement mid-request.
    todayKey,
  });

  // Error (not warn) so the fallback reaches Sentry: silent 1:1 conversion is a
  // known production failure mode. Aggregated to one log per request.
  if (missingRateCurrencies.size > 0) {
    logger.error('Net-worth history exchange rate fallback to 1:1', {
      userId,
      baseCurrency: userBaseCurrency.currencyCode,
      currencies: Array.from(missingRateCurrencies),
      dateRange: { from: minDate, to: maxDate },
    });
  }

  // Info-only: the degradation is already surfaced via `fxFallbackCurrencies` in
  // the response, and a range reaching back past a currency's first stored rate
  // is approximated on every request.
  if (approximatedRateCurrencies.size > 0) {
    logger.info('Net-worth history converted days before the first stored exchange rate at that rate', {
      userId,
      baseCurrency: userBaseCurrency.currencyCode,
      currencies: Array.from(approximatedRateCurrencies),
      dateRange: { from: minDate, to: maxDate },
    });
  }

  // Info-only: the degradation is already surfaced via `unpricedSecurities` in
  // the response, and permanent price gaps would page Sentry on every request.
  if (unpricedSecurityIds.size > 0) {
    logger.info('Net-worth history valued holdings at cost basis for unpriced days', {
      userId,
      baseCurrency: userBaseCurrency.currencyCode,
      dateRange: { from: minDate, to: maxDate },
      unpricedSecurityIds: Array.from(unpricedSecurityIds),
      unpricedDates: Array.from(unpricedDates).toSorted(),
    });
  }

  const unpricedSecurities = buildUnpricedSecurityLabels({
    securityIds: unpricedSecurityIds,
    labelsById: securityLabelById,
  });

  // The replays traffic in decimals; everything this service returns is cents.
  const portfolioValueByDate = new Map<string, Cents>();
  for (const dateStr of snapshotDates) {
    const holdingsForDate = holdingsValueByDate.get(dateStr) ?? 0;
    const cashForDate = cashInBaseByDate.get(dateStr) ?? 0;
    portfolioValueByDate.set(
      dateStr,
      Money.fromDecimal(holdingsForDate)
        .add(Money.fromDecimal(cashForDate))
        .add(Money.fromCents(manual?.get(dateStr) ?? 0))
        .toCents(),
    );
  }

  return {
    valuesByDate: portfolioValueByDate,
    unpricedSecurities,
    fxFallbackCurrencies: [...new Set([...missingRateCurrencies, ...approximatedRateCurrencies])],
  };
};
