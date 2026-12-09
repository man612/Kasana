import ExchangeRates from '@models/exchange-rates.model';
import UserExchangeRates from '@models/user-exchange-rates.model';
import { API_LAYER_BASE_CURRENCY_CODE } from '@services/exchange-rates/constants';
import { buildUsdRateLookup } from '@services/stats/build-usd-rate-lookup';
import {
  buildUserRatesMap,
  createFindLatestUsdRate,
  createGetExchangeRate,
} from '@services/stats/get-combined-balance-history/exchange-rate-lookup';
import { endOfDay, parseISO, startOfDay } from 'date-fns';
import { Op } from 'sequelize';

type ExchangeRateRow = Pick<UserExchangeRates, 'baseCode' | 'quoteCode' | 'date' | 'rate'>;

/** Prepare the tenant's direct overrides and USD-pivot lookup for an already-derived history window. */
export const prepareHistoricalExchangeRate = async ({
  userId,
  userBaseCurrencyCode,
  currencyCodes,
  dataFetchMinDate,
  maxDate,
  onMissingRate,
}: {
  userId: number;
  userBaseCurrencyCode: string;
  /** Distinct asset currencies, in caller order. */
  currencyCodes: string[];
  dataFetchMinDate: string;
  maxDate: string;
  onMissingRate: Parameters<typeof createGetExchangeRate>[0]['onMissingRate'];
}): Promise<ReturnType<typeof createGetExchangeRate>> => {
  const usdRateQuoteCodes = [...new Set([userBaseCurrencyCode, ...currencyCodes])].filter(
    (code) => code !== API_LAYER_BASE_CURRENCY_CODE,
  );

  const [userCustomExchangeRates, systemExchangeRates] = await Promise.all([
    UserExchangeRates.findAll({
      where: {
        userId,
        baseCode: { [Op.in]: currencyCodes },
        quoteCode: userBaseCurrencyCode,
        date: { [Op.between]: [dataFetchMinDate, maxDate] },
      },
      attributes: ['baseCode', 'quoteCode', 'date', 'rate'],
      raw: true,
    }) as Promise<ExchangeRateRow[]>,
    ExchangeRates.findAll({
      where: {
        baseCode: API_LAYER_BASE_CURRENCY_CODE,
        quoteCode: { [Op.in]: usdRateQuoteCodes },
        date: {
          [Op.between]: [startOfDay(parseISO(dataFetchMinDate)), endOfDay(parseISO(maxDate))],
        },
      },
      order: [
        ['quoteCode', 'ASC'],
        ['date', 'ASC'],
      ],
      raw: true,
    }),
  ]);

  const userRatesMap = buildUserRatesMap(userCustomExchangeRates);
  const { usdRatesMap, usdRateDatesByQuote } = await buildUsdRateLookup({
    systemRates: systemExchangeRates,
    quoteCodes: usdRateQuoteCodes,
    windowStart: dataFetchMinDate,
  });

  return createGetExchangeRate({
    userBaseCurrencyCode,
    userRatesMap,
    findLatestUsdRate: createFindLatestUsdRate({ usdRatesMap, usdRateDatesByQuote }),
    onMissingRate,
  });
};
