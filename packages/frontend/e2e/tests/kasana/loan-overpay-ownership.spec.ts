import { expect, test } from '@playwright/test';

import {
  apiGet,
  completeOnboarding,
  createAccount,
  createAuthenticatedApiContext,
  createLoan,
  createTransaction,
  extractId,
  getTransaction,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

test.use({ viewport: { width: 1280, height: 900 }, timezoneId: 'Asia/Jakarta' });

test('links an overpaying loan batch only after the same disclosed batch is explicitly confirmed', async ({
  page,
  playwright,
}) => {
  const api = await createAuthenticatedApiContext({
    playwright,
    ...buildTestCredentials({ prefix: 'loan-overpay-ui' }),
  });
  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    const accountId = extractId(
      await createAccount({
        request: api,
        name: 'Dompet uji pembayaran',
        currencyCode: 'IDR',
        initialBalance: 900_000,
      }),
    );
    const owed = 100_000;
    const loanId = extractId(
      await createLoan({ request: api, name: 'Pinjaman uji pembayaran', currencyCode: 'IDR', balance: owed }),
    );
    const candidates = [
      { amount: 80_000, note: 'Pembayaran uji pertama' },
      { amount: 70_000, note: 'Pembayaran uji kedua' },
    ];
    const ids = [];
    for (const row of candidates) {
      ids.push(extractId(await createTransaction({ request: api, accountId, ...row })));
    }
    const loanEndpoint = `/api/v1/loans/${loanId}`;
    const linkEndpoint = `${loanEndpoint}/link-payments`;
    const readLoan = async () => (await apiGet({ request: api, path: loanEndpoint })).response;
    const readLegs = async () =>
      (await apiGet({ request: api, path: `/api/v1/transactions?limit=50&accountIds=${loanId}` })).response;
    expect((await readLoan()).currentBalance).toBe(-owed);

    const submissions: Array<{ transactionIds: string[]; confirmOverpay: boolean }> = [];
    page.on('request', (request) => {
      if (request.method() === 'POST' && new URL(request.url()).pathname === linkEndpoint) {
        submissions.push(request.postDataJSON());
      }
    });
    const waitForLink = () =>
      page.waitForResponse(
        (response) => response.request().method() === 'POST' && new URL(response.url()).pathname === linkEndpoint,
      );
    await page.context().addCookies((await api.storageState()).cookies);
    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'id'));
    await page.goto(`/loans/${loanId}`);
    await page.getByTestId('route-page').getByRole('button', { name: 'Tindakan lainnya', exact: true }).click();
    await page.getByRole('menuitem', { name: 'Hubungkan pembayaran sebelumnya', exact: true }).click();

    const dialog = page.getByRole('dialog', { name: 'Hubungkan pembayaran sebelumnya', exact: true });
    for (const candidate of candidates) {
      const row = dialog.getByText(candidate.note, { exact: true }).locator('xpath=ancestor::label[1]');
      const checkbox = row.getByRole('checkbox');
      await checkbox.click();
      await expect(checkbox).toBeChecked();
    }
    const preflight = waitForLink();
    await dialog.getByRole('button', { name: 'Hubungkan 2', exact: true }).click();
    const rejected = await preflight;
    expect(rejected.status()).toBe(422);
    const excess = candidates.reduce((sum, candidate) => sum + candidate.amount, 0) - owed;
    expect((await rejected.json()).response).toMatchObject({
      code: 'LOAN_PAYMENT_OVERPAY_CONFIRMATION_REQUIRED',
      details: { maxLinkable: owed, overpayBy: excess },
    });
    expect(submissions).toHaveLength(1);
    expect(submissions[0]).toEqual({ transactionIds: ids, confirmOverpay: false });

    const warning = page.getByRole('alertdialog', { name: 'Pembayaran melebihi saldo', exact: true });
    await expect(warning.getByText(/Rp\s*50[.,]000/)).toBeVisible();
    expect((await readLoan()).currentBalance).toBe(-owed);
    expect(await readLegs()).toEqual([]);
    for (const id of ids) {
      expect((await getTransaction({ request: api, id })).response.transferNature).toBe('not_transfer');
    }

    const accepted = waitForLink();
    await warning.getByRole('button', { name: 'Tetap hubungkan', exact: true }).click();
    const linked = await accepted;
    expect(linked.ok()).toBe(true);
    expect((await linked.json()).response.linkedCount).toBe(2);
    await expect(warning).toBeHidden();
    await expect(dialog).toBeHidden();
    expect(submissions).toEqual([
      { transactionIds: ids, confirmOverpay: false },
      { transactionIds: ids, confirmOverpay: true },
    ]);
    expect((await readLoan()).currentBalance).toBe(0);
    const legs = await readLegs();
    expect(legs).toHaveLength(2);
    for (const leg of legs) {
      expect(leg).toMatchObject({ accountId: loanId, transactionType: 'income', transferNature: 'transfer_to_loan' });
    }
    for (const id of ids) {
      expect((await getTransaction({ request: api, id })).response.transferNature).toBe('transfer_to_loan');
    }
  } finally {
    await api.dispose();
  }
});
