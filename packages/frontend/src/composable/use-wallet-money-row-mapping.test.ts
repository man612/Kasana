import type { BudgetBakersWalletAccountMapping, CategoryMappingConfig, MsMoneyAccountMapping } from '@bt/shared/types';
import { describe, expect, it } from 'vitest';
import { computed, ref } from 'vue';

import { type WalletMoneyAccountFormMapping, useWalletMoneyRowMapping } from './use-wallet-money-row-mapping';

const ACCOUNT = '  Savings: EUR (2)  ';
const CATEGORY = 'Auto:Gas';

function setup(currencyCode = 'EUR') {
  const accountMapping = ref<WalletMoneyAccountFormMapping>({});
  const categoryMapping = ref<CategoryMappingConfig>({});
  const currencies = ref(new Map([[ACCOUNT, currencyCode]]));
  const actions = useWalletMoneyRowMapping({
    accountMapping,
    categoryMapping,
    toCreateAccount: (name) => ({
      action: 'create-new',
      currencyCode: currencies.value.get(name) ?? '',
      currentBalance: null,
    }),
  });
  return { accountMapping, categoryMapping, currencies, ...actions };
}

describe('useWalletMoneyRowMapping', () => {
  it('retains a live create-new row and distinct decimal, zero and null wire values', () => {
    const mapping = setup();
    const accounts = mapping.accountMapping.value;
    mapping.setAccountAction({ name: ACCOUNT, action: 'create-new' });
    const row = accounts[ACCOUNT];
    expect(row).toEqual({ action: 'create-new', currencyCode: 'EUR', currentBalance: null });
    const balance = computed(() => {
      const entry = mapping.accountMapping.value[ACCOUNT];
      return entry?.action === 'create-new' ? entry.currentBalance : undefined;
    });
    expect(balance.value).toBeNull();
    for (const currentBalance of [12.34, -0.25, 0, null]) {
      mapping.setAccountCurrentBalance({ name: ACCOUNT, currentBalance });
      expect(mapping.accountMapping.value).toBe(accounts);
      expect(accounts[ACCOUNT]).toBe(row);
      expect(balance.value).toBe(currentBalance);
      const wallet: BudgetBakersWalletAccountMapping = mapping.toWireAccountMapping();
      const money: MsMoneyAccountMapping = mapping.toWireAccountMapping();
      const expected = { [ACCOUNT]: { action: 'create-new', currencyCode: 'EUR', currentBalance } };
      expect(wallet).toEqual(expected);
      expect(money).toEqual(expected);
      expect(JSON.parse(JSON.stringify(wallet))).toEqual(expected);
      expect(wallet).not.toBe(accounts);
      expect(wallet[ACCOUNT]).toBe(row);
    }
    mapping.setAccountAction({ name: ACCOUNT, action: 'skip' });
    const skipped = accounts[ACCOUNT];
    mapping.setAccountCurrentBalance({ name: ACCOUNT, currentBalance: 99 });
    mapping.setAccountCurrentBalance({ name: 'absent', currentBalance: 0 });
    expect(mapping.toWireAccountMapping()).toEqual({ [ACCOUNT]: { action: 'skip' } });
    expect(mapping.toWireAccountMapping()[ACCOUNT]).toBe(skipped);
    expect(Object.keys(accounts)).toEqual([ACCOUNT]);
    mapping.setAccountAction({ name: ACCOUNT, action: 'create-new' });
    expect(accounts[ACCOUNT]).toEqual({ action: 'create-new', currencyCode: 'EUR', currentBalance: null });
  });

  it('rejects an unset or cleared account link with the original error, and serializes a chosen target', () => {
    const mapping = setup();
    const message = `Account "${ACCOUNT}" is set to link to an existing account but no target was selected.`;
    mapping.setAccountAction({ name: ACCOUNT, action: 'link-existing' });
    expect(mapping.accountMapping.value[ACCOUNT]).toStrictEqual({ action: 'link-existing', accountId: undefined });
    expect(mapping.toWireAccountMapping).toThrow(message);
    mapping.setAccountTarget({ name: ACCOUNT, accountId: '0' });
    const linked = mapping.accountMapping.value[ACCOUNT];
    mapping.setAccountCurrentBalance({ name: ACCOUNT, currentBalance: 12.34 });
    expect(mapping.accountMapping.value[ACCOUNT]).toBe(linked);
    const wire = mapping.toWireAccountMapping();
    expect(wire).toStrictEqual({ [ACCOUNT]: { action: 'link-existing', accountId: '0' } });
    expect(wire[ACCOUNT]).not.toBe(linked);
    mapping.setAccountTarget({ name: ACCOUNT, accountId: '' });
    expect(mapping.accountMapping.value[ACCOUNT]).toStrictEqual({ action: 'link-existing', accountId: undefined });
    expect(mapping.toWireAccountMapping).toThrow(message);
    expect(wire[ACCOUNT]).toEqual({ action: 'link-existing', accountId: '0' });
  });

  it('keeps category keys and the empty category target sentinel without serializing categories', () => {
    const mapping = setup();
    const categories = mapping.categoryMapping.value;
    mapping.setCategoryAction({ name: CATEGORY, action: 'link-existing' });
    expect(categories[CATEGORY]).toStrictEqual({ action: 'link-existing', categoryId: '' });
    mapping.setCategoryTarget({ name: CATEGORY, categoryId: 'cat-1' });
    expect(categories[CATEGORY]).toEqual({ action: 'link-existing', categoryId: 'cat-1' });
    mapping.setCategoryTarget({ name: CATEGORY, categoryId: '' });
    expect(categories[CATEGORY]).toEqual({ action: 'link-existing', categoryId: '' });
    mapping.setCategoryAction({ name: CATEGORY, action: 'create-new' });
    expect(mapping.categoryMapping.value).toBe(categories);
    expect(categories).toStrictEqual({ [CATEGORY]: { action: 'create-new' } });
    expect(mapping.toWireAccountMapping()).toEqual({});
  });

  it('uses replacement refs and current currency inputs without sharing state between bindings', () => {
    const wallet = setup('USD');
    const money = setup('EUR');
    wallet.setAccountAction({ name: ACCOUNT, action: 'create-new' });
    wallet.setCategoryTarget({ name: CATEGORY, categoryId: 'wallet-cat' });
    money.setAccountAction({ name: ACCOUNT, action: 'create-new' });
    money.setAccountCurrentBalance({ name: ACCOUNT, currentBalance: 0 });
    expect(wallet.toWireAccountMapping()).toEqual({
      [ACCOUNT]: { action: 'create-new', currencyCode: 'USD', currentBalance: null },
    });
    expect(money.categoryMapping.value).toEqual({});
    const oldAccounts = money.accountMapping.value;
    const oldCategories = money.categoryMapping.value;
    money.accountMapping.value = {};
    money.categoryMapping.value = {};
    money.currencies.value.set(ACCOUNT, 'IDR');
    money.setAccountAction({ name: ACCOUNT, action: 'create-new' });
    money.setCategoryAction({ name: CATEGORY, action: 'create-new' });
    expect(money.toWireAccountMapping()).toEqual({
      [ACCOUNT]: { action: 'create-new', currencyCode: 'IDR', currentBalance: null },
    });
    expect(oldAccounts).toEqual({ [ACCOUNT]: { action: 'create-new', currencyCode: 'EUR', currentBalance: 0 } });
    expect(oldCategories).toEqual({});
    expect(wallet.categoryMapping.value).toEqual({ [CATEGORY]: { action: 'link-existing', categoryId: 'wallet-cat' } });
    expect(wallet.toWireAccountMapping()[ACCOUNT]).toEqual({
      action: 'create-new',
      currencyCode: 'USD',
      currentBalance: null,
    });
  });
});
