<script setup lang="ts">
import OptimizationPageHeader from '../components/optimization-page-header.vue';
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/lib/ui/tabs';
import { cn } from '@/lib/utils';
import { computed, reactive, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { useOptimizationTabLayout } from '../use-optimization-tab-layout';
import HistoryTab from './components/history-tab.vue';
import StuckPendingTab from './components/stuck-pending-tab.vue';
import TransactionsTab from './components/transactions-tab.vue';
import { useStuckPending } from './use-reconciliation';

const TAB = { transactions: 'transactions', stuckPending: 'stuck-pending', history: 'history' } as const;
type Tab = (typeof TAB)[keyof typeof TAB];
const TAB_VALUES = Object.values(TAB) as string[];

const route = useRoute();
const router = useRouter();

const activeTab = computed<Tab>(() =>
  TAB_VALUES.includes(String(route.query.tab)) ? (route.query.tab as Tab) : TAB.transactions,
);

// Keep selection after the first visit without fetching every tab on entry.
const visited = reactive(new Set<Tab>());
watch(activeTab, (tab) => visited.add(tab), { immediate: true });

const onTabChange = (value: string | number) => {
  router.replace({ query: { ...route.query, tab: String(value) } });
};

const { data: stuckPending } = useStuckPending();
const stuckPendingCount = computed(() => stuckPending.value?.length ?? 0);

const { pageRef, isMobileMode, tabContentClass } = useOptimizationTabLayout({ activeTab });
</script>

<template>
  <div
    ref="pageRef"
    class="flex h-[calc(100dvh-var(--header-height))] min-h-0 flex-col gap-3 overflow-hidden p-4 max-md:h-[calc(100dvh-var(--header-height)-var(--bottom-navbar-height))] md:p-6"
  >
    <OptimizationPageHeader :title="$t('optimizations.reconciliation.title')" feature="reconciliation" />

    <Tabs
      :model-value="activeTab"
      :unmount-on-hide="false"
      class="flex min-h-0 flex-1 flex-col"
      @update:model-value="onTabChange"
    >
      <TabsList variant="underline" :class="cn('shrink-0', activeTab !== TAB.transactions && 'max-w-5xl')">
        <TabsTrigger :value="TAB.transactions">{{ $t('optimizations.reconciliation.tabs.transactions') }}</TabsTrigger>
        <TabsTrigger :value="TAB.stuckPending">
          {{ $t('optimizations.reconciliation.tabs.stuckPending') }}
          <span
            v-if="stuckPendingCount > 0"
            class="bg-warning-text/15 text-warning-text rounded-full px-1.5 py-0.5 text-xs font-semibold tabular-nums"
          >
            {{ stuckPendingCount }}
          </span>
        </TabsTrigger>
        <TabsTrigger :value="TAB.history">{{ $t('optimizations.reconciliation.tabs.history') }}</TabsTrigger>
      </TabsList>

      <TabsContent :value="TAB.transactions" :class="tabContentClass({ tab: TAB.transactions })">
        <TransactionsTab v-if="visited.has(TAB.transactions)" :is-mobile-mode="isMobileMode" />
      </TabsContent>

      <TabsContent :value="TAB.stuckPending" :class="tabContentClass({ tab: TAB.stuckPending })">
        <StuckPendingTab v-if="visited.has(TAB.stuckPending)" :is-mobile-mode="isMobileMode" />
      </TabsContent>

      <TabsContent :value="TAB.history" :class="tabContentClass({ tab: TAB.history })">
        <HistoryTab v-if="visited.has(TAB.history)" />
      </TabsContent>
    </Tabs>
  </div>
</template>
