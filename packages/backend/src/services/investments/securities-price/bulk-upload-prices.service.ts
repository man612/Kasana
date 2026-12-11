import type { SecuritySearchResult } from '@bt/shared/types';
import { ValidationError } from '@js/errors';
import ExchangeRates from '@models/exchange-rates.model';
import SecurityPricing from '@models/investments/security-pricing.model';
import { exchangeRateProviderRegistry } from '@services/exchange-rates/providers';
import { Op, QueryTypes } from 'sequelize';

import { addSecurityFromSearch } from '../securities/add-from-search.service';
import { startOfDayUtc } from './pricing-anchor';

interface bulkUploadSecurityPrices {
  searchResult: SecuritySearchResult;
  prices: {
    price: number;
    date: string;
    currency: string;
  }[];
  autoFilter?: boolean;
  override?: boolean;
}

// Fallback date if no providers are registered (should not happen in practice)
const FALLBACK_MIN_DATE = new Date('1999-01-04');
// PostgreSQL DECIMAL(20, 10) rounds positive ties away from zero. A half
// storage unit rounds up to 0.0000000001; smaller positives become zero.
const MIN_NONZERO_UPLOAD_PRICE = 5e-11;

function getMinAllowedDate(): Date {
  return exchangeRateProviderRegistry.getEarliestHistoricalDate() ?? FALLBACK_MIN_DATE;
}

export const bulkUploadSecurityPrices = async (params: bulkUploadSecurityPrices) => {
  const { searchResult, prices, autoFilter = false, override = false } = params;

  // Check the whole submitted batch before filtering dates, creating a
  // security, or writing any price (including sequential override writes).
  const tinyPriceIndex = prices.findIndex(({ price }) => price > 0 && price < MIN_NONZERO_UPLOAD_PRICE);
  if (tinyPriceIndex !== -1) {
    throw new ValidationError({
      message: `Price on row ${tinyPriceIndex + 1} (${prices[tinyPriceIndex]!.date}) would round to zero. Enter a price of at least 0.00000000005.`,
    });
  }

  // Get or create the security from search result (skip price fetch - we're uploading them manually)
  const { security } = await addSecurityFromSearch({ searchResult, skipPriceFetch: true });
  const securityId = security.id;

  // Validate all prices match security's currency
  const invalidCurrency = prices.find((p) => p.currency !== security.currencyCode);
  if (invalidCurrency) {
    throw new ValidationError({
      message: `All prices must be in security's currency (${security.currencyCode}). Found ${invalidCurrency.currency}.`,
    });
  }

  // Get available exchange rate date range
  const minAllowedDate = getMinAllowedDate();
  const oldestRate = await ExchangeRates.findOne({
    where: {
      [Op.or]: [{ baseCode: security.currencyCode }, { quoteCode: security.currencyCode }],
      date: {
        [Op.gte]: minAllowedDate,
      },
    },
    order: [['date', 'ASC']],
    attributes: ['date'],
    raw: true,
  });

  const newestRate = await ExchangeRates.findOne({
    where: {
      [Op.or]: [{ baseCode: security.currencyCode }, { quoteCode: security.currencyCode }],
    },
    order: [['date', 'DESC']],
    attributes: ['date'],
    raw: true,
  });

  if (!oldestRate || !newestRate) {
    throw new ValidationError({
      message: `No exchange rates found for currency ${security.currencyCode}. Cannot upload prices for this security.`,
    });
  }

  // Compare the uploaded day using the same UTC anchor as the persisted row.
  const oldestAllowedDate = startOfDayUtc(new Date(Math.max(minAllowedDate.getTime(), oldestRate.date.getTime())));
  const newestAllowedDate = startOfDayUtc(newestRate.date);

  // Filter or validate dates
  let filteredPrices = prices;
  let filteredCount = 0;

  if (autoFilter) {
    // Auto-filter dates outside range
    filteredPrices = prices.filter((p) => {
      const priceDate = startOfDayUtc(new Date(p.date));
      const isValid = priceDate >= oldestAllowedDate && priceDate <= newestAllowedDate;
      if (!isValid) filteredCount++;
      return isValid;
    });
  } else {
    // Validate all dates are within range
    const invalidDate = prices.find((p) => {
      const priceDate = startOfDayUtc(new Date(p.date));
      return priceDate < oldestAllowedDate || priceDate > newestAllowedDate;
    });

    if (invalidDate) {
      throw new ValidationError({
        message: `Date ${invalidDate.date} is outside available exchange rate range (${oldestRate.date.toISOString().split('T')[0]} to ${newestRate.date.toISOString().split('T')[0]})`,
      });
    }
  }

  if (filteredPrices.length === 0) {
    throw new ValidationError({
      message: 'No valid prices to upload after filtering',
    });
  }

  // Prepare data for bulk insert
  const pricingData = filteredPrices.map((p) => ({
    securityId,
    // Match provider daily rows and the unique security/date index, independent of server TZ.
    date: startOfDayUtc(new Date(p.date)),
    priceClose: p.price.toString(),
    source: 'manual-upload',
  }));

  // Insert/upsert
  let insertedCount = 0;
  let duplicatesCount = 0;

  if (override) {
    // Upsert mode - update existing records
    for (const data of pricingData) {
      // PostgreSQL's Sequelize upsert created flag is always null. Generate the
      // candidate primary key using the model default and compare it with the
      // ID returned by the atomic upsert. Never replace an existing row's ID.
      const id = SecurityPricing.build(data).id;
      const [stored] = await SecurityPricing.upsert(
        { ...data, id },
        { conflictFields: ['securityId', 'date'], fields: ['priceClose', 'source'], returning: true },
      );
      if (stored.id === id) {
        insertedCount++;
      } else {
        duplicatesCount++;
      }
    }
  } else {
    // Keep the first proposed price per timestamp when override is off.
    // The unique index, not a preceding SELECT, decides whether it is new.
    const byDate = new Map<string, { id: string; date: string; priceClose: string }>();
    for (const data of pricingData) {
      const date = data.date.toISOString();
      if (!byDate.has(date)) {
        byDate.set(date, { id: SecurityPricing.build(data).id, date, priceClose: data.priceClose });
      }
    }

    // Sequelize bulkCreate returns input-shaped instances even when conflicts
    // are ignored. Count the actual rows returned by PostgreSQL instead.
    const [result] = await SecurityPricing.sequelize!.query<{ count: number }>(
      `WITH inserted AS (
         INSERT INTO "SecurityPricings" ("id", "securityId", "date", "priceClose", "source", "createdAt", "updatedAt")
         SELECT p.id, $securityId::uuid, p.date, p."priceClose", 'manual-upload', $now::timestamptz, $now::timestamptz
         FROM jsonb_to_recordset($rows::jsonb) AS p(id uuid, date timestamptz, "priceClose" numeric)
         ORDER BY p.date
         ON CONFLICT ("securityId", "date") DO NOTHING
         RETURNING id
       )
       SELECT count(*)::integer AS count FROM inserted`,
      {
        bind: { securityId, rows: JSON.stringify([...byDate.values()]), now: new Date().toISOString() },
        type: QueryTypes.SELECT,
      },
    );
    insertedCount = result!.count;
    duplicatesCount = pricingData.length - insertedCount;
  }

  // Get new oldest/newest dates for this security
  const oldestPrice = await SecurityPricing.findOne({
    where: { securityId },
    order: [['date', 'ASC']],
    attributes: ['date'],
    raw: true,
  });

  const newestPrice = await SecurityPricing.findOne({
    where: { securityId },
    order: [['date', 'DESC']],
    attributes: ['date'],
    raw: true,
  });

  return {
    newOldestDate: oldestPrice?.date || null,
    newNewestDate: newestPrice?.date || null,
    summary: {
      inserted: insertedCount,
      duplicates: duplicatesCount,
      filtered: filteredCount,
    },
  };
};
