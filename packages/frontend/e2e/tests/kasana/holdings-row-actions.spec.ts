import { expect, test, type APIRequestContext, type Request } from '@playwright/test';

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
    const totalCost = table.getByRole('button', { name: 'Total cost', exact: true });
    const selectedHeader = table.locator('thead th[aria-sort]');
    const expectSort = async (name: string, direction: 'ascending' | 'descending') => {
      await expect(selectedHeader).toHaveCount(1);
      await expect(table.getByRole('columnheader', { name, exact: true })).toHaveAttribute('aria-sort', direction);
    };
    const order = () =>
      table
        .getByRole('button', { name: /^(ETEST|ISCRL)$/ })
        .evaluateAll((buttons) => buttons.map((button) => button.getAttribute('aria-label')));
    await expect(retainedButton).toBeVisible();
    await expect(removedButton).toBeVisible();
    await expect(table.locator('thead th[scope="col"]')).toHaveCount(10);
    await expect(table.locator('thead button:visible')).toHaveCount(7);
    await expectSort('Total cost', 'descending');

    const sortWrites: string[] = [];
    const observeSortWrites = (request: Request) => {
      const path = new URL(request.url()).pathname;
      if (path.startsWith('/api/v1/investments/') && !['GET', 'HEAD', 'OPTIONS'].includes(request.method())) {
        sortWrites.push(request.method() + ' ' + path);
      }
    };
    page.on('request', observeSortWrites);

    // The compact container exposes labels, not focusable off-screen sort buttons.
    await page.setViewportSize({ width: 390, height: 844 });
    await expect(retainedButton).toBeVisible();
    await expect(table.locator('thead button:visible')).toHaveCount(0);
    const compactTicker = table.locator('thead button').first();
    await compactTicker.evaluate((button) => (button as HTMLButtonElement).focus());
    await expect(compactTicker).not.toBeFocused();
    await expect(table.getByRole('columnheader', { name: 'Ticker', exact: true })).toHaveCount(1);
    await page.setViewportSize({ width: 1600, height: 900 });
    await expect(ticker).toBeVisible();
    await expectSort('Total cost', 'descending');

    await ticker.focus();
    await expect(ticker).toBeFocused();
    await page.keyboard.press('Enter');
    await expect.poll(order).toEqual(['ETEST', 'ISCRL']);
    await expect(ticker).toBeFocused();
    await expect(ticker).toHaveCSS('outline-width', '2px');
    await expect(ticker).toHaveCSS('outline-style', 'solid');
    await expectSort('Ticker', 'ascending');
    await expect(ticker.locator('svg')).toHaveAttribute('aria-hidden', 'true');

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
    await expectSort('Ticker', 'descending');

    // Both fixture holdings have zero cost; do not assert a tie-breaking order.
    await totalCost.focus();
    await page.keyboard.press('Space');
    await expect(totalCost).toBeFocused();
    await expect(totalCost).toHaveCSS('outline-width', '2px');
    await expectSort('Total cost', 'ascending');
    await expect(ticker.locator('svg')).toHaveCount(0);
    await ticker.focus();
    await page.keyboard.press('Enter');
    await expectSort('Ticker', 'ascending');
    await expect.poll(order).toEqual(['ETEST', 'ISCRL']);
    await page.keyboard.press('Enter');
    await expectSort('Ticker', 'descending');
    await expect.poll(order).toEqual(['ISCRL', 'ETEST']);
    await expect(ticker).toBeFocused();
    await expect(retainedButton).toHaveAttribute('aria-expanded', 'true');
    await expect(retainedButton).toHaveAttribute('aria-controls', panelId!);
    await expect(removedButton).toHaveAttribute('aria-expanded', 'false');
    await expect(page.locator(`[id="${panelId}"]`)).toBeVisible();
    const snapshot = (items: HoldingSnapshot[]) =>
      items
        .map(({ securityId, quantity, costBasis }) => ({ securityId, quantity, costBasis }))
        .sort((a, b) => a.securityId.localeCompare(b.securityId));
    expect(snapshot(await readHoldings(api, portfolioId))).toEqual(snapshot(before));
    expect(sortWrites).toEqual([]);
    page.off('request', observeSortWrites);

    const retainedRow = table.getByRole('row').filter({ has: retainedButton });
    const removedRow = table.getByRole('row').filter({ has: removedButton });
    const deleteRetained = retainedRow.getByRole('button', { name: 'Delete holding', exact: true });
    await deleteRetained.focus();
    await expect(deleteRetained).toBeFocused();
    await expect(deleteRetained).toHaveAttribute('data-state', 'instant-open');
    await expect(deleteRetained).toHaveAttribute('aria-describedby', /.+/);
    const tooltipId = (await deleteRetained.getAttribute('aria-describedby'))!;
    const tooltip = page.locator(`[role="tooltip"][id="${tooltipId}"]`);
    await expect(tooltip).toHaveText('Delete holding');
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

    // A single Escape restores focus but must not reopen the tooltip over another row.
    await expect(deleteRetained).toBeFocused();
    await expect(deleteRetained).toHaveAttribute('data-state', 'closed');
    await expect(deleteRetained).not.toHaveAttribute('aria-describedby', /.+/);
    await expect(tooltip).toHaveCount(0);
    const deleteRemoved = removedRow.getByRole('button', { name: 'Delete holding', exact: true });
    await expect
      .poll(() =>
        deleteRemoved.evaluate((target) => {
          const rect = target.getBoundingClientRect();
          const hit = document.elementFromPoint(rect.x + rect.width / 2, rect.y + rect.height / 2);
          return Boolean(hit && target.contains(hit));
        }),
      )
      .toBe(true);
    expect(deletes).toEqual([]);

    await deleteRemoved.click();
    await expect(confirmation.getByText('ISCRL', { exact: true })).toBeVisible();
    let deleteAccepted = false;
    const postDeleteReads = new Set<Request>();
    page.on('request', (request) => {
      if (
        deleteAccepted &&
        request.method() === 'GET' &&
        new URL(request.url()).pathname === `/api/v1/investments/portfolios/${portfolioId}/holdings`
      ) {
        postDeleteReads.add(request);
      }
    });
    const response = page.waitForResponse((result) => {
      if (result.request().method() !== 'DELETE' || new URL(result.url()).pathname !== '/api/v1/investments/holding') {
        return false;
      }
      deleteAccepted = result.ok();
      return true;
    });
    const listResponse = page.waitForResponse((result) => postDeleteReads.has(result.request()));
    await confirmation.getByRole('button', { name: 'Delete holding', exact: true }).click();
    const deletion = await response;
    expect(deletion.ok()).toBe(true);
    expect(deletion.request().postDataJSON()).toEqual({ portfolioId, securityId: removed.securityId, force: true });
    const refetched = await listResponse;
    expect(refetched.ok()).toBe(true);
    const payload = await refetched.json();
    const refreshed: HoldingSnapshot[] = payload.response ?? payload;
    expect(refreshed.map((item) => item.securityId)).toEqual([retained.securityId]);
    expect(refreshed[0]).toMatchObject({ quantity: retained.quantity, costBasis: retained.costBasis });
    await expect(confirmation).toBeHidden();
    await expect(removedButton).toHaveCount(0);
    await expect(retainedButton).toHaveAttribute('aria-expanded', 'true');
    await expect(page.locator(`[id="${panelId}"]`)).toBeVisible();

    const afterRows = await readHoldings(api, portfolioId);
    expect(afterRows.map((item) => item.securityId)).toEqual([retained.securityId]);
    const [after] = afterRows;
    expect(after).toMatchObject({
      securityId: retained.securityId,
      quantity: retained.quantity,
      costBasis: retained.costBasis,
    });
    expect(deletes).toEqual([{ portfolioId, securityId: removed.securityId, force: true }]);

    // New keyboard focus and pointer hover still expose help on the surviving trigger.
    await ticker.focus();
    await deleteRetained.focus();
    await expect(deleteRetained).toBeFocused();
    await expect(deleteRetained).toHaveAttribute('data-state', 'instant-open');
    await expect(tooltip).toHaveText('Delete holding');
    await ticker.focus();
    await expect(tooltip).toHaveCount(0);
    await deleteRetained.hover();
    await expect(tooltip).toHaveText('Delete holding');
    expect(deletes).toEqual([{ portfolioId, securityId: removed.securityId, force: true }]);
  } finally {
    await api.dispose();
  }
});
