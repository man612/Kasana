import { SECURITY_PROVIDER } from '@bt/shared/types/investments';
import { afterEach, beforeEach, describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import ExchangeRates from '@models/exchange-rates.model';
import Securities from '@models/investments/securities.model';
import SecurityPricing from '@models/investments/security-pricing.model';
import { withTransaction } from '@services/common/with-transaction';
import { exchangeRateProviderRegistry } from '@services/exchange-rates/providers';
import { addSecurityFromSearch } from '@services/investments/securities/add-from-search.service';
import { rememberSearchResults } from '@services/investments/securities/verified-search-cache';
import * as helpers from '@tests/helpers';
import { startOfDay } from 'date-fns';
import { Op, QueryTypes } from 'sequelize';

import { bulkUploadSecurityPrices } from './bulk-upload-prices.service';

const day = (date: Date) => date.toISOString().split('T')[0]!;

describe('POST /investments/securities/prices/bulk-upload', () => {
  let originalAdminUsers: string | undefined;

  beforeEach(async () => {
    // Save original ADMIN_USERS env var
    originalAdminUsers = process.env.ADMIN_USERS;
  });

  afterEach(() => {
    // Restore original ADMIN_USERS env var
    if (originalAdminUsers !== undefined) {
      process.env.ADMIN_USERS = originalAdminUsers;
    } else {
      delete process.env.ADMIN_USERS;
    }
  });

  describe('Authorization', () => {
    it('enforces the admin guard', async () => {
      const payload = {
        searchResult: helpers.buildSecuritySearchResult(),
        prices: [{ price: 100, date: '2024-01-01', currency: 'USD' }],
      };

      delete process.env.ADMIN_USERS;
      const unconfigured = await helpers.bulkUploadSecurityPrices({ payload });
      expect(unconfigured.statusCode).toBe(ERROR_CODES.Unauthorized);

      process.env.ADMIN_USERS = 'admin-user';
      const nonAdmin = await helpers.bulkUploadSecurityPrices({ payload });
      expect(nonAdmin.statusCode).toBe(ERROR_CODES.Unauthorized);

      if (originalAdminUsers === undefined) {
        delete process.env.ADMIN_USERS;
      } else {
        process.env.ADMIN_USERS = originalAdminUsers;
      }
      const admin = await helpers.bulkUploadSecurityPrices({ payload });
      // Fails deeper on validation (no exchange rates), but passes authorization
      expect(admin.statusCode).not.toBe(ERROR_CODES.Unauthorized);
    }, 30000);
  });

  describe('Validation', () => {
    it('rejects malformed payloads', async () => {
      const emptyPrices = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: helpers.buildSecuritySearchResult(),
          prices: [],
        },
      });
      expect(emptyPrices.statusCode).toBe(ERROR_CODES.ValidationError);

      const negativePrice = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: helpers.buildSecuritySearchResult(),
          prices: [{ price: -100, date: '2024-01-01', currency: 'USD' }],
        },
      });
      expect(negativePrice.statusCode).toBe(ERROR_CODES.ValidationError);

      const oversizedPrice = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: helpers.buildSecuritySearchResult(),
          prices: [{ price: 1e13, date: '2024-01-01', currency: 'USD' }],
        },
      });
      expect(oversizedPrice.statusCode).toBe(ERROR_CODES.ValidationError);

      const badDateFormat = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: helpers.buildSecuritySearchResult(),
          prices: [{ price: 100, date: '01/01/2024', currency: 'USD' }],
        },
      });
      expect(badDateFormat.statusCode).toBe(ERROR_CODES.ValidationError);

      const badCurrencyCode = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: helpers.buildSecuritySearchResult(),
          prices: [{ price: 100, date: '2024-01-01', currency: 'US' }],
        },
      });
      expect(badCurrencyCode.statusCode).toBe(ERROR_CODES.ValidationError);
    }, 30000);

    it.each([false, true])('rejects impossible calendar dates before any writes (autoFilter=%s)', async (autoFilter) => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTINVALIDDATE',
        name: 'Invalid Date Security',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const validDate = day(new Date(info.newestDate));
      const invalidDates = ['2024-02-30', '2023-02-29', '2024-13-01'];

      expect(await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } })).toBeNull();
      const pricesBefore = await SecurityPricing.count();
      for (const date of invalidDates) {
        const response = await helpers.bulkUploadSecurityPrices({
          payload: {
            searchResult,
            autoFilter,
            prices: [
              { price: 100, date: validDate, currency: 'USD' },
              { price: 200, date, currency: 'USD' },
            ],
          },
        });
        expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
        expect(await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } })).toBeNull();
        expect(await SecurityPricing.count()).toBe(pricesBefore);
      }
    });

    it('rejects prices beyond database precision before writing any rows', async () => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTPRICEOVERFLOW',
        name: 'Price Overflow Security',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const date = day(new Date(info.newestDate));
      const pricesBefore = await SecurityPricing.count();

      for (const price of [1e10, 1e12]) {
        const response = await helpers.bulkUploadSecurityPrices({
          payload: {
            searchResult,
            prices: [
              { price: 100, date, currency: 'USD' },
              { price, date, currency: 'USD' },
            ],
          },
        });
        expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
        expect(await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } })).toBeNull();
        expect(await SecurityPricing.count()).toBe(pricesBefore);
      }
    });

    it('rejects a price just below the half-unit before creating a security, even with auto-filter', async () => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTNEWTINYPRICE',
        name: 'New Tiny Price Security',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const date = day(new Date(info.newestDate));
      const outsideRange = day(new Date(new Date(date).getTime() + 86400000));
      const identity = { providerSymbol: searchResult.providerSymbol };
      const pricesBefore = await SecurityPricing.count();
      expect(await Securities.count({ where: identity })).toBe(0);

      const response = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult,
          autoFilter: true,
          prices: [
            { date, price: 5e-11, currency: 'USD' },
            { date: outsideRange, price: 4.9999999999999995e-11, currency: 'USD' },
          ],
        },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(response.body.response).toMatchObject({
        message: `Price on row 2 (${outsideRange}) would round to zero. Enter a price of at least 0.00000000005.`,
      });
      expect(await Securities.count({ where: identity })).toBe(0);
      expect(await SecurityPricing.count()).toBe(pricesBefore);
    });

    it.each([false, true])(
      'rejects a mixed tiny-price batch without changing stored rows (override=%s)',
      async (override) => {
        const searchResult = await helpers.searchSecurityViaFmp({
          symbol: 'TESTMIXEDTINY',
          name: 'Mixed Tiny Price Security',
          currencyCode: 'USD',
        });
        const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
        const date = day(new Date(info.newestDate));
        const nextDates = [1, 2].map((offset) => new Date(new Date(date).getTime() + offset * 86400000));
        try {
          for (const nextDate of nextDates) {
            await helpers.seedUsdExchangeRates({ date: nextDate, ratesPerUsd: { EUR: 1 } });
          }
          const initial = await helpers.bulkUploadSecurityPrices({
            payload: { searchResult, prices: [{ date, price: 100, currency: 'USD' }] },
            raw: true,
          });
          expect(initial.summary).toEqual({ inserted: 1, duplicates: 0, filtered: 0 });
          const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
          expect(security).not.toBeNull();

          const readPrices = async () => {
            const rows = await SecurityPricing.findAll({
              where: { securityId: security!.id },
              order: [['date', 'ASC']],
            });
            return rows.map((row) => ({
              id: row.id,
              date: row.date,
              price: row.priceClose.toDecimalString(10),
              source: row.source,
              createdAt: row.createdAt,
              updatedAt: row.updatedAt,
            }));
          };
          const before = await readPrices();
          expect(before).toHaveLength(1);
          expect(before[0]!.price).toBe('100.0000000000');

          const invalidDate = day(nextDates[1]!);
          const rejected = await helpers.bulkUploadSecurityPrices({
            payload: {
              searchResult,
              override,
              prices: [
                { date, price: 200, currency: 'USD' },
                { date: day(nextDates[0]!), price: 5e-11, currency: 'USD' },
                { date: invalidDate, price: 4.9e-11, currency: 'USD' },
              ],
            },
          });

          expect(rejected.statusCode).toBe(ERROR_CODES.ValidationError);
          expect(rejected.body.response).toMatchObject({
            message: `Price on row 3 (${invalidDate}) would round to zero. Enter a price of at least 0.00000000005.`,
          });
          expect(await readPrices()).toEqual(before);

          // The exact half-unit rounds up. A full storage unit stays nonzero.
          const accepted = await helpers.bulkUploadSecurityPrices({
            payload: {
              searchResult,
              override,
              prices: [
                { date: day(nextDates[0]!), price: 5e-11, currency: 'USD' },
                { date: day(nextDates[1]!), price: 1e-10, currency: 'USD' },
              ],
            },
            raw: true,
          });
          expect(accepted.summary).toEqual({ inserted: 2, duplicates: 0, filtered: 0 });
          const after = await readPrices();
          expect(after[0]).toEqual(before[0]);
          expect(after.slice(1).map((row) => row.price)).toEqual(['0.0000000001', '0.0000000001']);
        } finally {
          await helpers.clearExchangeRatesForDates({ dates: nextDates });
        }
      },
    );

    it('accepts a representable large price below the database limit', async () => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTPRICELIMIT',
        name: 'Large Price Security',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const date = day(new Date(info.newestDate));
      const price = 9_999_999_999.99;
      const response = await helpers.bulkUploadSecurityPrices({
        payload: { searchResult, prices: [{ price, date, currency: 'USD' }] },
        raw: true,
      });
      expect(response.summary).toEqual({ inserted: 1, duplicates: 0, filtered: 0 });
      const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
      const rows = await SecurityPricing.findAll({ where: { securityId: security!.id } });
      expect(rows).toHaveLength(1);
      expect(rows[0]!.priceClose.toDecimalString(10)).toBe('9999999999.9900000000');
    });

    it('rejects payloads the rate and currency checks cannot satisfy', async () => {
      const newestRate = await ExchangeRates.findOne({
        order: [['date', 'DESC']],
        attributes: ['date'],
        raw: true,
      });

      if (!newestRate) {
        throw new Error('No exchange rates found in test database');
      }

      const futureDate = new Date(newestRate.date);
      futureDate.setFullYear(futureDate.getFullYear() + 10);
      const futureDateStr = futureDate.toISOString().split('T')[0]!;

      // SSP is a valid ISO code with no exchange rates seeded, so the request
      // passes schema validation and fails deeper on the missing rate lookup.
      // Its own symbol keeps the SSP security separate from the USD cases below.
      const missingRates = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: await helpers.searchSecurityViaFmp({
            symbol: 'TESTSSP',
            name: 'Test Security',
            currencyCode: 'SSP',
          }),
          prices: [{ price: 100, date: '2024-01-01', currency: 'SSP' }],
        },
      });
      expect(missingRates.statusCode).toBe(ERROR_CODES.ValidationError);

      const usdSearchResult = await helpers.searchSecurityViaFmp({ symbol: 'TEST', name: 'Test Security' });

      const currencyMismatch = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: usdSearchResult,
          prices: [{ price: 100, date: '2024-01-01', currency: 'EUR' }],
        },
      });
      expect(currencyMismatch.statusCode).toBe(ERROR_CODES.ValidationError);

      const outOfRange = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: usdSearchResult,
          prices: [{ price: 100, date: futureDateStr, currency: 'USD' }],
          autoFilter: false,
        },
      });
      expect(outOfRange.statusCode).toBe(ERROR_CODES.ValidationError);

      const everythingFiltered = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: usdSearchResult,
          prices: [{ price: 100, date: futureDateStr, currency: 'USD' }],
          autoFilter: true,
        },
      });
      expect(everythingFiltered.statusCode).toBe(ERROR_CODES.ValidationError);
    }, 30000);

    it('rejects a new security that no provider search returned', async () => {
      const exchangeRate = await ExchangeRates.findOne({
        where: { [Op.or]: [{ baseCode: 'USD' }, { quoteCode: 'USD' }] },
        order: [['date', 'DESC']],
        attributes: ['date'],
        raw: true,
      });
      if (!exchangeRate) {
        throw new Error('No exchange rates found for USD');
      }

      const response = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult: helpers.buildSecuritySearchResult({ symbol: 'NEVERSEARCHED', providerSymbol: 'NEVERSEARCHED' }),
          prices: [{ price: 100, date: exchangeRate.date.toISOString().split('T')[0]!, currency: 'USD' }],
        },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
      expect(await Securities.findOne({ where: { providerSymbol: 'NEVERSEARCHED' } })).toBeNull();
      expect(await SecurityPricing.count()).toBe(0);
    });
  });

  describe('Successful Upload', () => {
    it('should successfully upload prices for new security', async () => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTUPLOAD',
        name: 'Test Upload Security',
        currencyCode: 'USD',
      });

      expect(await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } })).toBeNull();

      // Get valid date for USD
      const exchangeRate = await ExchangeRates.findOne({
        where: {
          [Op.or]: [{ baseCode: 'USD' }, { quoteCode: 'USD' }],
        },
        order: [['date', 'DESC']],
        attributes: ['date'],
        raw: true,
      });

      if (!exchangeRate) {
        throw new Error('No exchange rates found for USD');
      }

      // Use the available date from the test DB
      const validDate = exchangeRate.date.toISOString().split('T')[0]!;

      // Only upload one price since test DB may only have one date with exchange rates
      const prices = [{ price: 100.5, date: validDate, currency: 'USD' }];

      const response = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult,
          prices,
        },
        raw: true,
      });

      expect(response.newOldestDate).toBeTruthy();
      expect(response.newNewestDate).toBeTruthy();
      expect(response.summary.inserted).toBe(1);
      expect(response.summary.duplicates).toBe(0);
      expect(response.summary.filtered).toBe(0);

      // Verify prices were actually inserted
      const securityPrices = await SecurityPricing.findAll({
        where: { source: 'manual-upload' },
        order: [['date', 'ASC']],
      });

      expect(securityPrices).toHaveLength(1);
      expect(Number(securityPrices[0]!.priceClose)).toBe(100.5);
      const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
      expect(security).toMatchObject({
        symbol: searchResult.symbol,
        currencyCode: searchResult.currencyCode,
        providerName: searchResult.providerName,
      });
      expect(securityPrices[0]!.securityId).toBe(security!.id);
    });

    it.each([false, true])('preserves historical FX publications and native prices (override=%s)', async (override) => {
      const currencyCode = 'SSP'; // No rates seeded: see missing-rate validation above.
      const where = { [Op.or]: [{ baseCode: currencyCode }, { quoteCode: currencyCode }] };
      expect(await ExchangeRates.count({ where })).toBe(0);
      const publications = [
        { baseCode: 'USD', quoteCode: currencyCode, date: new Date('2020-03-10T13:00:00Z'), rate: 500 },
        { baseCode: currencyCode, quoteCode: 'USD', date: new Date('2020-03-20T18:00:00Z'), rate: 0.001 },
      ];
      try {
        await ExchangeRates.bulkCreate(publications);
        const readRates = () => ExchangeRates.findAll({ where, order: [['date', 'ASC']], raw: true });
        const before = await readRates();
        expect(before.map(({ baseCode, quoteCode, date, rate }) => ({ baseCode, quoteCode, date, rate }))).toEqual(
          publications,
        );
        const info = await helpers.getPriceUploadInfo({ payload: { currencyCode }, raw: true });
        expect(new Date(info.oldestDate).toISOString()).toBe(publications[0]!.date.toISOString());
        expect(new Date(info.newestDate).toISOString()).toBe(publications[1]!.date.toISOString());
        const searchResult = await helpers.searchSecurityViaFmp({
          symbol: 'TESTHISTORICALFX',
          name: 'Synthetic Historical FX Upload',
          currencyCode,
        });
        const identity = { symbol: searchResult.symbol, currencyCode };
        expect(await Securities.count({ where: identity })).toBe(0);
        const response = await helpers.bulkUploadSecurityPrices({
          payload: {
            searchResult,
            override,
            autoFilter: true,
            prices: [
              { date: '2020-03-09', price: 1, currency: currencyCode },
              { date: '2020-03-10', price: 125.25, currency: currencyCode },
              { date: '2020-03-15', price: 250.5, currency: currencyCode },
              { date: '2020-03-20', price: 375.75, currency: currencyCode },
              { date: '2020-03-21', price: 999, currency: currencyCode },
            ],
          },
          raw: true,
        });
        expect(response.summary).toEqual({ inserted: 3, duplicates: 0, filtered: 2 });
        expect(new Date(response.newOldestDate!).toISOString()).toBe('2020-03-10T00:00:00.000Z');
        expect(new Date(response.newNewestDate!).toISOString()).toBe('2020-03-20T00:00:00.000Z');
        const securities = await Securities.findAll({ where: identity });
        expect(securities).toHaveLength(1);
        const rows = await SecurityPricing.findAll({
          where: { securityId: securities[0]!.id },
          order: [['date', 'ASC']],
        });
        expect(rows.map((row) => [row.date.toISOString(), row.priceClose.toDecimalString(10), row.source])).toEqual([
          ['2020-03-10T00:00:00.000Z', '125.2500000000', 'manual-upload'],
          ['2020-03-15T00:00:00.000Z', '250.5000000000', 'manual-upload'],
          ['2020-03-20T00:00:00.000Z', '375.7500000000', 'manual-upload'],
        ]);
        expect(await readRates()).toEqual(before);
      } finally {
        await ExchangeRates.destroy({
          where: { [Op.or]: publications.map(({ baseCode, quoteCode, date }) => ({ baseCode, quoteCode, date })) },
        });
      }
    });

    it.each([false, true])('retries a failed first price upload (override=%s)', async (override) => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTFIRSTPRICEFAIL',
        name: 'Synthetic First Price Failure',
        currencyCode: 'USD',
      });
      const identity = { symbol: searchResult.symbol, currencyCode: 'USD' };
      expect(await Securities.count({ where: identity })).toBe(0);
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const firstDate = day(new Date(info.newestDate));
      const nextDate = new Date(new Date(firstDate).getTime() + 86400000);
      try {
        await helpers.seedUsdExchangeRates({ date: nextDate, ratesPerUsd: { EUR: 1 } });
        await expect(
          bulkUploadSecurityPrices({
            searchResult,
            override,
            prices: [
              { date: firstDate, price: 125.25, currency: 'USD' },
              { date: day(nextDate), price: 1e10, currency: 'USD' },
            ],
          }),
        ).rejects.toMatchObject({ parent: { code: '22003' } });
        const securities = await Securities.findAll({ where: identity });
        expect(securities).toHaveLength(1); // Creation commits before standalone price writes.
        const securityId = securities[0]!.id;
        const readPrices = () => SecurityPricing.findAll({ where: { securityId }, order: [['date', 'ASC']] });
        const before = await readPrices();
        expect(before.map((row) => [day(row.date), row.priceClose.toDecimalString(10)])).toEqual(
          override ? [[firstDate, '125.2500000000']] : [],
        );
        const retry = await helpers.bulkUploadSecurityPrices({
          payload: {
            searchResult,
            override,
            prices: [
              { date: firstDate, price: 125.25, currency: 'USD' },
              { date: day(nextDate), price: 250.5, currency: 'USD' },
            ],
          },
          raw: true,
        });
        expect(retry.summary).toEqual({ inserted: override ? 1 : 2, duplicates: override ? 1 : 0, filtered: 0 });
        expect((await Securities.findAll({ where: identity })).map((row) => row.id)).toEqual([securityId]);
        const after = await readPrices();
        expect(after.map((row) => [row.date.toISOString(), row.priceClose.toDecimalString(10), row.source])).toEqual([
          [`${firstDate}T00:00:00.000Z`, '125.2500000000', 'manual-upload'],
          [`${day(nextDate)}T00:00:00.000Z`, '250.5000000000', 'manual-upload'],
        ]);
        if (override) expect(after[0]!.id).toBe(before[0]!.id);
      } finally {
        await helpers.clearExchangeRatesForDates({ dates: [nextDate] });
      }
    });

    it.each([false, true])('targets the provider UTC daily row (override=%s)', async (override) => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTUTCANCHOR',
        name: 'Test UTC Price Anchor',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const date = day(new Date(info.newestDate));
      const utcAnchor = new Date(`${date}T00:00:00.000Z`);
      const first = await helpers.bulkUploadSecurityPrices({
        payload: { searchResult, override, prices: [{ date, price: 100, currency: 'USD' }] },
        raw: true,
      });
      expect(first.summary).toEqual({ inserted: 1, duplicates: 0, filtered: 0 });
      const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
      const initial = await SecurityPricing.findOne({ where: { securityId: security!.id } });
      expect(initial!.date.toISOString()).toBe(utcAnchor.toISOString());

      // Simulate a daily provider refresh on its canonical UTC anchor.
      await SecurityPricing.bulkCreate(
        [{ securityId: security!.id, date: utcAnchor, priceClose: '150', source: 'provider-fixture' }],
        { updateOnDuplicate: ['priceClose', 'source'] },
      );
      const second = await helpers.bulkUploadSecurityPrices({
        payload: { searchResult, override, prices: [{ date, price: 200, currency: 'USD' }] },
        raw: true,
      });
      expect(second.summary).toEqual({ inserted: 0, duplicates: 1, filtered: 0 });
      const rows = await SecurityPricing.findAll({ where: { securityId: security!.id } });
      expect(rows).toHaveLength(1);
      expect(rows[0]!.id).toBe(initial!.id);
      expect(rows[0]!.date.toISOString()).toBe(utcAnchor.toISOString());
      expect(Number(rows[0]!.priceClose)).toBe(override ? 200 : 150);
      expect(rows[0]!.source).toBe(override ? 'manual-upload' : 'provider-fixture');
    });

    it.each([false, true])('isolates daily uploads from same-day intraday rows (override=%s)', async (override) => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTINTRADAYANCHOR',
        name: 'Synthetic Intraday Anchor',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const date = day(new Date(info.newestDate));
      const { security } = await addSecurityFromSearch({ searchResult, skipPriceFetch: true });
      const intraday = [
        { date: new Date(`${date}T12:00:00.000Z`), priceClose: '75.1234567890' },
        { date: new Date(`${date}T23:59:59.999Z`), priceClose: '76.0000000001' },
      ];
      await SecurityPricing.bulkCreate(
        intraday.map((row) => ({
          ...row,
          securityId: security.id,
          priceAsOf: row.date,
          source: 'provider-fixture',
        })),
      );

      const readStored = () =>
        SecurityPricing.sequelize!.query<{
          id: string;
          date: Date;
          priceClose: string;
          priceAsOf: Date | null;
          source: string;
          createdAt: Date;
          updatedAt: Date;
        }>(
          `SELECT id, date, "priceClose"::text AS "priceClose", "priceAsOf", source, "createdAt", "updatedAt"
             FROM "SecurityPricings" WHERE "securityId" = $securityId ORDER BY date`,
          { bind: { securityId: security.id }, type: QueryTypes.SELECT },
        );
      const before = await readStored();
      expect(before.map(({ date: timestamp, priceAsOf, priceClose, source }) => ({
        date: timestamp,
        priceAsOf,
        priceClose,
        source,
      }))).toEqual(intraday.map((row) => ({
        ...row,
        priceAsOf: row.date,
        source: 'provider-fixture',
      })));

      const upload = (price: number) =>
        helpers.bulkUploadSecurityPrices({
          payload: { searchResult, override, prices: [{ date, price, currency: 'USD' }] },
          raw: true,
        });
      expect((await upload(100)).summary).toEqual({ inserted: 1, duplicates: 0, filtered: 0 });
      const inserted = await readStored();
      expect(inserted).toHaveLength(3);
      expect(inserted[0]).toMatchObject({
        date: new Date(`${date}T00:00:00.000Z`),
        priceClose: '100.0000000000',
        source: 'manual-upload',
      });
      expect(inserted.slice(1)).toEqual(before);

      expect((await upload(125.25)).summary).toEqual({ inserted: 0, duplicates: 1, filtered: 0 });
      const after = await readStored();
      expect(after).toHaveLength(3);
      expect(after.slice(1)).toEqual(before);
      if (override) {
        expect(after[0]).toMatchObject({
          id: inserted[0]!.id,
          date: inserted[0]!.date,
          priceClose: '125.2500000000',
          source: inserted[0]!.source,
          createdAt: inserted[0]!.createdAt,
        });
      } else {
        expect(after[0]).toEqual(inserted[0]);
      }
    });

    it.each([false, undefined])('should ignore duplicates when override is %s', async (override) => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTDUP',
        name: 'Test Duplicate Security',
        currencyCode: 'USD',
      });

      const exchangeRate = await ExchangeRates.findOne({
        where: {
          [Op.or]: [{ baseCode: 'USD' }, { quoteCode: 'USD' }],
        },
        order: [['date', 'DESC']],
        attributes: ['date'],
        raw: true,
      });

      if (!exchangeRate) {
        throw new Error('No exchange rates found for USD');
      }

      const testDateStr = exchangeRate.date.toISOString().split('T')[0]!;

      const prices = [{ price: 100, date: testDateStr, currency: 'USD' }];

      // First upload
      const firstResponse = await helpers.bulkUploadSecurityPrices({
        payload: { searchResult, prices },
        raw: true,
      });

      expect(firstResponse.summary.inserted).toBe(1);
      expect(firstResponse.summary.duplicates).toBe(0);

      // Second upload with same date (should be ignored)
      const secondResponse = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult,
          prices: [{ price: 200, date: testDateStr, currency: 'USD' }],
          override,
        },
        raw: true,
      });

      expect(secondResponse.summary.inserted).toBe(0);
      expect(secondResponse.summary.duplicates).toBe(1);

      // Verify original price is unchanged
      const securityPrices = await SecurityPricing.findAll({
        where: { source: 'manual-upload' },
      });

      expect(securityPrices).toHaveLength(1);
      expect(Number(securityPrices[0]!.priceClose)).toBe(100);
    });

    it.each([false, undefined])('keeps the first price for a repeated date when override is %s', async (override) => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTDUPINFILE',
        name: 'Test Repeated Date',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const date = day(new Date(info.newestDate));
      const response = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult,
          override,
          prices: [
            { date, price: 100, currency: 'USD' },
            { date, price: 200, currency: 'USD' },
          ],
        },
        raw: true,
      });
      expect(response.summary).toEqual({ inserted: 1, duplicates: 1, filtered: 0 });
      const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
      const rows = await SecurityPricing.findAll({ where: { securityId: security!.id } });
      expect(rows).toHaveLength(1);
      expect(Number(rows[0]!.priceClose)).toBe(100);
    });

    it('counts competing uploads of the same date without overwriting the winning price', async () => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTDUPCONCURRENT',
        name: 'Test Concurrent Price Upload',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const date = day(new Date(info.newestDate));

      // Establish the security first to isolate the price conflict from
      // the separate shared-security creation contract.
      await helpers.bulkUploadSecurityPrices({
        payload: { searchResult, prices: [{ date, price: 50, currency: 'USD' }] },
        raw: true,
      });
      const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
      await SecurityPricing.destroy({ where: { securityId: security!.id } });

      const prices = [100, 200];
      const responses = await Promise.all(
        prices.map((price) =>
          helpers.bulkUploadSecurityPrices({
            payload: { searchResult, override: false, prices: [{ date, price, currency: 'USD' }] },
            raw: true,
          }),
        ),
      );
      expect(responses.map(({ summary }) => summary.inserted).sort()).toEqual([0, 1]);
      expect(responses.map(({ summary }) => summary.duplicates).sort()).toEqual([0, 1]);
      expect(responses.every(({ summary }) => summary.filtered === 0)).toBe(true);
      const winner = responses.findIndex(({ summary }) => summary.inserted === 1);
      const rows = await SecurityPricing.findAll({ where: { securityId: security!.id } });
      expect(rows).toHaveLength(1);
      expect(Number(rows[0]!.priceClose)).toBe(prices[winner]);
    });

    it.each([
      { override: false, crossProvider: false },
      { override: true, crossProvider: false },
      { override: false, crossProvider: true },
    ])(
      'resolves concurrent first uploads to one security (override=$override, crossProvider=$crossProvider)',
      async ({ override, crossProvider }) => {
        const searchResult = await helpers.searchSecurityViaFmp({
          symbol: 'TESTFIRSTUPLOAD',
          name: 'Concurrent First Upload',
          currencyCode: 'USD',
        });
        const other = crossProvider
          ? { ...searchResult, providerName: SECURITY_PROVIDER.yahoo, providerSymbol: 'TESTFIRSTUPLOAD.Y' }
          : searchResult;
        // Synthetic verified search copy, not an untrusted request or live provider call.
        if (crossProvider) await rememberSearchResults({ results: [other] });

        const identity = { symbol: searchResult.symbol, currencyCode: 'USD' };
        expect(await Securities.count({ where: identity })).toBe(0);
        const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
        const date = day(new Date(info.newestDate));
        const prices = [100, 200];
        const responses = await Promise.all(
          [searchResult, other].map((result, i) =>
            helpers.bulkUploadSecurityPrices({
              payload: { searchResult: result, override, prices: [{ date, price: prices[i]!, currency: 'USD' }] },
              raw: true,
            }),
          ),
        );

        expect(responses.map(({ summary }) => summary.inserted).sort()).toEqual([0, 1]);
        expect(responses.map(({ summary }) => summary.duplicates).sort()).toEqual([0, 1]);
        expect(responses.every(({ summary }) => summary.filtered === 0)).toBe(true);
        const securities = await Securities.findAll({ where: identity });
        expect(securities).toHaveLength(1);
        expect([searchResult.providerName, other.providerName]).toContain(securities[0]!.providerName);
        const rows = await SecurityPricing.findAll({ where: { securityId: securities[0]!.id } });
        expect(rows).toHaveLength(1);
        expect(rows[0]!.date.toISOString()).toBe(`${date}T00:00:00.000Z`);
        const winner = responses.findIndex(({ summary }) => (override ? summary.duplicates : summary.inserted) === 1);
        expect(rows[0]!.priceClose.toDecimalString(10)).toBe(prices[winner]!.toFixed(10));
        expect(rows[0]!.source).toBe('manual-upload');
      },
    );

    it('releases the first-creation lock on rollback and permits a verified upload retry', async () => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTCREATEROLLBACK',
        name: 'First Creation Rollback',
        currencyCode: 'USD',
      });
      const identity = { symbol: searchResult.symbol, currencyCode: 'USD' };
      const failure = new Error('synthetic outer transaction failure');
      let rolledBackId: string | undefined;
      await expect(
        withTransaction(async () => {
          const { security } = await addSecurityFromSearch({ searchResult, skipPriceFetch: true });
          rolledBackId = security.id;
          expect(await Securities.count({ where: identity })).toBe(1);
          throw failure;
        })(),
      ).rejects.toBe(failure);
      expect(rolledBackId).toBeDefined();
      expect(await Securities.count({ where: identity })).toBe(0);

      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const date = day(new Date(info.newestDate));
      const response = await helpers.bulkUploadSecurityPrices({
        payload: { searchResult, prices: [{ date, price: 125.25, currency: 'USD' }] },
        raw: true,
      });
      expect(response.summary).toEqual({ inserted: 1, duplicates: 0, filtered: 0 });
      const securities = await Securities.findAll({ where: identity });
      expect(securities).toHaveLength(1);
      expect(securities[0]!.id).not.toBe(rolledBackId);
      const rows = await SecurityPricing.findAll({ where: { securityId: securities[0]!.id } });
      expect(rows).toHaveLength(1);
      expect(rows[0]!.priceClose.toDecimalString(10)).toBe('125.2500000000');
    });

    it.each([false, true])('preserves the existing price-write failure boundary (override=%s)', async (override) => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTPRICEWRITEFAIL',
        name: 'Price Write Failure',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const initialDate = day(new Date(info.newestDate));
      const nextDates = [1, 2].map((offset) => new Date(new Date(initialDate).getTime() + offset * 86400000));
      try {
        for (const date of nextDates) await helpers.seedUsdExchangeRates({ date, ratesPerUsd: { EUR: 1 } });
        const initial = await helpers.bulkUploadSecurityPrices({
          payload: { searchResult, prices: [{ date: initialDate, price: 50, currency: 'USD' }] },
          raw: true,
        });
        expect(initial.summary).toEqual({ inserted: 1, duplicates: 0, filtered: 0 });
        const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
        expect(security).not.toBeNull();
        const original = await SecurityPricing.findOne({ where: { securityId: security!.id } });
        expect(original).not.toBeNull();

        // Direct service invocation deliberately reaches the real DECIMAL constraint.
        // HTTP overflow rejection is already covered separately; no live data is used.
        await expect(
          bulkUploadSecurityPrices({
            searchResult,
            override,
            prices: [
              { date: day(nextDates[0]!), price: 75.25, currency: 'USD' },
              { date: day(nextDates[1]!), price: 1e10, currency: 'USD' },
            ],
          }),
        ).rejects.toMatchObject({ parent: { code: '22003' } });

        const rows = await SecurityPricing.findAll({
          where: { securityId: security!.id },
          order: [['date', 'ASC']],
        });
        expect(rows[0]!.id).toBe(original!.id);
        expect(rows[0]!.createdAt).toEqual(original!.createdAt);
        expect(rows[0]!.updatedAt).toEqual(original!.updatedAt);
        expect(rows.map((row) => ({ date: day(row.date), price: row.priceClose.toDecimalString(10) }))).toEqual([
          { date: initialDate, price: '50.0000000000' },
          ...(override ? [{ date: day(nextDates[0]!), price: '75.2500000000' }] : []),
        ]);
        expect(await Securities.count({ where: { providerSymbol: searchResult.providerSymbol } })).toBe(1);
      } finally {
        await helpers.clearExchangeRatesForDates({ dates: nextDates });
      }
    });

    it.each([false, true])(
      'preserves the exact existing-row write boundary on later failure (override=%s)',
      async (override) => {
        const searchResult = await helpers.searchSecurityViaFmp({
          symbol: 'TESTEXACTWRITEFAIL',
          name: 'Exact Price Write Failure',
          currencyCode: 'USD',
        });
        const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
        const date = day(new Date(info.newestDate));
        const nextDate = new Date(new Date(date).getTime() + 86400000);
        try {
          await helpers.seedUsdExchangeRates({ date: nextDate, ratesPerUsd: { EUR: 1 } });
          const initial = await helpers.bulkUploadSecurityPrices({
            payload: { searchResult, prices: [{ date, price: 50, currency: 'USD' }] },
            raw: true,
          });
          expect(initial.summary).toEqual({ inserted: 1, duplicates: 0, filtered: 0 });
          const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
          expect(security).not.toBeNull();

          const readStored = async () => {
            const rows = await SecurityPricing.sequelize!.query<{
              id: string;
              date: Date;
              priceClose: string;
              source: string;
              createdAt: Date;
              updatedAt: Date;
            }>(
              `SELECT id, date, "priceClose"::text AS "priceClose", source, "createdAt", "updatedAt"
                 FROM "SecurityPricings" WHERE "securityId" = $securityId`,
              { bind: { securityId: security!.id }, type: QueryTypes.SELECT },
            );
            expect(rows).toHaveLength(1);
            return rows[0]!;
          };
          const before = await readStored();
          expect(before.priceClose).toBe('50.0000000000');
          expect(before.date.toISOString()).toBe(`${date}T00:00:00.000Z`);
          expect(before.source).toBe('manual-upload');

          // One representable decimal unit, not the unresolved sub-unit rounding policy.
          // A later overflow reaches PostgreSQL directly; HTTP already rejects it.
          await expect(
            bulkUploadSecurityPrices({
              searchResult,
              override,
              prices: [
                { date, price: 1e-10, currency: 'USD' },
                { date: day(nextDate), price: 1e10, currency: 'USD' },
              ],
            }),
          ).rejects.toMatchObject({ parent: { code: '22003' } });

          const after = await readStored();
          if (override) {
            // Preserve the documented sequential upsert boundary, not whole-upload atomicity.
            expect(after).toMatchObject({
              id: before.id,
              date: before.date,
              priceClose: '0.0000000001',
              source: before.source,
              createdAt: before.createdAt,
            });
          } else {
            expect(after).toEqual(before);
          }
          expect(await Securities.count({ where: { providerSymbol: searchResult.providerSymbol } })).toBe(1);
        } finally {
          await helpers.clearExchangeRatesForDates({ dates: [nextDate] });
        }
      },
    );

    it('should override duplicates when override is true', async () => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTOVERRIDE',
        name: 'Test Override Security',
        currencyCode: 'USD',
      });

      const exchangeRate = await ExchangeRates.findOne({
        where: {
          [Op.or]: [{ baseCode: 'USD' }, { quoteCode: 'USD' }],
        },
        order: [['date', 'DESC']],
        attributes: ['date'],
        raw: true,
      });

      if (!exchangeRate) {
        throw new Error('No exchange rates found for USD');
      }

      const testDateStr = exchangeRate.date.toISOString().split('T')[0]!;

      const prices = [{ price: 100, date: testDateStr, currency: 'USD' }];

      // Override must also correctly count a brand-new row.
      const firstResponse = await helpers.bulkUploadSecurityPrices({
        payload: { searchResult, prices, override: true },
        raw: true,
      });
      expect(firstResponse.summary).toEqual({ inserted: 1, duplicates: 0, filtered: 0 });
      const original = await SecurityPricing.findOne({ where: { source: 'manual-upload' } });
      expect(original).not.toBeNull();

      // Second upload with override
      const secondResponse = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult,
          prices: [{ price: 200, date: testDateStr, currency: 'USD' }],
          override: true,
        },
        raw: true,
      });

      expect(secondResponse.summary.inserted).toBe(0);
      expect(secondResponse.summary.duplicates).toBe(1);

      // Verify price was updated
      const securityPrices = await SecurityPricing.findAll({
        where: { source: 'manual-upload' },
      });

      expect(securityPrices).toHaveLength(1);
      expect(Number(securityPrices[0]!.priceClose)).toBe(200);
      expect(securityPrices[0]!.id).toBe(original!.id);
      expect(securityPrices[0]!.createdAt).toEqual(original!.createdAt);
    });

    it('counts repeated dates in override mode and keeps the existing last-write behavior', async () => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTOVERRIDEINFILE',
        name: 'Test Repeated Override Date',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const date = day(new Date(info.newestDate));
      const response = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult,
          override: true,
          prices: [
            { date, price: 100, currency: 'USD' },
            { date, price: 200, currency: 'USD' },
          ],
        },
        raw: true,
      });
      expect(response.summary).toEqual({ inserted: 1, duplicates: 1, filtered: 0 });
      const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
      const rows = await SecurityPricing.findAll({ where: { securityId: security!.id } });
      expect(rows).toHaveLength(1);
      expect(Number(rows[0]!.priceClose)).toBe(200);
    });

    it('filters dates strictly outside the available rate range while retaining both inclusive boundaries', async () => {
      const searchResult = await helpers.searchSecurityViaFmp({
        symbol: 'TESTFILTER',
        name: 'Test Filter Security',
        currencyCode: 'USD',
      });
      const info = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' }, raw: true });
      const oldest = new Date(info.oldestDate);
      const newest = new Date(info.newestDate);
      const before = new Date(oldest.getTime() - 86400000);
      const after = new Date(newest.getTime() + 86400000);
      // The test database may have only one valid date.
      const validDates = [...new Set([day(oldest), day(newest)])];
      const valid = validDates.map((date, i) => ({ date, price: 100 + i, currency: 'USD' }));
      const response = await helpers.bulkUploadSecurityPrices({
        payload: {
          searchResult,
          autoFilter: true,
          prices: [
            { date: day(before), price: 10, currency: 'USD' },
            ...valid,
            { date: day(after), price: 999, currency: 'USD' },
          ],
        },
        raw: true,
      });
      expect(response.summary).toEqual({ inserted: valid.length, duplicates: 0, filtered: 2 });
      expect(day(new Date(response.newOldestDate!))).toBe(validDates[0]);
      expect(day(new Date(response.newNewestDate!))).toBe(validDates.at(-1));
      const security = await Securities.findOne({ where: { providerSymbol: searchResult.providerSymbol } });
      const rows = await SecurityPricing.findAll({
        where: { securityId: security!.id, source: 'manual-upload' },
        order: [['date', 'ASC']],
      });
      expect(rows.map((row) => ({ date: day(new Date(row.date)), price: Number(row.priceClose) }))).toEqual(
        valid.map(({ date, price }) => ({ date, price })),
      );
    });
  });
});

describe('POST /investments/securities/price-upload-info', () => {
  let originalAdminUsers: string | undefined;

  beforeEach(async () => {
    originalAdminUsers = process.env.ADMIN_USERS;
    process.env.ADMIN_USERS = 'test1';
  });

  afterEach(() => {
    if (originalAdminUsers !== undefined) {
      process.env.ADMIN_USERS = originalAdminUsers;
    } else {
      delete process.env.ADMIN_USERS;
    }
  });

  describe('Authorization', () => {
    it('enforces the admin guard', async () => {
      delete process.env.ADMIN_USERS;
      const unconfigured = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' } });
      expect(unconfigured.statusCode).toBe(ERROR_CODES.Unauthorized);

      process.env.ADMIN_USERS = 'admin-user';
      const nonAdmin = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' } });
      expect(nonAdmin.statusCode).toBe(ERROR_CODES.Unauthorized);

      process.env.ADMIN_USERS = 'test1';
      const admin = await helpers.getPriceUploadInfo({ payload: { currencyCode: 'USD' } });
      expect(admin.statusCode).not.toBe(ERROR_CODES.Unauthorized);
    }, 30000);
  });

  describe('Validation', () => {
    it('should validate currency code length', async () => {
      const response = await helpers.getPriceUploadInfo({
        payload: { currencyCode: 'US' },
      });

      expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
    });

    it('should return error for currency with no exchange rates', async () => {
      // Valid ISO code with no exchange rates seeded, so the request passes
      // schema validation and fails deeper on the missing rate lookup.
      const response = await helpers.getPriceUploadInfo({
        payload: { currencyCode: 'SSP' },
      });

      expect(response.statusCode).toBe(ERROR_CODES.NotFoundError);
    });
  });

  describe('Success', () => {
    it('should return date range for valid currency', async () => {
      const response = await helpers.getPriceUploadInfo({
        payload: { currencyCode: 'USD' },
        raw: true,
      });

      expect(response.oldestDate).toBeTruthy();
      expect(response.newestDate).toBeTruthy();
      expect(response.currencyCode).toBe('USD');
      const expectedMinDate = exchangeRateProviderRegistry.getEarliestHistoricalDate();
      expect(expectedMinDate).not.toBeNull();
      expect(startOfDay(new Date(response.minAllowedDate))).toEqual(startOfDay(expectedMinDate!));

      // Verify dates are in correct order
      expect(new Date(response.oldestDate).getTime()).toBeLessThanOrEqual(new Date(response.newestDate).getTime());
    });

    it('should return consistent date range across multiple calls', async () => {
      const firstResponse = await helpers.getPriceUploadInfo({
        payload: { currencyCode: 'USD' },
        raw: true,
      });

      const secondResponse = await helpers.getPriceUploadInfo({
        payload: { currencyCode: 'USD' },
        raw: true,
      });

      expect(firstResponse.oldestDate).toEqual(secondResponse.oldestDate);
      expect(firstResponse.newestDate).toEqual(secondResponse.newestDate);
    });
  });
});
