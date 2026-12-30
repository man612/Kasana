import { ASSET_CLASS, SECURITY_PROVIDER, SecuritySearchResult } from '@bt/shared/types/investments';
import { currencyCode } from '@common/lib/zod/custom-types';
import { z } from 'zod';

/** A search hit as `POST /investments/holding` takes it; `search_securities` returns items that satisfy it. */
export const SecuritySearchResultSchema = z.object({
  symbol: z.string(),
  providerSymbol: z.string(),
  priceSourceSymbol: z.string().trim().min(1).max(255).optional(),
  name: z.string(),
  assetClass: z.nativeEnum(ASSET_CLASS),
  providerName: z.nativeEnum(SECURITY_PROVIDER),
  exchangeAcronym: z.string().optional(),
  exchangeMic: z.string().optional(),
  exchangeName: z.string().optional(),
  currencyCode: currencyCode(),
  cryptoCurrencyCode: z.string().optional(),
  cusip: z.string().optional(),
  isin: z.string().optional(),
  logoUrl: z.string().nullable().optional(),
  matchType: z.enum(['exact', 'partial']).optional(),
  marketCapRank: z.number().nullable().optional(),
}) satisfies z.ZodType<SecuritySearchResult>;

// Manual price uploads have never accepted a price-source alias. Keep stripping it.
export const bulkUploadSecuritySearchResultSchema = SecuritySearchResultSchema.omit({ priceSourceSymbol: true });
