import { expect, test, type APIRequestContext, type Page, type Request } from '@playwright/test';

import {
  API_BASE_URL,
  apiGet,
  apiPatch,
  completeOnboarding,
  createAuthenticatedApiContext,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

test.use({ serviceWorkers: 'block' });

const SETTINGS = '/api/v1/user/settings';
const isSettingsPatch = (request: Request) =>
  request.method() === 'PATCH' && new URL(request.url()).pathname === SETTINGS;

const openAppearance = async (page: Page, request: APIRequestContext, locale: 'en' | 'id') => {
  await page.context().addCookies((await request.storageState()).cookies);
  await page.addInitScript((language) => localStorage.setItem('preferred-locale', language), locale);
  await page.goto('/settings/appearance');
  await expect(page.locator('html')).toHaveAttribute('lang', locale);
};

const readSettings = async (request: APIRequestContext) => {
  const body = await apiGet({ request, path: SETTINGS });
  return body.response ?? body;
};

const expectScheme = async (page: Page, theme: 'light' | 'dark') => {
  const root = page.locator('html');
  await expect(root).toHaveClass(new RegExp('(?:^|\\s)' + theme + '(?:\\s|$)'));
  await expect(root).not.toHaveClass(new RegExp('(?:^|\\s)' + (theme === 'light' ? 'dark' : 'light') + '(?:\\s|$)'));
};

test.describe('Appearance theme semantics and keyboard continuity', () => {
  let api: APIRequestContext;

  test.beforeEach(async ({ playwright }, info) => {
    for (const url of [API_BASE_URL, info.project.use.baseURL ?? '']) {
      expect(['localhost', '127.0.0.1', '[::1]']).toContain(new URL(url).hostname);
    }
    api = await createAuthenticatedApiContext({ playwright, ...buildTestCredentials({ prefix: 'appearance-theme' }) });
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
  });

  test.afterEach(async () => {
    await api?.dispose();
  });

  test('follows the device until an explicit preference is saved, at 320px with reduced motion', async ({
    page,
    browser,
  }, info) => {
    await apiPatch({
      request: api,
      path: SETTINGS,
      data: { locale: 'en', colorTheme: 'system', currencyDisplay: 'narrowSymbol' },
    });
    await page.setViewportSize({ width: 320, height: 720 });
    await page.emulateMedia({ colorScheme: 'light', reducedMotion: 'reduce' });
    await openAppearance(page, api, 'en');

    const group = page.getByRole('group', { name: 'Theme', exact: true });
    const system = group.getByRole('button', { name: 'System', pressed: true, exact: true });
    const dark = group.getByRole('button', { name: 'Dark', exact: true });
    await expect(group.getByRole('button')).toHaveCount(3);
    await expect(system).toBeVisible();
    await expectScheme(page, 'light');
    const width = await group.evaluate((node) => ({ scrollWidth: node.scrollWidth, clientWidth: node.clientWidth }));
    expect(width.clientWidth).toBeGreaterThan(0);
    expect(width.scrollWidth).toBeLessThanOrEqual(width.clientWidth + 1);
    await expect(dark).toHaveCSS('transition-property', 'none');

    await page.emulateMedia({ colorScheme: 'dark', reducedMotion: 'reduce' });
    await expectScheme(page, 'dark');
    await expect(system).toBeVisible();

    await dark.focus();
    const [response] = await Promise.all([
      page.waitForResponse((value) => isSettingsPatch(value.request())),
      page.keyboard.press('Enter'),
    ]);
    expect(response.ok()).toBe(true);
    expect(response.request().postDataJSON()).toEqual({ colorTheme: 'dark' });
    await expect(group).toHaveAttribute('aria-busy', 'false');
    await expect(dark).toBeFocused();
    await expect(dark).toHaveAttribute('aria-pressed', 'true');
    await expect(group.getByRole('button', { pressed: true })).toHaveCount(1);
    expect(await readSettings(api)).toMatchObject({ colorTheme: 'dark', currencyDisplay: 'narrowSymbol' });

    await page.emulateMedia({ colorScheme: 'light', reducedMotion: 'reduce' });
    await expectScheme(page, 'dark');

    // Fresh context shares the authenticated cookie but no theme cache.
    const context = await browser.newContext({
      baseURL: info.project.use.baseURL,
      ignoreHTTPSErrors: info.project.use.ignoreHTTPSErrors,
      serviceWorkers: 'block',
      colorScheme: 'light',
      viewport: { width: 1280, height: 800 },
    });
    try {
      const fresh = await context.newPage();
      await openAppearance(fresh, api, 'en');
      await expect(
        fresh
          .getByRole('group', { name: 'Theme', exact: true })
          .getByRole('button', { name: 'Dark', pressed: true, exact: true }),
      ).toBeVisible();
      await expectScheme(fresh, 'dark');
    } finally {
      await context.close();
    }
  });

  test('preserves keyboard focus on a failed save, restores the selection, then retries in Indonesian', async ({
    page,
  }) => {
    await apiPatch({ request: api, path: SETTINGS, data: { locale: 'id', colorTheme: 'system' } });
    await page.setViewportSize({ width: 1280, height: 800 });
    await page.emulateMedia({ colorScheme: 'dark' });
    await openAppearance(page, api, 'id');
    const group = page.getByRole('group', { name: 'Tema', exact: true });
    const light = group.getByRole('button', { name: 'Terang', exact: true });
    const system = group.getByRole('button', { name: 'Sistem', exact: true });
    await expect(system).toHaveAttribute('aria-pressed', 'true');
    await expectScheme(page, 'dark');

    const sent: unknown[] = [];
    page.on('request', (request) => {
      if (isSettingsPatch(request)) sent.push(request.postDataJSON());
    });
    const blocked = Promise.withResolvers<void>();
    let intercepted = false;
    await page.route(
      (url) => url.pathname === SETTINGS,
      async (route) => {
        if (!isSettingsPatch(route.request()) || intercepted) return route.continue();
        intercepted = true;
        await blocked.promise;
        await route.fulfill({ status: 503, json: { message: 'Synthetic transient save failure' } });
      },
    );

    try {
      await light.focus();
      await page.keyboard.press('Space');
      await expect(group).toHaveAttribute('aria-busy', 'true');
      await expect(light).toHaveAttribute('aria-disabled', 'true');
      await expect(light).toHaveAttribute('aria-pressed', 'true');
      await expect(light).toBeFocused();
      await expectScheme(page, 'light');
      // Try a *different* choice while pending; the browser must retain the in-flight intent.
      await page.keyboard.press('Tab');
      const dark = group.getByRole('button', { name: 'Gelap', exact: true });
      await expect(dark).toBeFocused();
      await page.keyboard.press('Enter');
      await expect(light).toHaveAttribute('aria-pressed', 'true');
      await page.keyboard.press('Shift+Tab');
      await expect(light).toBeFocused();
      await expect.poll(() => sent).toEqual([{ colorTheme: 'light' }]);
    } finally {
      blocked.resolve();
    }

    await expect(page.getByText('Pengaturan gagal disimpan. Silakan coba lagi.', { exact: true })).toBeVisible();
    await expect(group).toHaveAttribute('aria-busy', 'false');
    await expect(light).toBeFocused();
    await expect(system).toHaveAttribute('aria-pressed', 'true');
    await expectScheme(page, 'dark');
    expect(await readSettings(api)).toMatchObject({ colorTheme: 'system' });

    const [retried] = await Promise.all([
      page.waitForResponse((value) => isSettingsPatch(value.request())),
      page.keyboard.press('Space'),
    ]);
    expect(retried.ok()).toBe(true);
    await expect(group).toHaveAttribute('aria-busy', 'false');
    await expect(light).toBeFocused();
    await expect(light).toHaveAttribute('aria-pressed', 'true');
    await expectScheme(page, 'light');
    expect(sent).toEqual([{ colorTheme: 'light' }, { colorTheme: 'light' }]);
    expect(await readSettings(api)).toMatchObject({ colorTheme: 'light' });
  });
});
