import { expect, test } from '@playwright/test';

import {
  apiGet,
  apiPatch,
  completeOnboarding,
  createAccount,
  createAuthenticatedApiContext,
  createPortfolio,
  createTransaction,
  extractId,
  getTransaction,
  linkTransactionToPortfolio,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

test.use({ viewport: { width: 1360, height: 800 } });

test('portfolio-linked detail closes from the keyboard and restores its Records opener without a write', async ({
  page,
  playwright,
}) => {
  const api = await createAuthenticatedApiContext({
    playwright,
    ...buildTestCredentials({ prefix: 'lajur-linked-keyboard' }),
  });
  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    await apiPatch({
      request: api,
      path: '/api/v1/user/settings',
      data: { locale: 'en', ui: { transactionsTable: { desktopView: 'list' } } },
    });
    const accountId = extractId(
      await createAccount({ request: api, name: 'Linked detail wallet', currencyCode: 'IDR', initialBalance: 100_000 }),
    );
    const portfolioName = 'Linked detail synthetic portfolio';
    const { response: portfolio } = await createPortfolio({ request: api, name: portfolioName });
    const note = 'Synthetic portfolio-linked row';
    const txId = extractId(
      await createTransaction({ request: api, accountId, transactionType: 'expense', amount: 12_000, note }),
    );
    await linkTransactionToPortfolio({ request: api, transactionId: txId, portfolioId: portfolio.id });

    const readTransaction = async () => (await getTransaction({ request: api, id: txId })).response;
    const readLink = async () =>
      (await apiGet({ request: api, path: `/api/v1/transactions/${txId}/portfolio-link` })).response;
    const original = await readTransaction();
    const link = await readLink();
    expect(original).toMatchObject({ id: txId, accountId, note, amount: 12_000, canEdit: true });
    expect(link).toMatchObject({ portfolioId: portfolio.id, portfolioName, transferType: 'deposit' });

    await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
    await page.context().addCookies((await api.storageState()).cookies);
    await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
    const row = page.locator('[data-transaction-row][aria-haspopup="dialog"]').filter({ hasText: note });
    await expect(row).toBeVisible();
    await row.focus();
    await expect(row).toBeFocused();

    const writes: string[] = [];
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      if (
        /^\/api\/v1\/(transactions|investments)(?:\/|$)/.test(path) &&
        /^(POST|PUT|PATCH|DELETE)$/.test(request.method())
      ) {
        writes.push(`${request.method()} ${path}`);
      }
    });

    await page.keyboard.press('Enter');
    const readView = page.getByTestId('transaction-read-view');
    await expect(readView.getByText(note, { exact: true })).toBeVisible();
    const edit = readView.getByRole('button', { name: 'Edit', exact: true });
    await expect(edit).toBeEnabled();
    await edit.focus();
    await expect(edit).toBeFocused();
    await page.keyboard.press('Enter');

    const title = 'Portfolio-linked transaction';
    const dialog = page.getByRole('dialog', { name: title, exact: true });
    const heading = dialog.getByRole('heading', { name: title, exact: true });
    await expect(heading).toBeVisible();
    await expect(dialog.getByRole('link', { name: portfolioName, exact: true })).toBeVisible();
    await expect(dialog.getByRole('button', { name: 'Unlink from portfolio', exact: true })).toBeVisible();
    // The native DialogClose is the heading's sibling; its nested styled button has the same name.
    const close = dialog
      .getByRole('button', { name: 'Close', exact: true })
      .and(heading.locator('..').locator(':scope > button[type="button"]'));
    await close.focus();
    await expect(close).toBeFocused();
    await page.keyboard.press('Escape');

    await expect(dialog).toBeHidden();
    await expect(readView.getByText(note, { exact: true })).toBeVisible();
    await expect(readView.locator('[data-transaction-heading]')).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(readView).toBeHidden();
    await expect(row).toBeFocused();

    expect(await readTransaction()).toEqual(original);
    expect(await readLink()).toEqual(link);
    expect(writes).toEqual([]);
  } finally {
    await api.dispose();
  }
});
