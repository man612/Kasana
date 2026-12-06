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
async function pollSnapshot(user, accept) {
  const deadline = Date.now() + 30000;
  do {
    const state = snapshot(user.id, user.authUserId);
    if (accept(state)) return state;
    await new Promise((resolve) => setTimeout(resolve, 150));
  } while (Date.now() < deadline);
  throw new Error('Synthetic auth cleanup did not reach the expected persisted state');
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
await ok('/api/v1/auth/sign-up/email', { method: 'POST', body: credentials });
const regularCookie = sessionCookie(await ok('/api/v1/auth/sign-in/email', {
  method: 'POST', body: { email: credentials.email, password: credentials.password },
}));
const regularResponse = await (await ok('/api/v1/user', { cookie: regularCookie })).json();
const regular = appIdentity(regularResponse.response.id);
assert.notEqual(regular.role, 'demo');
await ok('/api/v1/user/currencies/base', { method: 'POST', body: { currencyCode: 'IDR' }, cookie: regularCookie });
await ok('/api/v1/user/currencies', { method: 'POST', body: { currencies: [{ currencyCode: 'IDR' }] }, cookie: regularCookie });
await ok('/api/v1/accounts', {
  method: 'POST', cookie: regularCookie,
  body: { name: 'Synthetic signout account', currencyCode: 'IDR', initialBalance: 12345, creditLimit: 0, accountCategory: 'general' },
});
const regularBefore = snapshot(regular.id, regular.authUserId);
assert(regularBefore.accounts > 0 && regularBefore.sessions > 0 && regularBefore.authAccounts > 0);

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
console.log('B005 real demo signout: app, owned accounts/transactions/categories and auth rows deleted; regular fixture untouched');

await signout(regularCookie);
const signedOut = await pollSnapshot(regular, (state) => state.sessions === 0);
assert.deepEqual(signedOut, { ...regularBefore, sessions: 0 });
assert.deepEqual(appIdentity(regular.id), regular);
const relogin = sessionCookie(await ok('/api/v1/auth/sign-in/email', {
  method: 'POST', body: { email: credentials.email, password: credentials.password },
}));
const signedIn = await (await ok('/api/v1/user', { cookie: relogin })).json();
assert.equal(signedIn.response.id, regular.id);
console.log('B005 real regular signout: session removed, app/auth identity and owned data preserved, login succeeds again');
