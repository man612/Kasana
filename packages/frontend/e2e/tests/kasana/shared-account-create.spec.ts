import { type APIRequestContext, expect, test } from '@playwright/test';

import {
  acceptShareInvitation,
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

    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
    await page.context().addCookies((await recipientApi.storageState()).cookies);
    await page.goto('/dashboard', { waitUntil: 'domcontentloaded' });
    await page
      .locator('.shadow-header')
      .getByRole('button', { name: /^(Tambah|Add|Transaksi Baru|Add transaction)$/i })
      .first()
      .click();

    const dialog = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
    await expect(dialog).toBeVisible();
    await dialog
      .getByTestId('transaction-type-switcher')
      .getByRole('button', { name: /Pengeluaran|Expense/i })
      .click();

    const accountPicker = page.locator('[data-test="account-select-dialog"]');
    await dialog.getByTestId('transaction-account-section').locator('[data-test="account-select-trigger"]').click();
    await accountPicker.getByRole('button', { name: new RegExp(accountName, 'i') }).click();
    await expect(accountPicker).toBeHidden();

    // Select the seeded owner category; automatic default selection is a separate concern.
    const category = dialog.getByRole('button', { name: /^(Pilih kategori|Select category)$/i });
    await category.click();
    await page
      .getByRole('textbox', { name: /Cari kategori|Search category/i })
      .or(page.getByRole('searchbox', { name: /Cari kategori|Search category/i }))
      .fill(categoryName);
    const ownerCategory = page.getByRole('option', { name: categoryName, exact: true });
    await expect(ownerCategory).toHaveCount(1);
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
    const submit = dialog.getByRole('button', { name: /^(Buat transaksi|Create transaction)$/i });
    await expect(submit).toBeEnabled();

    const [created] = await Promise.all([
      page.waitForResponse(
        (response) =>
          response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/v1/transactions',
      ),
      submit.click(),
    ]);
    expect(created.ok(), `Transaction creation returned HTTP ${created.status()}`).toBe(true);
    expect(created.request().postDataJSON()).toMatchObject({ accountId, categoryId, amount });
    const transactionId = extractId(await created.json());
    await expect(dialog).not.toBeVisible({ timeout: 15_000 });

    // Read the exact new transaction through the owner's separate authenticated API context.
    const persisted = await getTransaction({ request: ownerApi, id: transactionId });
    expect(persisted.response).toMatchObject({ id: transactionId, accountId, categoryId, amount, currencyCode });
  } finally {
    await Promise.all([ownerApi.dispose(), recipientApi?.dispose()]);
  }
});
