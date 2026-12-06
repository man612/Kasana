import { expect, test, type APIRequestContext } from '@playwright/test';

import {
  addUserCurrencies,
  apiGet,
  apiPatch,
  completeOnboarding,
  createAuthenticatedApiContext,
  createHolding,
  createPortfolio,
  extractId,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

interface HoldingSnapshot {
  securityId: string;
  quantity: string;
  costBasis: string;
  security: { symbol: string };
}

async function readHoldings(api: APIRequestContext, portfolioId: string): Promise<HoldingSnapshot[]> {
  const result = await apiGet({ request: api, path: `/api/v1/investments/portfolios/${portfolioId}/holdings` });
  return result.response ?? result;
}

test('G2.1e sorts holding rows, retains expansion and deletes only the explicitly confirmed target', async ({
  page,
  context,
  playwright,
}) => {
  const api = await createAuthenticatedApiContext({
    playwright,
    ...buildTestCredentials({ prefix: 'b023-holdings' }),
  });

  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    await addUserCurrencies({ request: api, currencyCode: 'USD' });
    await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'en' } });
    const name = 'B023 holding row fixture';
    const portfolioId = extractId(await createPortfolio({ request: api, name }));
    // Both symbols are deterministic backend test-fixture securities, not live provider results.
    for (const symbol of ['ETEST', 'ISCRL']) {
      await createHolding({ request: api, portfolioId, symbol, currencyCode: 'USD' });
    }
    const before = await readHoldings(api, portfolioId);
    expect(before).toHaveLength(2);
    const retained = before.find((item) => item.security.symbol === 'ETEST')!;
    const removed = before.find((item) => item.security.symbol === 'ISCRL')!;
    expect(retained.securityId).toBeTruthy();
    expect(removed.securityId).toBeTruthy();

    const deletes: unknown[] = [];
    page.on('request', (request) => {
      if (request.method() === 'DELETE' && new URL(request.url()).pathname === '/api/v1/investments/holding') {
        deletes.push(request.postDataJSON());
      }
    });

    await page.setViewportSize({ width: 1600, height: 900 });
    await context.addCookies((await api.storageState()).cookies);
    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
    await page.goto('/investments');
    const main = page.locator('[data-testid="route-page"]:not([inert])');
    const portfolio = main.getByRole('link', { name, exact: true });
    await expect(portfolio).toHaveCount(1);
    await expect(portfolio).toHaveAttribute('href', `/portfolios/${portfolioId}`);
    await portfolio.click();
    await expect(page).toHaveURL(new RegExp(`/portfolios/${portfolioId}import { expect, test, type APIRequestContext } from '@playwright/test';

import {
  addUserCurrencies,
  apiGet,
  apiPatch,
  completeOnboarding,
  createAuthenticatedApiContext,
  createHolding,
  createPortfolio,
  extractId,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

interface HoldingSnapshot {
  securityId: string;
  quantity: string;
  costBasis: string;
  security: { symbol: string };
}

async function readHoldings(api: APIRequestContext, portfolioId: string): Promise<HoldingSnapshot[]> {
  const result = await apiGet({ request: api, path: `/api/v1/investments/portfolios/${portfolioId}/holdings` });
  return result.response ?? result;
}

test('G2.1e sorts holding rows, retains expansion and deletes only the explicitly confirmed target', async ({
  page,
  context,
  playwright,
}) => {
  const api = await createAuthenticatedApiContext({
    playwright,
    ...buildTestCredentials({ prefix: 'b023-holdings' }),
  });

  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    await addUserCurrencies({ request: api, currencyCode: 'USD' });
    await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'en' } });
    const name = 'B023 holding row fixture';
    const portfolioId = extractId(await createPortfolio({ request: api, name }));
    // Both symbols are deterministic backend test-fixture securities, not live provider results.
    for (const symbol of ['ETEST', 'ISCRL']) {
      await createHolding({ request: api, portfolioId, symbol, currencyCode: 'USD' });
    }
    const before = await readHoldings(api, portfolioId);
    expect(before).toHaveLength(2);
    const retained = before.find((item) => item.security.symbol === 'ETEST')!;
    const removed = before.find((item) => item.security.symbol === 'ISCRL')!;
    expect(retained.securityId).toBeTruthy();
    expect(removed.securityId).toBeTruthy();

    const deletes: unknown[] = [];
    page.on('request', (request) => {
      if (request.method() === 'DELETE' && new URL(request.url()).pathname === '/api/v1/investments/holding') {
        deletes.push(request.postDataJSON());
      }
    });

    await page.setViewportSize({ width: 1600, height: 900 });
    await context.addCookies((await api.storageState()).cookies);
    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
    await page.goto('/investments');
));
    await page.getByRole('tab', { name: 'Assets', exact: true }).click();

    const retainedButton = page.getByRole('button', { name: 'ETEST', exact: true });
    const removedButton = page.getByRole('button', { name: 'ISCRL', exact: true });
    const table = page.getByRole('table').filter({ has: retainedButton });
    const ticker = table.getByRole('button', { name: 'Ticker', exact: true });
    const order = () =>
      table.getByRole('button', { name: /^(ETEST|ISCRL)$/ }).evaluateAll((buttons) =>
        buttons.map((button) => button.getAttribute('aria-label')),
      );
    await expect(retainedButton).toBeVisible();
    await expect(removedButton).toBeVisible();

    await ticker.focus();
    await expect(ticker).toBeFocused();
    await page.keyboard.press('Enter');
    await expect.poll(order).toEqual(['ETEST', 'ISCRL']);
    await expect(ticker).toBeFocused();

    await retainedButton.click();
    await expect(retainedButton).toHaveAttribute('aria-expanded', 'true');
    const panelId = await retainedButton.getAttribute('aria-controls');
    expect(panelId).toBeTruthy();
    await expect(page.locator(`[id="${panelId}"]`)).toBeVisible();

    await ticker.focus();
    await expect(ticker).toBeFocused();
    await page.keyboard.press('Enter');
    await expect.poll(order).toEqual(['ISCRL', 'ETEST']);
    await expect(retainedButton).toHaveAttribute('aria-expanded', 'true');
    await expect(retainedButton).toHaveAttribute('aria-controls', panelId!);
    await expect(removedButton).toHaveAttribute('aria-expanded', 'false');

    const retainedRow = table.getByRole('row').filter({ has: retainedButton });
    const removedRow = table.getByRole('row').filter({ has: removedButton });
    const deleteRetained = retainedRow.getByRole('button', { name: 'Delete holding', exact: true });
    await deleteRetained.focus();
    await expect(deleteRetained).toBeFocused();
    await page.keyboard.press('Enter');
    const confirmation = page.getByRole('alertdialog', { name: 'Delete holding' });
    await expect(confirmation).toBeVisible();
    await expect(confirmation.getByText('ETEST', { exact: true })).toBeVisible();
    await expect.poll(() => confirmation.evaluate((element) => element.contains(document.activeElement))).toBe(true);
    await page.keyboard.press('Escape');
    await expect(confirmation).toBeHidden();
    expect(deletes).toEqual([]);
    expect((await readHoldings(api, portfolioId)).map((item) => item.securityId).sort()).toEqual(
      [retained.securityId, removed.securityId].sort(),
    );

    await removedRow.getByRole('button', { name: 'Delete holding', exact: true }).click();
    await expect(confirmation.getByText('ISCRL', { exact: true })).toBeVisible();
    const response = page.waitForResponse(
      (result) =>
        result.request().method() === 'DELETE' &&
        new URL(result.url()).pathname === '/api/v1/investments/holding',
    );
    await confirmation.getByRole('button', { name: 'Delete holding', exact: true }).click();
    expect((await response).ok()).toBe(true);
    await expect(confirmation).toBeHidden();
    await expect(removedButton).toHaveCount(0);
    await expect(retainedButton).toHaveAttribute('aria-expanded', 'true');
    await expect(page.locator(`[id="${panelId}"]`)).toBeVisible();

    await expect.poll(async () => (await readHoldings(api, portfolioId)).map((item) => item.securityId)).toEqual([
      retained.securityId,
    ]);
    const [after] = await readHoldings(api, portfolioId);
    expect(after).toMatchObject({
      securityId: retained.securityId,
      quantity: retained.quantity,
      costBasis: retained.costBasis,
    });
    expect(deletes).toEqual([{ portfolioId, securityId: removed.securityId, force: true }]);
  } finally {
    await api.dispose();
  }
});
