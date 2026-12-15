import {chromium} from '@playwright/test';
import fs from 'node:fs';
import assert from 'node:assert/strict';
const base=process.argv[2]||'http://localhost:18772';
const browser=await chromium.launch({...(process.env.LAB_CHROME_PATH?{executablePath:process.env.LAB_CHROME_PATH}:{}),headless:true});
const out={errors:[],contexts:[],note:'Reduced motion is a diagnostic factor, not a proposed visual change.'};
try{
 for(const motion of ['no-preference','reduce','reduce','no-preference']){
 const context=await browser.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,locale:'id-ID',colorScheme:'dark',reducedMotion:motion,serviceWorkers:'block'});
 try{
 await context.route('**/*',r=>{const u=new URL(r.request().url());return u.origin===base||['data:','blob:'].includes(u.protocol)?r.continue():r.abort()});
 await context.addInitScript(()=>{
   localStorage.setItem('lajur:mobile-interaction-sound','off');
   window.__frames=[];window.__tasks=[];window.__loaf=[];
   if(PerformanceObserver.supportedEntryTypes.includes('long-animation-frame'))new PerformanceObserver(l=>window.__loaf.push(...l.getEntries().map(e=>e.toJSON()))).observe({type:'long-animation-frame'});
   new PerformanceObserver(l=>window.__tasks.push(...l.getEntries().map(e=>({start:e.startTime,duration:e.duration})))).observe({type:'longtask'});
   let last=0;const tick=t=>{if(last)window.__frames.push({end:t,gap:t-last});last=t;requestAnimationFrame(tick)};requestAnimationFrame(tick);
 });
 const page=await context.newPage();page.on('pageerror',e=>out.errors.push(e.message));
 await page.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:30000});
 await page.locator('[data-widget-id=balance-trend]').waitFor();await page.waitForTimeout(800);
 const supported=await page.evaluate(()=>PerformanceObserver.supportedEntryTypes.includes('long-animation-frame'));
 const cd=await context.newCDPSession(page);await cd.send('Performance.enable');
 const metrics=async()=>Object.fromEntries((await cd.send('Performance.getMetrics')).metrics.map(m=>[m.name,m.value]));
 const phases=[];
 const sample=async(name,action)=>{
   await page.evaluate(()=>{window.__frames=[];window.__tasks=[];window.__loaf=[];window.__start=performance.now()});
   const pre=await metrics();
   await action();const ready=await page.evaluate(()=>performance.now()-window.__start);
   await page.waitForTimeout(420);
   const post=await metrics();
   const data=await page.evaluate(()=>{
      const start=window.__start;
      return {frames:window.__frames.filter(e=>e.end-e.gap>=start).map(e=>e.gap),tasks:window.__tasks.filter(e=>e.start>=start).map(e=>Math.round(e.duration)),loaf:window.__loaf.filter(e=>e.startTime>=start).map(e=>({duration:Math.round(e.duration),blocking:Math.round(e.blockingDuration),render:e.renderStart?Math.round(e.startTime+e.duration-e.renderStart):0,styleLayout:e.styleAndLayoutStart?Math.round(e.startTime+e.duration-e.styleAndLayoutStart):0,scripts:e.scripts.map(s=>({source:s.sourceURL,fn:s.sourceFunctionName,invoker:s.invoker,duration:Math.round(s.duration),forced:Math.round(s.forcedStyleAndLayoutDuration)})).sort((a,b)=>b.duration-a.duration).slice(0,5)}))};
   });
   const result={name,ready:Math.round(ready),maxGap:Math.round(Math.max(0,...data.frames)),gaps:data.frames.length,long:data.tasks,style:Math.round((post.RecalcStyleDuration-pre.RecalcStyleDuration)*1000),layout:Math.round((post.LayoutDuration-pre.LayoutDuration)*1000),loaf:data.loaf};
   phases.push(result);console.log('PHASE',JSON.stringify({motion,...result}));
 };
 const go=async path=>{await page.locator('[data-ui-next-dock] a[href="'+path+'"]').tap();await page.waitForURL(base+path);if(path==='/transactions')await page.locator('.nx-journal [data-clean-journal-row]').first().waitFor();else if(path==='/accounts')await page.locator('[data-testid=route-page]').last().waitFor()};
 await sample('journalFirst',()=>go('/transactions'));
 await sample('accounts',()=>go('/accounts'));
 await sample('journalWarm',()=>go('/transactions'));
 for(let i=0;i<2;i++){
  await sample('entry'+i,async()=>{await page.locator('[data-ui-next-dock] .nx-glass-add').tap();await page.locator('[data-clean-entry]').waitFor();await page.waitForFunction(()=>{const e=document.querySelector('.entry-amount input');return e&&!e.disabled})});
  await page.locator('[data-clean-entry] .entry-close').tap();await page.locator('[data-clean-entry]').waitFor({state:'hidden'});await page.waitForTimeout(350);
 }
 assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth-innerWidth),0);
 out.contexts.push({motion,supported,phases});
 }finally{await context.close()}
 }
 assert.equal(out.errors.length,0);console.log('ATTRIBUTION_PASS',JSON.stringify(out.contexts.map(c=>({motion:c.motion,supported:c.supported,phases:c.phases.map(({loaf,...p})=>({...p,loafCount:loaf.length}))}))));
}catch(e){out.error=String(e.stack||e);console.log('ATTRIBUTION_FAIL',out.error);process.exitCode=1}finally{await browser.close();fs.writeFileSync('r04-frame-attribution.json',JSON.stringify(out,null,2))}
