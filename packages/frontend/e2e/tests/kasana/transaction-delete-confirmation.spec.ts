import { expect, test } from '@playwright/test';

import {
  apiGet,
  apiPost,
  completeOnboarding,
  createAccount,
  createTransaction,
  extractId,
  getTransaction,
  signInViaApi,
} from '../../helpers/api-client';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

test.use({ viewport: { width: 360, height: 780 }, hasTouch: true });

test('cancels transaction deletion without sending a request, then confirms and removes the row', async ({
  page,
  playwright,
}) => {
  const creds = buildTestCredentials({ prefix: 'lajur-tx-delete-confirm' });
  await signUpAndVerify({ creds });
  const api = await signInViaApi({ playwright, email: creds.email, password: creds.password });
  const note = 'Synthetic deletion confirmation';
  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    const accountId = extractId(
      await createAccount({
        request: api,
        name: 'Wallet deletion audit',
        currencyCode: 'IDR',
        initialBalance: 100_000,
      }),
    );
    const id = extractId(await createTransaction({ request: api, accountId, amount: 12_000, note }));
    await page.context().addCookies((await api.storageState()).cookies);
    const endpoint = (url: URL) => url.pathname.endsWith('/transactions/' + id);
    let deleteRequests = 0;
    page.on('request', (request) => {
      if (request.method() === 'DELETE' && endpoint(new URL(request.url()))) deleteRequests += 1;
    });

    await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
    const row = page.locator('[data-transaction-row]').filter({ hasText: note });
    await row.tap({ noWaitAfter: true });
    const details = page.getByTestId('transaction-read-view');
    await expect(details.getByText(note, { exact: true })).toBeVisible();
    await details.getByRole('button', { name: /^(Sunting|Edit)$/i }).tap({ noWaitAfter: true });
    const form = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
    const remove = form.getByRole('button', { name: /^(Hapus transaksi|Delete transaction)$/i });
    const confirmation = page.getByRole('alertdialog').filter({ hasText: /Pindahkan ke Tempat Sampah|Move to Trash/i });
    await expect(remove).toBeEnabled();
    await remove.click();
    await expect(confirmation).toBeVisible();
    await confirmation.getByRole('button', { name: /^(Batal|Cancel)$/i }).click();
    await expect(confirmation).toBeHidden();
    await expect(form).toBeVisible();
    expect(deleteRequests).toBe(0);

    await remove.click();
    await expect(confirmation).toBeVisible();
    const deleted = page.waitForResponse(
      (response) => endpoint(new URL(response.url())) && response.request().method() === 'DELETE',
    );
    await confirmation.getByRole('button', { name: /^(Hapus|Delete)$/i }).click();
    expect((await deleted).ok()).toBe(true);
    await expect(form).toBeHidden();
    await expect(row).toHaveCount(0);
    expect(deleteRequests).toBe(1);

    // The confirmation promises recoverability. Verify the server-side Trash
    // contract after the real UI deletion, then reload the recovered row.
    const trashBody = await apiGet({ request: api, path: '/api/v1/transactions/trash' });
    const trash = trashBody.response ?? trashBody;
    expect(trash).toHaveLength(1);
    expect(trash[0].transactions.map((tx: { id: string }) => tx.id)).toEqual([id]);
    expect(new Date(trash[0].expiresAt).getTime() - new Date(trash[0].deletedAt).getTime()).toBe(30 * 86400000);
    const restoredBody = await apiPost({
      request: api,
      path: '/api/v1/transactions/trash/restore',
      data: { transactionIds: [id] },
    });
    expect((restoredBody.response ?? restoredBody).restoredIds).toEqual([id]);
    const recoveredBody = await getTransaction({ request: api, id });
    const recovered = recoveredBody.response ?? recoveredBody;
    expect(recovered).toMatchObject({ id, accountId, note });
    expect(Number(recovered.amount)).toBe(12_000);
    await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
    await expect(row).toHaveCount(1);
  } finally {
    await api.dispose();
  }
});
