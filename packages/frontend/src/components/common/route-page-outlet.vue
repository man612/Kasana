<script setup lang="ts">
import { ROUTES_NAMES } from '@/routes/constants';
import { Button } from '@/components/lib/ui/button';
import { computed, defineComponent, h, onErrorCaptured, onScopeDispose, ref, watch, type PropType, type VNode } from 'vue';
import { useMediaQuery } from '@vueuse/core';
import { useUserStore } from '@/stores/user';
import { useRoute, useRouter } from 'vue-router';

const route = useRoute();
const router = useRouter();
const failedPath = ref<string>();
const renderFailed = ref(false);
const attempt = ref(0);
const direction = ref('kasana-page');
// One bounded retained root only. All other routes keep their original lifetime.
// A wrapper preserves the existing transition/focus/test surface.
const pageFrame = (name:string) => defineComponent({
  name,
  props:{page:{type:Object as PropType<VNode>,required:true},focusPage:Boolean},
  setup(props){return()=>h('div',{class:['outline-none',props.focusPage&&'bg-background'],'data-testid':'route-page',tabindex:-1},[props.page]);},
});
const OrdinaryFrame=pageFrame('LajurOrdinaryRouteFrame');
const JournalFrame=pageFrame('LajurRetainedJournalFrame');
const mobile=useMediaQuery('(max-width:767px)');
const allowRetain=ref(true);
const cacheInclude=computed(()=>mobile.value&&allowRetain.value?['LajurRetainedJournalFrame']:[]);
const currentFrame=computed(()=>route.name===ROUTES_NAMES.transactions?JournalFrame:OrdinaryFrame);
const userStore=useUserStore();
watch(()=>userStore.user,()=>{allowRetain.value=false;},{flush:'sync'});
// Retaining an open teleported dialog or selection could leak UI authority into another page.
// Prune instead of retaining on those paths. Do not change router guard outcomes.
const stopRetainGuard=router.beforeEach((to,from)=>{
 if(from.name===ROUTES_NAMES.transactions&&to.name!==ROUTES_NAMES.transactions){
  const safe=document.querySelector('[data-ui-next-page="transactions"][data-nx-retainable="true"]');
  const overlay=document.querySelector('[data-lajur-overlay-layer], [data-dismissable-layer][data-state="open"], [aria-modal="true"]');
  allowRetain.value=Boolean(mobile.value&&safe&&!overlay);
 }
 if(to.name===ROUTES_NAMES.transactions&&from.name!==ROUTES_NAMES.transactions)allowRetain.value=true;
});
onScopeDispose(stopRetainGuard);
const detailRoutes = new Set<string>([
  ROUTES_NAMES.account,
  ROUTES_NAMES.accountsVehicleDetails,
  ROUTES_NAMES.loanDetail,
  ROUTES_NAMES.portfolioDetail,
  ROUTES_NAMES.automationCreate,
  ROUTES_NAMES.automationDetails,
]);
const stopDirection = router.afterEach((to, from, failure) => {
  if (failure || to.matched[1]?.path === from.matched[1]?.path) return;
  if (to.meta.focusPage === true || from.meta.focusPage === true) {
    direction.value = 'lajur-focus-page';
    return;
  }
  direction.value = detailRoutes.has(String(to.name))
    ? 'lajur-detail-forward'
    : detailRoutes.has(String(from.name))
      ? 'lajur-detail-back'
      : 'kasana-page';
});
onScopeDispose(stopDirection);
const routeKey = computed(() => {
  const path = route.name === ROUTES_NAMES.automationDetails ? route.path : (route.matched[1]?.path ?? route.path);
  return `${path}:${attempt.value}`;
});

const stopListening = router.onError((_error, to) => {
  failedPath.value = to.fullPath;
});
onScopeDispose(stopListening);
watch(
  () => route.fullPath,
  () => {
    failedPath.value = undefined;
    renderFailed.value = false;
  },
);
onErrorCaptured(() => {
  renderFailed.value = true;
});

const retry = async () => {
  if (renderFailed.value) {
    renderFailed.value = false;
    attempt.value += 1;
  } else if (failedPath.value) {
    const failure = await router.push(failedPath.value).catch(() => true);
    if (!failure) failedPath.value = undefined;
  }
};

const deactivateLeavingPage = (element: Element) => {
  if (!(element instanceof HTMLElement)) return;
  element.inert = true;
  // Snapshot the outgoing editorial grid once rather than making the
  // browser re-evaluate an ancestor :has() selector on every row mutation.
  element.toggleAttribute('data-nx-editorial-leave', !!element.querySelector('.nx-dashboard-grid[data-editorial="true"]'));
};

const clearEditorialLeave = (element: Element) => element.removeAttribute('data-nx-editorial-leave');

const activateEnteringPage = (element: Element) => {
  if (!(element instanceof HTMLElement)) return;
  element.inert = false;
  clearEditorialLeave(element);
  if (direction.value !== 'kasana-page') element.focus({ preventScroll: true });
};

// Vue's CSS leave implementation forces a synchronous reflow even for
// routes with no exit animation. Keep the existing geometry and direction
// contracts, but let WAAPI own the time-based interpolation.
const pageMotions = new Map<Element, () => void>();
const stopPageMotion = (element: Element) => pageMotions.get(element)?.();
const motionEase = 'cubic-bezier(0.22, 0.8, 0.25, 1)';
type MotionPart = { frames: Keyframe[]; duration: number; easing?: string };
const runPageMotion = (element: Element, parts: MotionPart[], done: () => void) => {
  stopPageMotion(element);
  const preference = window.matchMedia('(prefers-reduced-motion: reduce)');
  if (!parts.length || preference.matches || typeof element.animate !== 'function') {
    done();
    return;
  }
  const animations: Animation[] = [];
  try {
    for (const part of parts) {
      animations.push(element.animate(part.frames, { duration: part.duration, easing: part.easing ?? motionEase, fill: 'forwards' }));
    }
  } catch {
    animations.forEach((animation) => animation.cancel());
    done();
    return;
  }
  const dispose = () => {
    pageMotions.delete(element);
    preference.removeEventListener?.('change', onPreference);
    animations.forEach((animation) => animation.cancel());
  };
  const finish = () => {
    if (pageMotions.get(element) !== dispose) return;
    dispose();
    done();
  };
  const onPreference = () => { if (preference.matches) finish(); };
  pageMotions.set(element, dispose);
  preference.addEventListener?.('change', onPreference);
  void Promise.all(animations.map((animation) => animation.finished.catch(() => undefined))).then(finish);
};
const enterPage = (element: Element, done: () => void) => {
  activateEnteringPage(element);
  const current = direction.value;
  if (current === 'lajur-focus-page') return done();
  const detail = current !== 'kasana-page';
  const transform = detail ? `translateX(${current === 'lajur-detail-forward' ? '1rem' : '-1rem'})` : 'translateY(4px)';
  runPageMotion(element, [{
    frames: [{ opacity: detail ? 0.65 : 0.9, transform }, { opacity: 1, transform: detail ? 'translateX(0)' : 'translateY(0)' }],
    duration: 260,
  }], done);
};
const leaveClasses = new WeakMap<Element, string>();
const clearLeavingPage = (element: Element) => {
  stopPageMotion(element);
  const name = leaveClasses.get(element);
  if (name) element.classList.remove(name);
  leaveClasses.delete(element);
  clearEditorialLeave(element);
};
const leavePage = (element: Element, done: () => void) => {
  const current = direction.value;
  const editorial = current === 'kasana-page' && element.hasAttribute('data-nx-editorial-leave');
  if (current === 'kasana-page' && !editorial) return done();
  // These existing classes own absolute positioning and dashboard child
  // stagger. No layout read is needed to start the root animation.
  const name = `${current}-leave-active`;
  leaveClasses.set(element, name);
  element.classList.add(name);
  const parts: MotionPart[] = [{
    frames: [{ opacity: 1 }, { opacity: 0 }],
    duration: editorial ? 210 : 160,
    easing: editorial ? 'ease-in' : motionEase,
  }];
  if (current === 'lajur-detail-forward' || current === 'lajur-detail-back') {
    parts.push({
      frames: [{ transform: 'translateX(0)' }, { transform: `translateX(${current === 'lajur-detail-forward' ? '-1rem' : '1rem'})` }],
      duration: 260,
    });
  }
  runPageMotion(element, parts, done);
};
onScopeDispose(() => {
  for (const dispose of pageMotions.values()) dispose();
});
</script>

<template>
  <section
    v-if="failedPath || renderFailed"
    class="bg-card m-4 grid justify-items-start gap-3 rounded-xl border p-4"
    data-testid="route-page-error"
  >
    <p role="alert">{{ $t('common.errors.pageLoadFailed') }}</p>
    <Button type="button" variant="outline" @click="retry">{{ $t('common.actions.retry') }}</Button>
  </section>
  <div v-if="!renderFailed" class="relative overflow-x-clip">
    <RouterView v-slot="{ Component }">
      <Transition :css="false" @before-leave="deactivateLeavingPage" @after-leave="clearLeavingPage" @leave-cancelled="clearLeavingPage" @enter="enterPage" @enter-cancelled="stopPageMotion" @leave="leavePage">
        <KeepAlive :include="cacheInclude" :max="1">
          <component v-if="Component" :is="currentFrame" :key="routeKey" :page="Component" :focus-page="route.meta.focusPage === true" />
        </KeepAlive>
      </Transition>
    </RouterView>
  </div>
</template>

<style scoped>
.lajur-focus-page-enter-active {
  position: relative;
  z-index: 1;
}

.lajur-focus-page-leave-active {
  position: absolute;
  inset: 0;
  overflow: clip;
  pointer-events: none;
  transition: opacity var(--kasana-motion-fast) var(--kasana-motion-ease);
}

.lajur-focus-page-leave-to {
  opacity: 0;
}

@media (prefers-reduced-motion: reduce) {
  .lajur-focus-page-leave-active {
    transition: none;
  }
}

.lajur-detail-forward-enter-active,
.lajur-detail-back-enter-active {
  position: relative;
}

.lajur-detail-forward-leave-active,
.lajur-detail-back-leave-active {
  position: absolute;
  inset: 0;
  overflow: clip;
  pointer-events: none;
  transition:
    opacity var(--kasana-motion-fast) var(--kasana-motion-ease),
    transform var(--kasana-motion-normal) var(--kasana-motion-ease);
}

.lajur-detail-forward-leave-to {
  opacity: 0;
  transform: translateX(-1rem);
}

.lajur-detail-back-leave-to {
  opacity: 0;
  transform: translateX(1rem);
}

@media (prefers-reduced-motion: reduce) {
  .lajur-detail-forward-leave-active,
  .lajur-detail-back-leave-active {
    transition: none;
  }
}
</style>
