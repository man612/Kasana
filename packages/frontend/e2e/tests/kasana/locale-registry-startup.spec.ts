import { expect, test } from '@playwright/test';

test.use({ serviceWorkers: 'block' });

const initialRoutes = [
  { locale: 'en', heading: 'Log in to account', registryCount: 0 },
  { locale: 'id', heading: 'Masuk ke akun', registryCount: 0 },
  { locale: 'de', heading: 'Bei deinem Konto anmelden', registryCount: 1 },
] as const;

for (const { locale, heading, registryCount } of initialRoutes) {
  test(`boots the ${locale} sign-in route without fetching other locale registries`, async ({ page }) => {
    const registries = new Set<string>();
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      if (/\/assets\/chunk-loaders-[^/]+\.js$|\/locales\/chunks\/[^/]+\/chunk-loaders\.ts$/.test(path)) {
        registries.add(path);
      }
    });

    await page.addInitScript((language) => localStorage.setItem('preferred-locale', language), locale);
    await page.goto('/sign-in');
    await expect(page.locator('html')).toHaveAttribute('lang', locale);
    await expect(page.getByRole('heading', { name: heading, exact: true })).toBeVisible();
    await expect(page.locator('#lajur-boot')).toHaveCount(0);
    expect(registries.size).toBe(registryCount);
  });
}
