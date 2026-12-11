import { type APIRequestContext, expect, test } from '@playwright/test';

import {
  API_BASE_URL,
  BASE_URL,
  acceptShareInvitation,
  apiGet,
  completeOnboarding,
  createAccount,
  createCategory,
  createShareInvitation,
  extractId,
  getTransaction,
  signInViaApi,
} from '../../helpers/api-client';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

test.use({ viewport: { width: 360, height: 780 }, hasTouch: true });

for (const permission of ['write', 'read'] as const) {
  test(`account-detail creation respects ${permission} share preselection`, async ({ page, playwright }) => {
    for (const url of [BASE_URL, API_BASE_URL]) {
      expect(['localhost', '127.0.0.1', '[::1]']).toContain(new URL(url).hostname);
    }
    const owner = buildTestCredentials({ prefix: 'shared-preselect-o' });
    const recipient = buildTestCredentials({ prefix: 'shared-preselect-r' });
    const currencyCode = 'IDR';
    const accountName = 'Shared detail wallet';
    const ownAccountName = 'Recipient detail wallet';
    // Account-scoped category graphs put ordinary roots in alphabetical order, before internal roots.
    const categoryName = '000 Owner automatic category';
    const amount = 17_250;
    const note = 'Shared detail automatic category expense';

    await signUpAndVerify({ creds: owner });
    await signUpAndVerify({ creds: recipient });
    const ownerApi = await signInViaApi({ playwright, email: owner.email, password: owner.password });
    let recipientApi: APIRequestContext | undefined;
    try {
      recipientApi = await signInViaApi({ playwright, email: recipient.email, password: recipient.password });
      await completeOnboarding({ request: ownerApi, currencyCode });
      await completeOnboarding({ request: recipientApi, currencyCode });
      const accountId = extractId(
        await createAccount({ request: ownerApi, name: accountName, currencyCode, initialBalance: 100_000 }),
      );
      const ownAccountId = extractId(
        await createAccount({ request: recipientApi, name: ownAccountName, currencyCode, initialBalance: 50_000 }),
      );
      const categoryId = extractId(await createCategory({ request: ownerApi, name: categoryName, color: '#FF00AA' }));
      const { token } = await createShareInvitation({
        request: ownerApi,
        inviteeEmail: recipient.email,
        resourceId: accountId,
        permission,
        ...(permission === 'write' ? { policy: { transactionsWriteScope: 'all' } } : {}),
      });
      await acceptShareInvitation({ request: recipientApi, token });

      const readRows = async (request: APIRequestContext, id: string) => {
        const result = await apiGet({ request, path: `/api/v1/transactions?limit=50&accountIds=${id}` });
        return result.response;
      };
      expect(await readRows(ownerApi, accountId)).toEqual([]);
      expect(await readRows(recipientApi, accountId)).toEqual([]);
      expect(await readRows(recipientApi, ownAccountId)).toEqual([]);
      const writes: string[] = [];
      page.on('request', (request) => {
        const path = new URL(request.url()).pathname;
        if (
          /^\/api\/v1\/transactions(?:\/|$)/.test(path) &&
          ['POST', 'PUT', 'PATCH', 'DELETE'].includes(request.method())
        ) {
          writes.push(`${request.method()} ${path}`);
        }
      });
      await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
      await page.context().addCookies((await recipientApi.storageState()).cookies);
      await page.goto(`/account/${accountId}`, { waitUntil: 'domcontentloaded' });
      await expect(page.getByRole('heading', { name: accountName, exact: true })).toBeVisible();
      const add = page.locator('.shadow-header').getByRole('button', { name: /^(Add|New transaction)$/i });
      const dialog = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
      const account = dialog.getByTestId('transaction-account-section').locator('[data-test="account-select-trigger"]');

      if (permission === 'read') {
        // Read access to the route must not turn into write access to that account.
        await add.click();
        await expect(dialog).toBeVisible();
        await expect(account).toContainText(ownAccountName);
        await account.click();
        const picker = page.locator('[data-test="account-select-dialog"]');
        await expect(picker.getByRole('button', { name: new RegExp(ownAccountName, 'i') })).toBeVisible();
        await expect(picker.getByRole('button', { name: new RegExp(accountName, 'i') })).toHaveCount(0);
        expect(writes).toEqual([]);
        expect(await readRows(ownerApi, accountId)).toEqual([]);
        expect(await readRows(recipientApi, accountId)).toEqual([]);
        expect(await readRows(recipientApi, ownAccountId)).toEqual([]);
        return;
      }

      // Mount the lazy transaction panel before creating, so the original live-list assertion is retained.
      const records = page.getByRole('tab', { name: /^(Transactions|Transaksi)$/i });
      await records.click();
      await expect(records).toHaveAttribute('aria-selected', 'true');
      const row = page.getByRole('tabpanel').locator('[data-transaction-row]').filter({ hasText: note });
      await expect(row).toHaveCount(0);

      const [ownerCategories] = await Promise.all([
        page.waitForResponse((response) => {
          const url = new URL(response.url());
          return (
            response.request().method() === 'GET' &&
            url.pathname === '/api/v1/categories' &&
            url.searchParams.get('accountId') === accountId
          );
        }),
        add.click(),
      ]);
      expect(ownerCategories.status()).toBe(200);
      expect((await ownerCategories.json()).response).toEqual(
        expect.arrayContaining([expect.objectContaining({ id: categoryId, name: categoryName })]),
      );
      await expect(dialog).toBeVisible();
      await expect(account).toContainText(accountName);
      const expense = dialog.getByTestId('transaction-type-switcher').getByRole('button', { name: /Expense/i });
      await expect(expense).toHaveAttribute('aria-pressed', 'true');
      // No account or category picker interaction: this is the retained legacy contract.
      const category = dialog.getByRole('button', { name: /^(Pilih kategori|Select category)$/i });
      await expect(category).toContainText(categoryName);
      await dialog.getByTestId('payment-method-dialog-trigger').click();
      const payment = page.getByTestId('payment-method-dialog');
      await payment.getByRole('button', { name: /^(Tunai|Cash)$/i }).click();
      await expect(payment).toBeHidden();
      const input = dialog.getByTestId('transaction-amount-date-stack').locator('input[inputmode="decimal"]');
      await input.fill('17250');
      await expect(input).toHaveValue('17.250');
      await dialog.getByRole('textbox', { name: /^(Catatan|Note)$/i }).fill(note);
      const submit = dialog.getByRole('button', { name: /^(Buat transaksi|Create transaction)$/i });
      await expect(submit).toBeEnabled();
      expect(writes).toEqual([]);
      const [created] = await Promise.all([
        page.waitForResponse(
          (response) =>
            response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/v1/transactions',
        ),
        submit.click(),
      ]);
      expect(created.status()).toBe(200);
      expect(created.request().postDataJSON()).toMatchObject({
        accountId,
        categoryId,
        amount,
        transactionType: 'expense',
        paymentType: 'cash',
        note,
      });
      const body = await created.json();
      const id = extractId(body);
      const expected = {
        id,
        accountId,
        categoryId,
        amount,
        currencyCode,
        transactionType: 'expense',
        transferNature: 'not_transfer',
        paymentType: 'cash',
        note,
      };
      expect(body.response).toHaveLength(1);
      expect(body.response[0]).toMatchObject(expected);
      await expect(dialog).toBeHidden();
      const assertPersisted = async (request: APIRequestContext) => {
        expect((await getTransaction({ request, id })).response).toMatchObject(expected);
        const rows = await readRows(request, accountId);
        expect(rows).toHaveLength(1);
        expect(rows[0]).toMatchObject(expected);
      };
      await expect(row).toHaveCount(1);
      await expect(row).toBeVisible();
      await assertPersisted(ownerApi);
      await assertPersisted(recipientApi);
      await page.reload({ waitUntil: 'domcontentloaded' });
      await expect(page.getByRole('heading', { name: accountName, exact: true })).toBeVisible();
      await records.click();
      await expect(records).toHaveAttribute('aria-selected', 'true');
      await expect(row).toHaveCount(1);
      await expect(row).toBeVisible();
      await assertPersisted(ownerApi);
      await assertPersisted(recipientApi);
      expect(await readRows(recipientApi, ownAccountId)).toEqual([]);
      expect(writes).toEqual(['POST /api/v1/transactions']);
    } finally {
      await Promise.all([ownerApi.dispose(), recipientApi?.dispose()]);
    }
  });
}
