<script setup lang="ts">
import LajurDockGlyph from './lajur-dock-glyph.vue';
import LayoutCollapse from '@/components/common/layout-collapse.vue';
import { Button, buttonVariants } from '@/components/lib/ui/button';
import { cn } from '@/lib/utils';
import { loadChunksForRoute } from '@/i18n';
import { ROUTES_NAMES } from '@/routes/constants';
import { useEventListener, usePreferredReducedMotion, createReusableTemplate } from '@vueuse/core';
import {
  CalendarClockIcon,
  ChartColumnIcon,
  ChevronRightIcon,
  CreditCardIcon,
  LayersIcon,
  LayoutDashboardIcon,
} from '@lucide/vue';
import { computed, nextTick, onScopeDispose, ref, watch, type Component } from 'vue';
import { loadRouteLocation, useRoute, useRouter } from 'vue-router';
import { kProvider, kTabbar, kTabbarLink, kToolbarPane } from 'konsta/vue';

import { SIDEBAR_NAV_CHILDREN, useAccountsNavChildren, type SidebarNavChild } from './nav-items';
import { useSidebarNavCollapse } from './use-nav-collapse';
import { useSidebarNavRoutes } from './use-nav-routes';

const props = defineProps<{ bottomNav?: boolean; contextOnly?: boolean }>();
const route = useRoute();
const router = useRouter();
const warmed = new Set<string>();
const warmRoute = ({ name }: { name: string }) => {
  if (name === route.name || warmed.has(name) || !navigator.onLine) return;
  const connection = (navigator as Navigator & { connection?: { saveData?: boolean; effectiveType?: string } })
    .connection;
  if (connection?.saveData || connection?.effectiveType?.endsWith('2g')) return;
  warmed.add(name);
  const target = router.resolve({ name });
  void Promise.all([loadRouteLocation(target), loadChunksForRoute({ route: target })]).catch(() => warmed.delete(name));
};
const nav = ref<HTMLElement | null>(null);
const pendingHref = ref('');
const reducedMotion = usePreferredReducedMotion();
const [DefineRouteLink, RouteLink] = createReusableTemplate<{
  name: string;
  label: string;
  icon: Component;
  active: boolean;
  nested?: boolean;
}>();
const { isAccountsOpen, isTransactionsOpen, isPlannedOpen } = useSidebarNavCollapse();
const { isAccountsRoute, isTransactionsRoute, isPlannedRoute, isChildActive } = useSidebarNavRoutes();
const accountChildren = useAccountsNavChildren();

const normalClasses =
  'relative h-auto min-h-10 w-full min-w-0 justify-start px-3 text-left whitespace-normal active:bg-accent';
const iconClasses = 'size-4 shrink-0 motion-safe:transition-[color,transform] motion-safe:duration-200';

const primary = [
  {
    name: ROUTES_NAMES.home,
    label: 'navigation.dashboard',
    icon: LayoutDashboardIcon,
    active: computed(() => route.name === ROUTES_NAMES.home),
  },
  { name: ROUTES_NAMES.accounts, label: 'navigation.accounts', icon: LayersIcon, active: isAccountsRoute },
  {
    name: ROUTES_NAMES.transactions,
    label: 'navigation.transactions',
    icon: CreditCardIcon,
    active: isTransactionsRoute,
  },
  {
    name: ROUTES_NAMES.analytics,
    label: 'navigation.analytics',
    icon: ChartColumnIcon,
    active: computed(() => route.matched.some((item) => item.name === ROUTES_NAMES.analytics)),
  },
];
const groups = [
  { ...primary[1]!, open: isAccountsOpen, children: accountChildren },
  { ...primary[2]!, open: isTransactionsOpen, children: computed(() => SIDEBAR_NAV_CHILDREN.transactions) },
  {
    name: 'planned',
    label: 'navigation.planned.planned',
    icon: CalendarClockIcon,
    active: isPlannedRoute,
    open: isPlannedOpen,
    children: computed(() => SIDEBAR_NAV_CHILDREN.planned),
  },
];

const activeChild = (children: SidebarNavChild[]) =>
  children.find((child) => child.routeName === route.name) ??
  children.find((child) =>
    isChildActive({ child, isActive: route.matched.some((item) => item.name === child.routeName) }),
  );
watch(
  () => route.meta.navSection,
  () => {
    if (!props.bottomNav) {
      const group = groups.find(({ active }) => active.value);
      if (group) group.open.value = true;
    }
  },
  { immediate: true },
);

let navigationFrame = 0;
let navigationTimer: ReturnType<typeof setTimeout>;
let navigationRequest = 0;
const cancelPending = () => {
  cancelAnimationFrame(navigationFrame);
  clearTimeout(navigationTimer);
  navigationRequest++;
  pendingHref.value = '';
};
const onActivate = (event: MouseEvent, href: string, navigate: () => Promise<unknown>) => {
  if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.altKey || event.ctrlKey || event.shiftKey)
    return;
  event.preventDefault();
  cancelPending();
  pendingHref.value = href;
  const request = navigationRequest;

  // Paint feedback before the route resolves and mounts its page. Keep only the latest tap.
  navigationFrame = requestAnimationFrame(() => {
    navigationTimer = setTimeout(() => {
      void navigate()
        .finally(() => {
          if (request === navigationRequest) pendingHref.value = '';
        })
        .catch(() => undefined);
    }, 0);
  });
};

let move: Animation | undefined;
const getActiveSurface = () => nav.value?.querySelector<HTMLElement>('[data-nav-current] > [data-nav-highlight]');
watch(
  () => route.fullPath,
  async () => {
    if (props.bottomNav || reducedMotion.value === 'reduce') return;
    const previous = getActiveSurface();
    const before = previous?.getBoundingClientRect();
    await nextTick();
    const current = getActiveSurface();
    if (!before || !current || current === previous || !current.animate) return;
    move?.cancel();
    const after = current.getBoundingClientRect();
    const dx = before.left - after.left;
    const dy = before.top - after.top;
    const nearby = Math.abs(dy) <= 120;
    move = current.animate(
      nearby
        ? [
            { transform: `translate3d(${dx}px,${dy}px,0)`, opacity: 0.8 },
            { transform: 'none', opacity: 1 },
          ]
        : [{ opacity: 0 }, { opacity: 1 }],
      { duration: nearby ? 220 : 150, easing: 'cubic-bezier(0.22, 1, 0.36, 1)' },
    );
  },
);
useEventListener(window, 'popstate', cancelPending);
onScopeDispose(() => {
  cancelPending();
  move?.cancel();
});
</script>

<template>
  <DefineRouteLink v-slot="{ name, label, icon, active, nested }">
    <RouterLink v-slot="{ href, navigate }" :to="{ name }" custom>
      <a
        :href="href"
        :aria-current="active ? 'page' : undefined"
        :data-nav-current="active || undefined"
        :data-nav-pending="pendingHref === href || undefined"
        :class="
          cn(
            buttonVariants({ variant: 'ghost', size: nested ? 'sm' : 'default' }),
            normalClasses,
            active && 'text-foreground',
            'data-[nav-pending]:bg-accent',
          )
        "
        @pointerenter="$event.pointerType === 'mouse' && warmRoute({ name })"
        @pointerdown="$event.isPrimary && warmRoute({ name })"
        @focus="warmRoute({ name })"
        @click="onActivate($event, href, navigate)"
      >
        <span
          v-if="active"
          data-nav-highlight
          aria-hidden="true"
          class="bg-primary/10 pointer-events-none absolute inset-0 rounded-[inherit]"
        />
        <component
          :is="icon"
          :class="
            cn(
              'relative',
              iconClasses,
              active && 'text-primary-text',
            )
          "
          aria-hidden="true"
        />
        <span class="relative min-w-0 wrap-anywhere">{{ $t(label) }}</span>
      </a>
    </RouterLink>
  </DefineRouteLink>

  <kProvider v-if="bottomNav" theme="ios" dark>
    <div class="k-ios lajur-library-nav">
      <kTabbar icons labels class="w-full" :colors="{ bgIos: 'bg-transparent' }">
        <kToolbarPane class="lajur-library-dock w-full">
          <RouterLink
            v-for="(item, index) in primary"
            :key="item.name"
            v-slot="{ href, navigate }"
            :to="{ name: item.name }"
            custom
          >
            <kTabbarLink
              :active="item.active.value"
              :label="item.active.value ? $t(item.label) : undefined"
              :aria-label="$t(item.label)"
              :link-props="{ href, 'aria-current': item.active.value ? 'page' : undefined }"
              :data-nav-current="item.active.value || undefined"
              :data-nav-pending="pendingHref === href || undefined"
              :colors="{ textIos: 'text-muted-foreground', textActiveIos: 'text-primary-text' }"
              class="lajur-dock-link focus-visible:outline-2 focus-visible:outline-ring"
              @pointerenter="$event.pointerType === 'mouse' && warmRoute({ name: item.name })"
              @pointerdown="$event.isPrimary && warmRoute({ name: item.name })"
              @focus="warmRoute({ name: item.name })"
              @click="onActivate($event, href, navigate)"
            >
              <template #icon>
                <LajurDockGlyph :kind="index" />
              </template>
            </kTabbarLink>
          </RouterLink>
        </kToolbarPane>
      </kTabbar>
    </div>
  </kProvider>
  <div v-else ref="nav" class="grid gap-0.5">
      <RouteLink v-if="!contextOnly" v-bind="primary[0]!" :active="primary[0]!.active.value" />
      <template v-for="group in groups.filter((entry) => !contextOnly || entry.active.value)" :key="group.name">
        <RouteLink
          v-if="group.name === ROUTES_NAMES.accounts && group.children.value.length === 1"
          v-bind="group"
          :active="group.active.value"
        />
        <div v-else>
          <Button
            type="button"
            variant="ghost"
            :class="normalClasses"
            :aria-expanded="group.open.value"
            :data-nav-current="
              (group.active.value && (!group.open.value || !activeChild(group.children.value))) || undefined
            "
            @click="group.open.value = !group.open.value"
          >
            <span
              v-if="group.active.value && (!group.open.value || !activeChild(group.children.value))"
              data-nav-highlight
              aria-hidden="true"
              class="bg-primary/10 pointer-events-none absolute inset-0 rounded-[inherit]"
            />
            <component
              :is="group.icon"
              :class="cn('relative', iconClasses, group.active.value && 'text-primary-text')"
              aria-hidden="true"
            />
            <span class="relative min-w-0 flex-1 wrap-anywhere">{{ $t(group.label) }}</span>
            <ChevronRightIcon
              :class="cn(iconClasses, 'relative', group.open.value && 'rotate-90')"
              aria-hidden="true"
            />
          </Button>
          <LayoutCollapse :open="group.open.value">
            <div class="border-border/40 mt-1 ml-2 grid gap-0.5 border-l pl-2">
              <RouteLink
                v-for="item in group.children.value"
                :key="item.routeName"
                :name="item.routeName"
                :label="item.labelKey"
                :icon="item.icon"
                :active="group.open.value && activeChild(group.children.value) === item"
                nested
              />
            </div>
          </LayoutCollapse>
        </div>
      </template>
      <RouteLink v-if="!contextOnly" v-bind="primary[3]!" :active="primary[3]!.active.value" />
  </div>
</template>
