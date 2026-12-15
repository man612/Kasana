import { chromium } from '@playwright/test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const base = process.argv[2] || 'http://localhost:18772';
const browser = await chromium.launch({
  ...(process.env.LAB_CHROME_PATH ? { executablePath: process.env.LAB_CHROME_PATH } : {}),
  headless: true,
});
const out = { errors: [], samples: [], cases: [] };
try {
  const context = await browser.newContext({
    viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true,
    locale: 'id-ID', colorScheme: 'dark', serviceWorkers: 'block',
  });
  await context.route('**/*', route => {
    const url = new URL(route.request().url());
    return url.origin === base || ['data:', 'blob:'].includes(url.protocol) ? route.continue() : route.abort();
  });
  await context.addInitScript(() => {
    window.__longTasks = [];
    new PerformanceObserver(list => window.__longTasks.push(...list.getEntries().map(e => Math.round(e.duration))))
      .observe({ type: 'longtask' });
  });
  const page = await context.newPage();
  page.on('pageerror', e => out.errors.push(e.message));
  await page.goto(base + '/dashboard', { waitUntil: 'domcontentloaded', timeout: 30000 });
  await page.locator('[data-widget-id=balance-trend]').waitFor();
  await page.waitForTimeout(600);
  const go = async path => {
    await page.locator('[data-ui-next-dock] a[href="' + path + '"]').tap();
    await page.waitForURL(base + path);
    if (path === '/transactions') await page.locator('[data-clean-journal-row]').first().waitFor();
    await page.waitForTimeout(550);
  };
  await page.evaluate(() => {
    window.__leaves = [];
    const observer = new MutationObserver(records => {
      for (const r of records) {
        const e = r.target;
        if (!(e instanceof HTMLElement) || !e.matches('[data-testid=route-page].kasana-page-leave-active')) continue;
        window.__leaves.push({
          editorial: !!e.querySelector('.nx-dashboard-grid[data-editorial=true]'),
          marked: e.hasAttribute('data-nx-editorial-leave'),
          position: getComputedStyle(e).position,
          inert: e.inert,
        });
      }
    });
    observer.observe(document.body, { subtree: true, attributes: true, attributeFilter: ['class'] });
  });
  await go('/transactions');
  const leaves = await page.evaluate(() => window.__leaves);
  assert.ok(leaves.some(e => e.editorial && e.marked && e.position === 'absolute' && e.inert), 'editorial dashboard exit must keep its absolute transition');
  assert.equal(await page.locator('[data-nx-editorial-leave]').count(), 0);
  out.cases.push('editorial dashboard exit marker and transition geometry preserved');

  await go('/accounts');
  const cdp = await context.newCDPSession(page);
  await cdp.send('Performance.enable');
  const metrics = async () => Object.fromEntries((await cdp.send('Performance.getMetrics')).metrics.map(m => [m.name, m.value]));
  for (let i = 0; i < 5; i++) {
    await page.evaluate(() => { window.__longTasks = []; });
    const pre = await metrics();
    await go('/transactions');
    const post = await metrics();
    const sample = {
      style: Math.round((post.RecalcStyleDuration - pre.RecalcStyleDuration) * 1000),
      layout: Math.round((post.LayoutDuration - pre.LayoutDuration) * 1000),
      long: await page.evaluate(() => window.__longTasks),
      rows: await page.locator('[data-clean-journal-row]').count(),
    };
    assert.ok(sample.rows > 0);
    out.samples.push(sample);
    console.log('RENDER_SAMPLE', JSON.stringify(sample));
    assert.equal(await page.locator('[data-nx-editorial-leave]').count(), 0);
    await go('/accounts');
  }
  await go('/transactions');
  const dock = page.locator('[data-ui-next-dock]');
  const optical = async () => dock.evaluate(el => ({
    covered: el.hasAttribute('data-nx-overlay-covered'),
    blur: [...el.querySelectorAll('.nx-glass-capsule,.nx-glass-add')].map(n => getComputedStyle(n).backdropFilter),
  }));
  const initial = await optical();
  assert.equal(initial.covered, false);
  assert.ok(initial.blur.every(x => x !== 'none'), 'uncovered dock keeps glass');
  await dock.locator('.nx-glass-add').tap();
  const editor = page.locator('[data-clean-entry]');
  await editor.waitFor();
  await page.waitForFunction(() => document.querySelector('[data-ui-next-dock]').hasAttribute('data-nx-overlay-covered'));
  const opened = await optical();
  assert.equal(opened.covered, true);
  assert.ok(opened.blur.every(x => x === 'none'));
  await editor.locator('[data-test=account-select-trigger]').first().tap();
  const nested = page.locator('[data-test=account-select-dialog]:visible');
  await nested.waitFor();
  assert.ok(await page.locator('[data-lajur-overlay-layer]').count() >= 2);
  assert.ok((await optical()).blur.every(x => x === 'none'));
  await page.keyboard.press('Escape');
  await nested.waitFor({ state: 'hidden' });
  assert.equal((await optical()).covered, true, 'closing nested overlay must not restore dock blur');
  await editor.locator('.entry-close').tap();
  await editor.waitFor({ state: 'hidden' });
  await page.waitForFunction(() => !document.querySelector('[data-lajur-overlay-layer]') &&
    !document.querySelector('[data-ui-next-dock]').hasAttribute('data-nx-overlay-covered'));
  const closed = await optical();
  assert.deepEqual(closed, initial, 'glass returns after final overlay exits');
  out.optical = { initial, opened, closed };
  out.cases.push('glass coverage through open, nested and final close');
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth), 0);
  assert.equal(out.errors.length, 0);
  console.log('RENDER_PASS', JSON.stringify(out));
} catch (e) {
  out.error = String(e.stack || e);
  console.log('RENDER_FAIL', JSON.stringify(out));
  process.exitCode = 1;
} finally {
  await browser.close();
  fs.writeFileSync('render-invalidation-r04.json', JSON.stringify(out, null, 2));
}
