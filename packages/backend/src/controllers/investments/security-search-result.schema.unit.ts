import { ASSET_CLASS, SECURITY_PROVIDER } from '@bt/shared/types/investments';
import { describe, expect, it } from '@jest/globals';

import { createHoldingBodySchema, SecuritySearchResultSchema } from './holdings/schemas';
import { bulkUploadSecuritySearchResultSchema } from './security-search-result.schema';

const hit = {
  symbol: 'SYN',
  providerSymbol: 'SYN',
  name: 'Synthetic security',
  assetClass: ASSET_CLASS.stocks,
  providerName: SECURITY_PROVIDER.yahoo,
  currencyCode: 'IDR',
  logoUrl: null,
  marketCapRank: null,
};
const portfolioId = '00000000-0000-4000-8000-000000000001';
const securityId = '00000000-0000-4000-8000-000000000002';

describe('security search result request boundaries', () => {
  it('retains the common search result fields and strips unrelated fields', () => {
    for (const schema of [SecuritySearchResultSchema, bulkUploadSecuritySearchResultSchema]) {
      expect(schema.parse({ ...hit, userId: 99 })).toEqual(hit);
      expect(schema.safeParse({ ...hit, providerName: 'unknown' }).success).toBe(false);
      expect(schema.safeParse({ ...hit, name: undefined }).success).toBe(false);
    }
  });

  it('keeps price-source aliases specific to holding creation', () => {
    expect(SecuritySearchResultSchema.parse({ ...hit, priceSourceSymbol: ' ALT ' })).toEqual({
      ...hit,
      priceSourceSymbol: 'ALT',
    });
    for (const priceSourceSymbol of [' ', 'x'.repeat(256), 123]) {
      expect(SecuritySearchResultSchema.safeParse({ ...hit, priceSourceSymbol }).success).toBe(false);
      expect(bulkUploadSecuritySearchResultSchema.parse({ ...hit, priceSourceSymbol })).toEqual(hit);
    }
  });

  it('preserves the exactly-one holding input rule', () => {
    expect(createHoldingBodySchema.parse({ portfolioId, securityId })).toEqual({ portfolioId, securityId });
    expect(createHoldingBodySchema.parse({ portfolioId, searchResult: hit })).toEqual({
      portfolioId,
      searchResult: hit,
    });
    expect(createHoldingBodySchema.safeParse({ portfolioId, securityId, searchResult: hit }).success).toBe(false);
    expect(createHoldingBodySchema.safeParse({ portfolioId }).success).toBe(false);
  });
});
