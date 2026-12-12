import { expect, test } from '@playwright/test';

import {
  apiPatch,
  completeOnboarding,
  createAccount,
  createAuthenticatedApiContext,
  createTransaction,
  extractId,
  getTransaction,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

test.use({ viewport: { width: 1440, height: 680 }, timezoneId: 'Asia/Jakarta' });

test('desktop inline note save restores the authoritative cell focus without moving the table', async ({
  page,
  playwright,
}) => {
  test.setTimeout(90_000);
  const api = await createAuthenticatedApiContext({
    playwright,
    ...buildTestCredentials({ prefix: 'lajur-inline-note-focus' }),
  });

  try {
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    await apiPatch({
      request: api,
      path: '/api/v1/user/settings',
      data: { locale: 'en', ui: { transactionsTable: { desktopView: 'table' } } },
    });
    const accountId = extractId(
      await createAccount({ request: api, name: 'Inline note fixture', currencyCode: 'IDR', initialBalance: 100_000 }),
    );
    const notes = { before: 'Synthetic target note before', after: 'Synthetic target note after' };
    let targetId = '';
    const now = Date.now() - 60_000;
    for (let i = 0; i < 20; i++) {
      const created = await createTransaction({
        request: api,
        accountId,
        amount: 1000,
        note: i === 8 ? notes.before : `Synthetic neighbor ${i}`,
        time: new Date(now - i * 1000).toISOString(),
      });
      if (i === 8) targetId = extractId(created);
    }
    expect(targetId).not.toBe('');
    const getTarget = async () => (await getTransaction({ request: api, id: targetId })).response;
    const before = await getTarget();
    expect(before).toMatchObject({ id: targetId, accountId, note: notes.before, amount: 1000, canEdit: true });

    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
    await page.context().addCookies((await api.storageState()).cookies);
    await page.goto('/transactions', { waitUntil: 'domcontentloaded' });

    const cell = page.getByRole('table').locator(`td[data-inline-cell="${targetId}:note"]`);
    await expect(cell).toHaveText(notes.before);
    await expect(cell).toHaveAttribute('tabindex', '0');
    // The modal inline editor hides the background table from role locators.
    // Keep the actual scroll viewport across both the portal and virtual row replacement.
    const viewport = (
      await cell.evaluateHandle((element) => element.closest<HTMLElement>('[data-reka-scroll-area-viewport]'))
    ).asElement();
    if (!viewport) throw new Error('Synthetic target cell has no table scroll viewport');
    const readScroll = () =>
      viewport.evaluate((element) => {
        if (!element.isConnected) throw new Error('Original table scroll viewport was detached');
        return { top: element.scrollTop, left: element.scrollLeft };
      });
    await expect
      .poll(() => viewport.evaluate((element) => element.scrollHeight - element.clientHeight))
      .toBeGreaterThan(128);
    await viewport.evaluate(async (element) => {
      if (element.scrollTop === 128) return;
      const scrolled = new Promise<void>((resolve) =>
        element.addEventListener('scroll', () => resolve(), { once: true }),
      );
      element.scrollTop = 128;
      await scrolled;
    });
    await expect.poll(async () => (await readScroll()).top).toBe(128);
    await expect(cell).toBeInViewport();
    const originalCell = await cell.elementHandle();
    if (!originalCell) throw new Error('Synthetic target cell did not mount');

    await cell.press('Enter');
    const input = page.getByPlaceholder('Add a note (optional)', { exact: true });
    await expect(input).toBeFocused();
    await expect(input).toHaveValue(notes.before);
    await input.fill(notes.after);
    const scrollBefore = await readScroll();
    expect(scrollBefore.top).toBe(128);

    const path = `/api/v1/transactions/${targetId}`;
    const matchingWrites: string[] = [];
    page.on('request', (request) => {
      const requestPath = new URL(request.url()).pathname;
      if (/^\/api\/v1\/transactions(?:\/|$)/.test(requestPath) && /^(POST|PUT|PATCH|DELETE)$/.test(request.method())) {
        matchingWrites.push(`${request.method()} ${requestPath}`);
      }
    });

    const [saveResponse, refreshedList] = await Promise.all([
      page.waitForResponse(
        (response) => new URL(response.url()).pathname === path && response.request().method() === 'PUT',
      ),
      page.waitForResponse(async (response) => {
        if (
          new URL(response.url()).pathname !== '/api/v1/transactions' ||
          response.request().method() !== 'GET' ||
          !response.ok()
        ) {
          return false;
        }
        const { response: rows } = await response.json();
        return (
          Array.isArray(rows) &&
          rows.some((row) => row.id === targetId && row.note === notes.after && row.updatedAt !== before.updatedAt)
        );
      }),
      input.press('Enter'),
    ]);
    expect(saveResponse.ok()).toBe(true);
    expect(saveResponse.request().postDataJSON()).toEqual({ note: notes.after });
    expect(refreshedList.ok()).toBe(true);
    await expect.poll(() => originalCell.evaluate((element) => element.isConnected)).toBe(false);
    await expect(cell).toHaveText(notes.after);
    await expect(cell).toBeFocused();
    await expect(input).toHaveCount(0);
    expect(await readScroll()).toEqual(scrollBefore);
    expect(await getTarget()).toMatchObject({
      id: targetId,
      accountId,
      note: notes.after,
      time: before.time,
      amount: before.amount,
      currencyCode: before.currencyCode,
    });
    expect(matchingWrites).toEqual([`PUT ${path}`]);
  } finally {
    await api.dispose();
  }
});
