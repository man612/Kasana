import {chromium} from '@playwright/test';import assert from 'node:assert/strict';import fs from 'node:fs';
const base=process.argv[2]||'http://localhost:18766',b=await chromium.launch({...(process.env.LAB_CHROME_PATH?{executablePath:process.env.LAB_CHROME_PATH}:{}),headless:true});let out={errors:[],requests:[],cases:[]};
try{const c=await b.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,locale:'id-ID',colorScheme:'dark',serviceWorkers:'block'});await c.route('**/*',r=>{let u=new URL(r.request().url());return u.origin===base||['data:','blob:'].includes(u.protocol)?r.continue():r.abort()});const p=await c.newPage();p.on('pageerror',e=>out.errors.push(e.message));p.on('request',r=>{let u=new URL(r.url());if(u.pathname.includes('/api/')&&u.pathname.includes('transaction'))out.requests.push(u.pathname+u.search)});await p.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:30000});await p.locator('[data-widget-id=balance-trend]').waitFor({timeout:30000});
const nav=async route=>{await p.evaluate(async route=>{await document.querySelector('#app').__vue_app__.config.globalProperties.$router.push(route)},route);await p.waitForTimeout(420)};
const journal=p.locator('[data-ui-next-page=transactions]'),row=p.locator('[data-clean-journal-row]').first();await nav('/transactions');await row.waitFor();await p.waitForTimeout(600);assert.equal(await journal.getAttribute('data-nx-retainable'),'true');
await p.evaluate(()=>{window.__journalNode=document.querySelector('[data-ui-next-page=transactions]');const el=document.querySelector('.nx-journal-list [data-reka-scroll-area-viewport]');if(!el)throw Error('Journal viewport missing');window.__journalScroller=el;el.scrollTop=450;});await p.waitForTimeout(300);out.scrollBefore=await p.evaluate(()=>window.__journalScroller.scrollTop);assert.ok(out.scrollBefore>0);
await nav('/accounts');assert.equal(await p.locator('.nx-journal-tools:visible').count(),0);assert.equal(await journal.count(),0);assert.equal(await p.locator('[data-lajur-overlay-layer]').count(),0);let before=out.requests.length;await p.waitForTimeout(300);assert.equal(out.requests.length,before);out.cases.push('no visible Journal or background request on Accounts');
await nav('/transactions');await row.waitFor();const same=await p.evaluate(()=>window.__journalNode===document.querySelector('[data-ui-next-page=transactions]'));assert.equal(same,true);assert.equal(await p.locator('.nx-journal-tools:visible').count(),1);out.cases.push('same Journal DOM retained, one toolbar');out.scroll=await p.evaluate(()=>window.__journalScroller?.scrollTop);assert.ok(Math.abs(out.scroll-out.scrollBefore)<=2,'retained scroll offset must be restored');out.cases.push('scroll position retained');
out.scrollChecks=[];
for(const offset of [1100,0,450]){
  const viewport=journal.locator('.nx-journal-list [data-reka-scroll-area-viewport]');
  await viewport.evaluate((el,offset)=>{el.scrollTop=offset},offset);
  await p.waitForTimeout(350);
  const before=await viewport.evaluate(el=>el.scrollTop);
  await nav('/accounts');
  await nav('/transactions');
  await row.waitFor();
  await p.waitForTimeout(200);
  const after=await viewport.evaluate(el=>({top:el.scrollTop,anchor:getComputedStyle(el).overflowAnchor}));
  assert.ok(Math.abs(after.top-before)<=2,'retained offset '+before+' must be restored');
  assert.equal(await journal.getAttribute('data-nx-scroll-restoring'),null);
  assert.equal(after.anchor,'auto');
  out.scrollChecks.push({requested:offset,before,after:after.top});
}
out.cases.push('repeated restoration and normal native anchoring');
await nav('/accounts');await nav('/transactions?transactionType=income');await row.waitFor();await p.waitForURL(base+'/transactions');await p.waitForTimeout(350);assert.equal(await p.locator('.clean-journal-filter button').last().getAttribute('aria-pressed'),'true');out.cases.push('deep link supersedes retained filters');
await nav('/transactions?transactionType=expense');await row.waitFor();await p.waitForURL(base+'/transactions');await p.waitForTimeout(350);assert.equal(await p.locator('.clean-journal-filter button').nth(1).getAttribute('aria-pressed'),'true');out.cases.push('same-route query supersedes active filters');assert.equal(await p.evaluate(()=>window.__journalNode===document.querySelector('[data-ui-next-page=transactions]')),true);
await p.locator('.nx-journal-tools button').last().click();await p.getByRole('menu').last().waitFor();await nav('/accounts');assert.equal(await p.locator('[data-lajur-overlay-layer]').count(),0);await nav('/transactions');await row.waitFor();assert.equal(await p.evaluate(()=>window.__journalNode===document.querySelector('[data-ui-next-page=transactions]')),false);out.cases.push('open overlay evicts retained Journal');
assert.equal(out.errors.length,0);assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth-innerWidth),0);console.log('RETAIN_PASS',JSON.stringify(out));
}catch(e){out.error=String(e.message);console.log('RETAIN_FAIL',JSON.stringify(out));process.exitCode=1}finally{await b.close();fs.writeFileSync('retained-journal-verification.json',JSON.stringify(out,null,2))}
