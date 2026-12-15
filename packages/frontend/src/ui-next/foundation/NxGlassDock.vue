<script setup lang="ts">
import {computed,ref,onScopeDispose,nextTick} from 'vue';
import {useRoute,useRouter} from 'vue-router';
import {kProvider,kButton} from 'konsta/vue';
import {PlusIcon} from '@lucide/vue';
import {ROUTES_NAMES} from '@/routes/constants';
import {useSidebarNavRoutes} from '@/components/sidebar/use-nav-routes';
import {isCreateTransactionDialogOpen} from '@/composable/global-state/create-transaction-dialog';
import {useCssVarFromElementSize} from '@/composable/use-css-var-from-element-size';
import {hasOverlayLayer} from '@/components/common/overlay-layer-stack';
import NxDockIcon from './NxDockIcon.vue';
const route=useRoute(),router=useRouter();
const {isAccountsRoute,isTransactionsRoute}=useSidebarNavRoutes();
const items=[{name:ROUTES_NAMES.home,label:'navigation.dashboard'},{name:ROUTES_NAMES.accounts,label:'navigation.accounts'},{name:ROUTES_NAMES.transactions,label:'navigation.transactions'},{name:ROUTES_NAMES.analytics,label:'navigation.analytics'}];
const active=computed(()=>route.name===ROUTES_NAMES.home?0:isAccountsRoute.value?1:isTransactionsRoute.value?2:route.matched.some(r=>r.name===ROUTES_NAMES.analytics)?3:-1);
const pending=ref<number|null>(null);
let request=0;
const addPending=ref(false);
let disposed=false;
async function openAdd(){
 if(addPending.value||isCreateTransactionDialogOpen.value)return;
 addPending.value=true;
 try{await feedbackFrame();if(!disposed)isCreateTransactionDialogOpen.value=true;}finally{addPending.value=false;}
}
const selected=computed(()=>pending.value??active.value);
// Let the pending tab paint before route setup can occupy the main thread.
// A hidden page must not wait for a suspended animation frame.
async function feedbackFrame(){
 await nextTick();
 if(document.visibilityState!=='visible')return;
 await new Promise<void>(resolve=>{let done=false,frame=0;const finish=()=>{if(done)return;done=true;clearTimeout(timer);cancelAnimationFrame(frame);resolve()};const timer=window.setTimeout(finish,48);frame=requestAnimationFrame(()=>{window.setTimeout(finish,0)});});
}
async function navigate(event:MouseEvent,index:number,go:()=>Promise<unknown>){
 if(event.defaultPrevented||event.button!==0||event.metaKey||event.ctrlKey||event.shiftKey||event.altKey)return;
 event.preventDefault();
 const id=++request;pending.value=index;
 try{await feedbackFrame();if(id===request)await go();}catch{}finally{if(id===request)pending.value=null;}
}
let touch:{x:number;y:number}|null=null;
function start(e:TouchEvent){if(e.touches.length===1)touch={x:e.touches[0]!.clientX,y:e.touches[0]!.clientY};}
function end(e:TouchEvent){
 const s=touch;touch=null;if(!s||e.changedTouches.length!==1)return;
 const p=e.changedTouches[0]!,dx=p.clientX-s.x,dy=p.clientY-s.y;
 if(Math.abs(dx)<65||Math.abs(dx)<Math.abs(dy)*1.6||active.value<0)return;
 const i=active.value+(dx<0?1:-1);if(i<0||i>3)return;
 e.preventDefault();pending.value=i;const id=++request;
 void feedbackFrame().then(()=>id===request?router.push({name:items[i]!.name}):undefined).catch(()=>{}).finally(()=>{if(id===request)pending.value=null;});
}
onScopeDispose(()=>{request++;disposed=true;});
const {elementRef:navbarRef}=useCssVarFromElementSize({cssVars:[{cssVarName:'--bottom-navbar-height',sizeSource:'borderBoxSize'}]});
</script>
<template>
 <div ref="navbarRef" class="nx-dock" data-ui-next-dock :data-nx-overlay-covered="hasOverlayLayer || undefined">
  <kProvider theme="ios" dark>
   <nav class="nx-glass-capsule" :aria-label="$t('navigation.dashboard')" @touchstart.passive="start" @touchend="end" @touchcancel="touch=null">
    <RouterLink v-for="(item,index) in items" :key="item.name" :to="{name:item.name}" custom v-slot="{href,navigate:go}">
      <a :href="href" :aria-label="$t(item.label)" :aria-current="active===index?'page':undefined" :data-selected="selected===index" @click="navigate($event,index,go)" class="nx-dock-tab">
        <NxDockIcon :kind="index" :active="selected===index"/>
        <span class="nx-dock-label"><span>{{ $t(item.label) }}</span></span>
      </a>
    </RouterLink>
   </nav>
   <kButton component="button" type="button" inline class="nx-glass-add" :aria-label="$t('header.newTransaction')"  :data-opening="addPending || undefined" @click="openAdd"><PlusIcon :size="26" :stroke-width="1.5" aria-hidden="true"/></kButton>
  </kProvider>
 </div>
</template>
<style scoped>
.nx-dock{display:flex;align-items:center;gap:8px;width:100%;padding:6px 12px max(8px,env(safe-area-inset-bottom));pointer-events:none;position:relative;isolation:isolate;touch-action:pan-y;}
.nx-glass-capsule,.nx-glass-add{pointer-events:auto;background:color-mix(in srgb,var(--card) 78%,transparent);border:1px solid color-mix(in srgb,var(--foreground) 16%,transparent);box-shadow:inset 0 1px 1px #ffffff26,inset 0 -1px 1px #00000018,0 4px 16px #00000024;}
@supports (backdrop-filter:blur(20px)){.nx-glass-capsule,.nx-glass-add{background:linear-gradient(145deg,#ffffff16,transparent 37%,#ffffff07),color-mix(in srgb,var(--card) 48%,transparent);backdrop-filter:blur(12px) saturate(1.35);-webkit-backdrop-filter:blur(12px) saturate(1.35);}}
.nx-glass-capsule{display:flex;align-items:center;flex:1 1 auto;min-width:0;padding:5px;gap:1px;height:57px;border-radius:999px;}
.nx-dock-tab{display:flex;align-items:center;justify-content:center;flex:1 1 0;min-width:44px;height:47px;gap:0;padding:0 4px;color:var(--foreground);border-radius:999px;transition:flex-grow var(--kasana-motion-normal) var(--kasana-motion-ease),background-color var(--kasana-motion-normal) var(--kasana-motion-ease),color var(--kasana-motion-fast),transform var(--kasana-motion-fast) var(--kasana-motion-ease);text-decoration:none;touch-action:manipulation;}
.nx-dock-tab[data-selected=true]{flex:2.25 1 0;background:var(--lajur-action);color:var(--lajur-action-text);}
.nx-dock-tab:active{transform:scale(.96);transition-duration:var(--kasana-motion-normal),var(--kasana-motion-normal),var(--kasana-motion-fast),var(--kasana-motion-press);}
.nx-dock-tab:focus-visible,.nx-glass-add:focus-visible{outline:2px solid var(--ring);outline-offset:2px;}
.nx-dock-label{display:grid;grid-template-columns:0fr;opacity:0;transition:grid-template-columns var(--kasana-motion-normal) var(--kasana-motion-ease),margin-left var(--kasana-motion-normal) var(--kasana-motion-ease),opacity var(--kasana-motion-fast) var(--kasana-motion-ease),transform var(--kasana-motion-normal) var(--kasana-motion-ease);transform:translateX(-3px);margin-left:0;min-width:0;font-size:11px;font-weight:600;white-space:nowrap;}
.nx-dock-label>span{overflow:hidden;min-width:0;}
.nx-dock-tab[data-selected=true] .nx-dock-label{grid-template-columns:1fr;opacity:1;transform:none;margin-left:4px;}
.nx-glass-add{display:grid;place-items:center;flex:0 0 57px;width:57px;height:57px;border-radius:50%;color:var(--foreground);padding:0;transition:transform var(--kasana-motion-normal) var(--kasana-motion-ease);}
.nx-glass-add:active,.nx-glass-add[data-opening=true]{transform:scale(.95) rotate(5deg);transition-duration:var(--kasana-motion-press);}
@media(max-width:359px){.nx-dock{gap:5px;padding-inline:8px;}.nx-glass-add{flex-basis:48px;width:48px;height:48px;}.nx-dock-tab{min-width:44px;padding:0 2px;}.nx-dock-label{font-size:10px;}.nx-dock-tab[data-selected=true] .nx-dock-label{margin-left:2px;}}
@media(prefers-reduced-transparency:reduce){.nx-glass-capsule,.nx-glass-add{background:var(--card);backdrop-filter:none;}}
@media(prefers-reduced-motion:reduce){.nx-dock-tab,.nx-dock-label,.nx-glass-add{transition:none;}}
</style>
