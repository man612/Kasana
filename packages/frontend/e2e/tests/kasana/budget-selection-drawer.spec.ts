import { expect, test } from '@playwright/test';

import {
  apiGet,
  apiPatch,
  apiPost,
  apiPut,
  completeOnboarding,
  createAccount,
  createAuthenticatedApiContext,
  createCategory,
  extractId,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

test.use({ viewport: { width: 360, height: 780 }, isMobile: true, hasTouch: true, timezoneId: 'Asia/Jakarta' });

test('G2.1d mobile budget selection preserves group identity, IDR totals and drawer selection without writes', async ({
  page,
  context,
  playwright,
}) => {
  const api = await createAuthenticatedApiContext({
    playwright,
    ...buildTestCredentials({ prefix: 'budget-selection-browser' }),
  });
  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'en' } });
    const accountId = extractId(
      await createAccount({
        request: api,
        name: 'Budget selection account',
        currencyCode: 'IDR',
        initialBalance: 200_000,
      }),
    );
    const root = '/api/v1/budget-plans';
    const created = await apiPost({
      request: api,
      path: root,
      data: {
        name: 'Budget selection fixture',
        type: 'category_caps',
        cadence: 'months',
        anchorDate: '2020-01-01',
        accountIds: [accountId],
        carryPolicy: 'none',
        poolEnabled: false,
        withSuggestedLines: false,
      },
    });
    const planId = (created.response ?? created).plan.id;
    expect(planId).toBeTruthy();
    const planPath = `${root}/${planId}`;
    const groupId = extractId(
      await apiPost({ request: api, path: `${planPath}/groups`, data: { name: 'Fixture group' } }),
    );
    const periodsResult = await apiGet({ request: api, path: `${planPath}/periods` });
    const periods: Array<{ id: string; startDate: string; endDate: string; isCurrent: boolean }> =
      periodsResult.response ?? periodsResult;
    const currentIndex = periods.findIndex((item) => item.isCurrent);
    const period = periods[currentIndex];
    expect(period).toBeDefined();

    // Omitting epochDate starts this new plan at the current cadence window.
    // The API materializes future periods, not history before the plan's epoch.
    const nextPeriod = periods[currentIndex + 1];
    expect(nextPeriod).toMatchObject({ startDate: period!.endDate, isCurrent: false });
    const viewPath = `${planPath}/periods/${period!.id}`;
    const nextViewPath = `${planPath}/periods/${nextPeriod!.id}`;

    const fixtures = [
      { name: 'Fixture Rent', amount: 12_000 },
      { name: 'Fixture Power', amount: 34_000 },
      { name: 'Fixture Other', amount: 7_000 },
    ];
    type FixtureRow = { lineId: string; groupId: string | null; assigned: number; available: number };
    const expectedRows: FixtureRow[] = [];
    for (const fixture of fixtures) {
      const categoryId = extractId(await createCategory({ request: api, name: fixture.name, color: '#123456' }));
      const lineGroupId = fixture.name === 'Fixture Other' ? null : groupId;
      const lineId = extractId(
        await apiPost({
          request: api,
          path: `${planPath}/lines`,
          data: { name: fixture.name, categoryIds: [categoryId], groupId: lineGroupId },
        }),
      );
      await apiPut({
        request: api,
        path: `${viewPath}/lines/${lineId}/assignment`,
        data: { scope: 'this_period', amount: fixture.amount },
      });
      expectedRows.push({ lineId, groupId: lineGroupId, assigned: fixture.amount, available: fixture.amount });
    }

    async function snapshot() {
      const result = await apiGet({ request: api, path: viewPath });
      const view = result.response ?? result;
      return view.lines
        .map(({ lineId, groupId: lineGroupId, assigned, available }: FixtureRow) => ({
          lineId,
          groupId: lineGroupId,
          assigned,
          available,
        }))
        .sort((a: { lineId: string }, b: { lineId: string }) => a.lineId.localeCompare(b.lineId));
    }
    expectedRows.sort((a, b) => a.lineId.localeCompare(b.lineId));
    expect(await snapshot()).toEqual(expectedRows);

    const writes: string[] = [];
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      if (path.startsWith(planPath) && ['POST', 'PUT', 'PATCH', 'DELETE'].includes(request.method())) {
        writes.push(`${request.method()} ${path}`);
      }
    });
    await context.addCookies((await api.storageState()).cookies);
    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
    await page.goto(`/budget/${planId}`);
    const main = page.locator('[data-testid="route-page"]:not([inert])');
    const summary = page.getByRole('dialog', { name: 'Summary' });
    const rentRow = main.getByRole('button', { name: /Fixture Rent/ });
    const powerRow = main.getByRole('button', { name: /Fixture Power/ });

    // Normal row activation opens the single-line drawer, then clears selection on dismissal.
    await rentRow.click();
    await expect(summary.getByRole('heading', { name: 'Fixture Rent', exact: true })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(summary).toBeHidden();
    await expect(rentRow).toHaveAttribute('aria-pressed', 'false');

    await main.getByRole('button', { name: 'Select lines', exact: true }).click();
    const rent = main.getByRole('checkbox', { name: 'Select Fixture Rent', exact: true });
    const power = main.getByRole('checkbox', { name: 'Select Fixture Power', exact: true });
    const other = main.getByRole('checkbox', { name: 'Select Fixture Other', exact: true });
    const group = main.getByRole('checkbox', { name: 'Select all lines in Fixture group', exact: true });
    await expect(rent).not.toBeChecked();
    await rent.click();
    await expect(group).toHaveAttribute('aria-checked', 'mixed');
    await group.click();
    await expect(rent).toBeChecked();
    await expect(power).toBeChecked();
    await expect(other).not.toBeChecked();
    await expect(main.getByText('2 lines selected', { exact: true })).toBeVisible();

    await main.getByRole('button', { name: 'Collapse Fixture group', exact: true }).click();
    await expect(rentRow).toHaveCount(0);
    await expect(powerRow).toHaveCount(0);
    await expect(group).toBeChecked();
    await main.getByRole('button', { name: 'Expand Fixture group', exact: true }).click();
    await expect(rent).toBeChecked();
    await expect(power).toBeChecked();

    await main.getByRole('button', { name: 'Breakdown', exact: true }).click();
    await expect(summary.getByRole('heading', { name: '2 lines selected', exact: true })).toBeVisible();
    // The selection summary uses two paragraphs; the breakdown uses spans.
    const total = summary
      .locator('p')
      .filter({ hasText: /^Available$/ })
      .locator('..');
    await expect(total).toHaveCount(1);
    await expect(total.locator('p + p')).toHaveText(/^(?:Rp|IDR)\s*46[,.]000(?:[,.]00)?$/);
    await page.keyboard.press('Escape');
    await expect(summary).toBeHidden();
    await expect(rent).toBeChecked();
    await expect(power).toBeChecked();
    await expect(other).not.toBeChecked();

    await main.getByRole('button', { name: 'Cancel', exact: true }).click();
    await expect(group).toHaveCount(0);
    await expect(rentRow).toHaveAttribute('aria-pressed', 'false');
    await expect(powerRow).toHaveAttribute('aria-pressed', 'false');
    await expect(main.getByRole('button', { name: 'Select lines', exact: true })).toBeVisible();

    // Keyboard-only preview: the controlled drawer returns focus to the exact row.
    await rentRow.press('Enter');
    await expect(summary.getByRole('heading', { name: 'Fixture Rent', exact: true })).toBeVisible();

    // Escape from an actual field in the nested assignment drawer dismisses that layer only.
    await summary.getByRole('button', { name: 'Assign', exact: true }).press('Enter');
    const assignment = page.getByRole('dialog', { name: 'Fixture Rent', exact: true });
    await expect(assignment).toBeVisible();
    const amountField = assignment.locator('input').first();
    await amountField.focus();
    await expect(amountField).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(assignment).toBeHidden();
    await expect(summary.getByRole('heading', { name: 'Fixture Rent', exact: true })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(summary).toBeHidden();
    await expect(rentRow).toHaveAttribute('aria-pressed', 'false');
    await expect(rentRow).toBeFocused();
    await expect(powerRow).toHaveAttribute('aria-pressed', 'false');

    const selectLines = main.getByRole('button', { name: 'Select lines', exact: true });
    const cancel = main.getByRole('button', { name: 'Cancel', exact: true });
    const breakdown = main.getByRole('button', { name: 'Breakdown', exact: true });

    await selectLines.press('Enter');
    await expect(cancel).toBeFocused();
    await rent.press('Space');
    await expect(rent).toBeChecked();
    await expect(group).toHaveAttribute('aria-checked', 'mixed');
    await group.press('Space');
    await expect(group).toBeChecked();
    await expect(rent).toBeChecked();
    await expect(power).toBeChecked();
    await expect(other).not.toBeChecked();

    await breakdown.press('Space');
    await expect(summary.getByRole('heading', { name: '2 lines selected', exact: true })).toBeVisible();
    await expect(total).toHaveCount(1);
    await expect(total.locator('p + p')).toHaveText(/^(?:Rp|IDR)\s*46[,.]000(?:[,.]00)?$/);
    await page.keyboard.press('Escape');
    await expect(summary).toBeHidden();
    await expect(breakdown).toBeFocused();
    await expect(group).toBeChecked();
    await expect(rent).toBeChecked();
    await expect(power).toBeChecked();
    await expect(other).not.toBeChecked();
    await expect(main.getByText('2 lines selected', { exact: true })).toBeVisible();

    // A second Escape exits selection mode, not just the drawer.
    await page.keyboard.press('Escape');
    await expect(group).toHaveCount(0);
    await expect(rentRow).toHaveAttribute('aria-pressed', 'false');
    await expect(powerRow).toHaveAttribute('aria-pressed', 'false');
    await expect(selectLines).toBeFocused();

    // Keyboard activation of Cancel has the same destination and clears selection.
    await selectLines.press('Space');
    await expect(cancel).toBeFocused();
    await rent.press('Space');
    await expect(rent).toBeChecked();
    await cancel.press('Enter');
    await expect(group).toHaveCount(0);
    await expect(rentRow).toHaveAttribute('aria-pressed', 'false');
    await expect(selectLines).toBeFocused();

    // Read a different period through the actual route, then restore the exact selected period.
    const next = main.getByRole('button', { name: 'Next period', exact: true });
    const previous = main.getByRole('button', { name: 'Previous period', exact: true });
    await expect(next).toBeEnabled();
    const [nextViewResponse] = await Promise.all([
      page.waitForResponse(
        (response) => response.request().method() === 'GET' && new URL(response.url()).pathname === nextViewPath,
      ),
      next.click(),
    ]);
    expect(nextViewResponse.ok()).toBe(true);
    await expect.poll(() => new URL(page.url()).searchParams.get('period')).toBe(nextPeriod!.id);

    await expect(previous).toBeEnabled();
    await previous.click();
    await expect.poll(() => new URL(page.url()).searchParams.get('period')).toBe(period!.id);
    await expect(rentRow).toHaveAttribute('aria-pressed', 'false');

    // Resize the live page with selection active, but no modal open. One selection
    // follows the actual mobile card → desktop panel → mobile card transition.
    await selectLines.press('Space');
    await rent.press('Space');
    await expect(rent).toBeChecked();
    await expect(summary).toBeHidden();

    await page.setViewportSize({ width: 1600, height: 900 });
    const desktopPanel = main.getByRole('complementary').filter({
      has: page.getByRole('separator', { name: 'Resize side panel', exact: true }),
    });
    await expect(desktopPanel.getByRole('heading', { name: 'Fixture Rent', exact: true })).toBeVisible();
    await expect(selectLines).toHaveCount(0);
    await expect(cancel).toHaveCount(0);
    await expect(rent).toBeChecked();
    await expect(power).not.toBeChecked();
    await expect(other).not.toBeChecked();
    await expect(summary).toBeHidden();

    await page.setViewportSize({ width: 360, height: 780 });
    await expect(selectLines).toBeVisible();
    await expect(desktopPanel).toHaveCount(0);
    await expect(rent).toHaveCount(0);
    await expect(rentRow).toHaveAttribute('aria-pressed', 'true');
    await expect(powerRow).toHaveAttribute('aria-pressed', 'false');
    await expect(summary).toBeHidden();

    // A different identity opens the narrow drawer, replacing the carried selection.
    await powerRow.press('Enter');
    await expect(summary.getByRole('heading', { name: 'Fixture Power', exact: true })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(summary).toBeHidden();
    await expect(powerRow).toBeFocused();
    await expect(rentRow).toHaveAttribute('aria-pressed', 'false');
    await expect(powerRow).toHaveAttribute('aria-pressed', 'false');

    expect(await snapshot()).toEqual(expectedRows);
    expect(writes).toEqual([]);
  } finally {
    await api.dispose();
  }
});
