import { chromium } from '@playwright/test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

const base = process.argv[2] || 'http://localhost:18772';
assert.ok(/^http:\/\/localhost:\d+$/.test(base));
const browser = await chromium.launch({
  ...(process.env.LAB_CHROME_PATH ? { executablePath: process.env.LAB_CHROME_PATH } : {}),
  headless: true,
});
const out = { cases: [], actual: [], errors: [] };
try {
  for (const reducedMotion of ['no-preference', 'reduce']) {
    const context = await browser.newContext({viewport:{width:390,height:844},isMobile:true,hasTouch:true,locale:'id-ID',colorScheme:'dark',serviceWorkers:'block',reducedMotion});
    try {
      await context.route('**/*', route => {
        const url = new URL(route.request().url());
        return url.origin === base || ['data:','blob:'].includes(url.protocol) ? route.continue() : route.abort();
      });
      await context.addInitScript(() => localStorage.setItem('lajur:mobile-interaction-sound','off'));
      const page = await context.newPage();
      page.on('pageerror', e=>out.errors.push(e.message));
      await page.goto(base+'/dashboard',{waitUntil:'domcontentloaded',timeout:90000});
      await page.locator('[data-widget-id=balance-trend]').waitFor({timeout:90000});
      await page.waitForTimeout(600);
      for (const kind of ['single','interrupt','reverse','keyboard','close','cap']) {
        const result = await page.evaluate(async ({kind,reducedMotion}) => {
          const {observeDialogHeight} = await import('/src/composable/animate-dialog-height.ts');
          const shell = document.createElement('div');
          shell.dataset.state='open';
          shell.style.cssText='position:fixed;bottom:10px;left:10px;width:300px;max-height:620px;box-sizing:border-box;overflow:hidden;z-index:99999;background:#222;';
          const child = document.createElement('div');
          child.style.height='200px';
          shell.append(child);
          document.body.append(shell);
          const calls=[];
          const original=shell.animate.bind(shell);
          shell.animate=(frames,options)=>{calls.push({from:parseFloat(frames[0].height),to:parseFloat(frames.at(-1).height),at:performance.now()});return original(frames,options);};
          const cleanup=observeDialogHeight(shell);
          const sleep=ms=>new Promise(r=>setTimeout(r,ms));
          try {
            await sleep(80);
            const samples=[];
            const began=performance.now();
            let stopped=false, timer=0, raf=0;
            // Sample in a task following rAF, not during the pre-layout callback.
            const sample=()=>{if(stopped)return;raf=requestAnimationFrame(()=>{timer=setTimeout(()=>{if(stopped)return;samples.push({t:Math.round(performance.now()-began),h:Math.round(shell.getBoundingClientRect().height)});sample();},0)});};
            samples.push({t:0,h:200});sample();
            child.style.height=kind==='cap'?'900px':'380px';
            if(kind==='interrupt'||kind==='reverse'||kind==='keyboard'||kind==='close'){
              await sleep(70);
              if(kind==='interrupt')child.style.height='480px';
              if(kind==='reverse')child.style.height='160px';
              if(kind==='keyboard'){shell.dataset.keyboardResize='';shell.style.maxHeight='240px';}
              if(kind==='close')shell.dataset.state='closed';
            }
            await sleep(520);
            stopped=true;cancelAnimationFrame(raf);clearTimeout(timer);
            return {kind,reducedMotion,final:Math.round(shell.getBoundingClientRect().height),active:shell.getAnimations().length,calls,maxJump:Math.max(0,...samples.slice(1).map((s,i)=>Math.abs(s.h-samples[i].h))),samples};
          } finally{cleanup();shell.remove();}
        },{kind,reducedMotion});
        const expected={single:380,interrupt:480,reverse:160,keyboard:240,close:380,cap:620}[kind];
        assert.equal(result.final,expected,kind+' final height');
        assert.equal(result.active,0,kind+' leftover animation');
        if(reducedMotion==='reduce'||kind==='cap')assert.equal(result.calls.length,0,kind+' must bypass animation');
        if(reducedMotion==='no-preference'&&['interrupt','reverse'].includes(kind)){
          assert.equal(result.calls.length,2,kind+' must retarget exactly once');
          assert.ok(result.calls[1].from>200&&result.calls[1].from<380,kind+' starts from intermediate rendered size');
          assert.equal(result.calls[1].to,expected);
        }
        out.cases.push(result);
        console.log('HEIGHT_CASE',JSON.stringify({...result,samples:undefined}));
      }
      if(reducedMotion==='no-preference'){
        await page.locator('.nx-glass-add').tap();
        const editor=page.locator('[data-clean-entry]');await editor.waitFor();
        await page.waitForFunction(()=>{const input=document.querySelector('.entry-amount input');return input&&!input.disabled});
        await editor.locator('[data-test=account-select-trigger]').first().tap();
        const picker=page.locator('[data-test=account-select-dialog]:visible');await picker.waitFor();
        await page.waitForTimeout(380);
        const search=picker.locator('input').first();
        assert.equal(await search.count(),1);
        const initial=await picker.evaluate(e=>e.getBoundingClientRect().height);
        await search.fill('zzzzzz-no-account');
        await page.waitForTimeout(90);
        const middle=await picker.evaluate(e=>e.getBoundingClientRect().height);
        await search.fill('');
        await page.waitForTimeout(450);
        const end=await picker.evaluate(e=>e.getBoundingClientRect().height);
        assert.ok(Math.abs(initial-end)<=2,'picker restores natural height');
        assert.ok(await search.evaluate(e=>e===document.activeElement),'search focus preserved');
        assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth-innerWidth),0);
        await page.keyboard.press('Escape');await picker.waitFor({state:'hidden'});
        await editor.locator('.entry-close').tap();await editor.waitFor({state:'hidden'});
        out.actual.push({initial,middle,end});
        console.log('ACTUAL_PICKER_PASS',JSON.stringify(out.actual[0]));
      }
    } finally { await context.close(); }
  }
  assert.deepEqual(out.errors,[]);
  console.log('DIALOG_HEIGHT_PASS',out.cases.length,'real nested picker');
} catch(error){out.error=String(error.stack||error);console.log('DIALOG_HEIGHT_FAIL',out.error);process.exitCode=1;}
finally{await browser.close();fs.writeFileSync('dialog-height-r04.json',JSON.stringify(out,null,2));}
