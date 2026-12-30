import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';

import { localTime, period } from '../src/ledger.ts';
const base = 'http://127.0.0.1:8090/api/v1';
let cookie = '';
async function api(path, body, status = 200, headers = {}, method) {
  const res = await fetch(base + path, {
    method: method ?? (body ? 'POST' : 'GET'),
    body: body && JSON.stringify(body),
    headers: { 'Content-Type': 'application/json', 'expo-origin': 'lajur-dev://', cookie, ...headers },
  });
  const data = await res.json();
  assert.equal(res.status, status, path + ' ' + res.status + ' ' + (res.ok ? '' : JSON.stringify(data).slice(0, 270)));
  if (path.startsWith('/auth/') && res.headers.has('set-cookie'))
    cookie = res.headers
      .getSetCookie()
      .map((c) => c.split(';')[0])
      .join('; ');
  return data.status === 'success' ? data.response : data;
}
const profile = { email: randomUUID() + '@example.test', password: randomUUID() };
await api('/auth/sign-up/email', { ...profile, name: 'Penguji' });
cookie = '';
await api('/auth/sign-in/email', profile);
assert.match(cookie, /bt_auth.session_token/);
assert.equal(await api('/user/currencies/base'), null);
assert.deepEqual(
  (await api('/models/currencies')).map((c) => c.code),
  ['IDR'],
);
await api('/user/currencies/base', { currencyCode: 'IDR' });
await api('/bank-data-providers', undefined, 404);
await api('/currencies/rates', undefined, 404);
await api('/user/currencies', { currencies: [{ currencyCode: 'USD' }] }, 404);
const accounts = () => api('/accounts');
const create = (name, initialBalance) =>
  api('/accounts', { name, initialBalance, accountCategory: 'cash', currencyCode: 'IDR' });
const a = await create('Utama', 500000);
const b = await create('Saku', 1000);
const cats = await api('/categories');
await api('/accounts', { name: 'Asing', currencyCode: 'USD' }, 422);
const expense = {
  command: randomUUID(),
  operation: 'post',
  accounts: [{ id: a.id, balance: 500000 }],
  rows: [],
  payload: {
    accountId: a.id,
    amount: 12500,
    transactionType: 'expense',
    transferNature: 'not_transfer',
    categoryId: cats[0].id,
    paymentType: 'qris',
    note: 'Makan siang',
  },
};
const post = () => api('/transactions/reviewed', expense);
const [one, two] = await Promise.all([post(), post()]);
assert.deepEqual(one, two);
const list = await api('/transactions?amountGte=12500&amountLte=12500');
assert.equal(list.length, 1);
assert.equal(list[0].id, one.ids[0]);
const key = { 'Idempotency-Key': randomUUID() };
const transfer = () =>
  api(
    '/transactions/reviewed/transfer',
    {
      review: { source: 487500, destination: 1000 },
      payload: {
        accountId: a.id,
        destinationAccountId: b.id,
        amount: 20000,
        destinationAmount: 20000,
        transactionType: 'expense',
        transferNature: 'transfer_between_user_accounts',
      },
    },
    200,
    key,
  );
const [x, y] = await Promise.all([transfer(), transfer()]);
assert.deepEqual(x, y);
cookie = '';
await api('/auth/sign-in/email', profile);
const rows = await accounts();
assert.equal(rows.find((r) => r.id === a.id).currentBalance, 467500);
assert.equal(rows.find((r) => r.id === b.id).currentBalance, 21000);
const receipt = await api('/transactions/transfer-receipt', undefined, 200, key);
assert.equal(receipt.command, key['Idempotency-Key']);
assert.deepEqual(
  receipt.legs.map((l) => l.signedRupiah),
  [-20000, 20000],
);
const settleTransfer = (command, destination = b.id) =>
  api('/transactions/reviewed/settle', { command, source: a.id, destination });
const posted = await settleTransfer(key['Idempotency-Key']);
assert.equal(posted.operation, 'transfer');
assert.deepEqual(posted.legs, receipt.legs);
const cancelledKey = randomUUID();
assert.equal((await settleTransfer(cancelledKey)).operation, 'cancelled');
assert.equal((await settleTransfer(cancelledKey)).operation, 'cancelled');
await api(
  '/transactions/reviewed/transfer',
  {
    review: { source: 467500, destination: 21000 },
    payload: {
      accountId: a.id,
      destinationAccountId: b.id,
      amount: 1,
      destinationAmount: 1,
      transactionType: 'expense',
      transferNature: 'transfer_between_user_accounts',
    },
  },
  409,
  { 'Idempotency-Key': cancelledKey },
);
assert.equal((await accounts()).find((r) => r.id === a.id).currentBalance, 467500);
const [orig] = await api('/transactions?amountGte=12500&amountLte=12500', undefined, 200, { 'X-Lajur-Review': '1' });
assert.ok(orig.reviewVersion);
const refund = {
  ...expense,
  command: randomUUID(),
  accounts: [{ id: a.id, balance: 467500 }],
  rows: [{ id: orig.id, version: orig.reviewVersion }],
  payload: { ...expense.payload, transactionType: 'income', refundForTxId: orig.id },
};
await api('/transactions/reviewed', refund);
assert.equal((await accounts()).find((r) => r.id === a.id).currentBalance, 480000);
await api('/transactions/reviewed', { ...expense, command: randomUUID() }, 409);
const plan = {
  ...expense,
  command: randomUUID(),
  accounts: [{ id: a.id, balance: 480000 }],
  payload: { ...expense.payload, isPlanned: true, time: new Date(Date.now() + 86400000).toISOString() },
};
await api('/transactions/reviewed', plan);
assert.equal((await accounts()).find((r) => r.id === a.id).currentBalance, 480000);
const [scheduled] = await api('/transactions?isPlanned=true', undefined, 200, { 'X-Lajur-Review': '1' });
const confirm = {
  command: randomUUID(),
  operation: 'confirm',
  accounts: plan.accounts,
  rows: [{ id: scheduled.id, version: scheduled.reviewVersion }],
  payload: { amount: scheduled.amount, note: scheduled.note },
};
await api(
  '/transactions/reviewed',
  { ...confirm, command: randomUUID(), payload: { ...confirm.payload, amount: 1 } },
  409,
);
const settle = () => api('/transactions/reviewed', confirm);
const [left, right] = await Promise.all([settle(), settle()]);
assert.deepEqual(left, right);
assert.deepEqual(left.ids, [scheduled.id]);
assert.equal((await accounts()).find((r) => r.id === a.id).currentBalance, 467500);
assert.equal((await api('/transactions?isPlanned=true')).length, 0);
const [actual] = await api('/transactions?limit=1', undefined, 200, { 'X-Lajur-Review': '1' });
assert.equal(actual.id, scheduled.id);
assert.ok(Date.parse(actual.time) <= Date.now());
const changed = {
  ...confirm,
  command: randomUUID(),
  operation: 'edit',
  accounts: [{ id: a.id, balance: 467500 }],
  rows: [{ id: actual.id, version: actual.reviewVersion }],
  payload: { amount: 10000, note: 'Jadwal dikoreksi' },
};
await api('/transactions/reviewed', { ...changed, operation: 'confirm' }, 409);
await api('/transactions/reviewed', changed);
await api('/transactions/reviewed', changed);
assert.equal((await accounts()).find((r) => r.id === a.id).currentBalance, 470000);
const reviewedRows = () => api('/transactions?isPlanned=false', undefined, 200, { 'X-Lajur-Review': '1' });
const summaryForA = () => api('/transactions/summary?isPlanned=false&accountIds=' + a.id);
const hide = (row, exclude = true) => ({
  command: randomUUID(),
  operation: 'visibility',
  accounts: [{ id: a.id, balance: 470000 }],
  rows: [{ id: row.id, version: row.reviewVersion }],
  payload: { amount: row.amount, note: row.note ?? '', exclude },
});
const beforeStats = await summaryForA();
for (const [id, delta, count] of [
  [actual.id, 10000, 1],
  [orig.id, 12500, 2],
]) {
  const command = hide((await reviewedRows()).find((r) => r.id === id));
  await api('/transactions/reviewed', command);
  await api('/transactions/reviewed', command);
  await api(
    '/transactions/reviewed',
    { ...command, command: randomUUID(), payload: { ...command.payload, exclude: false } },
    409,
  );
  const hidden = (await reviewedRows()).find((r) => r.id === id);
  assert.equal(hidden.excludeFromStats, true);
  const after = await summaryForA();
  assert.equal(after.expense, beforeStats.expense - delta);
  assert.equal(after.count, beforeStats.count - count);
  assert.equal((await accounts()).find((r) => r.id === a.id).currentBalance, 470000);
  await api('/transactions/reviewed', hide(hidden, false));
  assert.deepEqual(await summaryForA(), beforeStats);
}
await api('/transactions/reviewed', { ...plan, command: randomUUID(), accounts: [{ id: a.id, balance: 470000 }] });
const day = new Date().toISOString().slice(0, 10);
await api(
  '/vehicles',
  {
    make: 'Honda',
    model: 'Beat',
    name: 'Motor',
    year: 2024,
    vehicleClass: 'motorcycle',
    currencyCode: 'IDR',
    purchasePrice: 15000000,
    purchaseDate: day,
  },
  201,
);
await api(
  '/loans',
  {
    name: 'Pinjaman',
    currencyCode: 'IDR',
    loanType: 'personal',
    originalPrincipal: 100000,
    initialBalance: 100000,
    interestRate: 0,
    termMonths: 10,
    startDate: day,
  },
  201,
);
await api('/investments/portfolios', { name: 'Tabungan', displayCurrencyCode: 'IDR' });
await api(
  '/budget-plans',
  {
    name: 'Bulanan',
    type: 'category_caps',
    cadence: 'months',
    intervalN: 1,
    anchorDate: day.slice(0, 8) + '01',
    accountIds: [a.id],
  },
  201,
);
for (const path of [
  '/vehicles',
  '/loans',
  '/investments/portfolios',
  '/budget-plans',
  '/transactions/planned-summary',
]) {
  const result = await api(path);
  assert.equal((result.data ?? result).length, 1, path);
  if (path === '/transactions/planned-summary') assert.equal(result[0].plannedDelta, -12500);
}
assert.equal((await api('/transactions?isPlanned=true&order=ASC&limit=100')).length, 1);
const [portfolio] = (await api('/investments/portfolios')).data;
const investments = '/investments/portfolios/' + portfolio.id;
const snapshots = investments + '/positions';
const quote = {
  symbol: 'EMAS',
  name: 'Emas keluarga',
  units: 1500000,
  price: 10001,
  cost: 14000,
  version: randomUUID(),
  previous: null,
};
const [saved, again] = await Promise.all([api(snapshots, quote), api(snapshots, quote)]);
assert.deepEqual(saved, again);
assert.equal((await api(snapshots))[0].value, 15002);
assert.equal((await api(investments + '/summary')).totalPortfolioValue, '15002.00');
const at = new Date().toISOString();
await api(snapshots, { ...quote, price: 0 }, 409);
await api(snapshots, { ...quote, version: randomUUID() }, 409);
await api(snapshots, { ...quote, version: randomUUID(), previous: quote.version, price: 12000 });
await api(snapshots, { ...quote, version: randomUUID(), previous: quote.version, price: 13000 }, 409);
assert.equal((await api(snapshots)).length, 1);
assert.equal((await api(investments + '/summary')).unrealizedGainValue, '4000.00');
assert.equal((await api(investments + '/summary?date=' + encodeURIComponent(at))).totalPortfolioValue, '15002.00');
const todayWib = localTime(new Date().toISOString(), 'WIB').slice(0, 10);
const beforeWib = localTime(new Date(Date.now() - 86400000).toISOString(), 'WIB').slice(0, 10);
const valueWindow = '?from=' + beforeWib + '&to=' + todayWib;
const assetHistory = await api('/stats/combined-balance-history' + valueWindow);
assert.deepEqual(
  assetHistory.map((day) => day.portfoliosBalance),
  [0, 18000],
);
const wealth = await api('/stats/net-worth-history' + valueWindow + '&granularity=monthly');
assert.equal(wealth.points.at(-1).assets.investments, 18000);
const [debt] = await api('/loans');
assert.equal(debt.currentBalance, -100000);
const loanKey = { 'Idempotency-Key': randomUUID() };
const loanPayment = {
  review: { source: 470000, destination: -100000 },
  payload: {
    accountId: a.id,
    destinationAccountId: debt.id,
    amount: 15000,
    destinationAmount: 15000,
    transactionType: 'expense',
    transferNature: 'transfer_to_loan',
    time: new Date().toISOString(),
    note: 'Cicilan uji',
    paymentType: 'bankTransfer',
  },
};
const repay = () => api('/transactions/reviewed/transfer', loanPayment, 200, loanKey);
const [firstPayment, replayPayment] = await Promise.all([repay(), repay()]);
assert.deepEqual(firstPayment, replayPayment);
const proof = await api('/transactions/transfer-receipt', undefined, 200, loanKey);
assert.deepEqual(
  proof.legs.map((leg) => leg.signedRupiah),
  [-15000, 15000],
);
assert.equal((await api('/loans'))[0].currentBalance, -85000);
assert.equal((await accounts()).find((r) => r.id === a.id).currentBalance, 455000);
await api(
  '/transactions/reviewed/transfer',
  {
    review: { source: 455000, destination: -85000 },
    payload: { ...loanPayment.payload, amount: 85001, destinationAmount: 85001 },
  },
  409,
  { 'Idempotency-Key': randomUUID() },
);
assert.equal((await api('/loans'))[0].currentBalance, -85000);
assert.equal((await accounts()).find((r) => r.id === a.id).currentBalance, 455000);
// Only one entry is in the selected month, even when the device and server clocks use another zone.
for (const zone of ['WIB', 'WITA', 'WIT']) {
  const account = await create('Batas ' + zone, 10000);
  const range = period('2025-01-15T12:00:00.000Z', zone);
  let balance = 10000;
  for (const [time, amount] of [
    [new Date(Date.parse(range.from) - 1).toISOString(), 10],
    [range.to, 20],
    [new Date(Date.parse(range.to) + 1).toISOString(), 30],
  ]) {
    await api('/transactions/reviewed', {
      ...expense,
      command: randomUUID(),
      accounts: [{ id: account.id, balance }],
      payload: { ...expense.payload, accountId: account.id, time, amount },
    });
    balance -= amount;
  }
  const query = new URLSearchParams({ ...range, accountIds: account.id, type: 'expense', excludePlanned: 'true' });
  const result = await api('/stats/spendings-by-categories?' + query);
  assert.equal(
    Object.values(result).reduce((total, item) => total + item.amount, 0),
    20,
    zone,
  );
  const summary = await api(
    '/transactions/summary?' + new URLSearchParams({ ...range, accountIds: account.id, isPlanned: 'false' }),
  );
  assert.equal(summary.expense, 20, zone);
  const row = (await reviewedRows()).find((r) => r.accountId === account.id && r.amount === 20);
  await api('/transactions/reviewed', { ...hide(row), accounts: [{ id: account.id, balance }] });
  const monthly = await api('/accounts/' + account.id + '/monthly-balance?month=2025-01&zone=' + zone);
  assert.deepEqual(monthly, { opening: 9990, days: [{ day: '2025-01-31', delta: -20, balance: 9970 }] });
  const noChanges = await api('/accounts/' + account.id + '/monthly-balance?month=2025-03&zone=' + zone);
  assert.deepEqual(noChanges, { opening: 9940, days: [] });
  const hiddenStats = await api('/stats/spendings-by-categories?' + query);
  assert.equal(
    Object.values(hiddenStats).reduce((total, item) => total + item.amount, 0),
    0,
    zone,
  );
}
cookie = '';
await api('/auth/sign-up/email', {
  email: randomUUID() + '@example.test',
  password: randomUUID(),
  name: 'Penguji lain',
});
await api('/user/currencies/base', { currencyCode: 'IDR' });
await api('/transactions/transfer-receipt', undefined, 404, key);
await api('/accounts/' + a.id + '/monthly-balance?month=2025-01&zone=WIB', undefined, 404);
await api('/transactions/reviewed', expense, 404);
await api(snapshots, undefined, 404);
await api(snapshots, quote, 404);
assert.equal((await api('/stats/combined-balance-history' + valueWindow)).at(-1)?.portfoliosBalance ?? 0, 0);
await api('/transactions/reviewed', confirm, 404);
await api('/transactions/reviewed/settle', { command: key['Idempotency-Key'], source: a.id, destination: b.id }, 404);
assert.equal((await accounts()).length, 0);
// A monthly cap must use the plan's local midnight, even in an earlier month.
for (const zone of ['WIB', 'WITA', 'WIT']) {
  cookie = '';
  await api('/auth/sign-up/email', {
    email: randomUUID() + '@example.test',
    password: randomUUID(),
    name: 'Uji anggaran',
  });
  await api('/user/currencies/base', { currencyCode: 'IDR' });
  const wallet = await create('Tunai', 100000);
  const food = (await api('/categories')).find((c) => c.key === 'food');
  const range = period('2025-01-15T00:00:00Z', zone);
  const { plan } = await api(
    '/budget-plans',
    {
      name: 'Batas ' + zone,
      zone,
      type: 'category_caps',
      cadence: 'months',
      intervalN: 1,
      anchorDate: '2025-01-01',
      epochDate: '2025-01-01',
      accountIds: [wallet.id],
    },
    201,
  );
  assert.equal(plan.zone, zone);
  const path = '/budget-plans/' + plan.id;
  const line = await api(path + '/lines', { name: 'Makan', categoryIds: [food.id], activeFrom: '2025-01-01' }, 201);
  const periods = await api(path + '/periods');
  const month = path + '/periods/' + periods.find((p) => p.startDate === '2025-01-01').id;
  await api(month + '/lines/' + line.id + '/assignment', { amount: 1000, scope: 'this_period' }, 200, {}, 'PUT');
  let balance = 100000;
  for (const [time, amt] of [
    [new Date(Date.parse(range.from) - 1).toISOString(), 5],
    [range.from, 10],
    [range.to, 20],
    [new Date(Date.parse(range.to) + 1).toISOString(), 40],
  ]) {
    await api('/transactions/reviewed', {
      ...expense,
      command: randomUUID(),
      accounts: [{ id: wallet.id, balance }],
      payload: { ...expense.payload, accountId: wallet.id, categoryId: food.id, time, amount: amt },
    });
    balance -= amt;
  }
  // Indonesian midnight boundaries across analytics.
  await api('/user/settings', { timezone: 'PST' }, 422, {}, 'PATCH');
  assert.equal((await api('/user/settings', { timezone: zone }, 200, {}, 'PATCH')).timezone, zone);
  assert.equal((await api('/user/settings')).timezone, zone);
  const header = { 'X-Timezone': zone };
  const rangeQuery = '?from=2025-01-01&to=2025-01-31';
  const dayReport = await api('/stats/cash-flow' + rangeQuery + '&granularity=daily', undefined, 200, header);
  assert.equal(dayReport.totals.expenses, 30, zone);
  const savedReport = await api('/stats/cash-flow' + rangeQuery + '&granularity=daily');
  assert.deepEqual(savedReport, dayReport);
  assert.deepEqual(
    dayReport.periods.filter((d) => d.expenses).map((d) => [d.periodStart, d.expenses]),
    [
      ['2025-01-01', 10],
      ['2025-01-31', 20],
    ],
    zone,
  );
  const monthReport = await api('/stats/spendings-by-categories/monthly' + rangeQuery, undefined, 200, header);
  assert.equal(monthReport[0].categories[food.id].expense, 30, zone);
  const table = await api(
    '/stats/pivot' + rangeQuery + '&granularity=monthly&measure=expense&rowDimension=category',
    undefined,
    200,
    header,
  );
  assert.equal(table.grandTotal, 30, zone);
  const cumulative = await api('/stats/cumulative' + rangeQuery + '&metric=expenses', undefined, 200, header);
  assert.equal(cumulative.currentPeriod.total, 30, zone);
  if (zone === 'WIB')
    await api('/stats/cash-flow' + rangeQuery + '&granularity=daily', undefined, 422, {
      'X-Timezone': 'Europe/London',
    });
  const view = await api(month);
  assert.equal(view.lines[0].activity, -30, zone);
  assert.equal(view.lines[0].available, 970, zone);
  const item = (await reviewedRows()).find((r) => r.amount === 20);
  await api('/transactions/reviewed', { ...hide(item), accounts: [{ id: wallet.id, balance }] });
  assert.equal((await api(month)).lines[0].available, 990, zone);
}
// Tagihan bulanan dan penolakan pembayaran ganda.
const billAccount = await create('Tagihan', 70000);
const billInput = {
  name: 'Internet rumah',
  expectedAmount: 15000,
  expectedCurrencyCode: 'IDR',
  accountId: billAccount.id,
  frequency: 'monthly',
  startDate: '2027-01-31',
  dueDate: '2027-01-31',
  autoRecord: false,
  notifyEmail: false,
};
await api('/subscriptions', { ...billInput, expectedCurrencyCode: 'USD' }, 422);
const bill = await api('/subscriptions', billInput, 201);
const readBill = async () => (await api('/subscriptions')).find((s) => s.id === bill.id);
const firstBill = await readBill();
assert.equal(firstBill.currentPeriod.dueDate, '2027-01-31');
const payPath = '/subscriptions/' + bill.id + '/periods/' + firstBill.currentPeriod.id + '/pay';
const review = {
  accountId: billAccount.id,
  balance: 70000,
  amount: 15000,
  dueDate: firstBill.currentPeriod.dueDate,
  paymentVersion: firstBill.paymentVersion,
};
await api(payPath, { createTransaction: true, review: { ...review, balance: 69999 } }, 409);
await api(payPath, { createTransaction: true, review: { ...review, amount: 15001 } }, 409);
const payOnce = () =>
  fetch(base + payPath, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'expo-origin': 'lajur-dev://', cookie },
    body: JSON.stringify({ createTransaction: true, review }),
  }).then((r) => r.status);
assert.deepEqual((await Promise.all([payOnce(), payOnce()])).sort(), [200, 409]);
const nextBill = await readBill();
assert.equal(nextBill.paidPeriodsCount, 1);
assert.equal(nextBill.currentPeriod.dueDate, '2027-02-28');
assert.equal((await accounts()).find((r) => r.id === billAccount.id).currentBalance, 55000);
const skipPath = '/subscriptions/' + bill.id + '/periods/' + nextBill.currentPeriod.id + '/skip';
const skipBody = { review: { dueDate: nextBill.currentPeriod.dueDate, paymentVersion: nextBill.paymentVersion } };
await api(skipPath, { review: { ...skipBody.review, dueDate: '2027-02-27' } }, 409);
assert.equal((await api(skipPath, skipBody)).status, 'skipped');
await api(skipPath, skipBody, 409);
const marchBill = await readBill();
assert.equal(marchBill.currentPeriod.dueDate, '2027-03-31');
assert.equal(marchBill.paidPeriodsCount, 1);
assert.equal((await accounts()).find((r) => r.id === billAccount.id).currentBalance, 55000);
// A skip and payment racing for the same period cannot both succeed.
const marchPath = '/subscriptions/' + bill.id + '/periods/' + marchBill.currentPeriod.id;
const marchReview = { paymentVersion: marchBill.paymentVersion, dueDate: marchBill.currentPeriod.dueDate };
const contest = (action, body) =>
  fetch(base + marchPath + '/' + action, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'expo-origin': 'lajur-dev://', cookie },
    body: JSON.stringify(body),
  }).then((r) => r.status);
const race = await Promise.all([
  contest('skip', { review: marchReview }),
  contest('pay', { createTransaction: true, review: { ...review, ...marchReview, balance: 55000 } }),
]);
assert.deepEqual([...race].sort(), [200, 409]);
assert.equal((await accounts()).find((r) => r.id === billAccount.id).currentBalance, race[1] === 200 ? 40000 : 55000);
assert.equal((await readBill()).currentPeriod.dueDate, '2027-04-30');
// Impor ulang, konflik dan rollback seluruh kelompok.
const importAccount = await create('Impor', 90000);
const importedCategory = (await api('/categories')).find((c) => c.key === 'food').id;
const importedRow = {
  reference: 'REF-01',
  time: '2025-01-31T17:00:00.000Z',
  delta: -20000,
  note: 'Belanja pasar',
  categoryId: importedCategory,
};
const batch = {
  operation: 'import',
  command: randomUUID(),
  accounts: [{ id: importAccount.id, balance: 90000 }],
  rows: [],
  payload: [importedRow, { ...importedRow, reference: 'REF-02', delta: 5000, note: 'Kembalian' }],
};
const importRows = (input, status) => api('/transactions/reviewed', input, status);
const [batchA, batchB] = await Promise.all([importRows(batch), importRows(batch)]);
assert.deepEqual(batchA, batchB);
assert.equal(batchA.ids.length, 2);
const repeated = {
  ...batch,
  command: randomUUID(),
  accounts: [{ id: importAccount.id, balance: 75000 }],
  payload: [
    { ...importedRow, reference: 'REF-03' },
    { ...importedRow, reference: 'ref-01' },
  ],
};
await importRows(repeated, 409);
assert.equal((await accounts()).find((r) => r.id === importAccount.id).currentBalance, 75000);
await importRows({ ...repeated, payload: [repeated.payload[0]] });
assert.equal((await accounts()).find((r) => r.id === importAccount.id).currentBalance, 55000);
await importRows({ ...repeated, command: randomUUID(), accounts: [{ id: a.id, balance: 55000 }] }, 404);
console.log('Alur IDR, saldo, duplikasi, refund, rencana dan pemisahan pengguna berhasil.');
