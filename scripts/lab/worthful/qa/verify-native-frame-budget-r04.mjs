import { chromium } from '@playwright/test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const base = process.argv[2] || 'http://localhost:18772';
const require120 = process.argv.includes('--require120');
const browser = await chromium.launch({ ...(process.env.LAB_CHROME_PATH ? {executablePath:process.env.LAB_CHROME_PATH}:{}), headless:true });
const out = { targetHz:120, budgetMs:1000/120, errors:[], phases:{} };
const summarize = (frames, tasks, cadence) => {
  const sorted = [...frames].sort((a,b)=>a-b);
  const percentile = p => sorted[Math.min(sorted.length-1,Math.floor(sorted.length*p))];
  const slots = frames.map(gap=>Math.max(1,Math.round(gap/cadence)));
  const missing = slots.reduce((a,n)=>a+n-1,0);
  const totalSlots = slots.reduce((a,n)=>a+n,0);
  return {samples:frames.length,p50:percentile(.5),p95:percentile(.95),p99:percentile(.99),max:sorted.at(-1),
    missedSlotEstimate:missing,missedSlotRate:totalSlots?missing/totalSlots:null,longTasks:tasks};
};
try {
  const context = await browser.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,locale:'id-ID',colorScheme:'dark',serviceWorkers:'block'});
  await context.route('**/*',r=>{const u=new URL(r.request().url());return u.origin===base||['data:','blob:'].includes(u.protocol)?r.continue():r.abort()});
  const page = await context.newPage();
  page.on('pageerror',e=>out.errors.push(e.message));
  await page.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:30000});
  await page.locator('[data-widget-id=balance-trend]').waitFor();
  await page.waitForTimeout(850);
  const begin = () => page.evaluate(()=>{
    const data = {frames:[],tasks:[],last:0,running:true,id:0};
    const observer = new PerformanceObserver(l=>data.tasks.push(...l.getEntries().map(e=>e.duration)));
    observer.observe({type:'longtask'});
    const tick=t=>{if(!data.running)return;if(data.last)data.frames.push(t-data.last);data.last=t;data.id=requestAnimationFrame(tick)};
    data.id=requestAnimationFrame(tick);
    window.__frameSample={data,observer};
  });
  const end = () => page.evaluate(()=>{
    const {data,observer}=window.__frameSample;
    data.running=false;cancelAnimationFrame(data.id);
    data.tasks.push(...observer.takeRecords().map(e=>e.duration));observer.disconnect();
    return {frames:data.frames,tasks:data.tasks};
  });
  await begin();await page.waitForTimeout(1200);
  const idle = await end();
  assert.ok(idle.frames.length>=30,'insufficient idle cadence observations');
  const cadence = [...idle.frames].sort((a,b)=>a-b)[Math.floor(idle.frames.length/2)];
  out.observedIdleHz=1000/cadence;
  out.phases.idle=summarize(idle.frames,idle.tasks,cadence);
  const sample = async (name,action) => {
    await begin();await action();await page.waitForTimeout(300);
    const result=await end();
    assert.ok(result.frames.length>0,'no frames observed: '+name);
    out.phases[name]=summarize(result.frames,result.tasks,cadence);
  };
  const nav = async path=>{
    await page.locator('[data-ui-next-dock] a[href="'+path+'"]').tap();
    await page.waitForURL(base+path);
    if(path==='/transactions')await page.locator('[data-ui-next-page=transactions] [data-clean-journal-row]').first().waitFor();
  };
  await sample('journalFirst',()=>nav('/transactions'));
  await sample('journalScroll',async()=>{
    const viewport=page.locator('.nx-journal-list [data-reka-scroll-area-viewport]');
    await viewport.evaluate(async el=>{
      const start=performance.now();
      await new Promise(resolve=>{
        const step=t=>{
          if(t-start>=2000)return resolve();
          el.scrollTop=Math.min(el.scrollHeight-el.clientHeight,(t-start)*1.6);
          requestAnimationFrame(step);
        };
        requestAnimationFrame(step);
      });
    });
    assert.ok(await viewport.evaluate(el=>el.scrollTop)>100);
  });
  await sample('accounts',()=>nav('/accounts'));
  await sample('journalWarm',()=>nav('/transactions'));
  await sample('entryOpen',async()=>{
    await page.locator('[data-ui-next-dock] .nx-glass-add').tap();
    await page.locator('[data-clean-entry]').waitFor();
  });
  await sample('entryClose',async()=>{
    await page.locator('[data-clean-entry] .entry-close').tap();
    await page.locator('[data-clean-entry]').waitFor({state:'hidden'});
  });
  assert.equal(out.errors.length,0);
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth-innerWidth),0);
  // A callback cadence proxy is not a hardware presentation or compositor trace.
  // Never label a 60 Hz harness as a 120 FPS pass.
  const workload=Object.entries(out.phases).filter(([name])=>name!=='idle').map(([,value])=>value);
  out.cadenceStatus=out.observedIdleHz<115?'UNSUPPORTED_CADENCE':workload.every(x=>x.missedSlotRate<.01 && x.longTasks.every(t=>t<50))?'CALLBACK_PROXY_PASS':'CALLBACK_PROXY_FAIL';
  out.physical120Acceptance='NOT_VERIFIED';
  console.log('FRAME_DIAGNOSTIC',JSON.stringify(out));
  if(require120 && out.cadenceStatus!=='CALLBACK_PROXY_PASS')process.exitCode=1;
} catch(e){out.error=String(e.stack||e);console.log('FRAME_FAIL',JSON.stringify(out));process.exitCode=1}
finally{await browser.close();fs.writeFileSync('native-frame-budget-r04.json',JSON.stringify(out,null,2))}
