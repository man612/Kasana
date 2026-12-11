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

for (const stacked of [false, true]) {
  test(`G2.1f/G5.2 ${stacked ? 'stacked segments' : 'single bars'} expose keyboard period selection and keep focus across redraw`, async ({
    page,
    context,
    playwright,
  }) => {
    const api = await createAuthenticatedApiContext({
      playwright,
      ...buildTestCredentials({ prefix: stacked ? 'trends-stack-keyboard' : 'trends-bar-keyboard' }),
    });

    try {
      await completeOnboarding({ request: api, currencyCode: 'IDR' });
      await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'en' } });
      const accountId = extractId(
        await createAccount({ request: api, name: 'Trends keyboard fixture', currencyCode: 'IDR', initialBalance: 500_000 }),
      );
      const categoryId = extractId(
        await createCategory({ request: api, name: 'Keyboard primary', color: '#336699' }),
      );
      await createTransaction({
        request: api,
        accountId,
        categoryId,
        amount: 8_765,
        note: 'August pointer fixture',
        time: '2026-08-15T12:00:00.000Z',
      });
      await createTransaction({
        request: api,
        accountId,
        categoryId,
        amount: 12_345,
        note: 'September keyboard fixture',
        time: '2026-09-15T12:00:00.000Z',
      });
      await createTransaction({
        request: api,
        accountId,
        categoryId,
        amount: 23_456,
        note: 'October keyboard fixture',
        time: '2026-10-15T12:00:00.000Z',
      });
      if (stacked) {
        const secondCategoryId = extractId(
          await createCategory({ request: api, name: 'Keyboard secondary', color: '#996633' }),
        );
        await createTransaction({
          request: api,
          accountId,
          categoryId: secondCategoryId,
          amount: 34_567,
          note: 'October secondary fixture',
          time: '2026-10-16T12:00:00.000Z',
        });
      }

      const writes: string[] = [];
      page.on('request', (request) => {
        if (
          request.method() !== 'GET' &&
          new URL(request.url()).pathname.startsWith('/api/v1/transactions')
        ) {
          writes.push(request.method() + ' ' + new URL(request.url()).pathname);
        }
      });
      await context.addCookies((await api.storageState()).cookies);
      await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
      const query = new URLSearchParams({
        metric: 'expenses',
        from: '2026-11-01T00:00:00.000Z',
        to: '2026-11-30T23:59:59.999Z',
      });
      await page.goto(`/analytics/trends-comparison?${query}`);
      const readout = page.getByTestId('trends-period-tooltip');
      const chart = readout.locator('..');
      const september = chart.getByRole('button', { name: /^September 2026, .*12[,.]345.*Show this month$/ });
      const october = chart.getByRole('button', { name: /^October 2026, .*Show this month$/ });
      const activeBar = chart.locator('[data-period-action]:focus');
      const period = () => page.evaluate(() => JSON.parse(sessionStorage.getItem('trends-comparison-period')!));
      const expectedPeriod = (month: '08' | '09' | '10' | '11') => ({
        from: `2026-${month}-01T00:00:00.000Z`,
        to: `2026-${month}-${month === '08' || month === '10' ? '31' : '30'}T23:59:59.999Z`,
      });

      await expect(september).toBeVisible();
      await expect(october).toHaveCount(stacked ? 2 : 1);
      await expect(september).toHaveClass(stacked ? 'bar-segment' : 'bar');
      if (stacked) {
        await expect(chart.getByRole('button', { name: /October 2026, Keyboard secondary, .*34[,.]567/ })).toBeVisible();
      }
      await expect.poll(period).toEqual(expectedPeriod('11'));

      // Focus alone reveals the value; moving by Tab cannot select a period.
      await september.focus();
      await expect(september).toBeFocused();
      await expect(september).toHaveCSS('outline-style', 'solid');
      await expect(readout).toBeVisible();
      await expect(readout).toContainText('September 2026');
      await expect(readout).toContainText(/12[,.]345/);
      await page.keyboard.press('Tab');
      await expect(activeBar).toHaveAttribute('aria-label', /^October 2026,/);
      await expect(readout).toContainText('October 2026');
      const octoberKey = await activeBar.getAttribute('data-period-action');
      expect(octoberKey).toBeTruthy();

      await page.keyboard.press('Escape');
      await expect(readout).toBeHidden();
      await expect(activeBar).toHaveAttribute('data-period-action', octoberKey!);
      await expect.poll(period).toEqual(expectedPeriod('11'));
      await page.keyboard.press('Space');
      await expect.poll(period).toEqual(expectedPeriod('10'));
      await expect(page.locator('[data-transaction-row]').filter({ hasText: 'October keyboard fixture' })).toBeVisible();
      await expect(page.locator('[data-transaction-row]').filter({ hasText: 'September keyboard fixture' })).toHaveCount(0);
      await expect(activeBar).toHaveAttribute('data-period-action', octoberKey!);

      // A real change in chart dimensions forces D3 to rebuild the bar nodes.
      const previousNode = await activeBar.elementHandle();
      expect(previousNode).toBeTruthy();
      await page.setViewportSize({ width: 1440, height: 900 });
      await expect.poll(() => previousNode!.evaluate((element) => element.isConnected)).toBe(false);
      await expect(activeBar).toHaveAttribute('data-period-action', octoberKey!);
      await page.keyboard.press('Shift+Tab');
      await expect(september).toBeFocused();
      await expect(activeBar).toHaveAttribute(
        'data-period-action',
        JSON.stringify(['monthly', '2026-09-01', stacked ? categoryId : null]),
      );
      const septemberRange = JSON.stringify([expectedPeriod('09').from, expectedPeriod('09').to]);
      await expect(activeBar).toHaveAttribute('data-period-range', septemberRange);
      await page.keyboard.press('Enter');
      await expect.poll(period).toEqual(expectedPeriod('09'));
      await expect(page.locator('[data-transaction-row]').filter({ hasText: 'September keyboard fixture' })).toBeVisible();
      await expect(page.locator('[data-transaction-row]').filter({ hasText: 'October keyboard fixture' })).toHaveCount(0);
      // October's second category is no longer in the chart window. The
      // September segment becomes an aggregate bar with the same period action.
      await expect(september).toHaveClass('bar');
      await expect(september).toHaveAttribute('data-period-action', JSON.stringify(['monthly', '2026-09-01', null]));
      await expect(september).toHaveAttribute('data-period-range', septemberRange);
      await expect(september).toBeFocused();
      await expect(readout).toContainText('September 2026');
      await expect(readout).toContainText(/12[,.]345/);

      // A redraw after moving to an external control must not reclaim focus.
      const filters = page.getByRole('button', { name: 'Filters', exact: true });
      await filters.focus();
      await expect(filters).toBeFocused();
      const oldSeptember = await september.elementHandle();
      expect(oldSeptember).toBeTruthy();
      await page.setViewportSize({ width: 1600, height: 900 });
      await expect.poll(() => oldSeptember!.evaluate((element) => element.isConnected)).toBe(false);
      await expect(filters).toBeFocused();
      await expect(activeBar).toHaveCount(0);

      // Pointer activation remains an ordinary click on a real nonzero bar.
      const august = chart.getByRole('button', { name: /^August 2026, .*8[,.]765.*Show this month$/ });
      await august.click();
      await expect.poll(period).toEqual(expectedPeriod('08'));
      await expect(page.locator('[data-transaction-row]').filter({ hasText: 'August pointer fixture' })).toBeVisible();
      await expect(page.locator('[data-transaction-row]').filter({ hasText: 'September keyboard fixture' })).toHaveCount(0);
      expect(writes).toEqual([]);
    } finally {
      await api.dispose();
    }
  });
}
