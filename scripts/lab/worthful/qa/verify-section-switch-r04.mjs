import {chromium} from '@playwright/test';import assert from 'node:assert/strict';import fs from 'node:fs';
assert.match(process.env.LAB_BASE_URL||'http://localhost:18772',/^http:\/\/localhost:\d+$/);
const base=process.env.LAB_BASE_URL||'http://localhost:18772',tag=process.argv[2]||'before',b=await chromium.launch({...(process.env.LAB_CHROME_PATH?{executablePath:process.env.LAB_CHROME_PATH}:{}),headless:true});const out={tag,cases:[],errors:[],writes:[]};
try{for(const width of [390,1280]){
const c=await b.newContext({viewport:{width,height:844},isMobile:width===390,hasTouch:width===390,locale:'id-ID',colorScheme:'dark',serviceWorkers:'block'});
try{await c.route('**/*',r=>{const u=new URL(r.request().url());if(u.origin!==base&&!['data:','blob:'].includes(u.protocol))return r.abort();if(u.pathname.startsWith('/api/')&&!['GET','HEAD','OPTIONS'].includes(r.request().method())){out.writes.push(u.pathname);return r.fulfill({status:405,body:'read only'})}return r.continue()});
await c.addInitScript(()=>{localStorage.setItem('lajur:mobile-interaction-sound','off');window.__events=[];new PerformanceObserver(l=>window.__events.push(...l.getEntries().map(x=>({s:x.startTime,d:x.duration})))).observe({type:'longtask'})});
const p=await c.newPage();p.on('pageerror',e=>out.errors.push(e.message));await p.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:90000});await p.locator('[data-widget-id=balance-trend]').waitFor({timeout:90000});
const mounted=async path=>p.waitForFunction(path=>{const app=document.querySelector('#app').__vue_app__,route=app.config.globalProperties.$router.currentRoute.value;if(route.path!==path)return false;const type=route.matched.at(-1)?.components?.default;if(!type)return false;const seen=new Set();function walk(v){if(!v||typeof v!=='object'||seen.has(v))return false;seen.add(v);if(v.component){const x=v.component;if(x.type===type&&x.isMounted&&!x.isUnmounted&&x.subTree.el?.isConnected)return true;if(walk(x.subTree))return true}return Array.isArray(v.children)&&v.children.some(walk)}return walk(app._instance.subTree)},path,{timeout:20000});
for(const [a,z] of [['/settings/payees/manage','/settings/payees/settings'],['/settings/data-management/import','/settings/data-management/export'],['/planned/recurring-payments','/planned/trackers']]){
 await p.evaluate(a=>document.querySelector('#app').__vue_app__.config.globalProperties.$router.push(a),a);await mounted(a);await p.waitForTimeout(500);
 for(const target of [z,a,z,a]){
 await p.evaluate(()=>{window.__start=performance.now();window.__events=[]});
 const link=p.locator('a[href="'+target+'"]:visible').first();let method='router';
 if(await link.count()){method='link';await link.click({timeout:5000})}
 else await p.evaluate(target=>document.querySelector('#app').__vue_app__.config.globalProperties.$router.push(target),target);
 await mounted(target);const ready=await p.evaluate(()=>performance.now()-window.__start);await p.waitForTimeout(350);
 const x=await p.evaluate(()=>({long:window.__events.filter(x=>x.s>=window.__start).map(x=>Math.round(x.d)),overflow:document.documentElement.scrollWidth-innerWidth,error:!!document.querySelector('[data-testid=route-page-error]')}));
 assert.equal(x.overflow,0);assert.equal(x.error,false);const result={width,target,method,ready:Math.round(ready),...x};out.cases.push(result);console.log('SECTION_SAMPLE',JSON.stringify(result));
 }
}
}finally{await c.close()}}assert.deepEqual(out.errors,[]);assert.deepEqual(out.writes,[]);console.log('SECTION_PASS',tag)}catch(e){out.error=String(e.stack||e);console.log('SECTION_FAIL',out.error);process.exitCode=1}finally{await b.close();fs.writeFileSync('section-switch-'+tag+'.json',JSON.stringify(out,null,2))}
