import { ASSET_CLASS } from '@bt/shared/types/investments';
import { sleep } from '@common/helpers';
import { afterEach, beforeEach, describe, expect, it, jest } from '@jest/globals';
import { endOfDay, startOfDay } from 'date-fns';

import { AlphaVantageDataProvider } from './alphavantage-provider';
import { toProviderSymbol } from './base-provider';
import { FmpDataProvider } from './fmp-provider';

jest.mock('alphavantage', () => ({ __esModule: true, default: jest.fn() }));
jest.mock('./clients', () => ({ FmpClient: jest.fn() }));
jest.mock('@js/utils', () => ({ logger: { info: jest.fn(), warn: jest.fn(), error: jest.fn() } }));
jest.mock('@common/helpers', () => ({ sleep: jest.fn() }));

const start = new Date(2026, 1, 12, 11, 20);
const end = new Date(2026, 1, 15, 18, 50);
const origin = 1_000_000;
let now = origin;

const rows = (n: number) =>
  Array.from({ length: n }, (_, i) => ({
    securityId: `security-${i}`,
    symbol: `display-${i}`,
    providerSymbol: toProviderSymbol(`native-${i}`),
    assetClass: ASSET_CLASS.stocks,
  }));

beforeEach(() => {
  now = origin;
  jest.spyOn(Date, 'now').mockImplementation(() => now);
  jest
    .mocked(sleep)
    .mockReset()
    .mockImplementation(async ({ ms }) => {
      now += ms;
    });
});

afterEach(() => {
  jest.restoreAllMocks();
});

describe.each([
  { name: 'Alpha Vantage', make: () => new AlphaVantageDataProvider('synthetic'), cap: 25, normalize: true },
  { name: 'FMP', make: () => new FmpDataProvider('synthetic'), cap: 250, normalize: false },
])('$name bulk replay pace', ({ make, cap, normalize }) => {
  it('paces attempts including failed or empty symbols and preserves provider date/ID mapping', async () => {
    const provider = make();
    const callsAt: number[] = [];
    const price = jest.spyOn(provider, 'getHistoricalPrices').mockImplementation(async (providerSymbol) => {
      callsAt.push(now - origin);
      if (providerSymbol === toProviderSymbol('native-0')) throw new Error('synthetic missing symbol');
      if (providerSymbol === toProviderSymbol('native-1')) return [];
      return [{ providerSymbol, date: end, priceClose: 42, priceAsOf: end, providerName: provider.providerName }];
    });
    const result = await provider.fetchPricesForSecurities(rows(7), end, { startDate: start });

    expect(callsAt).toEqual([0, 12_000, 24_000, 36_000, 48_000, 109_000, 121_000]);
    expect(jest.mocked(sleep).mock.calls.map(([{ ms }]) => ms)).toEqual([
      12_000, 12_000, 12_000, 12_000, 61_000, 12_000,
    ]);
    expect(price).toHaveBeenNthCalledWith(1, toProviderSymbol('native-0'), {
      startDate: normalize ? startOfDay(start) : start,
      endDate: normalize ? endOfDay(end) : end,
    });
    expect([...result.keys()]).toEqual(['security-2', 'security-3', 'security-4', 'security-5', 'security-6']);
    expect(result.get('security-2')?.[0]).toMatchObject({ securityId: 'security-2', priceClose: 42 });
  });

  it('preserves its own cap and resets pacing for the next independent batch', async () => {
    const provider = make();
    const price = jest.spyOn(provider, 'getHistoricalPrices').mockResolvedValue([]);
    await provider.fetchPricesForSecurities(rows(cap + 2), end);
    expect(price).toHaveBeenCalledTimes(cap);

    price.mockClear();
    jest.mocked(sleep).mockClear();
    await expect(provider.fetchPricesForSecurities([], end)).resolves.toEqual(new Map());
    expect(price).not.toHaveBeenCalled();
    await provider.fetchPricesForSecurities(rows(1), end);
    expect(price).toHaveBeenCalledTimes(1);
    expect(sleep).not.toHaveBeenCalled();
  });

  it('does not add another wait when the previous attempt already covered the batch pause', async () => {
    const provider = make();
    let attempts = 0;
    jest.spyOn(provider, 'getHistoricalPrices').mockImplementation(async () => {
      attempts++;
      if (attempts === 5) now += 62_000;
      return [];
    });
    await provider.fetchPricesForSecurities(rows(6), end);
    expect(jest.mocked(sleep).mock.calls.map(([{ ms }]) => ms)).toEqual([12_000, 12_000, 12_000, 12_000]);
  });
});
