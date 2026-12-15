import { chromium } from '@playwright/test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const base = process.argv[2] || 'http://localhost:18772';
const browser = await chromium.launch({...(process.env.LAB_CHROME_PATH ? {executablePath:process.env.LAB_CHROME_PATH}:{}),headless:true});
const out = { cases:[], errors:[] };
try {
  const context = await browser.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,locale:'id-ID',colorScheme:'dark',serviceWorkers:'block'});
  await context.route('**/*', r => {
    const u = new URL(r.request().url());
    if (u.origin !== base && !['data:','blob:'].includes(u.protocol)) return r.abort();
    if (u.pathname === '/__qa-breakpoints') return r.fulfill({contentType:'text/html',body:'<!doctype html><meta name="viewport" content="width=device-width, initial-scale=1"><title>Isolated breakpoint QA</title>'});
    return r.continue();
  });
  await context.addInitScript(() => {
    window.__resize = {add:0,remove:0};
    for (const name of ['addEventListener','removeEventListener']) {
      const original = EventTarget.prototype[name];
      EventTarget.prototype[name] = function(type,...args) {
        if (this === window && type === 'resize') window.__resize[name === 'addEventListener' ? 'add':'remove']++;
        return original.call(this,type,...args);
      };
    }
    window.__fmt = {construct:0,format:0};
    const tracked = new WeakSet();
    const Original = Intl.NumberFormat;
    const descriptor = Object.getOwnPropertyDescriptor(Original.prototype,'format');
    Intl.NumberFormat = new Proxy(Original,{
      construct(target,args,newTarget) {
        const instance = Reflect.construct(target,args,newTarget);
        if(args[1]?.style==='currency' && args[1]?.signDisplay==='always' && args[1]?.maximumFractionDigits===0){
          tracked.add(instance);window.__fmt.construct++;
        }
        return instance;
      }
    });
    Object.defineProperty(Original.prototype,'format',{...descriptor,get(){
      const format=descriptor.get.call(this);
      if(!tracked.has(this))return format;
      return (...args)=>{window.__fmt.format++;return format(...args)};
    }});
  });
  const page = await context.newPage();
  page.on('pageerror', e => out.errors.push(e.message));
  await page.goto(base+'/__qa-breakpoints');
  await page.evaluate(async()=>{
    const source='/src/composable/window-breakpoints.ts';
    const text=await (await fetch(source)).text();
    const vue=text.match(/from "([^"]+\/vue\.js[^"]*)"/)?.[1];
    if(!vue)throw Error('Vue import not found');
    const {effectScope}=await import(vue);
    const {useWindowBreakpoints}=await import(source);
    const a=effectScope(),b=effectScope();
    window.__a=a;window.__b=b;
    window.__refs=[a.run(()=>useWindowBreakpoints(767,{wait:0})),b.run(()=>useWindowBreakpoints(767,{wait:50})),b.run(()=>useWindowBreakpoints([767,1024],{direction:'up',wait:300}))];
  });
  await page.waitForTimeout(400);
  const state=()=>page.evaluate(()=>({width:innerWidth,values:window.__refs.map(x=>x.value),listeners:{...window.__resize}}));
  let s=await state();
  assert.deepEqual(s.values,[true,true,[false,false]]);
  assert.equal(s.listeners.add-s.listeners.remove,1);
  const states=[s];
  for (const width of [767,768,1024,390]) {
    await page.setViewportSize({width,height:844});
    await page.waitForTimeout(420);
    s=await state();
    assert.equal(s.width,width);
    assert.deepEqual(s.values,[width<=767,width<=767,[width>=767,width>=1024]]);
    assert.equal(s.listeners.add-s.listeners.remove,1);
    states.push(s);
  }
  await page.evaluate(()=>window.__a.stop());
  assert.equal((await state()).listeners.add-(await state()).listeners.remove,1);
  await page.evaluate(()=>window.__b.stop());
  await page.waitForTimeout(50);
  s=await state();
  assert.equal(s.listeners.add-s.listeners.remove,0);
  out.breakpoints={states,disposed:s.listeners};
  out.cases.push('one shared listener across scopes; inclusive scalar/array/up/down boundaries; last-scope cleanup');
  await page.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:30000});
  await page.locator('[data-widget-id=balance-trend]').waitFor();
  await page.evaluate(async()=>{await document.querySelector('#app').__vue_app__.config.globalProperties.$router.push('/settings/payees/manage')});
  const table=page.locator('[class~="@container/payees-table"]');
  await table.locator('[data-index]').first().waitFor();
  await page.waitForTimeout(650);
  out.formatter=await page.evaluate(()=>{
    const host=document.querySelector('[class~="@container/payees-table"]');
    const v=host.__vueParentComponent;
    const s=v.setupState;
    const opts={style:'currency',currency:s.refCurrencyCode,signDisplay:'always',maximumFractionDigits:0};
    const expected=new Intl.NumberFormat(s.locale,opts);
    const vals=[-123456.7,-1,0,1,123456.7];
    const samples=vals.map(value=>({value,actual:s.formatNetFlow(value),expected:expected.format(value)}));
    const before={...window.__fmt};
    for(let i=0;i<100;i++)s.formatNetFlow(i);
    const after={...window.__fmt};
    return {samples,constructDelta:after.construct-before.construct,formatDelta:after.format-before.format,liveRows:host.querySelectorAll('[data-index]').length};
  });
  assert.ok(out.formatter.samples.every(x=>x.actual===x.expected));
  assert.equal(out.formatter.constructDelta,0);
  assert.equal(out.formatter.formatDelta,100);
  out.cases.push('100 calls reuse formatter; negative/zero/positive currency output unchanged');
  const rows=table.locator('[data-index]');
  assert.ok(await rows.count()>0);
  for (const width of [1280,390]) {
    await page.setViewportSize({width,height:844});
    await page.waitForTimeout(750);
    assert.ok(await rows.count()>0);
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth-innerWidth),0);
  }
  out.cases.push('Payees survives mobile/desktop/mobile resize');
  assert.equal(out.errors.length,0);
  console.log('SHARED_PASS',JSON.stringify(out));
} catch(e){out.error=String(e.stack||e);console.log('SHARED_FAIL',JSON.stringify(out));process.exitCode=1}
finally{await browser.close();fs.writeFileSync('shared-breakpoints-r04.json',JSON.stringify(out,null,2))}
