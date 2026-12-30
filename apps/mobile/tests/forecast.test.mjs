import assert from 'node:assert/strict';
import test from 'node:test';

import { forecast, upcomingBills } from '../src/forecast.ts';

const cash = { id: 'cash', currencyCode: 'IDR', currentBalance: 80000 };
const bank = { id: 'bank', currencyCode: 'IDR', currentBalance: 10000 };
const bill = {
  id: 'internet',
  transactionType: 'expense',
  expectedCurrencyCode: 'IDR',
  expectedAmount: 30000,
  currentPeriod: { id: 'jan', dueDate: '2027-01-01' },
  accountId: cash.id,
  autoRecord: false,
};

test('One open period per manual bill, using its local date and selected IDR account', () => {
  const excluded = [
    { autoRecord: true },
    { currentPeriod: null },
    { transactionType: 'income' },
    { expectedCurrencyCode: 'USD' },
    { expectedAmount: null },
    { expectedAmount: 0 },
    { expectedAmount: 1.5 },
    { accountId: 'other' },
    { accountId: 'foreign' },
  ].map((extra, i) => ({ ...bill, id: String(i), ...extra }));
  const accounts = [cash, { ...bank, id: 'foreign', currencyCode: 'USD' }];
  assert.deepEqual(upcomingBills(accounts, [...excluded, bill, bill]), [{ bill, source: cash, day: '2027-01-01' }]);
});

test('Forecast includes all scheduled changes and next charges without changing posted balances', () => {
  const accounts = [cash, bank];
  const plans = [{ accountId: cash.id, count: 2, plannedDelta: -10000 }];
  const due = upcomingBills(accounts, [bill, { ...bill, id: 'other', accountId: bank.id }]);
  assert.deepEqual(forecast(accounts, plans, due), [
    { account: cash, balance: 40000, plans: 2, bills: 1 },
    { account: bank, balance: -20000, plans: 0, bills: 1 },
  ]);
  assert.equal(cash.currentBalance, 80000);
  assert.equal(forecast(accounts, plans, [])[0].balance, 70000);
  assert.equal(forecast(accounts, [{ ...plans[0], plannedDelta: Number.MAX_SAFE_INTEGER }], due)[0].balance, null);
});
