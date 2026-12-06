import { describe, expect, it } from '@jest/globals';

import { buildValuationDegraded } from './build-valuation-degraded';

describe('buildValuationDegraded', () => {
  const securities = [{ securityId: 'synthetic-security', symbol: 'TEST', name: 'Synthetic' }];
  const currencies = ['IDR', 'EUR'];

  it('omits the whole warning when neither degradation occurred', () => {
    expect(buildValuationDegraded({ unpricedSecurities: [], fxFallbackCurrencies: [] })).toBeUndefined();
  });

  it('omits empty FX warnings but preserves the exact security records', () => {
    const result = buildValuationDegraded({ unpricedSecurities: securities, fxFallbackCurrencies: [] });
    expect(result).toStrictEqual({ unpricedSecurities: securities });
    expect(result?.unpricedSecurities).toBe(securities);
  });

  it('omits empty security warnings but preserves currency ordering', () => {
    const result = buildValuationDegraded({ unpricedSecurities: [], fxFallbackCurrencies: currencies });
    expect(result).toStrictEqual({ fxFallbackCurrencies: currencies });
    expect(result?.fxFallbackCurrencies).toBe(currencies);
  });

  it('keeps both independent warnings when both occurred', () => {
    expect(buildValuationDegraded({ unpricedSecurities: securities, fxFallbackCurrencies: currencies })).toStrictEqual({
      unpricedSecurities: securities,
      fxFallbackCurrencies: currencies,
    });
  });
});
