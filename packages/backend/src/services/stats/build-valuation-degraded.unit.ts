import { describe, expect, it } from '@jest/globals';

import { buildUnpricedSecurityLabels, buildValuationDegraded } from './build-valuation-degraded';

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

describe('buildUnpricedSecurityLabels', () => {
  const labelsById = new Map([
    ['priced', { symbol: 'PRICED', name: 'No warning' }],
    ['second', { symbol: 'TWO', name: null }],
    ['first', { symbol: '', name: 'Original label' }],
  ]);

  it('preserves encounter order, exact identity and null or empty labels', () => {
    const securityIds = new Set(['second', 'missing', 'first', 'second']);
    const unpricedSecurities = buildUnpricedSecurityLabels({ securityIds, labelsById });

    expect(unpricedSecurities).toStrictEqual([
      { securityId: 'second', symbol: 'TWO', name: null },
      { securityId: 'missing', symbol: null, name: null },
      { securityId: 'first', symbol: '', name: 'Original label' },
    ]);
    expect(buildValuationDegraded({ unpricedSecurities, fxFallbackCurrencies: [] })).toStrictEqual({
      unpricedSecurities,
    });
  });

  it('does not emit a warning when all holdings priced', () => {
    const unpricedSecurities = buildUnpricedSecurityLabels({ securityIds: new Set(), labelsById });

    expect(unpricedSecurities).toStrictEqual([]);
    expect(buildValuationDegraded({ unpricedSecurities, fxFallbackCurrencies: [] })).toBeUndefined();
  });
});
