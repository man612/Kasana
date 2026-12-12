import { type APIRequestContext, expect, test } from '@playwright/test';

import {
  API_BASE_URL,
  acceptShareInvitation,
  apiGet,
  completeOnboarding,
  createAccount,
  createCategory,
  createShareInvitation,
  createTransaction,
  extractId,
  getTransaction,
  signInViaApi,
} from '../../helpers/api-client';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

test.use({ viewport: { width: 360, height: 780 }, hasTouch: true });

test('a late shared transaction read cannot reopen its editor or grant edit on another row', async ({
  baseURL,
  page,
  playwright,
}) => {
  if (!baseURL) throw new Error('This test requires a disposable local browser origin');
  for (const origin of [baseURL, API_BASE_URL]) {
    expect(['localhost', '127.0.0.1', '[::1]']).toContain(new URL(origin).hostname);
  }

  const owner = buildTestCredentials({ prefix: 'shared-session-o' });
  const recipient = buildTestCredentials({ prefix: 'shared-session-r' });
  const accountName = 'Shared detail session wallet';
  const ownNote = 'Recipient expense waiting for its detail';
  const ownerNote = 'Owner expense with read-only access';
  const currencyCode = 'IDR';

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
    const categoryId = extractId(
      await createCategory({ request: ownerApi, name: 'Shared detail purchase', color: '#FF00AA' }),
    );
    const { token } = await createShareInvitation({
      request: ownerApi,
      inviteeEmail: recipient.email,
      resourceId: accountId,
      permission: 'write',
      policy: { transactionsWriteScope: 'own' },
    });
    await acceptShareInvitation({ request: recipientApi, token });

    const ownerId = extractId(
      await createTransaction({ request: ownerApi, accountId, categoryId, amount: 12_000, note: ownerNote }),
    );
    const ownId = extractId(
      await createTransaction({ request: recipientApi, accountId, categoryId, amount: 17_250, note: ownNote }),
    );
    const expectedRows = [
      { id: ownerId, note: ownerNote, amount: 12_000 },
      { id: ownId, note: ownNote, amount: 17_250 },
    ].map((row) => ({ ...row, accountId, categoryId, currencyCode }));

    const readRows = async (request: APIRequestContext) =>
      (await apiGet({ request, path: `/api/v1/transactions?limit=50&accountIds=${accountId}` })).response;
    const assertRowsUnchanged = async (request: APIRequestContext) => {
      const rows = await readRows(request);
      expect(rows).toHaveLength(2);
      expect(rows).toEqual(expect.arrayContaining(expectedRows.map((row) => expect.objectContaining(row))));
    };
    await assertRowsUnchanged(ownerApi);
    await assertRowsUnchanged(recipientApi);
    expect((await getTransaction({ request: recipientApi, id: ownId })).response).toMatchObject({
      id: ownId,
      canEdit: true,
    });
    expect((await getTransaction({ request: recipientApi, id: ownerId })).response).toMatchObject({
      id: ownerId,
      canEdit: false,
    });

    const transactionWrites: string[] = [];
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      const method = request.method();
      if (/^\/api\/v1\/transactions(?:\/|$)/.test(path) && ['POST', 'PUT', 'PATCH', 'DELETE'].includes(method)) {
        transactionWrites.push(`${method} ${path}`);
      }
    });
    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
    await page.context().addCookies((await recipientApi.storageState()).cookies);
    await page.goto(`/account/${accountId}`, { waitUntil: 'domcontentloaded' });
    const tab = page.getByRole('tab', { name: /^(Transactions|Transaksi)$/i });
    await tab.click();
    await expect(tab).toHaveAttribute('aria-selected', 'true');

    const rows = page.getByRole('tabpanel').locator('[data-transaction-row]');
    const ownRow = rows.filter({ hasText: ownNote });
    const ownerRow = rows.filter({ hasText: ownerNote });
    const details = page.getByTestId('transaction-read-view');
    const edit = details.getByRole('button', { name: /^(Edit|Sunting)$/i });
    const close = details.getByRole('button', { name: /^(Close|Tutup)$/i });
    const form = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });

    const detailPath = (id: string) => `/api/v1/transactions/${id}`;
    const ownDetailURL = (url: URL) => url.pathname === detailPath(ownId);
    const observeDetail = (id: string) =>
      page.waitForResponse(
        (response) => new URL(response.url()).pathname === detailPath(id) && response.request().method() === 'GET',
      );

    // Pass the request through to the real authenticated service. Only hold back
    // delivery of its original response; do not change canEdit, identity, or data.
    const releaseFirstRead = Promise.withResolvers<void>();
    await page.route(
      ownDetailURL,
      async (route) => {
        if (route.request().method() !== 'GET') return route.continue();
        const response = await route.fetch();
        await releaseFirstRead.promise;
        await route.fulfill({ response });
      },
      { times: 1 },
    );
    const lateOwnDetail = observeDetail(ownId);
    try {
      await ownRow.click();
      await expect(details.getByText(ownNote, { exact: true })).toBeVisible();
      await edit.click();
      await expect(edit).toBeDisabled();
      await expect(edit).toHaveAttribute('aria-busy', 'true');
      await expect(form).toBeHidden();
      await close.click();
      await expect(details).toBeHidden();

      const nextDetail = observeDetail(ownerId);
      await ownerRow.click();
      const received = await nextDetail;
      expect(received.ok()).toBe(true);
      expect((await received.json()).response).toMatchObject({ id: ownerId, canEdit: false });
      await expect(details.getByText(ownerNote, { exact: true })).toBeVisible();
      await expect(edit).toHaveCount(0);
    } finally {
      // Never leave the real route hung if any assertion fails.
      releaseFirstRead.resolve();
    }
    const stale = await lateOwnDetail;
    expect(stale.ok()).toBe(true);
    expect((await stale.json()).response).toMatchObject({ id: ownId, canEdit: true });
    // Let the page process the completed fetch and paint, rather than relying
    // on a negative assertion immediately after releasing the held response.
    await page.evaluate(
      () => new Promise<void>((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve()))),
    );
    await expect(details.getByText(ownerNote, { exact: true })).toBeVisible();
    await expect(details.getByText(ownNote, { exact: true })).toHaveCount(0);
    await expect(edit).toHaveCount(0);
    await expect(form).toBeHidden();

    // Prove the first row remains genuinely writable in a fresh visit through
    // the same list and close the unmodified editor without touching either row.
    await close.click();
    await expect(details).toBeHidden();
    const ownDetailAgain = observeDetail(ownId);
    await ownRow.click();
    const fresh = await ownDetailAgain;
    expect(fresh.ok()).toBe(true);
    expect((await fresh.json()).response).toMatchObject({ id: ownId, canEdit: true });
    await expect(details.getByText(ownNote, { exact: true })).toBeVisible();
    await edit.click();
    await expect(form).toBeVisible();
    await expect(form.getByRole('textbox', { name: /^(Note|Catatan)$/i })).toHaveValue(ownNote);
    await expect(
      form.getByTestId('transaction-account-section').locator('[data-test="account-select-trigger"]'),
    ).toContainText(accountName);
    await expect(form.getByRole('button', { name: /^(Edit transaction|Sunting transaksi)$/i })).toBeDisabled();
    await page.keyboard.press('Escape');
    await expect(form).toBeHidden();
    await expect(details.getByText(ownNote, { exact: true })).toBeVisible();
    await expect(page.getByRole('alertdialog')).toBeHidden();
    await close.click();
    await expect(details).toBeHidden();

    expect(transactionWrites).toEqual([]);
    await assertRowsUnchanged(ownerApi);
    await assertRowsUnchanged(recipientApi);
  } finally {
    await Promise.all([ownerApi.dispose(), recipientApi?.dispose()]);
  }
});
