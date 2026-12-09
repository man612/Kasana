import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { logger } from '@js/utils';
import { connection } from '@models/connection';
import ExchangeRates from '@models/exchange-rates.model';
import UserExchangeRates from '@models/user-exchange-rates.model';
import { Op, QueryTypes } from 'sequelize';

import { prepareHistoricalExchangeRate } from './prepare-historical-exchange-rate';

jest.mock('@js/utils', () => ({ logger: { error: jest.fn() } }));
jest.mock('@models/connection', () => ({ connection: { sequelize: { query: jest.fn() } } }));
jest.mock('@models/exchange-rates.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));
jest.mock('@models/user-exchange-rates.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));

type CustomRow = Pick<UserExchangeRates, 'baseCode' | 'quoteCode' | 'date' | 'rate'>;
type SystemRow = Pick<ExchangeRates, 'quoteCode' | 'date' | 'rate'>;
const customFind = UserExchangeRates.findAll as unknown as jest.Mock<(options: unknown) => Promise<CustomRow[]>>;
const systemFind = ExchangeRates.findAll as unknown as jest.Mock<(options: unknown) => Promise<SystemRow[]>>;
const anchorQuery = connection.sequelize.query as unknown as jest.Mock<
  (sql: string, options: unknown) => Promise<SystemRow[]>
>;

const row = (quoteCode: string, day: number, rate: number): SystemRow => ({
  quoteCode,
  date: new Date(2024, 4, day),
  rate,
});
const override = (baseCode: string, day: number, rate: number): CustomRow => ({
  baseCode,
  quoteCode: 'AED',
  date: new Date(2024, 4, day),
  rate,
});

const makeArgs = () => ({
  userId: 41,
  userBaseCurrencyCode: 'AED',
  currencyCodes: ['EUR', 'USD', 'AED', 'GBP', 'JPY', 'CHF', 'CAD'],
  // Both callers pass their already-derived May 12 minus seven days, not a chart start.
  dataFetchMinDate: '2024-05-05',
  maxDate: '2024-05-20',
  onMissingRate: jest.fn(),
});

beforeEach(() => {
  jest.resetAllMocks();
  customFind.mockResolvedValue([]);
  systemFind.mockResolvedValue([]);
  anchorQuery.mockResolvedValue([]);
});

describe('prepareHistoricalExchangeRate', () => {
  it.each([
    { caller: 'vehicle', userId: 41 },
    { caller: 'venture', userId: 73 },
  ])('preserves the $caller query options and actual lookup outcomes', async ({ userId }) => {
    const args = { ...makeArgs(), userId };
    customFind.mockResolvedValue([
      override('EUR', 12, 7),
      override('EUR', 12, 8), // The last row for a key still wins.
      override('USD', 12, 0),
      override('AED', 12, 99), // Same-currency conversion wins over an override.
      // The model declares number, but permits NULL in the raw DB column. Preserve
      // the existing !== undefined check, rather than silently normalizing NULL.
      override('CAD', 12, null as unknown as number),
    ]);
    // In-window rows follow the required quote/date ascending query order.
    systemFind.mockResolvedValue([
      row('AED', 5, 4),
      row('AED', 20, 6),
      row('EUR', 10, 2),
      row('EUR', 15, 3),
      row('JPY', 12, 0),
    ]);
    anchorQuery.mockResolvedValueOnce([row('EUR', 1, 1)]).mockResolvedValueOnce([row('GBP', 25, 2)]); // Future-only currency, no CHF or CAD.

    const getRate = await prepareHistoricalExchangeRate(args);
    expect(customFind).toHaveBeenCalledTimes(1);
    expect(customFind).toHaveBeenCalledWith({
      where: {
        userId,
        baseCode: { [Op.in]: ['EUR', 'USD', 'AED', 'GBP', 'JPY', 'CHF', 'CAD'] },
        quoteCode: 'AED',
        date: { [Op.between]: ['2024-05-05', '2024-05-20'] },
      },
      attributes: ['baseCode', 'quoteCode', 'date', 'rate'],
      raw: true,
    });
    const anchorCodes = ['AED', 'EUR', 'GBP', 'JPY', 'CHF', 'CAD'];
    expect(systemFind).toHaveBeenCalledTimes(1);
    expect(systemFind).toHaveBeenCalledWith({
      where: {
        baseCode: 'USD',
        quoteCode: { [Op.in]: anchorCodes },
        date: { [Op.between]: [new Date(2024, 4, 5), new Date(2024, 4, 20, 23, 59, 59, 999)] },
      },
      order: [
        ['quoteCode', 'ASC'],
        ['date', 'ASC'],
      ],
      raw: true,
    });
    expect(anchorQuery).toHaveBeenCalledTimes(2);
    expect(anchorQuery).toHaveBeenNthCalledWith(1, expect.stringContaining('AND "date" < :windowStart'), {
      type: QueryTypes.SELECT,
      replacements: { baseCode: 'USD', anchorCodes, windowStart: new Date(2024, 4, 5) },
    });
    expect(anchorQuery.mock.calls[0]![0]).toContain('ORDER BY "quoteCode", "date" DESC');
    expect(anchorQuery).toHaveBeenNthCalledWith(2, expect.stringContaining('ORDER BY "quoteCode", "date" ASC'), {
      type: QueryTypes.SELECT,
      replacements: { baseCode: 'USD', uncoveredCodes: ['GBP', 'CHF', 'CAD'] },
    });

    expect(getRate('AED', '2024-05-12')).toBe(1);
    expect(getRate('EUR', '2024-05-12')).toBe(8);
    expect(getRate('USD', '2024-05-12')).toBe(0);
    expect(getRate('CAD', '2024-05-12')).toBeNull();
    expect(getRate('EUR', '2024-05-05')).toBe(4); // pre-window anchor
    expect(getRate('EUR', '2024-05-10')).toBe(2); // exact
    expect(getRate('EUR', '2024-05-13')).toBe(2); // prior, no direct carry-forward
    expect(getRate('EUR', '2024-05-20')).toBe(2); // inclusive end, later prior EUR
    expect(getRate('USD', '2024-05-20')).toBe(6);
    expect(args.onMissingRate).not.toHaveBeenCalled();

    expect(getRate('GBP', '2024-05-12')).toBe(2); // earliest future rate
    expect(getRate('CHF', '2024-05-12')).toBe(1); // no stored rate (null lookup)
    expect(getRate('JPY', '2024-05-12')).toBe(1); // zero divisor is missing, not infinity
    expect(args.onMissingRate.mock.calls).toEqual([
      [{ currencyCode: 'GBP', approximated: true }],
      [{ currencyCode: 'CHF', approximated: false }],
      [{ currencyCode: 'JPY', approximated: false }],
    ]);
    expect(logger.error).toHaveBeenCalledTimes(1);
    expect(logger.error).toHaveBeenCalledWith(
      'Stored exchange rate is zero for USD->JPY on 2024-05-12; treating as missing.',
    );
  });

  it('keeps USD out of the system quote set even when it is the user base', async () => {
    const args = { ...makeArgs(), userBaseCurrencyCode: 'USD', currencyCodes: ['USD'] };
    const getRate = await prepareHistoricalExchangeRate(args);
    expect(customFind).toHaveBeenCalledWith({
      where: {
        userId: args.userId,
        baseCode: { [Op.in]: ['USD'] },
        quoteCode: 'USD',
        date: { [Op.between]: [args.dataFetchMinDate, args.maxDate] },
      },
      attributes: ['baseCode', 'quoteCode', 'date', 'rate'],
      raw: true,
    });
    expect(systemFind).toHaveBeenCalledWith({
      where: {
        baseCode: 'USD',
        quoteCode: { [Op.in]: [] },
        date: { [Op.between]: [new Date(2024, 4, 5), new Date(2024, 4, 20, 23, 59, 59, 999)] },
      },
      order: [
        ['quoteCode', 'ASC'],
        ['date', 'ASC'],
      ],
      raw: true,
    });
    expect(anchorQuery).not.toHaveBeenCalled();
    expect(getRate('USD', '2024-05-12')).toBe(1);
    expect(args.onMissingRate).not.toHaveBeenCalled();
  });

  it('preserves missing, approximated and zero numerator behavior on the user base leg', async () => {
    const args = { ...makeArgs(), currencyCodes: ['EUR'] };
    systemFind.mockResolvedValue([row('EUR', 5, 2)]);
    anchorQuery.mockResolvedValueOnce([]).mockResolvedValueOnce([row('AED', 25, 4)]);
    const approximated = await prepareHistoricalExchangeRate(args);
    expect(approximated('EUR', '2024-05-12')).toBe(2);
    expect(args.onMissingRate).toHaveBeenLastCalledWith({ currencyCode: 'EUR', approximated: true });

    const missing = await prepareHistoricalExchangeRate(args);
    expect(missing('EUR', '2024-05-12')).toBe(1);
    expect(args.onMissingRate).toHaveBeenLastCalledWith({ currencyCode: 'EUR', approximated: false });

    args.onMissingRate.mockClear();
    systemFind.mockResolvedValue([row('AED', 5, 0), row('EUR', 5, 2)]);
    const zero = await prepareHistoricalExchangeRate(args);
    expect(zero('EUR', '2024-05-12')).toBe(0); // Only the denominator is guarded today.
    expect(args.onMissingRate).not.toHaveBeenCalled();
    expect(logger.error).not.toHaveBeenCalled();
  });

  it('dispatches both window reads before awaiting either, and loads anchors only after both finish', async () => {
    let resolveCustom!: (rows: CustomRow[]) => void;
    let resolveSystem!: (rows: SystemRow[]) => void;
    customFind.mockReturnValue(new Promise((resolve) => (resolveCustom = resolve)));
    systemFind.mockReturnValue(new Promise((resolve) => (resolveSystem = resolve)));
    const pending = prepareHistoricalExchangeRate({ ...makeArgs(), currencyCodes: ['EUR'] });
    expect(customFind).toHaveBeenCalledTimes(1);
    expect(systemFind).toHaveBeenCalledTimes(1);
    expect(anchorQuery).not.toHaveBeenCalled();
    resolveSystem([row('AED', 5, 4), row('EUR', 5, 2)]);
    await Promise.resolve();
    expect(anchorQuery).not.toHaveBeenCalled();
    resolveCustom([]);
    const getRate = await pending;
    expect(anchorQuery).toHaveBeenCalledTimes(1);
    expect(getRate('EUR', '2024-05-12')).toBe(2);
  });

  it.each(['custom', 'system', 'anchor', 'earliest'] as const)(
    'propagates %s query rejection unchanged',
    async (stage) => {
      const error = new Error(`synthetic ${stage} failure`);
      if (stage === 'custom') customFind.mockRejectedValueOnce(error);
      if (stage === 'system') systemFind.mockRejectedValueOnce(error);
      if (stage === 'anchor') anchorQuery.mockRejectedValueOnce(error);
      if (stage === 'earliest') anchorQuery.mockResolvedValueOnce([]).mockRejectedValueOnce(error);
      const args = makeArgs();
      await expect(prepareHistoricalExchangeRate(args)).rejects.toBe(error);
      expect(customFind).toHaveBeenCalledTimes(1);
      expect(systemFind).toHaveBeenCalledTimes(1);
      expect(anchorQuery).toHaveBeenCalledTimes(stage === 'earliest' ? 2 : stage === 'anchor' ? 1 : 0);
      expect(args.onMissingRate).not.toHaveBeenCalled();
    },
  );
});
