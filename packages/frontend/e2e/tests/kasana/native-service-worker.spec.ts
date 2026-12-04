import { expect, test } from '@playwright/test';

test('production PWA registers the native service worker and caches its offline document', async ({ page }) => {
  test.skip(process.env.LAJUR_PRODUCTION_BROWSER_SMOKE !== '1', 'Requires the disposable production build');
  await page.goto('/dashboard');
  await expect
    .poll(
      () =>
        page.evaluate(async () => {
          const registration = await navigator.serviceWorker.getRegistration();
          return registration?.active?.state === 'activated' &&
            new URL(registration.active.scriptURL).pathname === '/service-worker.js';
        }),
      { timeout: 20_000 },
    )
    .toBe(true);

  // The initial page is intentionally not claimed during installation.
  await page.reload();
  await expect
    .poll(() =>
      page.evaluate(() => navigator.serviceWorker.controller?.scriptURL.endsWith('/service-worker.js') ?? false),
    )
    .toBe(true);
  expect(await page.evaluate(async () => Boolean(await caches.match('/offline.html')))).toBe(true);
});
