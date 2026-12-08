import { expect, test } from '@playwright/test';

import { API_BASE_URL, BASE_URL } from '../../helpers/api-client';
import { loginViaUI } from '../../helpers/auth';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

const baseCurrencyPath = '/api/v1/user/currencies/base';

test.use({ viewport: { width: 390, height: 844 }, hasTouch: true, locale: 'id-ID', timezoneId: 'Asia/Jakarta' });

test('confirms Rupiah once for a fresh login and retains it after reload', async ({ page }) => {
  for (const url of [BASE_URL, API_BASE_URL]) {
    expect(['localhost', '127.0.0.1', '[::1]']).toContain(new URL(url).hostname);
  }

  const { email, password, name } = buildTestCredentials({ prefix: 'kasana-first-idr' });
  await signUpAndVerify({ creds: { email, password, name } });
  await page.addInitScript(() => localStorage.setItem('preferred-locale', 'id'));

  await loginViaUI({ page, email, password });
  await expect(page).toHaveURL(/\/welcome(?:[?#]|$)/);
  await expect(page.getByRole('heading', { name: 'Pilih Mata Uang Dasar' })).toBeVisible();
  const baseBefore = await page.request.get(baseCurrencyPath);
  expect(baseBefore.ok()).toBe(true);
  expect(await baseBefore.json()).toMatchObject({ response: null });

  const submit = page.getByRole('button', { name: 'Konfirmasi Mata Uang', exact: true });
  await expect(submit).toBeEnabled();
  await expect(page.getByText('IDR - Rupiah Indonesia', { exact: true })).toBeVisible();

  let submissions = 0;
  const pathChanges: string[] = [];
  page.on('request', (request) => {
    if (request.method() === 'POST' && new URL(request.url()).pathname === baseCurrencyPath) submissions++;
  });
  page.on('framenavigated', (frame) => {
    if (frame === page.mainFrame()) pathChanges.push(new URL(frame.url()).pathname);
  });

  const [confirmed] = await Promise.all([
    page.waitForResponse(
      (response) => response.request().method() === 'POST' && new URL(response.url()).pathname === baseCurrencyPath,
    ),
    submit.click(),
  ]);
  expect(confirmed.ok()).toBe(true);
  expect(confirmed.request().postDataJSON()).toEqual({ currencyCode: 'IDR' });
  await expect(page).toHaveURL(/\/dashboard(?:[?#]|$)/, { timeout: 30_000 });
  await expect(submit).not.toBeVisible();
  await page.reload();
  await expect(page).toHaveURL(/\/dashboard(?:[?#]|$)/);
  await expect(submit).not.toBeVisible();

  const persisted = await page.request.get(baseCurrencyPath);
  expect(persisted.ok()).toBe(true);
  expect(await persisted.json()).toMatchObject({ response: { currencyCode: 'IDR', isDefaultCurrency: true } });
  // The initial Welcome navigation can still be reported after the listener is attached.
  // A return to Welcome after reaching the dashboard is the regression.
  const firstDashboardIndex = pathChanges.indexOf('/dashboard');
  expect(firstDashboardIndex).toBeGreaterThanOrEqual(0);
  expect(pathChanges.slice(firstDashboardIndex + 1)).not.toContain('/welcome');
  expect(submissions).toBe(1);
});
