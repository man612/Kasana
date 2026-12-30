import { ACCOUNT_CATEGORIES } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { calendarDay, type IndonesiaZone } from '@common/utils/indonesia-zone';
import { logger } from '@js/utils';
import Accounts from '@models/accounts.model';
import Portfolios from '@models/investments/portfolios.model';
import Securities from '@models/investments/securities.model';
import UsersCurrencies from '@models/users-currencies.model';
import { withTransaction } from '@services/common/with-transaction';
import { manualHistory } from '@services/investments/manual-history';
import { buildUsdRateLookup } from '@services/stats/build-usd-rate-lookup';
import { calculateVehiclesBalanceHistory } from '@services/stats/calculate-vehicles-balance-history';
import { calculateVentureBalanceHistory } from '@services/stats/calculate-venture-balance-history';
import { getAggregatedBalanceHistory } from '@services/stats/get-balance-history';
import { getCreditLimitAdjustment } from '@services/stats/get-credit-limit-adjustment';
import { eachDayOfInterval, format, parseISO, subDays } from 'date-fns';
import { Op } from 'sequelize';

import { loadPortfolioReplayInputs, loadPortfolioValuationMarketInputs } from '../portfolio-valuation-inputs';
import { resolveOldestEventDate } from './date-range';
import { buildUserRatesMap, createFindLatestUsdRate, createGetExchangeRate } from './exchange-rate-lookup';
import { computeHoldingsValueByDate } from './holdings-replay';
import { accumulateCashDeltas, computePortfolioCashByDate } from './portfolio-cash-replay';
import { collectPortfolioValuationCurrencyCodes } from './portfolio-valuation-currencies';
import { buildPriceLookupWithPreWindowAnchors } from './security-price-anchors';
import { createFindPriceForDate } from './security-price-lookup';
import type { CombinedBalanceHistoryItem, SecurityRow } from './types';

export type { CombinedBalanceHistoryItem } from './types';

/**
 * Portfolio slice of the combined history. Runs independently of the accounts
 * balance calculation; the orchestrator merges the per-date values back in.
 */
const calculatePortfolioBalanceHistory = async ({
  zone = 'WIB',
  userId,
  minDate,
  maxDate,
  uniqueDates,
  userBaseCurrencyPromise,
}: {
  zone?: IndonesiaZone;
  userId: number;
  minDate: string;
  maxDate: string;
  uniqueDates: string[];
  userBaseCurrencyPromise: Promise<Pick<UsersCurrencies, 'currencyCode'> | null>;
}): Promise<Map<string, number> | null> => {
  const [userBaseCurrency, portfolios] = await Promise.all([
    userBaseCurrencyPromise,
    Portfolios.findAll({
      where: { userId, isEnabled: true },
      attributes: ['id'],
      raw: true,
    }),
  ]);

  if (!userBaseCurrency?.currencyCode || portfolios.length === 0) {
    return null;
  }

  const portfolioIds = portfolios.map((p: { id: string }) => p.id);

  // Fetch cash rows through end-of-TODAY even when the window ends earlier:
  // `computePortfolioCashByDate` anchors on current stored cash and needs
  // every delta through today (see its doc) — otherwise post-window deltas
  // smear a constant offset across every historical day.
  const todayKey = calendarDay(zone);
  const cashFetchMaxDate = maxDate > todayKey ? maxDate : todayKey;

  const [transactions, portfolioTransfers, currentBalances] = await loadPortfolioReplayInputs({
    userId,
    portfolioIds,
    cashFetchMaxDate,
    includeFees: false,
  });

  // A user with portfolios but no trades, transfers, or stored cash has nothing to chart.
  const manual =
    userBaseCurrency.currencyCode === 'IDR' ? await manualHistory({ userId, zone, dates: uniqueDates }) : null;
  if (transactions.length === 0 && portfolioTransfers.length === 0 && currentBalances.length === 0) {
    if (manual?.size) return manual;
    return null;
  }

  const securityIds = [...new Set(transactions.map((t) => t.securityId))];

  // Look up securities to get the *security's* native currency and asset class.
  // Transactions store the cash-leg currency (often the brokerage's settlement
  // currency, e.g. USD for an ASML.AS purchase), which is NOT the right currency
  // for converting market value — prices are in the security's native currency.
  const securities: SecurityRow[] = await Securities.findAll({
    where: { id: { [Op.in]: securityIds } },
    attributes: ['id', 'currencyCode', 'assetClass'],
    raw: true,
  });
  const securitiesById = new Map(securities.map((s) => [s.id, s]));

  const currencyCodes = collectPortfolioValuationCurrencyCodes({
    securities,
    transactions,
    portfolioTransfers,
    currentBalances,
  });

  // Fetch starting 7 days before minDate to ensure fallback lookups have prior
  // trading-day data available for weekends/holidays.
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

  // Seed the lookup with one pre-window anchor per security so a holding whose last stored
  // price predates the fetched window still values at that price instead of collapsing to
  // cost basis and fabricating a price move.
  const findPriceForDate = createFindPriceForDate(
    await buildPriceLookupWithPreWindowAnchors({
      windowPrices: securityPrices,
      securityIds,
      windowStart: dataFetchMinDate,
    }),
  );

  const userRatesMap = buildUserRatesMap(userCustomExchangeRates);

  // The lookup is seeded with one rate from before the window so a currency
  // whose latest stored rate predates the chart range still resolves instead
  // of collapsing to 1:1.
  const { usdRatesMap, usdRateDatesByQuote } = await buildUsdRateLookup({
    systemRates: systemExchangeRates,
    quoteCodes: usdRateQuoteCodes,
    windowStart: dataFetchMinDate,
  });

  const missingRateCurrencies = new Set<string>();
  const approximatedRateCurrencies = new Set<string>();
  const findLatestUsdRate = createFindLatestUsdRate({ usdRatesMap, usdRateDatesByQuote });
  const getExchangeRate = createGetExchangeRate({
    userBaseCurrencyCode: userBaseCurrency.currencyCode,
    userRatesMap,
    findLatestUsdRate,
    onMissingRate: ({ currencyCode, approximated }) =>
      (approximated ? approximatedRateCurrencies : missingRateCurrencies).add(currencyCode),
  });

  const transactionsByPortfolio = Map.groupBy(transactions, (tx) => tx.portfolioId);

  // Holdings give securities market value; portfolio cash (deposits, sale/dividend
  // proceeds, transfers, in-portfolio FX) lives in `PortfolioBalances` and must
  // be added so the trend matches the portfolio detail page (`getPortfolioSummary`
  // = holdings + cash).
  const cashDeltaByCurrencyDay = accumulateCashDeltas({
    transactions,
    portfolioTransfers,
    portfolioIdSet: new Set(portfolioIds),
  });

  const cashInBaseByDate = computePortfolioCashByDate({
    cashDeltaByCurrencyDay,
    currentBalances,
    uniqueDates,
    maxDate,
    getExchangeRate,
    // Same key the cash-row fetch was bounded with — avoids a midnight-boundary disagreement mid-request.
    todayKey,
  });

  // A holding with no price on a day is carried at cost basis by the replay, understating
  // its price movement; collect which securities and which days so the fallback is logged.
  const unpricedSecurityIds = new Set<string>();
  const unpricedDates = new Set<string>();

  const holdingsValueByDate = computeHoldingsValueByDate({
    uniqueDates,
    portfolioIds,
    transactionsByPortfolio,
    securitiesById,
    findPriceForDate,
    getExchangeRate,
    onMissingPrice: ({ securityId, dateStr }) => {
      unpricedSecurityIds.add(securityId);
      unpricedDates.add(dateStr);
    },
  });

  const portfolioValuesByDate = new Map<string, number>();
  for (const dateStr of uniqueDates) {
    const holdingsForDate = holdingsValueByDate.get(dateStr) ?? 0;
    const cashForDate = cashInBaseByDate.get(dateStr) ?? 0;
    portfolioValuesByDate.set(
      dateStr,
      Money.fromDecimal(holdingsForDate)
        .add(Money.fromDecimal(cashForDate))
        .add(Money.fromCents(manual?.get(dateStr) ?? 0))
        .toCents(),
    );
  }

  // Error (not warn) so the fallback reaches Sentry: silent 1:1 conversion is
  // a known production failure mode (MONEY-MATTER-BACKEND-7B). Aggregated to
  // one log per request rather than one per lookup.
  if (missingRateCurrencies.size > 0) {
    logger.error('Exchange rate fallback to 1:1', {
      userId,
      baseCurrency: userBaseCurrency.currencyCode,
      currencies: Array.from(missingRateCurrencies),
      dateRange: { from: minDate, to: maxDate },
    });
  }

  // Info-only: a range reaching back past a currency's first stored rate is
  // approximated on every request, so an error here would repeat forever.
  if (approximatedRateCurrencies.size > 0) {
    logger.info('Combined balance history converted days before the first stored exchange rate at that rate', {
      userId,
      baseCurrency: userBaseCurrency.currencyCode,
      currencies: Array.from(approximatedRateCurrencies),
      dateRange: { from: minDate, to: maxDate },
    });
  }

  // Holdings without a price fall back to cost basis, understating market value.
  // Info-only: price gaps can be permanent (delisted tickers, provider history
  // caps), so a per-request Sentry event would repeat forever.
  if (unpricedSecurityIds.size > 0) {
    logger.info('Combined balance history valued holdings at cost basis for unpriced days', {
      userId,
      baseCurrency: userBaseCurrency.currencyCode,
      dateRange: { from: minDate, to: maxDate },
      unpricedSecurityIds: Array.from(unpricedSecurityIds),
      unpricedDates: Array.from(unpricedDates).toSorted(),
    });
  }

  return portfolioValuesByDate;
};

/**
 * Daily balance snapshots (accounts, portfolios, ventures, vehicles, total)
 * for a user within an inclusive `yyyy-MM-dd` date range. Portfolio values
 * are replayed from transaction history against daily prices. When `from` is
 * omitted the window extends back to the oldest recorded event
 * (`resolveOldestEventDate`).
 */
export const getCombinedBalanceHistory = async ({
  userId,
  from,
  to,
  zone = 'WIB',
  includeCreditLimit = false,
}: {
  userId: number;
  from?: string;
  to?: string;
  zone?: IndonesiaZone;
  includeCreditLimit?: boolean;
}): Promise<CombinedBalanceHistoryItem[]> => {
  try {
    const maxDate = to || calendarDay(zone);
    const minDate = from ?? (await resolveOldestEventDate({ zone, userId, fallback: maxDate }));

    const uniqueDates = eachDayOfInterval({
      start: parseISO(minDate),
      end: parseISO(maxDate),
    }).map((date) => format(date, 'yyyy-MM-dd'));

    // One read transaction pins a single Postgres connection for the whole
    // parallel fan-out below (cls-hooked propagates it into every branch, so
    // the sub-calculators' queries queue on that one connection). The branches
    // are all cheap index scans, so serializing them costs little — while one
    // connection per branch would let a burst of dashboard loads exhaust the
    // pool's warm connections and pay slow physical `pg.connect` + session
    // setup in the middle of the request.
    const [
      accountsBalanceHistory,
      loansBalanceHistory,
      vehicleValuesByDate,
      portfolioValuesByDate,
      ventureValuesByDate,
      creditLimitSum,
    ] = await withTransaction(async () => {
      // Shared by every sub-calculator that converts to base currency — fetch once.
      const userBaseCurrencyPromise = UsersCurrencies.findOne({
        where: { userId, isDefaultCurrency: true },
        raw: true,
        attributes: ['currencyCode'],
      }) as Promise<Pick<UsersCurrencies, 'currencyCode'> | null>;

      // Split accounts/vehicles/loans into separate filtered aggregations so each
      // keeps its own forward-fill partition (otherwise vehicle/loan anchor dates
      // would forward-fill into the cash-accounts series).
      return Promise.all([
        getAggregatedBalanceHistory({
          userId,
          accountScope: 'owned',
          from: minDate,
          to: maxDate,
          categoryFilter: { exclude: [ACCOUNT_CATEGORIES.vehicle, ACCOUNT_CATEGORIES.loan] },
        }),
        (async () => {
          // Back-fill each loan's pre-anchor days from its opening balance
          // (`refInitialBalance` — the outstanding as-of the anchor date) rather than
          // from the anchor-day Balances row. A payment only ever writes
          // `currentBalance`, so the opening is immutable; this stops a payoff dated
          // on the anchor day (which folds the anchor row toward zero) from
          // retroactively rewriting the loan balance shown on earlier days.
          const loanAccounts = await Accounts.findAll({
            where: { userId, accountCategory: ACCOUNT_CATEGORIES.loan, excludeFromStats: false },
            attributes: ['id', 'refInitialBalance'],
          });
          const openingCentsByAccount = new Map(loanAccounts.map((a) => [a.id, a.refInitialBalance.toCents()]));

          return getAggregatedBalanceHistory({
            userId,
            accountScope: 'owned',
            from: minDate,
            to: maxDate,
            categoryFilter: { only: [ACCOUNT_CATEGORIES.loan] },
            openingCentsByAccount,
          });
        })(),
        calculateVehiclesBalanceHistory({ userId, maxDate, uniqueDates, userBaseCurrencyPromise }),
        calculatePortfolioBalanceHistory({ zone, userId, minDate, maxDate, uniqueDates, userBaseCurrencyPromise }),
        calculateVentureBalanceHistory({ userId, minDate, maxDate, uniqueDates, userBaseCurrencyPromise }),
        includeCreditLimit ? getCreditLimitAdjustment({ userId, accountScope: 'owned' }) : Promise.resolve(0),
      ]);
    })();

    if (
      (!accountsBalanceHistory || accountsBalanceHistory.length === 0) &&
      (!loansBalanceHistory || loansBalanceHistory.length === 0) &&
      (!vehicleValuesByDate || vehicleValuesByDate.size === 0) &&
      (!portfolioValuesByDate || portfolioValuesByDate.size === 0) &&
      (!ventureValuesByDate || ventureValuesByDate.size === 0)
    ) {
      return [];
    }

    // Build Maps for O(1) lookup instead of O(n) find on each merge cell.
    const accountsBalanceByDate = new Map<string, number>();
    for (const item of accountsBalanceHistory) {
      accountsBalanceByDate.set(item.date, item.amount);
    }

    const loansBalanceByDate = new Map<string, number>();
    for (const item of loansBalanceHistory) {
      loansBalanceByDate.set(item.date, item.amount);
    }

    const combinedHistory: CombinedBalanceHistoryItem[] = uniqueDates.map((dateStr) => {
      const accountsBalance = (accountsBalanceByDate.get(dateStr) ?? 0) - creditLimitSum;
      const vehiclesBalance = vehicleValuesByDate?.get(dateStr) ?? 0;
      const portfoliosBalance = portfolioValuesByDate?.get(dateStr) ?? 0;
      const venturesBalance = ventureValuesByDate?.get(dateStr) ?? 0;
      const loansBalance = loansBalanceByDate.get(dateStr) ?? 0;

      return {
        date: dateStr,
        accountsBalance,
        portfoliosBalance,
        venturesBalance,
        vehiclesBalance,
        loansBalance,
        totalBalance: accountsBalance + portfoliosBalance + venturesBalance + vehiclesBalance + loansBalance,
      };
    });

    return combinedHistory;
  } catch (err) {
    console.error('Error getting optimized combined balance history:', err);
    throw err;
  }
};
