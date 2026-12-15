/* Synthetic lab only. Paste into the inspected tab's DevTools Console.
 * No upload, no text/form capture. Results stay in memory.
 * rAF cadence is a proxy, not Android presented-frame evidence. */
(() => {
  if (window.__lajurMotionProbe) window.__lajurMotionProbe.stop();
  if (!/^https?:$/.test(location.protocol)) throw Error('Use the synthetic web lab');
  const records = [], gaps = [], events = [], long = [], loaf = [], observers = [];
  const started = performance.now();
  let active = true, frame = 0, last = 0, current = null;
  const round = n => Math.round(n * 10) / 10;
  const typeFor = el => {
    if (!(el instanceof Element)) return 'other';
    if (el.closest('.nx-glass-add')) return 'add';
    if (el.closest('.nx-sidebar-trigger')) return 'sidebar';
    if (el.closest('.nx-dock-tab')) return 'dock';
    if (el.closest('[role=dialog],[data-vaul-drawer]')) return 'dialog';
    return 'other';
  };
  const observe = (type, fn, extra = {}) => {
    if (!PerformanceObserver.supportedEntryTypes.includes(type)) return;
    const obs = new PerformanceObserver(list => list.getEntries().forEach(fn));
    obs.observe({type, ...extra}); observers.push({obs,fn});
  };
  observe('event', e => { if (e.interactionId) events.push({t:round(e.startTime),name:e.name,id:e.interactionId,d:round(e.duration),input:round(e.processingStart-e.startTime),processing:round(e.processingEnd-e.processingStart),presentation:round(Math.max(0,e.startTime+e.duration-e.processingEnd))}); }, {durationThreshold:16});
  observe('longtask', e => long.push({t:round(e.startTime),d:round(e.duration)}));
  observe('long-animation-frame', e => loaf.push({t:round(e.startTime),d:round(e.duration),blocking:round(e.blockingDuration??0),forced:round((e.scripts??[]).reduce((n,s)=>n+(s.forcedStyleAndLayoutDuration??0),0))}));
  const click = e => {
    const t = performance.now();
    current = {kind:typeFor(e.target),t:round(t),gaps:[]}; records.push(current);
  };
  const visibility = () => {last=0; current=null};
  const tick = t => {
    if (!active) return;
    if (performance.now()-started > 120000) { stop(); return; }
    if (last && document.visibilityState === 'visible') {
      const gap = t-last;
      gaps.push(gap);
      if (current && t-current.t <= 500) current.gaps.push(round(gap));
      else current = null;
    }
    last=t; frame=requestAnimationFrame(tick);
  };
  const report = () => {
    const quiet = [...gaps].sort((a,b)=>a-b);
    const cadence = quiet[Math.floor(quiet.length*.25)]??null;
    const samples = records.map(r => {
      const associated=events.filter(e=>e.t>=r.t-250&&e.t<=r.t+50);
      const tasks=long.filter(e=>e.t>=r.t&&e.t<=r.t+500);
      const slots=cadence&&r.gaps.length?r.gaps.reduce((n,g)=>n+Math.max(1,Math.round(g/cadence)),0):null;
      return {kind:r.kind,t:r.t,frameMax:r.gaps.length?Math.max(...r.gaps):null,estimatedMissedSlots:slots===null?null:slots-r.gaps.length,estimatedSlots:slots,eventMs:associated.length?Math.max(...associated.map(e=>e.d)):null,longTasks:tasks};
    });
    return {elapsed:round(performance.now()-started),viewport:[innerWidth,innerHeight],cadenceProxy:cadence===null?null:round(cadence),sampleCount:samples.length,samples,events:[...events],long:[...long],loaf:[...loaf],limitations:'Event Timing is quantized; rAF gaps do not prove presented frames. Use DevTools Frames and Perfetto for physical acceptance.'};
  };
  const stop = () => {if(active){active=false;cancelAnimationFrame(frame);document.removeEventListener('click',click,true);document.removeEventListener('visibilitychange',visibility);observers.forEach(({obs,fn})=>{obs.takeRecords().forEach(fn);obs.disconnect()});}return report()};
  document.addEventListener('click',click,true);
  document.addEventListener('visibilitychange',visibility);
  frame=requestAnimationFrame(tick);
  window.__lajurMotionProbe={report,stop};
  console.info('Lajur probe active. Perform interactions, then run copy(JSON.stringify(window.__lajurMotionProbe.stop(), null, 2)).');
})();
