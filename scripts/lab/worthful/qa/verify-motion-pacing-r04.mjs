import {chromium} from '@playwright/test';import assert from 'node:assert/strict';import fs from 'node:fs';
const base=process.argv[2]||'http://localhost:18772',tag=process.argv[3]||'motion',b=await chromium.launch({...(process.env.LAB_CHROME_PATH?{executablePath:process.env.LAB_CHROME_PATH}:{}),headless:true}),out={tag,cases:[],errors:[]};
try{for(const [width,reduce] of [[390,'no-preference'],[320,'no-preference'],[390,'reduce']]){const c=await b.newContext({viewport:{width,height:844},isMobile:true,hasTouch:true,locale:'id-ID',colorScheme:'dark',reducedMotion:reduce,serviceWorkers:'block'});try{await c.route('**/*',r=>{const u=new URL(r.request().url());return u.origin===base||['data:','blob:'].includes(u.protocol)?r.continue():r.abort()});await c.addInitScript(()=>{localStorage.setItem('lajur:mobile-interaction-sound','off');window.__motion={gaps:[],long:[],widths:[],start:0};let last=0;const frame=t=>{if(window.__motion.start&&last)window.__motion.gaps.push(t-last);last=t;requestAnimationFrame(frame)};requestAnimationFrame(frame);new PerformanceObserver(l=>{if(window.__motion.start)window.__motion.long.push(...l.getEntries().map(e=>Math.round(e.duration)))}).observe({type:'longtask'});document.addEventListener('click',e=>{if(!e.target.closest?.('.nx-dock-tab,.nx-glass-add'))return;const m=window.__motion;m.gaps=[];m.long=[];m.widths=[];m.start=performance.now();},true)});const p=await c.newPage();p.on('pageerror',e=>out.errors.push(e.message));await p.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:45000});await p.locator('[data-widget-id=balance-trend]').waitFor({timeout:45000});await p.waitForTimeout(500);const tab=p.locator('[data-ui-next-dock] a[href="/transactions"]');
const initial=await tab.evaluate(e=>({width:e.getBoundingClientRect().width,transition:getComputedStyle(e).transitionProperty,duration:getComputedStyle(e).transitionDuration}));
await tab.tap();await p.waitForURL(base+'/transactions');await p.locator('[data-ui-next-page=transactions] [data-clean-journal-row]').first().waitFor();await p.waitForTimeout(450);const nav=await p.evaluate(()=>({gaps:window.__motion.gaps,long:window.__motion.long}));const final=await tab.evaluate(e=>({width:e.getBoundingClientRect().width,transition:getComputedStyle(e).transitionProperty,duration:getComputedStyle(e).transitionDuration,selected:e.dataset.selected}));assert.equal(final.selected,'true');assert.ok(final.width>initial.width);const compositor=await p.locator('.nx-glass-capsule').evaluate(e=>e.hasAttribute('data-compositor-motion'));assert.equal(compositor,reduce==='no-preference');assert.equal(final.transition.includes('flex-grow'),false);assert.equal(await p.locator('[data-dock-ghost]').count(),0);assert.equal(await p.locator('.nx-dock-tab').evaluateAll(es=>es.every(e=>e.getAnimations().length===0)),true);
if(reduce==='no-preference'){
  // Direct click dispatch allows overlap without Playwright's stable-element
  // wait. The real touch gate separately covers physical hit testing.
  for(const href of ['/accounts','/dashboard','/transactions']){
    await p.locator('.nx-dock-tab[href="'+href+'"]').dispatchEvent('click',{button:0,bubbles:true,cancelable:true});
    await p.waitForTimeout(35);
  }
  await p.waitForURL(base+'/transactions');
  await p.waitForTimeout(420);
  assert.equal(await p.locator('.nx-dock-tab[data-selected=true]').count(),1);
  assert.equal(await p.locator('.nx-dock-tab[href="/transactions"]').getAttribute('data-selected'),'true');
  assert.equal(await p.locator('[data-dock-ghost]').count(),0);
  assert.equal(await p.locator('.nx-dock-tab').evaluateAll(es=>es.every(e=>e.getAnimations().length===0&&e.getBoundingClientRect().width>=44)),true);
  await p.locator('.nx-dock-tab[href="/accounts"]').dispatchEvent('click',{button:0,bubbles:true,cancelable:true});
  await p.emulateMedia({reducedMotion:'reduce'});
  await p.waitForURL(base+'/accounts');
  await p.waitForTimeout(350);
  assert.equal(await p.locator('.nx-glass-capsule[data-compositor-motion]').count(),0);
  assert.equal(await p.locator('[data-dock-ghost]').count(),0);
  await p.emulateMedia({reducedMotion:'no-preference'});
  await p.locator('.nx-dock-tab[href="/transactions"]').tap();
  await p.waitForURL(base+'/transactions');
  await p.waitForTimeout(400);
}assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth-innerWidth),0);
await p.locator('.nx-glass-add').tap();await p.locator('[data-clean-entry]').waitFor();await p.waitForFunction(()=>!document.querySelector('.entry-amount input').disabled);const stages=await p.locator('[data-clean-stage]').evaluateAll(es=>es.map(e=>{const s=getComputedStyle(e);return {duration:s.animationDuration,delay:s.animationDelay,timing:s.animationTimingFunction}}));assert.equal(stages.length,8);for(const stage of stages){assert.ok(reduce==='reduce'?parseFloat(stage.duration)<=0.001:parseFloat(stage.duration)===0.26);assert.ok(parseFloat(stage.delay)<=0.04);}await p.waitForTimeout(450);const editor=await p.evaluate(()=>({gaps:window.__motion.gaps,long:window.__motion.long,focus:!!document.activeElement?.closest('[role=dialog]')}));assert.equal(editor.focus,true);await p.locator('.entry-close').tap();await p.locator('[data-clean-entry]').waitFor({state:'hidden'});const result={width,reduce,initial,final,stages,nav:{max:Math.round(Math.max(...nav.gaps)),long:nav.long},editor:{max:Math.round(Math.max(...editor.gaps)),long:editor.long}};out.cases.push(result);console.log('MOTION_CASE',JSON.stringify(result));}finally{await c.close()}}assert.deepEqual(out.errors,[]);console.log('MOTION_PASS')}catch(e){out.error=String(e.stack||e);console.log('MOTION_FAIL',out.error);process.exitCode=1}finally{await b.close();fs.writeFileSync('motion-'+tag+'.json',JSON.stringify(out,null,2))}
