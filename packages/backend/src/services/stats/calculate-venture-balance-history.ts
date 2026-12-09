import { VENTURE_EVENT_TYPE } from '@bt/shared/types/venture';
import { Money } from '@common/types/money';
import { logger } from '@js/utils';
import UsersCurrencies from '@models/users-currencies.model';
import VentureDeals from '@models/venture/venture-deals.model';
import VentureEvents from '@models/venture/venture-events.model';
import { prepareHistoricalExchangeRate } from '@services/stats/prepare-historical-exchange-rate';
import { costBasisDelta } from '@services/venture/metrics/compute-cost-basis';
import Big from 'big.js';
import { format, parseISO, subDays } from 'date-fns';
import { Op } from 'sequelize';

const NAV_BEARING_TYPES: readonly VENTURE_EVENT_TYPE[] = [
  VENTURE_EVENT_TYPE.nav_update,
  VENTURE_EVENT_TYPE.writedown,
  VENTURE_EVENT_TYPE.exit,
  VENTURE_EVENT_TYPE.distribution,
];

const DISTRIBUTION_TYPES: readonly VENTURE_EVENT_TYPE[] = [VENTURE_EVENT_TYPE.distribution, VENTURE_EVENT_TYPE.exit];

interface DealCompute {
  id: string;
  currencyCode: string;
  investmentDate: string;
  baseCost: Big;
  events: VentureEvents[];
}

/**
 * Day-by-day LP-side value of all venture deals for a user, converted to base.
 *
 * For each day D and each deal:
 *   - If investmentDate > D, deal contributes 0 (not yet invested).
 *   - Else find the latest NAV-bearing event (nav_update / writedown / exit /
 *     distribution) at-or-before D with a non-null navAfter; that value wins.
 *   - Else fall back to `costBasis(D) − cumulativeDistributions(D)`, where
 *     costBasis follows `costBasisDelta`.
 *
 * Matches the live deal-metrics calculation (see compute-current-value.ts)
 * but skips the current-status short-circuit because historical points can't
 * use a present-tense status field.
 */
export const calculateVentureBalanceHistory = async ({
  userId,
  minDate,
  maxDate,
  uniqueDates,
  userBaseCurrencyPromise,
}: {
  userId: number;
  minDate: string;
  maxDate: string;
  uniqueDates: string[];
  userBaseCurrencyPromise: Promise<Pick<UsersCurrencies, 'currencyCode'> | null>;
}): Promise<Map<string, number> | null> => {
  const [userBaseCurrency, deals] = await Promise.all([
    userBaseCurrencyPromise,
    VentureDeals.findAll({
      where: { userId },
      attributes: ['id', 'currencyCode', 'investmentDate', 'principal', 'entryFee'],
    }),
  ]);

  if (!userBaseCurrency?.currencyCode || deals.length === 0) {
    return null;
  }

  const dealIds = deals.map((d) => d.id);
  const events = await VentureEvents.findAll({
    where: { dealId: { [Op.in]: dealIds } },
    order: [
      ['dealId', 'ASC'],
      ['eventDate', 'ASC'],
      ['createdAt', 'ASC'],
    ],
  });

  const eventsByDeal = new Map<string, VentureEvents[]>();
  for (const ev of events) {
    const list = eventsByDeal.get(ev.dealId);
    if (list) list.push(ev);
    else eventsByDeal.set(ev.dealId, [ev]);
  }

  const dealComputes: DealCompute[] = deals.map((d) => ({
    id: d.id,
    currencyCode: d.currencyCode,
    investmentDate: d.investmentDate,
    baseCost: new Big(d.principal.toDecimalString(10)).plus(d.entryFee.toDecimalString(10)),
    events: eventsByDeal.get(d.id) ?? [],
  }));

  const dealCurrencyCodes = [...new Set(deals.map((d) => d.currencyCode))];

  // Same +7-day backfill as portfolio history — gives findLatestUsdRate a
  // prior trading day to fall back on for weekends/holidays at minDate.
  const dataFetchMinDate = format(subDays(parseISO(minDate), 7), 'yyyy-MM-dd');

  const missingRateCurrencies = new Set<string>();
  const getExchangeRate = await prepareHistoricalExchangeRate({
    userId,
    userBaseCurrencyCode: userBaseCurrency.currencyCode,
    currencyCodes: dealCurrencyCodes,
    dataFetchMinDate,
    maxDate,
    onMissingRate: ({ currencyCode, approximated }) => {
      if (!approximated) missingRateCurrencies.add(currencyCode);
    },
  });

  const dealValueAt = (deal: DealCompute, dateStr: string): Big => {
    if (deal.investmentDate > dateStr) return new Big(0);

    let basis = new Big(deal.baseCost);
    let cumDist = new Big(0);
    let latestNav: Big | null = null;

    for (const ev of deal.events) {
      if (ev.eventDate > dateStr) break;

      basis = basis.plus(costBasisDelta({ event: ev }));
      if (DISTRIBUTION_TYPES.includes(ev.type) && ev.lpNetAmount) {
        cumDist = cumDist.plus(ev.lpNetAmount.toDecimalString(10));
      }
      if (NAV_BEARING_TYPES.includes(ev.type) && ev.navAfter !== null) {
        latestNav = new Big(ev.navAfter.toDecimalString(10));
      }
    }

    return latestNav ?? basis.minus(cumDist);
  };

  const ventureValuesByDate = new Map<string, number>();
  for (const dateStr of uniqueDates) {
    let totalInBase = new Big(0);
    for (const deal of dealComputes) {
      const valueInDealCurrency = dealValueAt(deal, dateStr);
      if (valueInDealCurrency.eq(0)) continue;
      const rate = getExchangeRate(deal.currencyCode, dateStr);
      totalInBase = totalInBase.plus(valueInDealCurrency.times(rate));
    }
    ventureValuesByDate.set(dateStr, Money.fromDecimal(Number(totalInBase.toFixed(10))).toCents());
  }

  if (missingRateCurrencies.size > 0) {
    logger.warn('Venture history exchange rate fallback to 1:1', {
      userId,
      baseCurrency: userBaseCurrency.currencyCode,
      currencies: Array.from(missingRateCurrencies),
      dateRange: { from: minDate, to: maxDate },
    });
  }

  return ventureValuesByDate;
};
