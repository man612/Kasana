import { chromium } from '@playwright/test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const base = process.argv[2];
const tag = process.argv[3];
assert.ok(['production','development'].includes(tag));
assert.ok(/^http:\/\/localhost:\d+$/.test(base));
const launch = () => chromium.launch({
  ...(process.env.LAB_CHROME_PATH ? { executablePath: process.env.LAB_CHROME_PATH } : {}),
  headless: true,
});
const samples = [];
// Fresh browser processes, not merely new contexts: cold Web Audio can
// otherwise benefit from an earlier audio service initialization.
for (const sound of ['on', 'off', 'off', 'on']) {
  const browser = await launch();
  try {
    const context = await browser.newContext({
      viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true,
      locale: 'id-ID', colorScheme: 'dark', serviceWorkers: 'block',
    });
    await context.route('**/*', r => {
      const url = new URL(r.request().url());
      return url.origin === base || ['data:', 'blob:'].includes(url.protocol) ? r.continue() : r.abort();
    });
    await context.addInitScript(sound => {
      localStorage.setItem('lajur:mobile-interaction-sound', sound);
      window.__diag = { tasks: [], audio: [], gaps: [], clicked: 0, firstFrame: null, media: [] };
      const d = window.__diag;
      const original = window.AudioContext;
      if (original) window.AudioContext = new Proxy(original, {
        construct(target, args, newTarget) {
          const start = performance.now();
          const audio = Reflect.construct(target, args, newTarget);
          d.audio.push({ start, duration: performance.now() - start, state: audio.state });
          return audio;
        },
      });
      const originalPlay = HTMLMediaElement.prototype.play;
      HTMLMediaElement.prototype.play = function (...args) {
        const begin = performance.now();
        const result = originalPlay.apply(this,args);
        const item = {start:begin,duration:performance.now()-begin,settled:null,error:null};
        d.media.push(item);
        result.then(()=>{item.settled=performance.now()-begin;},e=>{item.error=e.name;});
        return result;
      };
      new PerformanceObserver(l => d.tasks.push(...l.getEntries().map(e => ({start:e.startTime, duration:e.duration}))))
        .observe({ type: 'longtask' });
      document.addEventListener('click', e => {
        if (!e.target.closest?.('.nx-dock-tab,.nx-glass-add')) return;
        d.clicked = performance.now();
        d.firstFrame = null;
        requestAnimationFrame(() => { d.firstFrame = performance.now() - d.clicked; });
      }, { capture: true });
      let last = 0;
      const tick = t => {
        if (last) d.gaps.push({ start: last, end: t, duration: t-last });
        last = t;
        requestAnimationFrame(tick);
      };
      requestAnimationFrame(tick);
    }, sound);
    const page = await context.newPage();
    const errors = [];
    page.on('pageerror', e => errors.push(e.message));
    const start = Date.now();
    await page.goto(base + '/dashboard', { waitUntil: 'domcontentloaded', timeout: 90000 });
    await page.locator('[data-widget-id=balance-trend]').waitFor({timeout:90000});
    const startup = Date.now() - start;
    await page.waitForTimeout(850);
    const sample = async (name, action) => {
      await page.evaluate(() => { window.__diag.clicked = 0; window.__diag.firstFrame = null; });
      await action();
      const readiness = await page.evaluate(() => performance.now() - window.__diag.clicked);
      await page.waitForTimeout(450);
      const result = await page.evaluate(() => {
        const d = window.__diag, t = d.clicked;
        return {
          clicked: t, feedback: d.firstFrame,
          long: d.tasks.filter(x => x.start >= t-2).map(x => Math.round(x.duration)),
          audio: d.audio.filter(x => x.start >= t-2).map(x => ({ duration: Math.round(x.duration*10)/10, state:x.state })),
          media: d.media.filter(x=>x.start>=t-2),
          maxGap: Math.round(Math.max(0,...d.gaps.filter(x=>x.end>=t && x.start>=t-34).map(x=>x.duration))*10)/10,
        };
      });
      assert.ok(result.clicked > 0, name + ': click not observed');
      return { name, readiness: Math.round(readiness), ...result };
    };
    const journal = await sample('journalFirst', async () => {
      await page.locator('[data-ui-next-dock] a[href="/transactions"]').tap();
      await page.waitForURL(base + '/transactions');
      await page.locator('[data-ui-next-page=transactions] [data-clean-journal-row]').first().waitFor();
    });
    const entry = await sample('entry', async () => {
      await page.locator('[data-ui-next-dock] .nx-glass-add').tap();
      await page.locator('[data-clean-entry]').waitFor();
      await page.waitForFunction(() => {
        const el = document.querySelector('.entry-amount input');
        return el && !el.disabled;
      });
    });
    await page.locator('.entry-close').tap();
    await page.locator('[data-clean-entry]').waitFor({state:'hidden'});
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth-innerWidth),0);
    assert.deepEqual(errors, []);
    if (sound === 'off') assert.equal(await page.evaluate(() => window.__diag.audio.length), 0);
    if (process.env.LAB_MEDIA_CANDIDATE === '1') {
      const all = await page.evaluate(()=>({audio:window.__diag.audio,media:window.__diag.media}));
      assert.equal(all.audio.length,0,'candidate must not create AudioContext');
      if (sound === 'on') {
        for(const x of [journal,entry]) {
          assert.equal(x.media.length,1,'one media request per gesture');
          assert.equal(x.media[0].error,null);
          assert.ok(x.media[0].settled !== null && x.media[0].settled < 250,'media must start before timeout');
        }
      } else assert.equal(all.media.length,0);
    }
    const result = { tag, sound, startup, journal, entry };
    samples.push(result);
    console.log('FIRST_TOUCH_SAMPLE', JSON.stringify(result));
  } finally {
    await browser.close();
  }
}
fs.writeFileSync('first-touch-'+tag+'.json',JSON.stringify(samples,null,2));
console.log('FIRST_TOUCH_COMPLETE',tag,samples.length);
