import { ACCOUNT_TYPES } from '@bt/shared/types';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import * as Currencies from '@models/currencies.model';
import { updateTransactions } from '@models/transactions-query';
import * as Transactions from '@models/transactions.model';
import * as UsersCurrencies from '@models/users-currencies.model';

import { getCurrencyInUseBlockers } from './currencies/get-currency-in-use-blockers';
import { revalueAccountsInCurrencies } from './user-exchange-rate/revalue-accounts-in-currencies';
import { deleteUserCurrency, editUserCurrency, setDefaultUserCurrency } from './user.service';

jest.mock('@i18n/index', () => ({
  t: ({ key, variables }: { key: string; variables?: { currencyCode?: string } }) =>
    [key, variables?.currencyCode].filter(Boolean).join(':'),
}));
jest.mock('@models/currencies.model', () => ({ getCurrency: jest.fn() }));
jest.mock('@models/transactions-query', () => ({ updateTransactions: jest.fn() }));
jest.mock('@models/transactions.model', () => ({ updateTransactions: jest.fn() }));
jest.mock('@models/users-currencies.model', () => ({
  getCurrency: jest.fn(),
  updateCurrency: jest.fn(),
  updateCurrencies: jest.fn(),
  deleteCurrency: jest.fn(),
}));
jest.mock('@models/users.model', () => ({}));
jest.mock('./common/with-transaction', () => ({ withTransaction: (callback: unknown) => callback }));
jest.mock('./currencies/add-user-currency', () => ({ addUserCurrencies: jest.fn() }));
jest.mock('./currencies/get-currency-in-use-blockers', () => ({ getCurrencyInUseBlockers: jest.fn() }));
jest.mock('./currencies/idr-beta-policy', () => ({ enforceBetaIdrCurrency: jest.fn() }));
jest.mock('./user-exchange-rate/revalue-accounts-in-currencies', () => ({ revalueAccountsInCurrencies: jest.fn() }));

const owned = { userId: 73, currencyCode: 'JPY' };
const getCurrency = UsersCurrencies.getCurrency as unknown as jest.Mock<
  (query: typeof owned) => Promise<Awaited<ReturnType<typeof UsersCurrencies.getCurrency>> | null>
>;
const connected = { liveRateUpdate: false, isDefaultCurrency: false } as NonNullable<
  Awaited<ReturnType<typeof UsersCurrencies.getCurrency>>
>;

beforeEach(() => {
  jest.resetAllMocks();
});

describe('connected owner currency write boundary', () => {
  it.each([
    { verb: 'edit', run: () => editUserCurrency({ ...owned, liveRateUpdate: true }) },
    { verb: 'set default', run: () => setDefaultUserCurrency(owned) },
    { verb: 'remove', run: () => deleteUserCurrency(owned) },
  ])('rejects an unconnected currency before any $verb side effects', async ({ run }) => {
    getCurrency.mockResolvedValue(null);
    await expect(run()).rejects.toThrow('userCurrencies.currencyNotExist:JPY');
    expect(getCurrency).toHaveBeenCalledTimes(1);
    expect(getCurrency).toHaveBeenCalledWith(owned);
    for (const operation of [
      UsersCurrencies.updateCurrencies,
      UsersCurrencies.updateCurrency,
      UsersCurrencies.deleteCurrency,
      getCurrencyInUseBlockers,
      revalueAccountsInCurrencies,
      updateTransactions,
      Transactions.updateTransactions,
    ]) {
      expect(operation).not.toHaveBeenCalled();
    }
  });

  it('edits and revalues only when the connected live-rate setting changes', async () => {
    getCurrency.mockResolvedValue(connected);
    await editUserCurrency({ ...owned, liveRateUpdate: false });
    expect(revalueAccountsInCurrencies).not.toHaveBeenCalled();
    await editUserCurrency({ ...owned, liveRateUpdate: true });
    expect(UsersCurrencies.updateCurrency).toHaveBeenLastCalledWith({
      ...owned,
      exchangeRate: undefined,
      liveRateUpdate: true,
    });
    expect(revalueAccountsInCurrencies).toHaveBeenCalledWith({
      userId: 73,
      pairs: [{ baseCode: 'JPY', quoteCode: 'JPY' }],
    });
    expect(UsersCurrencies.updateCurrencies).not.toHaveBeenCalled();
    expect(UsersCurrencies.deleteCurrency).not.toHaveBeenCalled();
  });

  it('keeps default restamping distinct from edit and removal', async () => {
    getCurrency.mockResolvedValue(connected);
    jest
      .mocked(Currencies.getCurrency)
      .mockResolvedValue({ code: 'JPY' } as NonNullable<Awaited<ReturnType<typeof Currencies.getCurrency>>>);
    await setDefaultUserCurrency(owned);
    expect(UsersCurrencies.updateCurrencies).toHaveBeenCalledWith({ userId: 73, isDefaultCurrency: false });
    expect(UsersCurrencies.updateCurrency).toHaveBeenCalledWith({ ...owned, isDefaultCurrency: true });
    expect(Transactions.updateTransactions).toHaveBeenCalledWith(
      { refCurrencyCode: 'JPY' },
      { userId: 73, accountType: ACCOUNT_TYPES.system },
    );
    expect(revalueAccountsInCurrencies).not.toHaveBeenCalled();
    expect(UsersCurrencies.deleteCurrency).not.toHaveBeenCalled();
  });

  it('models a guarded deletion without touching another tenant or changing the default', async () => {
    getCurrency.mockResolvedValue(connected);
    jest.mocked(getCurrencyInUseBlockers).mockResolvedValue([]);
    await deleteUserCurrency(owned);
    expect(getCurrencyInUseBlockers).toHaveBeenCalledWith(owned);
    expect(updateTransactions).toHaveBeenCalledWith({
      planned: 'include',
      access: { creator: 73 },
      balanceAdjustments: 'include',
      where: { originalCurrencyCode: 'JPY' },
      values: { originalAmount: null, originalCurrencyCode: null },
      paranoid: false,
    });
    expect(UsersCurrencies.deleteCurrency).toHaveBeenCalledWith(owned);
    expect(UsersCurrencies.updateCurrencies).not.toHaveBeenCalled();
    expect(revalueAccountsInCurrencies).not.toHaveBeenCalled();
  });
});
