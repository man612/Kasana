import { type Locator, type Page, expect, test } from '@playwright/test';

import {
  API_BASE_URL,
  BASE_URL,
  apiGet,
  apiPatch,
  apiPost,
  completeOnboarding,
  createAuthenticatedApiContext,
  createVehicle,
  extractId,
} from '../../helpers/api-client';
import { buildTestCredentials } from '../../helpers/test-setup';

const WIDTHS = [390, 1280];
const PRINCIPAL = 12_000_000;
const MONTHLY_PAYMENT = 100_000;
const PURCHASE_PRICE = 20_000_000;

type ChartKind = 'vehicle' | 'payoff' | 'journey';

const assertLoopback = (value: string) => {
  const url = new URL(value);
  expect(['http:', 'https:']).toContain(url.protocol);
  expect(['localhost', '127.0.0.1', '[::1]'], 'Synthetic chart fixtures require a loopback stack').toContain(
    url.hostname,
  );
};

const readAxes = (svg: Locator) =>
  svg.evaluate((element) => {
    const container = element.parentElement!;
    const plot = element.querySelector<SVGGElement>(':scope > g');
    const axes = plot ? [...plot.querySelectorAll<SVGGElement>(':scope > g')] : [];
    const readAxis = (axis: SVGGElement) => ({
      className: axis.getAttribute('class'),
      transform: axis.getAttribute('transform'),
      domain: axis.querySelector('.domain')?.getAttribute('d') ?? null,
      domainStroke: axis.querySelector('.domain')?.getAttribute('stroke') ?? null,
      domainOpacity: axis.querySelector('.domain')?.getAttribute('stroke-opacity') ?? null,
      ticks: [...axis.querySelectorAll<SVGGElement>(':scope > .tick')].map((tick) => {
        const position = tick.transform.baseVal.getItem(0).matrix;
        const line = tick.querySelector('line');
        const text = tick.querySelector('text');
        return {
          x: position.e,
          y: position.f,
          label: text?.textContent ?? null,
          fontSize: text?.getAttribute('font-size') ?? null,
          fill: text?.getAttribute('fill') ?? null,
          line: line
            ? {
                x2: line.getAttribute('x2'),
                stroke: line.getAttribute('stroke'),
                opacity: line.getAttribute('stroke-opacity'),
              }
            : null,
        };
      }),
    });
    const style = getComputedStyle(document.documentElement);
    return {
      width: container.clientWidth,
      height: container.clientHeight,
      transform: plot?.getAttribute('transform') ?? null,
      axes: axes.map(readAxis),
      curves: plot
        ? [...plot.querySelectorAll<SVGPathElement>(':scope > path[fill="none"]')].map((path) => path.getAttribute('d'))
        : [],
      gridColor: style.getPropertyValue('--border').trim() || 'rgb(39, 39, 42)',
      textColor: style.getPropertyValue('--muted-foreground').trim() || 'rgb(161, 161, 170)',
    };
  });

const checkAxes = async ({ svg, kind, viewportWidth }: { svg: Locator; kind: ChartKind; viewportWidth: number }) => {
  await expect(svg).toHaveCount(1);
  await expect(svg).toBeVisible();
  // ResizeObserver redraws the plot. Retry the complete geometry assertion so
  // that axes from the previous viewport cannot satisfy the next one.
  await expect(async () => {
    const result = await readAxes(svg);
    const vehicle = kind === 'vehicle';
    const mobile = result.width < (vehicle ? 420 : 400);
    expect(mobile, `Chart container width at ${viewportWidth}px viewport`).toBe(viewportWidth === 390);
    const left = mobile ? 52 : 64;
    const right = mobile ? (vehicle ? 12 : 14) : 24;
    const top = vehicle ? 16 : 12;
    const innerWidth = result.width - left - right;
    const innerHeight = result.height - top - 28;
    const fontSize = mobile ? '10px' : '11px';
    expect(innerWidth).toBeGreaterThan(0);
    expect(innerHeight).toBeGreaterThan(0);
    expect(result.transform).toBe(`translate(${left},${top})`);
    expect(result.axes).toHaveLength(3);
    const [grid, y, x] = result.axes;
    if (!grid || !y || !x) throw new Error('Missing financial chart axes');

    expect(grid.className).toBe(vehicle ? 'grid' : null);
    expect(grid.domain).toBeNull();
    expect(y.domain).toBeNull();
    expect(x.transform).toBe(`translate(0,${innerHeight})`);
    expect(x.domain).toMatch(/^M/);
    expect(x.domainStroke).toBe(result.gridColor);
    expect(x.domainOpacity).toBe('0.5');

    expect(grid.ticks.length).toBeGreaterThanOrEqual(3);
    expect(y.ticks.map((tick) => tick.y)).toEqual(grid.ticks.map((tick) => tick.y));
    for (const tick of grid.ticks) {
      expect(tick.label).toBe('');
      expect(tick.x).toBe(0);
      expect(tick.y).toBeGreaterThanOrEqual(0);
      expect(tick.y).toBeLessThanOrEqual(innerHeight + 1);
      expect(tick.line).toEqual({ x2: String(innerWidth), stroke: result.gridColor, opacity: '0.45' });
    }
    expect(y.ticks[0]?.label).toMatch(/0$/);
    expect(new Set(y.ticks.map((tick) => tick.label)).size).toBe(y.ticks.length);
    for (const tick of y.ticks) {
      expect(tick.line).toBeNull();
      expect(tick.label).toMatch(/\d/);
      expect(tick.fontSize).toBe(fontSize);
      expect(tick.fill).toBe(result.textColor);
    }

    const yearStep = mobile ? 2 : 1;
    const years = x.ticks.map((tick) => Number(tick.label));
    // Each fixture spans at least ten years; no fixed current-year assumption.
    expect(years.length).toBeGreaterThanOrEqual(mobile ? 5 : 10);
    if (vehicle) {
      expect(years).toEqual(Array.from({ length: 12 / yearStep + 1 }, (_, index) => 2020 + index * yearStep));
    } else if (kind === 'journey') {
      expect(years[0]).toBe(2020);
    }
    for (const [index, tick] of x.ticks.entries()) {
      expect(tick.label).toMatch(/^\d{4}$/);
      expect(years[index]! % yearStep).toBe(0);
      expect(tick.x).toBeGreaterThanOrEqual(0);
      expect(tick.x).toBeLessThanOrEqual(innerWidth + 1);
      if (index > 0) {
        expect(years[index]! - years[index - 1]!).toBe(yearStep);
        expect(tick.x).toBeGreaterThan(x.ticks[index - 1]!.x);
      }
      expect(tick.line?.stroke).toBe(result.gridColor);
      expect(tick.line?.opacity).toBe('0.5');
      expect(tick.fontSize).toBe(fontSize);
      expect(tick.fill).toBe(result.textColor);
    }
    expect(result.curves).toHaveLength(kind === 'vehicle' ? 1 : kind === 'payoff' ? 3 : 2);
    for (const curve of result.curves) {
      expect(curve).toMatch(/^M/);
      expect(curve).not.toMatch(/NaN|Infinity/);
    }
  }).toPass({ timeout: 10_000 });
};

const checkFinancialChartInput = async ({ page, svg, kind }: { page: Page; svg: Locator; kind: ChartKind }) => {
  const chart = svg.locator('..');
  const tooltip = chart.getByTestId('financial-chart-tooltip');
  const status = chart.getByTestId('financial-chart-status');
  const date = tooltip.locator('.uppercase');
  const overlay = svg.locator(':scope > g > rect[fill="transparent"]');
  const writes: string[] = [];
  page.on('request', (request) => {
    const path = new URL(request.url()).pathname;
    if (
      /^\/api\/v1\/(?:loans|vehicles|transactions|accounts)(?:\/|$)/.test(path) &&
      !['GET', 'HEAD', 'OPTIONS'].includes(request.method())
    ) {
      writes.push(`${request.method()} ${path}`);
    }
  });

  await expect(chart).toHaveAttribute('data-testid', 'financial-chart-input');
  await expect(chart).toHaveAttribute('tabindex', '0');
  await expect(chart).toHaveAccessibleName(/\S/);
  await expect(chart).toHaveAccessibleDescription(/panah kiri dan kanan/);
  await expect(page.locator('html')).toHaveAttribute('lang', 'id');
  await expect(chart.locator('[tabindex="0"], button, input, select, a[href]')).toHaveCount(0);
  await expect(overlay).toHaveCount(1);
  await expect(status).toBeEmpty();

  const readPointer = async (end: boolean, differentFrom?: string) => {
    await overlay.scrollIntoViewIfNeeded();
    const bounds = await overlay.boundingBox();
    if (!bounds) throw new Error('Expected the actual financial plot hit area');
    await page.mouse.move(bounds.x + (end ? bounds.width - 1 : 1), bounds.y + bounds.height / 2);
    await expect(tooltip).toBeVisible();
    if (differentFrom !== undefined) await expect(tooltip).not.toHaveText(differentFrom);
    await expect(status).toBeEmpty();
    const text = await tooltip.textContent();
    expect(text?.trim()).toBeTruthy();
    return text!;
  };
  const first = await readPointer(false);
  const last = await readPointer(true, first);
  const lastDate = (await date.textContent())!.trim();
  expect(last).not.toBe(first);
  await page.mouse.move(0, 0);
  await expect(tooltip).toBeHidden();

  // Anchor once, then enter through actual sequential keyboard navigation.
  await chart.focus();
  await page.keyboard.press('Shift+Tab');
  await expect(chart).not.toBeFocused();
  await page.keyboard.press('Tab');
  await expect(chart).toBeFocused();
  await expect(chart).toHaveCSS('outline-style', 'solid');
  await expect(chart).toHaveCSS('outline-width', '2px');
  await expect(tooltip).toBeVisible();
  await expect(tooltip).toHaveText(first);
  await expect(status).not.toBeEmpty();
  const firstStatus = (await status.textContent())!;
  const parts = await tooltip.locator('.uppercase, span.tabular-nums, span.truncate').allTextContents();
  expect(parts.length).toBeGreaterThan(1);
  for (const part of parts) await expect(status).toContainText(part.trim());
  await expect(status).toContainText(kind === 'vehicle' ? /Rp\s*20[.,]000[.,]000/ : /Rp\s*12[.,]000[.,]000/);

  await page.keyboard.press('ArrowLeft');
  await expect(tooltip).toHaveText(first);
  await expect(status).toHaveText(firstStatus);
  await page.keyboard.press('ArrowRight');
  await expect(tooltip).not.toHaveText(first);
  await page.keyboard.press('ArrowLeft');
  await expect(tooltip).toHaveText(first);
  if (kind !== 'payoff') {
    // The fixture begins in January 2020; May distinguishes ID from English.
    await expect(date).toHaveText('Jan 2020');
    for (let index = 0; index < 4; index++) await page.keyboard.press('ArrowRight');
    await expect(date).toHaveText('Mei 2020');
    await expect(status).toContainText('Mei 2020');
  }
  await page.keyboard.press('End');
  await expect(tooltip).toHaveText(last);
  const lastStatus = (await status.textContent())!;
  await page.keyboard.press('ArrowRight');
  await expect(tooltip).toHaveText(last);
  await expect(status).toHaveText(lastStatus);
  if (kind === 'vehicle') await expect(date).toHaveText('Jan 2032');
  else await expect(tooltip).toContainText('Lunas');

  const focusNode = await chart.elementHandle();
  const previousPlot = await svg.locator(':scope > g').elementHandle();
  if (!focusNode || !previousPlot) throw new Error('Expected mounted focus target and D3 plot');
  await page.emulateMedia({ reducedMotion: 'reduce' });
  expect(await page.evaluate(() => matchMedia('(prefers-reduced-motion: reduce)').matches)).toBe(true);
  await page.setViewportSize({ width: 390, height: 844 });
  await expect.poll(() => previousPlot.evaluate((element) => element.isConnected)).toBe(false);
  await checkAxes({ svg, kind, viewportWidth: 390 });
  await expect(chart).toBeFocused();
  expect(await focusNode.evaluate((element) => element === document.activeElement)).toBe(true);
  await expect(tooltip).toHaveText(last);
  await expect(status).toHaveText(lastStatus);
  await expect(chart).toHaveCSS('outline-style', 'solid');

  await page.keyboard.press('Escape');
  await expect(tooltip).toBeHidden();
  await expect(status).toBeEmpty();
  await expect(chart).toBeFocused();
  await page.setViewportSize({ width: 1280, height: 844 });
  await checkAxes({ svg, kind, viewportWidth: 1280 });
  await expect(chart).toBeFocused();
  await expect(tooltip).toBeHidden();
  await page.keyboard.press('Home');
  await expect(tooltip).toHaveText(first);
  await page.keyboard.press('Tab');
  await expect(chart).not.toBeFocused();
  await expect(tooltip).toBeHidden();
  await expect(status).toBeEmpty();

  // A later redraw must not reclaim focus from a neighboring control.
  const outside = await page.evaluateHandle(() => document.activeElement);
  await page.setViewportSize({ width: 390, height: 844 });
  await checkAxes({ svg, kind, viewportWidth: 390 });
  // A responsive control may legitimately be removed; a surviving control
  // must retain focus, and the chart must never take focus in either case.
  if (await outside.evaluate((element) => Boolean(element?.isConnected))) {
    expect(await outside.evaluate((element) => element === document.activeElement)).toBe(true);
  }
  await outside.dispose();
  await expect(chart).not.toBeFocused();
  await expect(tooltip).toBeHidden();

  if (kind === 'payoff') {
    // A slower custom preview extends past the first (minimum) scenario.
    // Editing this neighboring input is local until the explicit Apply action.
    await page.setViewportSize({ width: 1280, height: 844 });
    await checkAxes({ svg, kind, viewportWidth: 1280 });
    const customPayment = chart.locator('..').locator('input[type="number"]');
    const oldCurve = (await readAxes(svg)).curves[2];
    await customPayment.fill('75000');
    await expect.poll(async () => (await readAxes(svg)).curves[2]).not.toBe(oldCurve);
    await expect(customPayment).toBeFocused();
    await expect(tooltip).toBeHidden();
    const longerEnd = await readPointer(true);
    await expect(date).not.toHaveText(lastDate);
    await chart.focus();
    await page.keyboard.press('End');
    await expect(tooltip).toHaveText(longerEnd);
    await expect(status).toContainText('Lunas');
    await page.keyboard.press('Escape');
    await expect(tooltip).toBeHidden();
  }
  expect(writes).toEqual([]);
};

test.describe('Financial time axes in actual detail charts', () => {
  let api: Awaited<ReturnType<typeof createAuthenticatedApiContext>>;
  let vehicleId: string;
  let activeLoanId: string;
  let settledLoanId: string;

  test.beforeAll(async ({ playwright }) => {
    assertLoopback(BASE_URL);
    assertLoopback(API_BASE_URL);
    assertLoopback(test.info().project.use.baseURL ?? BASE_URL);
    api = await createAuthenticatedApiContext({
      playwright,
      ...buildTestCredentials({ prefix: 'financial-axes' }),
    });
    await completeOnboarding({ request: api, currencyCode: 'IDR' });
    await apiPatch({ request: api, path: '/api/v1/user/settings', data: { locale: 'id' } });
    vehicleId = extractId(
      await createVehicle({ request: api, name: 'Axis vehicle', currencyCode: 'IDR', purchasePrice: PURCHASE_PRICE }),
    );

    const seedLoan = async ({ name, initialBalance }: { name: string; initialBalance: number }) => {
      const created = await apiPost({
        request: api,
        path: '/api/v1/loans',
        data: {
          name,
          currencyCode: 'IDR',
          loanType: 'mortgage',
          initialBalance,
          originalPrincipal: PRINCIPAL,
          interestRate: 0,
          termMonths: 120,
          minPayment: MONTHLY_PAYMENT,
          plannedPayment: MONTHLY_PAYMENT,
          startDate: '2020-01-01',
        },
      });
      const id = extractId(created);
      const saved = (await apiGet({ request: api, path: `/api/v1/loans/${id}` })).response;
      expect(saved).toMatchObject({
        id,
        currencyCode: 'IDR',
        currentBalance: initialBalance === 0 ? 0 : -initialBalance,
        loanDetails: { originalPrincipal: PRINCIPAL, termMonths: 120, interestRate: 0 },
        projection: { isPaidOff: initialBalance === 0 },
      });
      return id;
    };
    activeLoanId = await seedLoan({ name: 'Axis active loan', initialBalance: PRINCIPAL });
    // The API supports loans already settled at creation. The contractual
    // schedule provides a nonzero axis; the actual series has zero outstanding.
    settledLoanId = await seedLoan({ name: 'Axis settled loan', initialBalance: 0 });
  });

  test.afterAll(async () => {
    await api?.dispose();
  });

  const openChart = async ({ page, path }: { page: Page; path: string }) => {
    await page.setViewportSize({ width: WIDTHS[0]!, height: 844 });
    await page.context().addCookies((await api.storageState()).cookies);
    await page.addInitScript(() => localStorage.setItem('preferred-locale', 'id'));
    await page.goto(path);
  };

  const checkResponsiveAxes = async ({ page, svg, kind }: { page: Page; svg: Locator; kind: ChartKind }) => {
    for (const width of WIDTHS) {
      await page.setViewportSize({ width, height: 844 });
      await checkAxes({ svg, kind, viewportWidth: width });
    }
  };

  test('vehicle depreciation retains its grid and responsive axes', async ({ page }) => {
    await openChart({ page, path: `/accounts/vehicles/${vehicleId}` });
    const svg = page.locator('section[data-no-nav-swipe][class~="@container/chart-card"] svg.h-full.w-full');
    await checkResponsiveAxes({ page, svg, kind: 'vehicle' });
    await checkFinancialChartInput({ page, svg, kind: 'vehicle' });
  });

  test('active loan payoff projection retains responsive axes', async ({ page }) => {
    await openChart({ page, path: `/loans/${activeLoanId}` });
    const svg = page.locator('[data-no-nav-swipe] [class~="@container/loan-payoff"] svg.h-full.w-full');
    await checkResponsiveAxes({ page, svg, kind: 'payoff' });
    await checkFinancialChartInput({ page, svg, kind: 'payoff' });
  });

  test('settled loan balance journey retains responsive axes', async ({ page }) => {
    // Observe the real history request rather than letting a failed fetch silently
    // exercise the chart's empty-history fallback.
    const [history] = await Promise.all([
      page.waitForResponse(
        (response) =>
          response.request().method() === 'GET' &&
          new URL(response.url()).pathname === `/api/v1/loans/${settledLoanId}/balance-history`,
      ),
      openChart({ page, path: `/loans/${settledLoanId}` }),
    ]);
    expect(history.ok()).toBe(true);
    expect((await history.json()).response).toEqual(expect.arrayContaining([expect.objectContaining({ amount: 0 })]));
    const svg = page.locator('[data-no-nav-swipe] [class~="@container/loan-journey"] svg.h-full.w-full');
    await checkResponsiveAxes({ page, svg, kind: 'journey' });
    await checkFinancialChartInput({ page, svg, kind: 'journey' });
  });
});
