import { expect, test } from '@playwright/test';

import {
  apiPatch,
  completeOnboarding,
  createAccount,
  createAuthenticatedApiContext,
  createCategory,
  createTransaction,
  extractId,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

test.use({ viewport: { width: 1600, height: 900 }, timezoneId: 'UTC' });

test('G2.1f/G5.2 cumulative chart reads paired values by keyboard without selecting a period', async ({
  page,
  context,
  playwright,
}) => {
  const api = await createAuthenticatedApiContext({
    playwright,
    ...buildTestCredentials({ prefix: 'trends-cumulative-readout' }),
  });

  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'en' } });
    const accountId = extractId(
      await createAccount({ request: api, name: 'Cumulative fixture', currencyCode: 'IDR', initialBalance: 500_000 }),
    );
    const categoryId = extractId(await createCategory({ request: api, name: 'Cumulative expense', color: '#336699' }));

    // The selected November 2026 view charts Dec 2025–Nov 2026 against
    // Dec 2024–Nov 2025. September and October accumulate different totals.
    for (const [time, amount] of [
      ['2025-09-15T12:00:00.000Z', 7_000],
      ['2025-10-15T12:00:00.000Z', 8_000],
      ['2026-09-15T12:00:00.000Z', 12_345],
      ['2026-10-15T12:00:00.000Z', 23_456],
    ] as const) {
      await createTransaction({ request: api, accountId, categoryId, amount, time, note: 'Cumulative readout fixture' });
    }

    const writes: string[] = [];
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      if (request.method() !== 'GET' && path.startsWith('/api/v1/transactions')) {
        writes.push(request.method() + ' ' + path);
      }
    });
    await context.addCookies((await api.storageState()).cookies);
    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
    const expectedPeriod = {
      from: '2026-11-01T00:00:00.000Z',
      to: '2026-11-30T23:59:59.999Z',
    };
    const query = new URLSearchParams({ metric: 'expenses', ...expectedPeriod });
    await page.goto(`/analytics/trends-comparison?${query}`);
    const cumulative = page.getByRole('button', { name: 'Cumulative', exact: true });
    await cumulative.click();
    await expect(cumulative).toHaveAttribute('aria-pressed', 'true');

    const readout = page.getByTestId('trends-cumulative-readout');
    const chart = readout.locator('..');
    const points = chart.locator('[data-cumulative-month]');
    const september = chart.getByRole('img', {
      name: /^Sep, Selected period: .*12[,.]345, Previous period: .*7[,.]000, Cumulative total up to this point$/,
    });
    const october = chart.getByRole('img', {
      name: /^Oct, Selected period: .*35[,.]801, Previous period: .*15[,.]000, Cumulative total up to this point$/,
    });
    const period = () => page.evaluate(() => JSON.parse(sessionStorage.getItem('trends-comparison-period')!));
    await expect(points).toHaveCount(12);
    await expect(september).toBeVisible();
    await expect(october).toBeVisible();
    await expect.poll(period).toEqual(expectedPeriod);

    // The chart is reachable from its native tab button. Zero-valued months
    // are useful readouts too and do not become fake action buttons.
    await cumulative.focus();
    await page.keyboard.press('Tab');
    await expect(points.first()).toBeFocused();
    await expect(points.first()).toHaveAttribute('aria-label', /^Dec, Selected period: .*0, Previous period: .*0,/);
    await expect(readout).toBeVisible();
    await september.focus();
    await expect(september).toBeFocused();
    await expect(september).toHaveCSS('outline-style', 'solid');
    await expect(readout).toContainText('Sep');
    await expect(readout).toContainText(/12[,.]345/);
    await expect(readout).toContainText(/7[,.]000/);

    await page.keyboard.press('Tab');
    await expect(october).toBeFocused();
    await expect(readout).toContainText('Oct');
    await expect(readout).toContainText(/35[,.]801/);
    await expect(readout).toContainText(/15[,.]000/);
    await page.keyboard.press('Escape');
    await expect(readout).toBeHidden();
    await expect(october).toBeFocused();

    const oldOctober = await october.elementHandle();
    expect(oldOctober).toBeTruthy();
    await page.setViewportSize({ width: 1440, height: 900 });
    await expect.poll(() => oldOctober!.evaluate((element) => element.isConnected)).toBe(false);
    await expect(october).toBeFocused();
    await expect(readout).toBeHidden();
    await page.keyboard.press('Shift+Tab');
    await expect(september).toBeFocused();
    await expect(readout).toContainText(/12[,.]345/);

    const filters = page.getByRole('button', { name: 'Filters', exact: true });
    await filters.focus();
    await expect(filters).toBeFocused();
    await expect(readout).toBeHidden();
    const oldSeptember = await september.elementHandle();
    expect(oldSeptember).toBeTruthy();
    await page.setViewportSize({ width: 1600, height: 900 });
    await expect.poll(() => oldSeptember!.evaluate((element) => element.isConnected)).toBe(false);
    await expect(filters).toBeFocused();
    await expect(chart.locator('[data-cumulative-month]:focus')).toHaveCount(0);

    // Ordinary pointer hover still reads the same values without navigating.
    await october.hover();
    await expect(readout).toBeVisible();
    await expect(readout).toContainText(/35[,.]801/);
    await expect(readout).toContainText(/15[,.]000/);
    await expect.poll(period).toEqual(expectedPeriod);
    expect(writes).toEqual([]);
  } finally {
    await api.dispose();
  }
});
