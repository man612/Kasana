<script setup lang="ts">
import { kLink, kProvider } from 'konsta/vue';
import { CalendarClockIcon } from '@lucide/vue';
import { ROUTES_NAMES } from '@/routes/constants';
import { useRoute } from 'vue-router';
import { useSidebarNavRoutes } from './use-nav-routes';
import LajurDockGlyph from './lajur-dock-glyph.vue';
const route = useRoute();
const { isAccountsRoute, isTransactionsRoute, isPlannedRoute } = useSidebarNavRoutes();
const items = [
  { name: ROUTES_NAMES.home, label: 'navigation.dashboard', kind: 0, active: () => route.name === ROUTES_NAMES.home },
  { name: ROUTES_NAMES.accounts, label: 'navigation.accounts', kind: 1, active: () => isAccountsRoute.value },
  { name: ROUTES_NAMES.transactions, label: 'navigation.transactions', kind: 2, active: () => isTransactionsRoute.value },
  { name: ROUTES_NAMES.analytics, label: 'navigation.analytics', kind: 3, active: () => route.matched.some((r) => r.name === ROUTES_NAMES.analytics) },
  { name: ROUTES_NAMES.budget, label: 'navigation.planned.planned', kind: 4, active: () => isPlannedRoute.value },
];
</script>
<template>
  <nav aria-label="Navigasi utama" class="lajur-primary-rail flex shrink-0 flex-col items-center gap-2 py-5">
    <kProvider theme="ios" dark>
      <RouterLink v-for="item in items" :key="item.name" :to="{ name: item.name }" custom v-slot="{ href, navigate }">
        <kLink :link-props="{ href }" :aria-current="item.active() ? 'page' : undefined" :aria-label="$t(item.label)" :title="$t(item.label)" :data-active="item.active() || undefined" class="lajur-rail-link" @click="navigate">
          <LajurDockGlyph v-if="item.kind < 4" :kind="item.kind" />
          <CalendarClockIcon v-else class="size-6" :stroke-width="1.15" />
        </kLink>
      </RouterLink>
    </kProvider>
  </nav>
</template>
