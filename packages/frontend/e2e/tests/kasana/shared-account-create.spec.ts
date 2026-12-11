import { type APIRequestContext, expect, test } from '@playwright/test';

import {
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

test('write/all recipient creates a shared-account transaction with the selected owner category', async ({
  page,
  playwright,
}) => {
  const owner = buildTestCredentials({ prefix: 'shared-create-o' });
  const recipient = buildTestCredentials({ prefix: 'shared-create-r' });
  const currencyCode = 'USD';
  const amount = 17.25;
  const accountName = `Shared Wallet ${owner.name}`;
  const categoryName = `OwnerOnly-${owner.name}`;
  const note = 'Shared account browser expense';

  await signUpAndVerify({ creds: owner });
  await signUpAndVerify({ creds: recipient });

  const ownerApi = await signInViaApi({ playwright, email: owner.email, password: owner.password });
  let recipientApi: APIRequestContext | undefined;

  try {
    recipientApi = await signInViaApi({ playwright, email: recipient.email, password: recipient.password });
    await completeOnboarding({ request: ownerApi, currencyCode });
    await completeOnboarding({ request: recipientApi, currencyCode });

    const accountId = extractId(
      await createAccount({ request: ownerApi, name: accountName, currencyCode, initialBalance: 1000 }),
    );
    const categoryId = extractId(await createCategory({ request: ownerApi, name: categoryName, color: '#FF00AA' }));
    await createAccount({ request: recipientApi, name: 'Recipient Wallet', currencyCode, initialBalance: 500 });

    const { token } = await createShareInvitation({
      request: ownerApi,
      inviteeEmail: recipient.email,
      resourceId: accountId,
      permission: 'write',
      policy: { transactionsWriteScope: 'all' },
    });
    await acceptShareInvitation({ request: recipientApi, token });

    const readAccountTransactions = async (request: APIRequestContext) => {
      const result = await apiGet({ request, path: `/api/v1/transactions?limit=50&accountIds=${accountId}` });
      return result.response;
    };
    // A fresh account must have no ordinary transactions before the browser write.
    expect(await readAccountTransactions(ownerApi)).toEqual([]);
    expect(await readAccountTransactions(recipientApi)).toEqual([]);

    const transactionWrites: string[] = [];
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      const method = request.method();
      if (
        (method === 'POST' && path === '/api/v1/transactions') ||
        (['PUT', 'PATCH', 'DELETE'].includes(method) && path.startsWith('/api/v1/transactions/'))
      ) {
        transactionWrites.push(`${method} ${path}`);
      }
    });

    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
    await page.context().addCookies((await recipientApi.storageState()).cookies);
    // Register before navigation: a fresh browser may preselect an account as the form mounts.
    const ownerCategoriesLoaded = page.waitForResponse((response) => {
      const url = new URL(response.url());
      return (
        response.request().method() === 'GET' &&
        url.pathname === '/api/v1/categories' &&
        url.searchParams.get('accountId') === accountId
      );
    });
    await page.goto('/dashboard', { waitUntil: 'domcontentloaded' });
    await page
      .locator('.shadow-header')
      .getByRole('button', { name: /^(Tambah|Add|Transaksi Baru|Add transaction|New transaction)$/i })
      .first()
      .click();

    const dialog = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
    await expect(dialog).toBeVisible();
    const expense = dialog
      .getByTestId('transaction-type-switcher')
      .getByRole('button', { name: /Pengeluaran|Expense/i });
    await expense.click();
    await expect(expense).toHaveAttribute('aria-pressed', 'true');

    const accountPicker = page.locator('[data-test="account-select-dialog"]');
    await dialog.getByTestId('transaction-account-section').locator('[data-test="account-select-trigger"]').click();
    await accountPicker.getByRole('button', { name: new RegExp(accountName, 'i') }).click();
    await expect(accountPicker).toBeHidden();

    // Require the real account-scoped fetch to succeed, then wait for the owner-only
    // option to render. The global category list may also contain shared categories.
    const categoryResponse = await ownerCategoriesLoaded;
    expect(categoryResponse.status()).toBe(200);
    expect((await categoryResponse.json()).response).toEqual(
      expect.arrayContaining([expect.objectContaining({ id: categoryId, name: categoryName })]),
    );
    const category = dialog.getByRole('button', { name: /^(Pilih kategori|Select category)$/i });
    await category.click();
    await page
      .getByRole('textbox', { name: /Cari kategori|Search category/i })
      .or(page.getByRole('searchbox', { name: /Cari kategori|Search category/i }))
      .fill(categoryName);
    const ownerCategory = page.getByRole('option', { name: categoryName, exact: true });
    await expect(ownerCategory).toHaveCount(1);
    await expect(ownerCategory).toBeVisible();
    await ownerCategory.click();
    await expect(category).toContainText(categoryName);

    await dialog.getByTestId('payment-method-dialog-trigger').click();
    const payment = page.getByTestId('payment-method-dialog');
    await payment.getByRole('button', { name: /^(Tunai|Cash)$/i }).click();
    await expect(payment).toBeHidden();

    // FormattedAmountField always uses id-ID separators, even for USD and an English UI.
    const input = dialog.getByTestId('transaction-amount-date-stack').locator('input[inputmode="decimal"]');
    await input.fill('17,25');
    await expect(input).toHaveValue('17,25');
    await dialog.getByRole('textbox', { name: /^(Catatan|Note)$/i }).fill(note);
    const submit = dialog.getByRole('button', { name: /^(Buat transaksi|Create transaction)$/i });
    await expect(submit).toBeEnabled();

    const [created] = await Promise.all([
      page.waitForResponse(
        (response) =>
          response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/v1/transactions',
      ),
      submit.click(),
    ]);
    expect(created.status(), 'Ordinary transaction creation must return HTTP 200').toBe(200);
    const submitted = created.request().postDataJSON();
    expect(submitted).toMatchObject({
      accountId,
      categoryId,
      amount,
      transactionType: 'expense',
      paymentType: 'cash',
      note,
    });
    // The ordinary client payload leaves transferNature to the server default.
    expect(submitted).not.toHaveProperty('destinationAccountId');
    const body = await created.json();
    const transactionId = extractId(body);
    await expect(dialog).not.toBeVisible({ timeout: 15_000 });

    const expected = {
      id: transactionId,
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
    const assertPersisted = async (request: APIRequestContext) => {
      const persisted = await getTransaction({ request, id: transactionId });
      expect(persisted.response).toMatchObject(expected);
      const rows = await readAccountTransactions(request);
      expect(rows).toHaveLength(1);
      expect(rows[0]).toMatchObject(expected);
    };

    // Independent authenticated reads by both permitted actors, not the mutation's response alone.
    await assertPersisted(ownerApi);
    await assertPersisted(recipientApi);
    expect(transactionWrites).toEqual(['POST /api/v1/transactions']);

    // Reload the real transaction list without submitting anything else, then prove the
    // same single row is still visible and unchanged to both permitted actors.
    await page.goto(`/account/${accountId}`, { waitUntil: 'domcontentloaded' });
    const showPersistedRow = async () => {
      // Account detail initially mounts Details, not the lazy Transactions panel.
      const records = page.getByRole('tab', { name: /^(Transactions|Transaksi)$/i });
      await records.click();
      await expect(records).toHaveAttribute('aria-selected', 'true');
      const row = page.getByRole('tabpanel').locator('[data-transaction-row]').filter({ hasText: note });
      await expect(row).toHaveCount(1);
      await expect(row).toBeVisible();
    };
    await showPersistedRow();
    await page.reload({ waitUntil: 'domcontentloaded' });
    await showPersistedRow();
    await assertPersisted(ownerApi);
    await assertPersisted(recipientApi);
    expect(transactionWrites).toEqual(['POST /api/v1/transactions']);
  } finally {
    await Promise.all([ownerApi.dispose(), recipientApi?.dispose()]);
  }
});
