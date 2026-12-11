import { expect, test } from '@playwright/test';

import {
  apiGet,
  completeOnboarding,
  createAccount,
  createTransaction,
  extractId,
  getTransaction,
  signInViaApi,
} from '../../helpers/api-client';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

test.use({ viewport: { width: 360, height: 780 }, hasTouch: true });

test('retains the dirty draft and restores keyboard focus through the nested account picker', async ({
  page,
  playwright,
}) => {
  const credentials = buildTestCredentials({ prefix: 'g52-account-focus' });
  await signUpAndVerify({ creds: credentials });
  const api = await signInViaApi({ playwright, email: credentials.email, password: credentials.password });
  const original = 'Original G52 account-picker note';
  const dirty = 'Unsaved G52 account-picker note';
  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    const source = extractId(
      await createAccount({ request: api, name: 'G52 source wallet', currencyCode: 'IDR', initialBalance: 100000 }),
    );
    const target = extractId(
      await createAccount({ request: api, name: 'G52 second wallet', currencyCode: 'IDR', initialBalance: 45000 }),
    );
    const id = extractId(await createTransaction({ request: api, accountId: source, amount: 12000, note: original }));
    const snapshot = async () => {
      const response = await getTransaction({ request: api, id });
      const accountResponse = await apiGet({ request: api, path: '/api/v1/accounts' });
      const rows = accountResponse.response ?? accountResponse;
      const balance = (accountId: string) => {
        const row = rows.find((item: { id: string }) => item.id === accountId);
        expect(row).toBeTruthy();
        return [Number(row.currentBalance), Number(row.refCurrentBalance)];
      };
      const transaction = response.response ?? response;
      return {
        transaction: {
          id: transaction.id,
          accountId: transaction.accountId,
          note: transaction.note,
          amount: Number(transaction.amount),
        },
        source: balance(source),
        target: balance(target),
      };
    };
    const before = await snapshot();
    expect(before.transaction).toEqual({ id, accountId: source, note: original, amount: 12000 });
    await page.context().addCookies((await api.storageState()).cookies);
    await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
    const writes: string[] = [];
    page.on('request', (request) => {
      if (
        ['PUT', 'PATCH', 'DELETE'].includes(request.method()) &&
        new URL(request.url()).pathname.endsWith('/transactions/' + id)
      ) {
        writes.push(request.method());
      }
    });
    const row = page.locator('[data-transaction-row]').filter({ hasText: original });
    await row.tap({ noWaitAfter: true });
    const details = page.getByTestId('transaction-read-view');
    // Make the real transition boundary observable on fast runners. The editor
    // must remain keyboard-usable while entering and when the animation ends.
    await page.addStyleTag({ content: '.lajur-detail-edit-enter-active { transition-duration: 1400ms !important; }' });
    await details.getByRole('button', { name: /^(Sunting|Edit)$/i }).tap({ noWaitAfter: true });
    const editor = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
    const note = editor.getByRole('textbox', { name: /^(Catatan|Note)$/i });
    const submit = editor.getByRole('button', { name: /^(Sunting transaksi|Edit transaction)$/i });
    const accountTrigger = editor
      .getByTestId('transaction-account-section')
      .locator('[data-test="account-select-trigger"]');
    const picker = page.locator('[data-test="account-select-dialog"]');
    const discard = page.getByRole('alertdialog').filter({ hasText: /Tutup tanpa menyimpan|Close without saving/i });
    const containsFocus = (element: Element) => element.contains(document.activeElement);

    await expect(note).toHaveValue(original);
    await expect(submit).toBeDisabled();
    await note.fill(dirty);
    await expect(submit).toBeEnabled();
    const entering = editor.locator('.lajur-detail-edit-enter-active');
    await expect(entering).toHaveCount(1);
    await expect(accountTrigger).toBeEnabled();
    await accountTrigger.focus();
    await expect(accountTrigger).toBeFocused();
    await expect(entering).toHaveCount(0);
    await expect(accountTrigger).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(picker).toBeVisible();
    await expect(picker.getByRole('button', { name: /G52 second wallet/i })).toBeVisible();
    // A mobile picker must own keyboard focus without forcing the search keyboard open.
    await expect.poll(() => picker.evaluate(containsFocus)).toBe(true);
    const search = picker.locator('input[type="search"]');
    await expect(search).toBeVisible();
    await expect(search).not.toBeFocused();
    for (const key of ['Tab', 'Shift+Tab']) {
      await page.keyboard.press(key);
      await expect.poll(() => picker.evaluate(containsFocus)).toBe(true);
    }
    await page.keyboard.press('Escape');
    await expect(picker).toBeHidden();
    await expect(discard).toBeHidden();
    await expect(note).toHaveValue(dirty);
    await expect(accountTrigger).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(discard).toBeVisible();
    await discard.getByRole('button', { name: /^(Batal|Cancel)$/i }).press('Enter');
    await expect(discard).toBeHidden();
    await expect(note).toHaveValue(dirty);
    await expect.poll(() => editor.evaluate(containsFocus)).toBe(true);
    await page.keyboard.press('Escape');
    await expect(discard).toBeVisible();
    await discard.getByRole('button', { name: /^(Buang|Discard)$/i }).press('Enter');
    await expect(editor).toBeHidden();
    await expect(details.getByText(original, { exact: true })).toBeVisible();
    expect(writes).toEqual([]);
    expect(await snapshot()).toEqual(before);
  } finally {
    await api.dispose();
  }
});
