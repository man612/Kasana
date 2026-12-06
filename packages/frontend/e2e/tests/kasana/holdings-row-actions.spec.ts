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
    // The holdings contract starts on the seeded portfolio detail, not the investments list.
    const portfolioPath = `/portfolios/${portfolioId}`;
    await page.goto(portfolioPath);
    await expect(page).toHaveURL((url) => url.pathname === portfolioPath);
    await expect(page.getByRole('heading', { name, level: 1, exact: true })).toBeVisible();
    await page.getByRole('tab', { name: 'Holdings', exact: true }).click();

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
    await expect(ticker).toBeFocused();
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

    // Reka restores the keyboard trigger when the alert closes. Focus can open its tooltip
    // over the preceding row; Escape dismisses that tooltip without moving keyboard focus.
    await expect(deleteRetained).toBeFocused();
    const deleteRemoved = removedRow.getByRole('button', { name: 'Delete holding', exact: true });
    await expect(deleteRetained).toHaveAttribute('data-state', 'instant-open');
    await expect(deleteRetained).toHaveAttribute('aria-describedby', /.+/);
    const tooltipId = (await deleteRetained.getAttribute('aria-describedby'))!;
    const tooltip = page.locator(`[role="tooltip"][id="${tooltipId}"]`);
    const tooltipSurface = page.locator('[data-dismissable-layer][data-state="instant-open"]').filter({ has: tooltip });
    await expect(tooltip).toHaveText('Delete holding');
    await expect(tooltipSurface).toBeVisible();
    const overlayEvidence = await deleteRemoved.evaluate((target, id) => {
      const owner = document.activeElement;
      const surface = document.getElementById(id)?.closest('[data-dismissable-layer]');
      const rect = target.getBoundingClientRect();
      const hit = document.elementFromPoint(rect.x + rect.width / 2, rect.y + rect.height / 2);
      return {
        ownerDescription: owner?.getAttribute('aria-describedby'),
        ownerLabel: owner?.getAttribute('aria-label'),
        ownerSymbol: owner?.closest('tr')?.querySelector('[aria-expanded]')?.getAttribute('aria-label'),
        tooltipId: id,
        targetSymbol: target.closest('tr')?.querySelector('[aria-expanded]')?.getAttribute('aria-label'),
        interceptsTarget: Boolean(hit && surface?.contains(hit)),
      };
    }, tooltipId);
    console.log('G2.1e post-cancel tooltip ownership:', JSON.stringify(overlayEvidence));
    expect(overlayEvidence).toMatchObject({
      ownerDescription: tooltipId,
      ownerLabel: 'Delete holding',
      ownerSymbol: 'ETEST',
      targetSymbol: 'ISCRL',
    });
    await page.keyboard.press('Escape');
    await expect(tooltipSurface).toHaveCount(0);
    await expect(tooltip).toHaveCount(0);
    await expect(deleteRetained).toBeFocused();
    expect(deletes).toEqual([]);

    await deleteRemoved.click();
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
