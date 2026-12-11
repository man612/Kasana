import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { ValidationError } from '@js/errors';
import * as UsersCurrencies from '@models/users-currencies.model';

import { getUserBaseCurrencyCode } from './get-user-base-currency-code';

jest.mock('@models/users-currencies.model', () => ({ getCurrency: jest.fn() }));
jest.mock('@i18n/index', () => ({ t: ({ key }: { key: string }) => key }));

const getCurrency = jest.mocked(UsersCurrencies.getCurrency);
type CurrencyRow = Awaited<ReturnType<typeof UsersCurrencies.getCurrency>>;
const row = (code: string) => ({ currency: { code } }) as CurrencyRow;

describe('getUserBaseCurrencyCode', () => {
  beforeEach(() => {
    getCurrency.mockReset();
  });

  it('queries once for the requested user and projects the currency code', async () => {
    getCurrency.mockResolvedValueOnce(row('IDR'));
    await expect(getUserBaseCurrencyCode({ userId: 42 })).resolves.toBe('IDR');
    expect(getCurrency).toHaveBeenCalledTimes(1);
    expect(getCurrency).toHaveBeenCalledWith({ userId: 42, isDefaultCurrency: true });
  });

  it('keeps users and repeated lookups independent without caching', async () => {
    getCurrency.mockResolvedValueOnce(row('IDR')).mockResolvedValueOnce(row('USD')).mockResolvedValueOnce(row('EUR'));
    await expect(getUserBaseCurrencyCode({ userId: 42 })).resolves.toBe('IDR');
    await expect(getUserBaseCurrencyCode({ userId: 73 })).resolves.toBe('USD');
    await expect(getUserBaseCurrencyCode({ userId: 42 })).resolves.toBe('EUR');
    expect(getCurrency.mock.calls).toEqual([
      [{ userId: 42, isDefaultCurrency: true }],
      [{ userId: 73, isDefaultCurrency: true }],
      [{ userId: 42, isDefaultCurrency: true }],
    ]);
  });

  it('throws the existing typed validation error when the default row is missing', async () => {
    // The model overload claims non-null, but findOne returns null for incomplete onboarding.
    getCurrency.mockResolvedValueOnce(null as unknown as CurrencyRow);
    const result = getUserBaseCurrencyCode({ userId: 42 });
    await expect(result).rejects.toBeInstanceOf(ValidationError);
    await expect(result).rejects.toMatchObject({ httpCode: 422, message: 'currencies.cannotFindForRefAmount' });
    expect(getCurrency).toHaveBeenCalledTimes(1);
    expect(getCurrency).toHaveBeenCalledWith({ userId: 42, isDefaultCurrency: true });
  });

  it('propagates the original database rejection without retrying', async () => {
    const error = new Error('synthetic database failure');
    getCurrency.mockRejectedValueOnce(error);
    await expect(getUserBaseCurrencyCode({ userId: 73 })).rejects.toBe(error);
    expect(getCurrency).toHaveBeenCalledTimes(1);
    expect(getCurrency).toHaveBeenCalledWith({ userId: 73, isDefaultCurrency: true });
  });
});
