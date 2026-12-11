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
import { loginViaUI } from '../../helpers/auth';
import { buildTestCredentials, signUpAndVerify } from '../../helpers/test-setup';

// Real browser on the disposable stack, no operator data or destructive write.
test.describe('Retained security navigation after product archive retirement', () => {
  test.use({ viewport: { width: 320, height: 700 } });

  test('keeps session and password tabs reachable and cancels a wipe without changing the IDR ledger', async ({
    page,
    playwright,
  }) => {
    test.setTimeout(90_000);
    const creds = buildTestCredentials({ prefix: 'lajur-security-retained' });
    await signUpAndVerify({ creds });
    const api = await signInViaApi({ playwright, email: creds.email, password: creds.password });
    try {
      await completeOnboarding({ request: api, currencyCode: 'IDR' });
      const accountId = extractId(
        await createAccount({ request: api, name: 'Synthetic retained security', currencyCode: 'IDR', initialBalance: 1000 }),
      );
      const transactionId = extractId(
        await createTransaction({ request: api, accountId, amount: 125.37, note: 'Synthetic wipe cancellation' }),
      );
      const before = (await apiGet({ request: api, path: '/api/v1/accounts/' + accountId })).response;
      expect(before.currentBalance).toBeCloseTo(874.63, 2);
      await loginViaUI({ page, email: creds.email, password: creds.password });

      let wipeRequests = 0;
      page.on('request', (request) => {
        if (request.method() === 'POST' && new URL(request.url()).pathname === '/api/v1/user/wipe-data') {
          wipeRequests++;
        }
      });

      await page.goto('/settings/security');
      await expect(page).toHaveURL(/\/settings\/security\/login-methods$/);
      const loginTab = page.getByRole('tab', { name: /Metode Masuk|Login methods/i });
      const sessionsTab = page.getByRole('tab', { name: /Sesi Aktif|Active sessions/i });
      const passwordTab = page.getByRole('tab', { name: /^(Kata Sandi|Password)$/i });
      const dangerTab = page.getByRole('tab', { name: /Zona Berbahaya|Danger zone/i });
      await expect(loginTab).toBeVisible();
      await expect(page.getByRole('tab', { name: /Cadangan & Pemulihan|Backup & restore/i })).toHaveCount(0);

      await sessionsTab.click();
      await expect(page).toHaveURL(/\/settings\/security\/sessions$/);
      const currentSession = page.getByTestId('session-item').filter({ hasText: /Saat Ini|Current/i });
      await expect(currentSession).toHaveCount(1);
      await expect(currentSession.getByRole('button')).toHaveCount(0);
      const otherSession = page.getByTestId('session-item').filter({ hasNotText: /Saat Ini|Current/i });
      const revoke = otherSession.first().getByRole('button', { name: /^(Keluar dari |Sign out )/i });
      await expect(revoke).toBeVisible();
      await expect(revoke).toHaveAttribute('aria-busy', 'false');
      await revoke.focus();
      await expect(revoke).toBeFocused();
      await passwordTab.click();
      await expect(page).toHaveURL(/\/settings\/security\/password$/);
      await expect(page.getByRole('button', { name: /Ubah Kata Sandi|Change password/i })).toBeVisible();

      await dangerTab.click();
      await expect(page).toHaveURL(/\/settings\/security\/danger$/);
      const wipe = page.getByRole('button', { name: /^(Hapus data|Wipe data)$/i });
      await wipe.click();
      const confirmation = page.getByRole('alertdialog', { name: /Hapus semua data Anda\?|Wipe all your data\?/i });
      await expect(confirmation).toBeVisible();
      const confirm = confirmation.getByRole('button', { name: /^(Hapus data|Wipe data)$/i });
      await expect(confirm).toBeDisabled();
      await confirmation.getByPlaceholder('WIPE MY DATA').fill('incorrect');
      await expect(confirm).toBeDisabled();
      await confirmation.getByRole('button', { name: /^(Batal|Cancel)$/i }).click();
      await expect(confirmation).toBeHidden();
      await expect(wipe).toBeVisible();

      expect(wipeRequests).toBe(0);
      const after = (await apiGet({ request: api, path: '/api/v1/accounts/' + accountId })).response;
      expect(after.id).toBe(accountId);
      expect(after.currentBalance).toBe(before.currentBalance);
      const transaction = (await getTransaction({ request: api, id: transactionId })).response;
      expect(transaction).toMatchObject({ id: transactionId, accountId, amount: 125.37 });
    } finally {
      await api.dispose();
    }
  });
});
