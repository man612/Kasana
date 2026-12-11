import ExchangeRates from '@models/exchange-rates.model';
import InvestmentTransaction from '@models/investments/investment-transaction.model';
import PortfolioBalances from '@models/investments/portfolio-balances.model';
import PortfolioTransfers from '@models/investments/portfolio-transfers.model';
import UserExchangeRates from '@models/user-exchange-rates.model';
import { API_LAYER_BASE_CURRENCY_CODE } from '@services/exchange-rates/constants';
import { endOfDay, parseISO, startOfDay } from 'date-fns';
import { Op } from 'sequelize';

import { loadDailySecurityPrices } from './get-combined-balance-history/security-price-anchors';
import type { TransactionRow } from './get-combined-balance-history/types';

/** Read inputs for replay; every caller first resolves the user's enabled portfolio scope. */
export const loadPortfolioReplayInputs = <IncludeFees extends boolean>({
  userId,
  portfolioIds,
  cashFetchMaxDate,
  includeFees,
}: {
  userId: number;
  portfolioIds: string[];
  cashFetchMaxDate: string;
  includeFees: IncludeFees;
}) => {
  type ReplayRow = IncludeFees extends true ? TransactionRow & { refFees: string } : TransactionRow;

  return Promise.all([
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
};

export const loadPortfolioValuationMarketInputs = ({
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
