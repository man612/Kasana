import {chromium} from '@playwright/test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const base='http://localhost:18772',tag=process.argv[2]||'before';
const b=await chromium.launch({...(process.env.LAB_CHROME_PATH?{executablePath:process.env.LAB_CHROME_PATH}:{}),headless:true});
const out={tag,results:[],errors:[],writes:[]};
try{
const c=await b.newContext({viewport:{width:390,height:844},hasTouch:true,isMobile:true,locale:'id-ID',colorScheme:'dark',serviceWorkers:'block'});
await c.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==base&&!['data:','blob:'].includes(u.protocol))return r.abort();if(u.pathname.startsWith('/api/')&&!['GET','HEAD','OPTIONS'].includes(r.request().method())){out.writes.push(u.pathname);return r.fulfill({status:405,body:'read only'});}return r.continue()});
await c.addInitScript(()=>{localStorage.setItem('lajur:mobile-interaction-sound','off');window.__qa=[];window.__clickAt=0;document.addEventListener('click',()=>{window.__clickAt=performance.now();window.__qa=[]},true);new PerformanceObserver(l=>window.__qa.push(...l.getEntries().map(e=>({start:e.startTime,duration:e.duration})))).observe({type:'longtask'})});
const p=await c.newPage();p.on('pageerror',e=>out.errors.push(e.message));
await p.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:90000});await p.locator('[data-widget-id=balance-trend]').waitFor({timeout:90000});await p.locator('[data-ui-next-dock] a[href="/transactions"]').tap();await p.waitForURL(base+'/transactions');
const row=p.locator('[data-ui-next-page=transactions] [data-clean-journal-row]').first();await row.waitFor();await row.tap();
const read=p.locator('[data-testid=transaction-read-view]'),editor=p.locator('.nx-entry-editor[data-nx-create=false]');
await read.waitFor();await p.waitForTimeout(850);console.log("READ_BUTTONS",JSON.stringify(await read.locator("button").allTextContents()));
for(let i=0;i<3;i++){
 const edit=read.getByRole('button',{name:/edit|ubah|sunting/i});await edit.tap();
 await editor.waitFor({state:'visible',timeout:15000});
 await p.locator('.nx-entry-editor[data-nx-create=false] .nx-entry-amount input').first().waitFor();
 const ready=await p.evaluate(()=>performance.now()-window.__clickAt);
 await p.waitForTimeout(420);
 const data=await p.evaluate(()=>({long:window.__qa.filter(x=>x.start>=window.__clickAt-2).map(x=>Math.round(x.duration)),focus:document.querySelector('.nx-entry-editor[data-nx-create=false]')?.closest('[role=dialog]')?.contains(document.activeElement),old:document.querySelectorAll('[data-testid=transaction-read-view]').length,overflow:document.documentElement.scrollWidth-innerWidth}));
 assert.equal(data.focus,true);assert.equal(data.old,0);assert.equal(data.overflow,0);
 await editor.locator('.nx-entry-close').tap();await read.waitFor({state:'visible'});const back=await p.evaluate(()=>performance.now()-window.__clickAt);
 await p.waitForTimeout(420);assert.equal(await editor.count(),0);
 const result={i,ready:Math.round(ready),back:Math.round(back),...data};out.results.push(result);console.log('MODE_SAMPLE',JSON.stringify(result));
}
await read.getByRole('button',{name:/edit|ubah|sunting/i}).tap();
await editor.waitFor({state:'visible'});
await p.waitForTimeout(400);
const amount=editor.locator('.nx-entry-amount input').first();
assert.equal(await amount.isEnabled(),true,'synthetic edit amount should be enabled');
const oldAmount=await amount.inputValue();
await amount.fill('7654321');
assert.notEqual(await amount.inputValue(),oldAmount);
await editor.locator('.nx-entry-close').tap();
const confirm=p.getByRole('alertdialog').last();
await confirm.waitFor();
console.log('DIRTY_BUTTONS',JSON.stringify(await confirm.locator('button').allTextContents()));
await confirm.locator('button').first().tap();await confirm.waitFor({state:'hidden'});
assert.equal(await editor.isVisible(),true);
assert.notEqual(await amount.inputValue(),oldAmount);
await editor.locator('.nx-entry-close').tap();await confirm.waitFor();
await confirm.locator('button').last().tap();await read.waitFor({state:'visible'});
await p.waitForTimeout(420);assert.equal(await editor.count(),0);
console.log('DIRTY_DISCARD_PASS');
await read.locator('button').first().tap();await read.waitFor({state:'hidden'});
assert.deepEqual(out.errors,[]);assert.deepEqual(out.writes,[]);console.log('MODE_PASS',tag);
}catch(e){out.error=String(e.stack||e);console.log('MODE_FAIL',out.error);process.exitCode=1}finally{await b.close();fs.writeFileSync('detail-mode-'+tag+'.json',JSON.stringify(out,null,2))}
