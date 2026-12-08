import { expect, test } from '@playwright/test';

import {
  completeOnboarding,
  createAccount,
  createCategory,
  createTransaction,
  extractId,
  getTransaction,
  signInViaApi,
} from '../../helpers/api-client';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

test.use({ viewport: { width: 360, height: 780 }, hasTouch: true });

test('keeps mobile category search usable from the keyboard after clearing it', async ({ page, playwright }) => {
  const credentials = buildTestCredentials({ prefix: 'g52-category-focus' });
  await signUpAndVerify({ creds: credentials });
  const api = await signInViaApi({ playwright, email: credentials.email, password: credentials.password });
  const originalNote = 'Original category picker note';
  const draftNote = 'Unsaved category picker note';
  const categoryName = 'G52 pantry';

  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    const accountId = extractId(
      await createAccount({ request: api, name: 'G52 category wallet', currencyCode: 'IDR', initialBalance: 100_000 }),
    );
    const categoryId = extractId(await createCategory({ request: api, name: categoryName, color: '#6048a5' }));
    const id = extractId(
      await createTransaction({ request: api, accountId, categoryId, amount: 12_000, note: originalNote }),
    );
    const before = await getTransaction({ request: api, id });

    await page.context().addCookies((await api.storageState()).cookies);
    await page.goto('/transactions', { waitUntil: 'domcontentloaded' });
    await page.locator('[data-transaction-row]').getByText(originalNote, { exact: true }).tap();
    await page
      .getByTestId('transaction-read-view')
      .getByRole('button', { name: /^(Sunting|Edit)$/i })
      .tap();

    const editor = page.getByRole('dialog').filter({ has: page.getByTestId('transaction-type-switcher') });
    const note = editor.getByRole('textbox', { name: /^(Catatan|Note)$/i });
    const trigger = editor.getByRole('button', { name: /^(Pilih kategori|Select category)$/i });
    const picker = page.getByRole('dialog', { name: /^(Pilih kategori|Select category)$/i });
    const search = picker.getByRole('textbox', { name: /^(Cari kategori|Search category)$/i });
    const clear = picker.getByRole('button', { name: /^(Bersihkan pencarian|Clear search)$/i });
    const category = picker.getByRole('option', { name: categoryName, exact: true });

    await note.fill(draftNote);
    await expect(trigger).toContainText(categoryName);
    await trigger.focus();
    await page.keyboard.press('Enter');
    await expect(picker).toBeVisible();
    await expect(search).not.toBeFocused();

    await page.keyboard.press('Tab'); // Close button
    await page.keyboard.press('Tab'); // Search
    await expect(search).toBeFocused();
    await page.keyboard.type('no-category-g52-match');
    await expect(category).toHaveCount(0);
    await page.keyboard.press('Tab');
    await expect(clear).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(search).toHaveValue('');
    await expect(search).toBeFocused();

    await page.keyboard.type(categoryName);
    await expect(search).toHaveValue(categoryName);
    // Clearing the query can leave an exiting tree row during the search-result remount.
    await expect(category).toHaveCount(1);
    await expect(category).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(picker).toBeHidden();
    await expect(trigger).toBeFocused();
    await expect(trigger).toContainText(categoryName);
    await expect(note).toHaveValue(draftNote);
    await expect(page.getByRole('alertdialog')).toBeHidden();
    expect(await getTransaction({ request: api, id })).toEqual(before);
  } finally {
    await api.dispose();
  }
});
