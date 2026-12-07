import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { gzipSync } from 'node:zlib';

// Never address an operator stack or a configurable remote URL. The caller
// creates and destroys this exact fresh Compose project inside GitHub Actions.
assert.equal(process.env.RUNNER_ENVIRONMENT, 'github-hosted');
assert.equal(process.env.GITHUB_ACTIONS, 'true');
const origin = 'http://localhost:8080';
const compose = [
  'compose', '-p', 'kasana-browser-ci', '-f', 'docker-compose.yml',
  '-f', 'docker-compose.build.yml', '-f', 'docker-compose.private.yml',
];

function sql(query) {
  const output = execFileSync('docker', [
    ...compose, 'exec', '-T', 'db', 'sh', '-c',
    'exec psql -X -U "$POSTGRES_USER" -d "$POSTGRES_DB" -At -v ON_ERROR_STOP=1 -c "$1"',
    'sh', query,
  ], { encoding: 'utf8', timeout: 10000 });
  return JSON.parse(output.trim());
}

async function request(path, { method = 'GET', body, cookie } = {}) {
  return fetch(origin + path, {
    method,
    redirect: 'error',
    signal: AbortSignal.timeout(60000),
    headers: {
      Origin: origin,
      ...(body !== undefined && { 'Content-Type': 'application/json' }),
      ...(cookie && { Cookie: cookie }),
    },
    ...(body !== undefined && { body: JSON.stringify(body) }),
  });
}
async function ok(path, options) {
  const response = await request(path, options);
  assert.equal(response.status, 200, path + ' expected 200');
  return response;
}
function sessionCookie(response) {
  const cookies = response.headers.getSetCookie().map((line) => line.split(';')[0]);
  assert(cookies.some((line) => /session_token=.+/.test(line)), 'real session cookie was not issued');
  return cookies.join('; ');
}
function appIdentity(userId) {
  assert(Number.isSafeInteger(userId) && userId > 0, 'invalid synthetic app user id');
  const row = sql('SELECT row_to_json(u) FROM (SELECT id, "authUserId", role FROM "Users" WHERE id = ' + userId + ') u');
  assert(row && row.id === userId);
  assert(/^[A-Za-z0-9_-]+$/.test(row.authUserId), 'invalid synthetic auth identifier');
  return row;
}
function snapshot(userId, authId) {
  assert(Number.isSafeInteger(userId) && userId > 0);
  assert(/^[A-Za-z0-9_-]+$/.test(authId));
  return sql("SELECT json_build_object(" +
    "'users', (SELECT count(*) FROM \"Users\" WHERE id = " + userId + ")," +
    "'accounts', (SELECT count(*) FROM \"Accounts\" WHERE \"userId\" = " + userId + ")," +
    "'transactions', (SELECT count(*) FROM \"Transactions\" WHERE \"userId\" = " + userId + ")," +
    "'categories', (SELECT count(*) FROM \"Categories\" WHERE \"userId\" = " + userId + ")," +
    "'authUsers', (SELECT count(*) FROM ba_user WHERE id = '" + authId + "')," +
    "'authAccounts', (SELECT count(*) FROM ba_account WHERE \"userId\" = '" + authId + "')," +
    "'sessions', (SELECT count(*) FROM ba_session WHERE \"userId\" = '" + authId + "'))");
}
async function signout(cookie) {
  const response = await ok('/api/v1/auth/sign-out', { method: 'POST', body: {}, cookie });
  assert(response.headers.getSetCookie().some((line) => /session_token=(?:"")?;/.test(line)),
    'signout did not clear the session cookie');
}
// Only query a session ID belonging to the synthetic identity, never its token.
function sessionExists(user, sessionId) {
  assert(/^[A-Za-z0-9_-]+$/.test(user.authUserId), 'invalid synthetic auth identifier');
  assert(typeof sessionId === 'string' && /^[A-Za-z0-9_-]+$/.test(sessionId), 'invalid synthetic session identifier');
  return sql("SELECT to_json(EXISTS (SELECT 1 FROM ba_session WHERE id = '" +
    sessionId + "' AND \"userId\" = '" + user.authUserId + "'))");
}

async function currentSession(cookie) {
  // Ask Better Auth for an authoritative read rather than accepting its signed
  // session-data cookie cache. Never log the returned token or identity.
  return (await (await ok('/api/v1/auth/get-session?disableCookieCache=true&disableRefresh=true', { cookie })).json());
}

async function pollSnapshot(user, accept, label = 'demo cleanup') {
  const deadline = Date.now() + 30000;
  let state;
  do {
    state = snapshot(user.id, user.authUserId);
    if (accept(state)) return state;
    await new Promise((resolve) => setTimeout(resolve, 150));
  } while (Date.now() < deadline);
  console.error('B007 synthetic snapshot timeout ' + JSON.stringify({ label, counts: state }));
  throw new Error('Synthetic auth cleanup did not reach the expected persisted state: ' + label);
}

// Record the HTML-declared static module assets of the actual served build.
// Vite's default modulepreload graph is included in index.html. This is the
// declared entry/preload set, NOT a manifest traversal or browser transfer size.
// Nginx intentionally redirects the retired landing page to the SPA dashboard.
// Observe only this unauthenticated canonical redirect; never follow a Location
// supplied by the server. Do not log an unexpected header (it may contain data).
const root = await fetch(origin + '/', {
  method: 'GET',
  redirect: 'manual',
  signal: AbortSignal.timeout(60000),
});
assert.equal(root.status, 302, 'frontend root must redirect with 302');
assert(root.headers.get('location') === '/dashboard', 'unexpected frontend canonical redirect target');
await root.body?.cancel();
console.log('B006 frontend canonical route: GET / -> 302 /dashboard (verified, not followed)');

// A separate request to the fixed same-origin path keeps the strict redirect
// policy used by all assets, authentication and data requests intact.
const shell = await ok('/dashboard');
assert.match(shell.headers.get('content-type') ?? '', /text\/html/);
const html = await shell.text();
const assets = new Set();
for (const tag of html.match(/<(?:script|link)\b[^>]*>/gi) ?? []) {
  if (!/\btype=["']module["']|\brel=["']modulepreload["']/i.test(tag)) continue;
  const target = tag.match(/\b(?:src|href)=["']([^"']+)["']/i)?.[1];
  if (!target) continue;
  const url = new URL(target, origin);
  assert.equal(url.origin, origin, 'entry asset must be local');
  assert(/^\/assets\/[\w.-]+\.m?js$/.test(url.pathname), 'unexpected module asset path');
  assets.add(url.pathname);
}
assert(assets.size > 0, 'no static entry assets discovered');
const metrics = [];
for (const asset of assets) {
  const response = await ok(asset);
  assert.match(response.headers.get('content-type') ?? '', /javascript/);
  const bytes = Buffer.from(await response.arrayBuffer());
  metrics.push({ asset, bytes: bytes.length, gzipBytes: gzipSync(bytes).length });
}
console.log('B005 entry/preload evidence ' + JSON.stringify({
  assets: metrics,
  bytes: metrics.reduce((n, x) => n + x.bytes, 0),
  gzipBytes: metrics.reduce((n, x) => n + x.gzipBytes, 0),
}));

// Create a normal account via the actual auth endpoint, then give it a real
// account row. It must survive both signouts with its auth identity intact.
const credentials = { email: 'pw-auth-lifecycle-' + randomUUID() + '@test.local',
  name: 'Synthetic signout user', password: 'E2eTestPass123!' };
// Signup on this no-email disposable stack also creates a session. Retain its
// cookie so the test can prove single-session signout without losing the other.
const signupCookie = sessionCookie(await ok('/api/v1/auth/sign-up/email', { method: 'POST', body: credentials }));
const signupResponse = await (await ok('/api/v1/user', { cookie: signupCookie })).json();
const regular = appIdentity(signupResponse.response.id);
assert.notEqual(regular.role, 'demo');
const signupSession = (await currentSession(signupCookie))?.session;
assert(signupSession?.userId === regular.authUserId, 'signup session must belong to synthetic regular user');
assert(sessionExists(regular, signupSession.id), 'signup session must be persisted');
const signupBefore = snapshot(regular.id, regular.authUserId);
console.log('B007 regular after signup ' + JSON.stringify({ counts: signupBefore, signupSessionExists: true }));
assert.equal(signupBefore.sessions, 1, 'signup must create exactly one session');

const regularCookie = sessionCookie(await ok('/api/v1/auth/sign-in/email', {
  method: 'POST', body: { email: credentials.email, password: credentials.password },
}));
const regularResponse = await (await ok('/api/v1/user', { cookie: regularCookie })).json();
assert(regularResponse.response.id === regular.id, 'login must use the same application identity');
const loginSession = (await currentSession(regularCookie))?.session;
assert(loginSession?.userId === regular.authUserId, 'login session must belong to synthetic regular user');
assert(loginSession.id !== signupSession.id, 'signup and explicit login must create distinct sessions');
await ok('/api/v1/user/currencies/base', { method: 'POST', body: { currencyCode: 'IDR' }, cookie: regularCookie });
await ok('/api/v1/user/currencies', { method: 'POST', body: { currencies: [{ currencyCode: 'IDR' }] }, cookie: regularCookie });
const accountResult = await (await ok('/api/v1/accounts', {
  method: 'POST', cookie: regularCookie,
  body: { name: 'Synthetic signout account', currencyCode: 'IDR', initialBalance: 12345, creditLimit: 0, accountCategory: 'general' },
})).json();
const accountId = accountResult.response?.id ?? accountResult.id;
assert(typeof accountId === 'string' && accountId.length > 0, 'missing synthetic account id');
const categoriesResult = await (await ok('/api/v1/categories', { cookie: regularCookie })).json();
const categories = categoriesResult.response ?? categoriesResult;
assert(Array.isArray(categories) && categories.length > 0, 'missing synthetic category');
await ok('/api/v1/transactions', {
  method: 'POST', cookie: regularCookie,
  body: {
    accountId, categoryId: categories[0].id, amount: 125,
    transactionType: 'expense', transferNature: 'not_transfer', paymentType: 'creditCard',
    time: new Date().toISOString(), note: 'Synthetic signout persistence',
  },
});
const regularBefore = snapshot(regular.id, regular.authUserId);
assert(regularBefore.transactions > 0, 'regular transaction fixture must be nonempty');

// Compare persisted financial rows in memory; emit only pass/fail predicates,
// never their IDs, amounts, notes or returned contents.
function regularFinancialRows() {
  return sql('SELECT json_build_object(' +
    "'accounts', (SELECT json_agg(a ORDER BY a.id) FROM " +
    '(SELECT id, "currentBalance" FROM "Accounts" WHERE "userId" = ' + regular.id + ') a),' +
    "'transactions', (SELECT json_agg(t ORDER BY t.id) FROM " +
    '(SELECT id, "accountId", "categoryId", amount, "transactionType" FROM "Transactions" WHERE "userId" = ' +
    regular.id + ') t))');
}
const originalFinancialRows = regularFinancialRows();
assert(Array.isArray(originalFinancialRows.accounts) && originalFinancialRows.accounts.length > 0);
assert(Array.isArray(originalFinancialRows.transactions) && originalFinancialRows.transactions.length > 0);
function assertFinancialPersistence(stage) {
  const unchanged = JSON.stringify(regularFinancialRows()) === JSON.stringify(originalFinancialRows);
  console.log('B008 regular financial persistence ' + JSON.stringify({ stage, unchanged }));
  assert(unchanged, 'synthetic financial rows changed during ' + stage);
}
const signupPresentBefore = sessionExists(regular, signupSession.id);
const loginPresentBefore = sessionExists(regular, loginSession.id);
console.log('B007 regular before signout ' + JSON.stringify({
  counts: regularBefore, signupSessionExists: signupPresentBefore, loginSessionExists: loginPresentBefore,
}));
assert(regularBefore.accounts > 0 && regularBefore.sessions > 0 && regularBefore.authAccounts > 0);
assert.equal(regularBefore.sessions, 2, 'signup and explicit login must both be persisted');
assert(signupPresentBefore && loginPresentBefore, 'both specific synthetic sessions must exist');

// Real demo creation signs in through Better Auth; no test auth mock is involved.
const demoResponse = await ok('/api/v1/demo', { method: 'POST', body: {} });
const demoCookie = sessionCookie(demoResponse);
const demo = appIdentity((await demoResponse.json()).response.user.id);
assert.equal(demo.role, 'demo');
const demoBefore = snapshot(demo.id, demo.authUserId);
for (const key of ['users', 'accounts', 'transactions', 'categories', 'authUsers', 'authAccounts', 'sessions']) {
  assert(demoBefore[key] > 0, 'demo fixture missing persisted ' + key);
}
await ok('/api/v1/user', { cookie: demoCookie });
await signout(demoCookie);
const deleted = await pollSnapshot(demo, (state) => Object.values(state).every((count) => count === 0));
assert(Object.values(deleted).every((count) => count === 0));
assert.deepEqual(snapshot(regular.id, regular.authUserId), regularBefore);
assertFinancialPersistence('demo cleanup');
console.log('B005 real demo signout: app, owned accounts/transactions/categories and auth rows deleted; regular fixture untouched');

await signout(regularCookie);
// Assert the exact session is revoked, not merely that an arbitrary row
// disappeared. Capture count/boolean evidence even if this predicate fails.
const afterLoginSignout = snapshot(regular.id, regular.authUserId);
const signupPresentAfter = sessionExists(regular, signupSession.id);
const loginPresentAfter = sessionExists(regular, loginSession.id);
console.log('B007 regular after login-session signout ' + JSON.stringify({
  counts: afterLoginSignout, signupSessionExists: signupPresentAfter, loginSessionExists: loginPresentAfter,
}));
assert(!loginPresentAfter, 'explicit login session was not deleted');
assert(signupPresentAfter, 'signout incorrectly deleted the separate signup session');
assert.deepEqual(afterLoginSignout, { ...regularBefore, sessions: 1 });
assertFinancialPersistence('login signout');
assert((await currentSession(regularCookie)) === null, 'signed-out login session is still accepted by authoritative auth');
assert((await currentSession(signupCookie))?.session?.id === signupSession.id, 'other session must remain usable');

// End the independent signup session too; retain the original zero-sessions
// invariant and the same owned-row persistence assertion.
await signout(signupCookie);
const signedOut = await pollSnapshot(regular, (state) => state.sessions === 0, 'regular after both signouts');
const signupPresentFinal = sessionExists(regular, signupSession.id);
const loginPresentFinal = sessionExists(regular, loginSession.id);
console.log('B007 regular after both signouts ' + JSON.stringify({
  counts: signedOut, signupSessionExists: signupPresentFinal, loginSessionExists: loginPresentFinal,
}));
assert(!signupPresentFinal && !loginPresentFinal, 'both original session rows must be deleted');
assert((await currentSession(signupCookie)) === null, 'signed-out signup session is still accepted by authoritative auth');
assert.deepEqual(signedOut, { ...regularBefore, sessions: 0 });
assertFinancialPersistence('both signouts');
assert(appIdentity(regular.id).authUserId === regular.authUserId, 'regular auth identity changed');
assert(appIdentity(regular.id).role === regular.role, 'regular role changed');
const relogin = sessionCookie(await ok('/api/v1/auth/sign-in/email', {
  method: 'POST', body: { email: credentials.email, password: credentials.password },
}));
const signedIn = await (await ok('/api/v1/user', { cookie: relogin })).json();
assert.equal(signedIn.response.id, regular.id);
const afterRelogin = snapshot(regular.id, regular.authUserId);
console.log('B007 regular after relogin ' + JSON.stringify({ counts: afterRelogin }));
assert.deepEqual(afterRelogin, { ...regularBefore, sessions: 1 });
assertFinancialPersistence('relogin');
console.log('B005 real regular signout: both sessions individually removed, app/auth identity and owned data preserved, login succeeds again');

// FIN-GEN9 retained ledger acceptance, on the same disposable production stack.
// The regular owner was signed up, authenticated, and onboarded above using
// actual Better Auth (not the Jest mock). All IDs remain in memory.
const api = async (path, options) => (await (await ok('/api/v1' + path, options)).json()).response;
const ownerOptions = { cookie: relogin };
const readAccount = () => api('/accounts/' + accountId, ownerOptions);
const beforeExpense = await readAccount();
assert.equal(beforeExpense.currencyCode, 'IDR');
const createLedgerRow = async (amount, transactionType, note) => {
  const rows = await api('/transactions', {
    method: 'POST', cookie: relogin,
    body: { accountId, categoryId: categories[0].id, amount, transactionType,
      transferNature: 'not_transfer', paymentType: 'creditCard', time: new Date().toISOString(), note },
  });
  assert(Array.isArray(rows) && rows[0]?.id);
  assert.equal(rows[0].amount, amount);
  assert.equal(rows[0].refAmount, amount);
  return rows[0];
};
const expense = await createLedgerRow(125.37, 'expense', 'Synthetic retained expense');
const refund = await createLedgerRow(25.12, 'income', 'Synthetic retained refund');
const refundLink = await api('/transactions/refund', {
  method: 'POST', cookie: relogin, body: { originalTxId: expense.id, refundTxId: refund.id },
});
assert.equal(refundLink.originalTxId, expense.id);
assert.equal(refundLink.refundTxId, refund.id);
const afterRefund = await readAccount();
const cents = (amount) => Math.round(Number(amount) * 100);
assert.equal(cents(afterRefund.currentBalance), cents(beforeExpense.currentBalance) - 12537 + 2512);
assert.equal(cents(afterRefund.refCurrentBalance), cents(afterRefund.currentBalance));
assert(/^[a-zA-Z0-9_-]+$/.test(expense.id) && /^[a-zA-Z0-9_-]+$/.test(refund.id));
const storedRows = sql('SELECT json_agg(t ORDER BY t.amount) FROM (SELECT amount, "refAmount", "userId", "transactionType" FROM "Transactions" WHERE id IN (' +
  "'" + expense.id + "','" + refund.id + "')) t");
assert.deepEqual(storedRows.map((row) => [row.amount, row.refAmount, row.userId, row.transactionType]),
  [[2512, 2512, regular.id, 'income'], [12537, 12537, regular.id, 'expense']]);
console.log('FIN-GEN9 PASS: current IDR expense/refund, exact native and reference cents, persisted owner and balance');

// Synthetic dated FX fixture only: the CI-only Compose project is fresh, no operator
// connection or current market data is used. Use a date before the historical bootstrap window and assert it is unoccupied first.
assert.equal(sql("SELECT to_json(count(*)) FROM \"ExchangeRates\" WHERE \"date\"::date = '1901-03-15'"), 0);
assert.equal(sql("WITH inserted AS (INSERT INTO \"ExchangeRates\" (\"baseCode\", \"quoteCode\", \"date\", \"rate\", \"source\") VALUES ('USD','IDR','1901-03-15',16000,'api-layer') RETURNING 1) SELECT to_json(count(*)) FROM inserted"), 1);
const pair = await api('/currencies/rates/pair?from=IDR&to=USD&date=1901-03-15', ownerOptions);
assert.equal(pair.baseCode, 'IDR');
assert.equal(pair.quoteCode, 'USD');
assert(Math.abs(pair.rate - 1 / 16000) < 1e-10, 'synthetic reciprocal IDR precision lost');
console.log('FIN-GEN9 PASS: synthetic IDR/USD reciprocal 0.0000625');

// Fresh catalog and connection state must stay empty despite direct requests.
assert.deepEqual(await api('/bank-data-providers', ownerOptions), { providers: [] });
assert.deepEqual(await api('/bank-data-providers/connections', ownerOptions), { connections: [] });
for (const provider of ['akahu', 'enable-banking', 'monobank', 'simplefin', 'walutomat', 'lunchflow']) {
  const denied = await request('/api/v1/bank-data-providers/' + provider + '/connect', {
    method: 'POST', cookie: relogin, body: { credentials: { apiToken: 'synthetic-retired-test' } },
  });
  assert.equal(denied.status, 405, 'retired connection request did not fail closed: ' + provider);
}
assert.deepEqual(await api('/bank-data-providers/connections', ownerOptions), { connections: [] });
const syncCheck = await api('/bank-data-providers/sync/check', ownerOptions);
assert.equal(syncCheck.syncTriggered, false);
assert.equal(sql('SELECT to_json(count(*)) FROM "BankDataProviderConnections" WHERE "userId" = ' + regular.id), 0);
console.log('FIN-GEN9 PASS: all six providers denied, catalog and owned connections empty, auto-sync false');

// Import two current rows (after the existing ledger boundary) using the same
// authenticated HTTP contract as the UI. No direct finance-table writes.
const today = new Date(Date.now() + 60000).toISOString().slice(0, 10);
const { jobId } = await api('/import/csv/execute', {
  method: 'POST', cookie: relogin,
  body: {
    fileContent: ['Date,Amount,Description,Category,Account,Currency,Type',
      today + ',10.11,Synthetic coffee,,A,IDR,expense',
      today + ',20.22,Synthetic lunch,,A,IDR,expense'].join('\n'),
    delimiter: ',', columnMapping: { date: 'Date', dateFieldOrder: 'month-first', amount: 'Amount',
      description: 'Description', category: { option: 'map-data-source-column', columnName: 'Category' },
      currency: { option: 'data-source-column', columnName: 'Currency' },
      transactionType: { option: 'data-source-column', columnName: 'Type', incomeValues: ['income'], expenseValues: ['expense'] },
      account: { option: 'data-source-column', columnName: 'Account' } },
    accountMapping: { A: { action: 'link-existing', accountId } },
    categoryMapping: {}, skipDuplicateIndices: [], recalculateBalance: true,
  },
});
assert(typeof jobId === 'string' && jobId.startsWith('csv-import-'));
let progress;
for (let attempt = 0; attempt < 200; attempt++) {
  progress = await api('/import/csv/execute/status/' + encodeURIComponent(jobId), ownerOptions);
  if (progress.status === 'completed' || progress.status === 'failed') break;
  await new Promise((resolve) => setTimeout(resolve, 150));
}
assert.equal(progress?.status, 'completed');
const summary = progress.summary;
assert.equal(summary.imported, 2);
assert.equal(summary.skipped, 0);
assert.deepEqual(summary.errors, []);
assert.equal(summary.newTransactionIds.length, 2);
assert(/^[a-zA-Z0-9_-]+$/.test(summary.batchId));
const importedBefore = await readAccount();
const beforeUndo = regularFinancialRows();

// Real second identity, not an alternate cookie for the same owner.
const outsiderCookie = sessionCookie(await ok('/api/v1/auth/sign-up/email', {
  method: 'POST', body: { email: 'pw-tenant-' + randomUUID() + '@test.local', name: 'Synthetic outsider', password: 'E2eTestPass123!' },
}));
const outsider = await api('/user', { cookie: outsiderCookie });
assert.notEqual(outsider.id, regular.id);
await api('/user/currencies/base', { method: 'POST', cookie: outsiderCookie, body: { currencyCode: 'IDR' } });
// GET-by-id intentionally returns HTTP 200 + null for a missing or unshared row.
const deniedRead = await api('/accounts/' + accountId, { cookie: outsiderCookie });
assert.equal(deniedRead, null, 'unshared account must not be returned');
const foreignUndo = await api('/import/batch/' + summary.batchId, { method: 'DELETE', cookie: outsiderCookie });
assert.deepEqual(foreignUndo, { deletedCount: 0, deletedIds: [] });
assert.deepEqual(regularFinancialRows(), beforeUndo);
assert.equal(cents((await readAccount()).currentBalance), cents(importedBefore.currentBalance));

const undo = await api('/import/batch/' + summary.batchId, { method: 'DELETE', cookie: relogin });
assert.equal(undo.deletedCount, 2);
assert.deepEqual(undo.deletedIds.toSorted(), summary.newTransactionIds.toSorted());
const afterUndo = await readAccount();
for (const field of ['initialBalance', 'currentBalance', 'refInitialBalance', 'refCurrentBalance']) {
  assert.equal(cents(afterUndo[field]), cents(afterRefund[field]), field + ' not restored after CSV undo');
}
const retainedRows = regularFinancialRows();
assert(retainedRows.transactions.some((row) => row.id === expense.id));
assert(retainedRows.transactions.some((row) => row.id === refund.id));
assert(!retainedRows.transactions.some((row) => summary.newTransactionIds.includes(row.id)));
await signout(outsiderCookie);
console.log('FIN-GEN9 PASS: current CSV import and exact undo, cross-owner read/undo denied, retained expense/refund preserved');
