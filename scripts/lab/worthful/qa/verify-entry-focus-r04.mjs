import {chromium} from '@playwright/test';import assert from 'node:assert/strict';import fs from 'node:fs';
const base=process.argv[2]||'http://localhost:18772',b=await chromium.launch({...(process.env.LAB_CHROME_PATH?{executablePath:process.env.LAB_CHROME_PATH}:{}),headless:true});
const out={cases:[],errors:[],samples:[]};
try{
 const c=await b.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,locale:'id-ID',colorScheme:'dark',serviceWorkers:'block'});
 await c.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==base&&!['data:','blob:'].includes(u.protocol))return r.abort();if(u.pathname==='/__qa-amount-focus')return r.fulfill({contentType:'text/html',body:'<!doctype html><meta name="viewport" content="width=device-width, initial-scale=1"><div id="root"></div>'});return r.continue()});
 await c.addInitScript(()=>{localStorage.setItem('lajur:mobile-interaction-sound','off');window.__focusCalls=[];window.__lt=[];const original=HTMLElement.prototype.focus;HTMLElement.prototype.focus=function(...args){const input=this instanceof HTMLInputElement;const disabled=input&&this.disabled;const t=performance.now();const ret=original.apply(this,args);if(input)window.__focusCalls.push({disabled,amount:this.matches('.entry-amount input'),ms:performance.now()-t,success:document.activeElement===this});return ret};new PerformanceObserver(l=>window.__lt.push(...l.getEntries().map(x=>Math.round(x.duration)))).observe({type:'longtask'})});
 const p=await c.newPage();p.on('pageerror',e=>out.errors.push(e.message));
 await p.goto(base+'/__qa-amount-focus');
 out.isolated=await p.evaluate(async()=>{
   const path='/src/components/fields/use-amount-input.ts';const code=await (await fetch(path)).text();const vue=code.match(/from "([^"]+\/vue\.js[^"]*)"/)?.[1];if(!vue)throw Error('Vue import not found');
   const {createApp,h,reactive,nextTick}=await import(vue);const {useAmountInput}=await import(path);const result=[];
   for(const disabled of [true,false]){
     const props=reactive({autofocus:true,disabled,modelValue:null});let exposed;
     const app=createApp({setup(){const field=useAmountInput(props,()=>{});exposed=field;return()=>h('input',{ref:field.inputRef,disabled:props.disabled})}});
     window.__focusCalls=[];app.mount('#root');await nextTick();
     const mounted={disabled,calls:[...window.__focusCalls],focused:document.activeElement===document.querySelector('#root input')};
     props.disabled=false;await nextTick();exposed.focus();mounted.explicit= document.activeElement===document.querySelector('#root input');
     result.push(mounted);app.unmount();
   }return result;
 });
 assert.equal(out.isolated[0].calls.length,0,'disabled input must not attempt initial focus');
 assert.equal(out.isolated[0].explicit,true);assert.equal(out.isolated[1].calls.length,1);assert.equal(out.isolated[1].focused,true);assert.equal(out.isolated[1].explicit,true);
 out.cases.push('disabled mount skips no-op focus, enabled autofocus and explicit focus preserved');
 await p.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:30000});await p.locator('[data-widget-id=balance-trend]').waitFor();await p.locator('[data-ui-next-dock] a[href="/transactions"]').tap();await p.waitForURL(base+'/transactions');await p.locator('.nx-journal [data-clean-journal-row]').first().waitFor();await p.waitForTimeout(600);
 for(let i=0;i<3;i++){
   await p.evaluate(()=>{window.__focusCalls=[];window.__lt=[];window.__clickAt=0;document.addEventListener('click',()=>{window.__clickAt=performance.now()},{capture:true,once:true})});
   await p.locator('[data-ui-next-dock] .nx-glass-add').tap();const editor=p.locator('[data-clean-entry]');await editor.waitFor();const amount=editor.locator('.entry-amount input');await p.waitForFunction(()=>{const e=document.querySelector('.entry-amount input');return e&&!e.disabled});
   const ready=await p.evaluate(()=>performance.now()-window.__clickAt);await p.waitForTimeout(350);
   const data=await p.evaluate(()=>({long:window.__lt,focus:window.__focusCalls,focusInside:document.querySelector('[data-clean-entry]')?.closest('[role=dialog]')?.contains(document.activeElement)??false,scroll:document.querySelector('.entry-scroll').scrollTop}));
   const sample={i,ready,...data};out.samples.push(sample);console.log('ENTRY',JSON.stringify(sample));
   assert.equal(data.focus.filter(x=>x.amount&&x.disabled).length,0);assert.equal(data.focusInside,true);assert.equal(data.scroll,0);
   if(i===2){await amount.tap();await amount.fill('12345');assert.equal(await amount.inputValue(),'12.345');await editor.locator('.entry-close').tap();const confirm=p.getByRole('alertdialog').last();await confirm.waitFor();console.log('DISCARD',await confirm.locator('button').allTextContents());await confirm.locator('button').last().tap();await editor.waitFor({state:'hidden'});out.cases.push('amount typing formatting and dirty confirmation preserved');}
   else{await editor.locator('.entry-close').tap();await editor.waitFor({state:'hidden'});}
   await p.waitForTimeout(350);
 }
 out.cases.push('three real editor opens skip disabled autofocus and retain modal focus');
 assert.equal(out.errors.length,0);assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth-innerWidth),0);console.log('ENTRY_FOCUS_PASS',JSON.stringify(out));
}catch(e){out.error=String(e.stack||e);console.log('ENTRY_FOCUS_FAIL',JSON.stringify(out));process.exitCode=1}finally{await b.close();fs.writeFileSync('entry-focus-r04.json',JSON.stringify(out,null,2))}
