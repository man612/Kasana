import {chromium} from '@playwright/test';import assert from 'node:assert/strict';import fs from 'node:fs';
const base=process.argv[2]||'http://localhost:18772',b=await chromium.launch({...(process.env.LAB_CHROME_PATH?{executablePath:process.env.LAB_CHROME_PATH}:{}),headless:true});const out={cases:[],errors:[],writes:[]};
try{const c=await b.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,locale:'id-ID',colorScheme:'dark',serviceWorkers:'block'});
await c.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==base&&!['data:','blob:'].includes(u.protocol))return r.abort();if(u.pathname.startsWith('/api/')&&!['GET','HEAD','OPTIONS'].includes(r.request().method())&&!u.pathname.includes('/user-settings')){out.writes.push({method:r.request().method(),path:u.pathname});return r.abort()}return r.continue()});
await c.addInitScript(()=>{localStorage.setItem('lajur:mobile-interaction-sound','off')});
const p=await c.newPage();p.on('pageerror',e=>out.errors.push(e.message));await p.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:30000});await p.locator('[data-widget-id=balance-trend]').waitFor();await p.locator('[data-ui-next-dock] a[href="/transactions"]').tap();await p.waitForURL(base+'/transactions');await p.locator('.nx-journal [data-clean-journal-row]').first().waitFor();
await p.locator('.nx-glass-add').tap();const editor=p.locator('[data-clean-entry]');await editor.waitFor();await p.waitForFunction(()=>{const e=document.querySelector('.entry-amount input');return e&&!e.disabled});await p.waitForTimeout(300);
const install=()=>p.evaluate(()=>{let n=document.querySelector('[data-clean-entry]').__vueParentComponent;while(n&&n.type.name!=='record-form'&&n.type.__name!=='dialog-content')n=n.parent;if(!n)throw Error('record form not found');window.__recordForm=n;return Object.keys(n.setupState).filter(k=>/Confirm|Visited|templating/.test(k))});
console.log('STATE_KEYS',await install());
const count=()=>p.evaluate(()=>{const visited=new Set(),counts={};function visit(v){if(!v||typeof v!=='object'||visited.has(v))return;visited.add(v);if(v.component){const c=v.component,k=c.type.__name||c.type.name||'anon';counts[k]=(counts[k]||0)+1;visit(c.subTree)}if(Array.isArray(v.children))v.children.forEach(visit);if(v.suspense)visit(v.suspense.activeBranch)}visit(window.__recordForm.subTree);return counts['responsive-alert-dialog']||0});
assert.equal(await count(),0);const alert=p.getByRole('alertdialog');
for(const [i,key] of ['template','isDuplicateConfirmOpen','confirmDisableMultiAccountOpen','isOptionalRemovalConfirmOpen'].entries()){
 for(let j=0;j<2;j++){
 await p.evaluate(key=>{const s=window.__recordForm.setupState;if(key==='template')s.templating.isApplyConfirmOpen.value=true;else s[key]=true},key);
 await alert.waitFor();assert.equal(await count(),i+1);assert.equal(await alert.count(),1);
 const title=await alert.locator('[id]').first().textContent();const focusInside=await alert.evaluate(e=>e.contains(document.activeElement));assert.equal(focusInside,true);
 await alert.getByRole('button',{name:'Batal',exact:true}).click();await alert.waitFor({state:'hidden'});await p.waitForTimeout(250);
 assert.equal(await count(),i+1);assert.equal(await editor.isVisible(),true);
 const state=await p.evaluate(key=>{const s=window.__recordForm.setupState;return {open:key==='template'?s.templating.isApplyConfirmOpen.value:s[key],focus:document.activeElement?.tagName}},key);assert.equal(state.open,false);
 out.cases.push({key,cycle:j,title,focus:state.focus});
 }
}
await editor.locator('.entry-amount input').fill('12345');await editor.locator('.entry-close').tap();await alert.waitFor();await alert.getByRole('button',{name:'Batal',exact:true}).click();await alert.waitFor({state:'hidden'});assert.equal(await editor.locator('.entry-amount input').inputValue(),'12.345');await editor.locator('.entry-close').tap();await alert.waitFor();await alert.getByRole('button',{name:'Buang',exact:true}).click();await editor.waitFor({state:'hidden'});
await p.waitForTimeout(350);await p.locator('.nx-glass-add').tap();await editor.waitFor();await p.waitForFunction(()=>!document.querySelector('.entry-amount input').disabled);await install();assert.equal(await count(),0);assert.equal(await editor.locator('.entry-amount input').inputValue(),'');await editor.locator('.entry-close').tap();await editor.waitFor({state:'hidden'});
out.cases.push('dirty guard cancel, discard and fresh session reset');
// Exercise actual multi-account toggle with an isolated in-memory draft.
// Optional-removal uses the production handler with a synthetic reference.
await p.waitForTimeout(350);
await p.locator('.nx-glass-add').tap();
await editor.waitFor();
await p.waitForFunction(()=>!document.querySelector('.entry-amount input').disabled);
await install();
await editor.locator('.entry-extra-trigger').tap();
const multi=editor.locator('[data-test=multi-account-toggle]');
await multi.waitFor();
await multi.tap();
await p.waitForFunction(()=>window.__recordForm.setupState.isMultiAccount);
await p.evaluate(()=>{window.__recordForm.setupState.form.paymentLegs[0].amount=5000});
await multi.tap();
await alert.waitFor();
await alert.getByRole('button',{name:'Batal',exact:true}).click();
await alert.waitFor({state:'hidden'});
assert.equal(await p.evaluate(()=>window.__recordForm.setupState.form.paymentLegs[0].amount),5000);
await multi.tap();
await alert.waitFor();
await alert.locator('button').last().click();
await alert.waitFor({state:'hidden'});
assert.equal(await p.evaluate(()=>window.__recordForm.setupState.isMultiAccount),false);
await p.evaluate(()=>{const s=window.__recordForm.setupState;s.form.externalReference='SYNTHETIC_REF';s.requestOptionalRemoval('externalReference')});
await alert.waitFor();
await alert.getByRole('button',{name:'Batal',exact:true}).click();
await alert.waitFor({state:'hidden'});
assert.equal(await p.evaluate(()=>window.__recordForm.setupState.form.externalReference),'SYNTHETIC_REF');
await p.evaluate(()=>window.__recordForm.setupState.requestOptionalRemoval('externalReference'));
await alert.waitFor();
await alert.locator('button').last().click();
await alert.waitFor({state:'hidden'});
assert.equal(await p.evaluate(()=>window.__recordForm.setupState.form.externalReference),undefined);
out.cases.push('multi-account and optional-reference cancel/confirm preserve draft semantics');
assert.equal(out.errors.length,0);assert.equal(out.writes.length,0);console.log('CONFIRM_LIFECYCLE_PASS',JSON.stringify(out));
}catch(e){out.error=String(e.stack||e);console.log('CONFIRM_LIFECYCLE_FAIL',JSON.stringify(out));process.exitCode=1}finally{await b.close();fs.writeFileSync('editor-confirm-lifecycle-r04.json',JSON.stringify(out,null,2))}
