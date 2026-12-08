import { expect, test, type APIRequestContext, type Locator, type Page } from '@playwright/test';

import {
  API_BASE_URL,
  BASE_URL,
  apiGet,
  apiPatch,
  apiPost,
  completeOnboarding,
  createAccount,
  createAuthenticatedApiContext,
  createTransaction,
  extractId,
  getTransaction,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

test.use({ viewport: { width: 390, height: 844 }, hasTouch: true });

const PURCHASE = 'Synthetic partial refund purchase';
const REFUND = 'Synthetic partial refund deposit';
const COST = 12_000;
const RETURNED = 3_000;
const WALLET_START = 50_000;
const CHECKING_START = 20_000;

const assertLoopback = (value: string) => {
  const url = new URL(value);
  expect(['http:', 'https:']).toContain(url.protocol);
  expect(['localhost', '127.0.0.1', '[::1]'], 'Refund tests require disposable loopback').toContain(url.hostname);
};

const row = (page: Page, note: string) => page.locator('[data-transaction-row]').filter({ hasText: note });
const editDialog = (page: Page) =>
  page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });

const openEdit = async (page: Page, note: string) => {
  await row(page, note).tap({ noWaitAfter: true });
  const details = page.getByTestId('transaction-read-view');
  await expect(details.getByText(note, { exact: true })).toBeVisible();
  await details.getByRole('button', { name: 'Edit', exact: true }).tap({ noWaitAfter: true });
  const form = editDialog(page);
  await expect(form).toBeVisible();
  return form;
};

const prepare = async (api: APIRequestContext) => {
  await completeOnboarding({ request: api, currencyCode: 'IDR' });
  await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'en' } });
  const wallet = extractId(
    await createAccount({
      request: api,
      name: 'Refund purchase wallet',
      currencyCode: 'IDR',
      initialBalance: WALLET_START,
    }),
  );
  const checking = extractId(
    await createAccount({
      request: api,
      name: 'Refund receiving account',
      currencyCode: 'IDR',
      initialBalance: CHECKING_START,
    }),
  );
  const purchase = extractId(
    await createTransaction({
      request: api,
      accountId: wallet,
      amount: COST,
      note: PURCHASE,
      time: new Date(Date.now() - 6 * 60 * 60 * 1000).toISOString(),
    }),
  );
  const refund = extractId(
    await createTransaction({
      request: api,
      accountId: checking,
      transactionType: 'income',
      amount: RETURNED,
      note: REFUND,
      time: new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString(),
    }),
  );
  return { wallet, checking, purchase, refund };
};

type Entries = Awaited<ReturnType<typeof prepare>>;

const readPair = (api: APIRequestContext, { purchase, refund }: Entries) =>
  api.get(API_BASE_URL + '/api/v1/transactions/refund', { params: { originalTxId: purchase, refundTxId: refund } });

const accountBalance = async (api: APIRequestContext, id: string) => {
  const result = await apiGet({ request: api, path: '/api/v1/accounts/' + id });
  const balance = (result.response ?? result).currentBalance;
  expect(balance).not.toBeNull();
  expect(balance).not.toBeUndefined();
  return Number(balance);
};

const assertLiveEntries = async (api: APIRequestContext, ids: Entries, linked: boolean) => {
  for (const [id, accountId, transactionType, note, amount] of [
    [ids.purchase, ids.wallet, 'expense', PURCHASE, COST],
    [ids.refund, ids.checking, 'income', REFUND, RETURNED],
  ] as const) {
    const result = await getTransaction({ request: api, id });
    const tx = result.response ?? result;
    expect(tx).toMatchObject({ id, accountId, transactionType, note, refundLinked: linked });
    expect(Number(tx.amount)).toBe(amount);
    expect(Number(tx.refAmount)).toBe(amount);
  }
  expect(await accountBalance(api, ids.wallet)).toBe(WALLET_START - COST);
  expect(await accountBalance(api, ids.checking)).toBe(CHECKING_START + RETURNED);
};

const assertPartialPair = async (api: APIRequestContext, ids: Entries) => {
  const res = await readPair(api, ids);
  expect(res.status()).toBe(200);
  const body = await res.json();
  const data = body.response ?? body;
  expect(data).toMatchObject({ originalTxId: ids.purchase, refundTxId: ids.refund, splitId: null });
  // Whole-refund links may store null; the credited leg is the actual partial amount.
  expect(data.amount === null || Number(data.amount) === RETURNED).toBe(true);
};

const openApp = async (page: Page, api: APIRequestContext) => {
  await page.context().addCookies((await api.storageState()).cookies);
  await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
  await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
  await expect(page.locator('html')).toHaveAttribute('lang', 'en');
};

const saveEdit = async (page: Page, form: Locator, id: string) => {
  const endpoint = '/api/v1/transactions/' + id;
  const [response] = await Promise.all([
    page.waitForResponse((r) => new URL(r.url()).pathname === endpoint && r.request().method() === 'PUT'),
    form.getByRole('button', { name: 'Edit transaction', exact: true }).click(),
  ]);
  expect(response.ok()).toBe(true);
  await expect(form).toBeHidden();
  return response.request().postDataJSON();
};

test.describe('Refund lifecycle in retained transaction and trash routes', () => {
  let api: APIRequestContext;

  test.beforeEach(async ({ playwright }) => {
    assertLoopback(BASE_URL);
    assertLoopback(API_BASE_URL);
    assertLoopback(test.info().project.use.baseURL ?? BASE_URL);
    api = await createAuthenticatedApiContext({ playwright, ...buildTestCredentials({ prefix: 'refund-lifecycle' }) });
  });

  test.afterEach(async () => {
    await api?.dispose();
  });

  test('cancels the refund picker, saves the partial link, then unlinks without changing either ledger entry', async ({
    page,
  }) => {
    const ids = await prepare(api);
    await openApp(page, api);
    const writes: string[] = [];
    page.on('request', (request) => {
      const pathname = new URL(request.url()).pathname;
      if (/^\/api\/v1\/transactions(?:\/|$)/.test(pathname) && /^(POST|PUT|PATCH|DELETE)$/.test(request.method())) {
        writes.push(request.method() + ' ' + pathname);
      }
    });

    const form = await openEdit(page, REFUND);
    const selectPurchase = async () => {
      // The retained mobile editor exposes optional fields through the portalled Add details menu.
      await form.getByRole('button', { name: /^Add details/ }).click();
      await page.getByRole('button', { name: 'Link refund', exact: true }).click();
      const picker = page.getByRole('dialog', { name: 'Link refund', exact: true });
      await expect(picker).toBeVisible();
      await picker.getByPlaceholder('Search notes…', { exact: true }).fill(PURCHASE);
      const candidate = row(page, PURCHASE).and(picker.locator('[data-transaction-row]'));
      await expect(candidate).toHaveCount(1);
      const checkbox = candidate.getByRole('checkbox');
      await expect(checkbox).toHaveCount(1);
      await checkbox.click();
      await expect(checkbox).toBeChecked();
      await expect(picker.getByRole('button', { name: 'Save', exact: true })).toBeEnabled();
      return picker;
    };

    const canceled = await selectPurchase();
    await canceled.getByRole('button', { name: 'Close', exact: true }).click();
    await expect(canceled).toBeHidden();
    expect((await readPair(api, ids)).status()).toBe(404);
    expect(writes).toEqual([]);

    const confirmed = await selectPurchase();
    await confirmed.getByRole('button', { name: 'Save', exact: true }).click();
    await expect(confirmed).toBeHidden();
    await expect(form.getByRole('button', { name: 'Unlink refund', exact: true })).toBeVisible();
    expect((await readPair(api, ids)).status()).toBe(404);
    expect(writes).toEqual([]);
    expect(await saveEdit(page, form, ids.refund)).toMatchObject({
      refundsTargets: [{ txId: ids.purchase, splitId: null }],
    });
    await assertPartialPair(api, ids);
    await assertLiveEntries(api, ids, true);

    await page.reload({ waitUntil: 'domcontentloaded' });
    const linkedForm = await openEdit(page, REFUND);
    const unlink = linkedForm.getByRole('button', { name: 'Unlink refund', exact: true });
    const submit = linkedForm.getByRole('button', { name: 'Edit transaction', exact: true });
    await expect(unlink).toBeEnabled();
    await expect(submit).toBeDisabled();
    await unlink.click();
    await expect(unlink).toHaveCount(0);
    await expect(submit).toBeEnabled();
    await assertPartialPair(api, ids);
    expect(await saveEdit(page, linkedForm, ids.refund)).toMatchObject({ refundsTargets: null });
    expect((await readPair(api, ids)).status()).toBe(404);
    await assertLiveEntries(api, ids, false);
    expect(writes).toEqual(Array(2).fill('PUT /api/v1/transactions/' + ids.refund));
  });

  test('trash and restore of a purchase hides and then recovers its original refund pair', async ({ page }) => {
    const ids = await prepare(api);
    await apiPost({
      request: api,
      path: '/api/v1/transactions/refund',
      data: { originalTxId: ids.purchase, refundTxId: ids.refund, amount: RETURNED },
    });
    await assertPartialPair(api, ids);
    await assertLiveEntries(api, ids, true);
    await openApp(page, api);
    const form = await openEdit(page, PURCHASE);
    await form.getByRole('button', { name: 'Delete transaction', exact: true }).click();
    const confirmation = page.getByRole('alertdialog').filter({ hasText: /Move to Trash/i });
    await expect(confirmation).toBeVisible();
    const [deleted] = await Promise.all([
      page.waitForResponse(
        (r) =>
          new URL(r.url()).pathname === '/api/v1/transactions/' + ids.purchase && r.request().method() === 'DELETE',
      ),
      confirmation.getByRole('button', { name: 'Delete', exact: true }).click(),
    ]);
    expect(deleted.ok()).toBe(true);
    await expect(form).toBeHidden();
    await expect(row(page, PURCHASE)).toHaveCount(0);
    await expect(row(page, REFUND)).toHaveCount(1);
    expect((await readPair(api, ids)).status()).toBe(404);
    const incomeResult = await getTransaction({ request: api, id: ids.refund });
    expect(incomeResult.response ?? incomeResult).toMatchObject({ refundLinked: false });
    expect(await accountBalance(api, ids.wallet)).toBe(WALLET_START);
    expect(await accountBalance(api, ids.checking)).toBe(CHECKING_START + RETURNED);

    await page.goto('/transactions/trash', { waitUntil: 'domcontentloaded' });
    await row(page, PURCHASE).click();
    const restore = page.getByRole('button', { name: 'Restore', exact: true });
    await expect(restore).toBeVisible();
    const [restored] = await Promise.all([
      page.waitForResponse(
        (r) => new URL(r.url()).pathname === '/api/v1/transactions/trash/restore' && r.request().method() === 'POST',
      ),
      restore.click(),
    ]);
    expect(restored.ok()).toBe(true);
    expect(restored.request().postDataJSON()).toMatchObject({ transactionIds: [ids.purchase] });
    const body = await restored.json();
    expect((body.response ?? body).restoredIds).toEqual([ids.purchase]);
    await expect(row(page, PURCHASE)).toHaveCount(0);
    await assertPartialPair(api, ids);
    await assertLiveEntries(api, ids, true);
    await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
    await expect(row(page, PURCHASE)).toHaveCount(1);
    await expect(row(page, REFUND)).toHaveCount(1);
  });
});
