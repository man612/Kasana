import { type APIRequestContext, type Locator, type Page, expect, test } from '@playwright/test';

import {
  API_BASE_URL,
  BASE_URL,
  apiGet,
  apiPatch,
  apiPost,
  completeOnboarding,
  createAccount,
  createAuthenticatedApiContext,
  createTransaction,
  extractId,
} from '../../helpers/api-client';
import { createGoal, seedMonthlyDeposits } from '../../helpers/goals';
import { buildTestCredentials } from '../../helpers/test-setup';

const MOBILE = { width: 390, height: 844 };
const DESKTOP = { width: 1280, height: 844 };
const GOAL_TARGET = 4250;
const GOAL_SAVED = 3250;
const TRACKER_LIMIT = 1000;
const TRACKER_START = '2024-06-01';
const TRACKER_END = '2024-06-03';

test.use({ viewport: MOBILE, timezoneId: 'UTC' });

const assertLoopback = (value: string) => {
  const url = new URL(value);
  expect(['http:', 'https:']).toContain(url.protocol);
  expect(['localhost', '127.0.0.1', '[::1]'], 'Synthetic timelines require a disposable loopback stack').toContain(
    url.hostname,
  );
};

const normalized = (value: string | null) => (value ?? '').replace(/[\s;]+/g, '');
const money = (value: string) => {
  expect(value).toMatch(/(?:Rp|IDR)\s*\d/);
  return Number(value.replace(/\u2212/g, '-').replace(/[^\d-]/g, ''));
};

const observeFinancialWrites = (page: Page) => {
  const writes: string[] = [];
  page.on('request', (request) => {
    const path = new URL(request.url()).pathname;
    if (
      /^(POST|PUT|PATCH|DELETE)$/.test(request.method()) &&
      /^\/api\/v1\/(goals|trackers|accounts|transactions)(\/|$)/.test(path)
    ) {
      writes.push(`${request.method()} ${path}`);
    }
  });
  return writes;
};

async function openTimeline({ page, path, api }: { page: Page; path: string; api: APIRequestContext }) {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.context().addCookies((await api.storageState()).cookies);
  await page.addInitScript(() => localStorage.setItem('preferred-locale', 'en'));
  await page.goto(path);
  await expect(page.locator('html')).toHaveAttribute('lang', 'en');
  expect(await page.evaluate(() => matchMedia('(prefers-reduced-motion: reduce)').matches)).toBe(true);
}

async function inspectTimeline({ page, name }: { page: Page; name: string }) {
  const chart = page.getByRole('img', { name, exact: true });
  const container = chart.locator('..');
  const tooltip = container.getByTestId('planning-timeline-tooltip');
  const status = container.getByTestId('planning-timeline-status');
  const hits = chart.locator(':scope > g > rect[fill="transparent"]');
  const plot = chart.locator(':scope > g');
  await expect(chart).toHaveCount(1);
  await expect(chart).toHaveAttribute('tabindex', '0');
  await expect(chart).toHaveAccessibleDescription(/Left and Right Arrow.*Home and End.*Escape/);
  await expect(chart.locator('[tabindex="0"]')).toHaveCount(0);
  await expect(hits.first()).toBeVisible();
  await expect(tooltip).toBeHidden();
  await expect(status).toHaveText('');
  await chart.scrollIntoViewIfNeeded();
  // Establish keyboard modality before focusing the stable SVG. Actual sequential
  // Tab and Shift+Tab traversal are exercised independently below.
  await page.keyboard.press('Tab');
  await chart.focus();
  await expect(chart).toBeFocused();
  await expect(chart).toHaveCSS('outline-style', 'solid');
  await expect(chart).toHaveCSS('outline-width', '2px');
  await expect(tooltip).toHaveCSS('position', 'fixed');

  const read = async () => {
    await expect(tooltip).toBeVisible();
    await expect(status).not.toHaveText('');
    await expect(tooltip).toHaveAttribute('aria-hidden', 'true');
    await expect.poll(async () => normalized(await status.textContent())).toBe(normalized(await tooltip.textContent()));
    return (await status.textContent())!
      .trim()
      .split(';')
      .map((field) => field.trim())
      .filter(Boolean);
  };
  const key = async (keyName: string) => {
    await page.keyboard.press(keyName);
    return read();
  };
  const pointerParity = async ({ hit, fraction = 0.5 }: { hit: Locator; fraction?: number }) => {
    const keyboardText = normalized(await tooltip.textContent());
    const bounds = await hit.boundingBox();
    if (!bounds) throw new Error('Timeline hit area has no geometry');
    await hit.hover({ position: { x: Math.max(1, Math.min(bounds.width - 1, fraction * bounds.width)), y: 12 } });
    await expect(tooltip).toBeVisible();
    await expect.poll(async () => normalized(await tooltip.textContent())).toBe(keyboardText);
    await expect(status).toHaveText('');
    await expect(tooltip).not.toHaveAttribute('aria-hidden', 'true');
    await expect(chart).toBeFocused();
    // Moving off the SVG must still dismiss the pointer's readout.
    await page.mouse.move(0, 0);
    await expect(tooltip).toBeHidden();
  };
  const resize = async (size: { width: number; height: number }) => {
    const oldPlot = await plot.elementHandle();
    if (!oldPlot) throw new Error('Missing rendered plot');
    await page.setViewportSize(size);
    await expect.poll(() => oldPlot.evaluate((element) => element.isConnected)).toBe(false);
    await oldPlot.dispose();
  };
  const checkLifecycle = async (neighbor: Locator) => {
    const selected = await read();
    const stable = await chart.elementHandle();
    if (!stable) throw new Error('Missing keyboard focus stop');
    await resize(DESKTOP);
    await expect(chart).toBeFocused();
    expect(await stable.evaluate((element) => element === document.activeElement)).toBe(true);
    expect(await read()).toEqual(selected);
    await page.keyboard.press('Escape');
    await expect(tooltip).toBeHidden();
    await expect(status).toHaveText('');
    await resize(MOBILE);
    await expect(chart).toBeFocused();
    await expect(tooltip).toBeHidden();
    await key('Home');
    await page.keyboard.press('Shift+Tab');
    await expect(chart).not.toBeFocused();
    await expect(tooltip).toBeHidden();
    await expect(status).toHaveText('');
    await page.keyboard.press('Tab');
    await expect(chart).toBeFocused();
    await read();
    await page.keyboard.press('Tab');
    await expect(chart).not.toBeFocused();
    await expect(tooltip).toBeHidden();
    await neighbor.focus();
    await expect(neighbor).toBeFocused();
    await resize(DESKTOP);
    await expect(neighbor).toBeFocused();
    await expect(tooltip).toBeHidden();
    await expect(status).toHaveText('');
    await stable.dispose();
  };
  return { chart, tooltip, status, hits, read, key, pointerParity, checkLifecycle };
}

test.describe('Planning timelines in actual detail routes', () => {
  let api: APIRequestContext;
  let goalId: string;
  let trackerId: string;
  let singleId: string;
  let emptyId: string;

  test.beforeAll(async ({ playwright }) => {
    assertLoopback(BASE_URL);
    assertLoopback(API_BASE_URL);
    assertLoopback(test.info().project.use.baseURL ?? BASE_URL);
    api = await createAuthenticatedApiContext({
      ...buildTestCredentials({ prefix: 'planning-timelines' }),
      playwright,
    });
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'en' } });
    const savings = extractId(
      await createAccount({
        request: api,
        name: 'Timeline savings',
        currencyCode: 'IDR',
        initialBalance: 2000,
        accountCategory: 'saving',
      }),
    );
    await seedMonthlyDeposits({ request: api, accountId: savings, amountsOldestFirst: [1000, -250, 500] });
    goalId = (
      await createGoal({
        request: api,
        name: 'Timeline goal',
        currencyCode: 'IDR',
        targetAmount: GOAL_TARGET,
        plannedMonthly: 500,
        accounts: [{ accountId: savings, sharePercent: 100 }],
      })
    ).id;
    const savedGoal = (await apiGet({ request: api, path: `/api/v1/goals/${goalId}` })).response;
    expect(savedGoal.insights).toMatchObject({ currentValue: GOAL_SAVED, pace: 500, etaMonths: 2 });
    const values: number[] = savedGoal.insights.monthEndValues;
    expect(values.at(-3)! - values.at(-4)!).toBe(-250);

    const wallet = extractId(
      await createAccount({ request: api, name: 'Timeline spending', currencyCode: 'IDR', initialBalance: 2000 }),
    );
    const expense = async (date: string, amount: number) =>
      extractId(await createTransaction({ request: api, accountId: wallet, time: `${date}T12:00:00.000Z`, amount }));
    const first = await expense(TRACKER_START, 120);
    const last = await expense(TRACKER_END, 340);
    const single = await expense('2024-06-05', 75);
    const seedTracker = async (name: string, transactionIds: string[], dated = false) => {
      const id = extractId(
        await apiPost({
          request: api,
          path: '/api/v1/trackers',
          data: {
            name,
            limitKind: 'spending',
            rulesEnabled: false,
            aiEnabled: false,
            ...(dated
              ? {
                  startDate: `${TRACKER_START}T00:00:00.000Z`,
                  endDate: `${TRACKER_END}T23:59:59.999Z`,
                  limitAmount: TRACKER_LIMIT,
                }
              : {}),
          },
        }),
      );
      if (transactionIds.length) {
        await apiPost({ request: api, path: `/api/v1/trackers/${id}/transactions`, data: { transactionIds } });
      }
      return id;
    };
    trackerId = await seedTracker('Timeline spending tracker', [first, last], true);
    singleId = await seedTracker('Timeline single period', [single]);
    emptyId = await seedTracker('Timeline empty tracker', []);
  });

  test.afterAll(async () => {
    await api?.dispose();
  });

  test('goal saved, signed change and projection are inspectable without writes', async ({ page }) => {
    await openTimeline({ page, api, path: `/goals/${goalId}` });
    const writes = observeFinancialWrites(page);
    const ui = await inspectTimeline({ page, name: 'Goal savings over time' });
    await expect(ui.hits).toHaveCount(1);
    const first = await ui.read();
    expect(first[1]).toBe('Saved');
    expect(await ui.key('ArrowLeft')).toEqual(first);
    await ui.pointerParity({ hit: ui.hits.first(), fraction: 0 });
    expect(await ui.key('Home')).toEqual(first);
    const last = await ui.key('End');
    expect(last[1]).toBe('Projection');
    expect(money(last[2]!)).toBe(GOAL_TARGET);
    expect(last).toHaveLength(3);
    expect(await ui.key('ArrowRight')).toEqual(last);
    await ui.pointerParity({ hit: ui.hits.first(), fraction: 1 });
    expect(await ui.key('End')).toEqual(last);
    await ui.key('ArrowLeft'); // one projected month remains
    const current = await ui.key('ArrowLeft');
    expect(current[1]).toBe('Saved');
    expect(money(current[2]!)).toBe(GOAL_SAVED);
    await ui.key('ArrowLeft');
    const withdrawal = await ui.key('ArrowLeft');
    expect(withdrawal[1]).toBe('Saved');
    expect(withdrawal[3]).toBe('Monthly change');
    expect(money(withdrawal[4]!)).toBe(-250);
    const dot = ui.chart.locator(':scope > g > circle').last();
    const fraction = Number(await dot.getAttribute('cx')) / Number(await ui.hits.first().getAttribute('width'));
    expect(fraction).toBeGreaterThan(0);
    expect(fraction).toBeLessThan(1);
    await ui.pointerParity({ hit: ui.hits.first(), fraction });
    await ui.key('ArrowRight');
    expect(await ui.key('ArrowLeft')).toEqual(withdrawal);
    await ui.checkLifecycle(
      page.locator('main').getByRole('button', { name: 'Progress', exact: true }).and(page.locator('[aria-pressed]')),
    );
    expect(writes).toEqual([]);
  });

  test('tracker amounts, zero periods, cumulative totals and limit stay inspectable', async ({ page }) => {
    const path = `/api/v1/trackers/${trackerId}/spending-stats`;
    const stats = (await apiGet({ request: api, path })).response.spendingOverTime;
    expect(stats).toEqual({
      granularity: 'daily',
      periods: [
        { periodStart: TRACKER_START, periodEnd: TRACKER_START, expense: 120, income: 0 },
        { periodStart: '2024-06-02', periodEnd: '2024-06-02', expense: 0, income: 0 },
        { periodStart: TRACKER_END, periodEnd: TRACKER_END, expense: 340, income: 0 },
      ],
    });
    await openTimeline({ page, api, path: `/planned/trackers/${trackerId}?tab=statistics` });
    const writes = observeFinancialWrites(page);
    const ui = await inspectTimeline({ page, name: 'Cumulative spending over time with per-period bars' });
    await expect(ui.hits).toHaveCount(3);
    await expect(ui.chart.locator(':scope > g > text').filter({ hasText: /limit$/ })).toContainText(
      /1[,.]?000\s+limit/,
    );
    await expect(ui.chart).toHaveAccessibleDescription(/1[,.]?000\s+limit/);
    const first = await ui.read();
    expect(first.slice(0, 2)).toEqual(['Jun 1, 2024', 'Expenses:']);
    expect(first[3]).toBe('Cumulative');
    expect([money(first[2]!), money(first[4]!)]).toEqual([120, 120]);
    expect(await ui.key('ArrowLeft')).toEqual(first);
    await ui.pointerParity({ hit: ui.hits.first() });
    expect(await ui.key('Home')).toEqual(first);
    const zero = await ui.key('ArrowRight');
    expect(zero[0]).toBe('Jun 2, 2024');
    expect([money(zero[2]!), money(zero[4]!)]).toEqual([0, 120]);
    await ui.pointerParity({ hit: ui.hits.nth(1) });
    const last = await ui.key('End');
    expect(last[0]).toBe('Jun 3, 2024');
    expect([money(last[2]!), money(last[4]!)]).toEqual([340, 460]);
    expect(await ui.key('ArrowRight')).toEqual(last);
    await ui.pointerParity({ hit: ui.hits.last() });
    expect(await ui.key('End')).toEqual(last);
    await ui.checkLifecycle(
      page.getByRole('button', { name: 'Statistics', exact: true }).and(page.locator('[aria-pressed]')),
    );
    expect(writes).toEqual([]);
    expect((await apiGet({ request: api, path })).response.spendingOverTime).toEqual(stats);
  });

  test('a single tracker period is inspectable, but empty statistics add no focus stop', async ({ page }) => {
    const path = `/api/v1/trackers/${singleId}/spending-stats`;
    expect((await apiGet({ request: api, path })).response.spendingOverTime).toEqual({
      granularity: 'daily',
      periods: [{ periodStart: '2024-06-05', periodEnd: '2024-06-05', expense: 75, income: 0 }],
    });
    await openTimeline({ page, api, path: `/planned/trackers/${singleId}?tab=statistics` });
    const writes = observeFinancialWrites(page);
    const ui = await inspectTimeline({ page, name: 'Cumulative spending over time with per-period bars' });
    await expect(ui.hits).toHaveCount(1);
    const single = await ui.read();
    expect(single[0]).toBe('Jun 5, 2024');
    expect([money(single[2]!), money(single[4]!)]).toEqual([75, 75]);
    for (const key of ['Home', 'End', 'ArrowLeft', 'ArrowRight']) expect(await ui.key(key)).toEqual(single);
    await ui.pointerParity({ hit: ui.hits.first() });
    expect(await ui.key('Home')).toEqual(single);
    await ui.checkLifecycle(
      page.getByRole('button', { name: 'Statistics', exact: true }).and(page.locator('[aria-pressed]')),
    );
    await page.goto(`/planned/trackers/${emptyId}?tab=statistics`);
    await expect(page.getByRole('heading', { name: 'No spending data', exact: true })).toBeVisible();
    await expect(page.getByTestId('planning-timeline-input')).toHaveCount(0);
    await expect(page.getByTestId('planning-timeline-status')).toHaveCount(0);
    expect(writes).toEqual([]);
  });
});
