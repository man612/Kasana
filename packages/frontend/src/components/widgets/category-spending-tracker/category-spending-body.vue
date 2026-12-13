<script setup lang="ts">
import CategoryCircle from '@/components/common/category-circle.vue';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { useFormatCurrency } from '@/composable/formatters';
import { cn } from '@/lib/utils';
import { PlusIcon } from '@lucide/vue';

import ErrorState from '../components/error-state.vue';
import CategoryTrendSparkline from './category-trend-sparkline.vue';

defineProps<{
  rows: { id: string; name: string; netAmount: number }[];
  trendByCategory: Record<string, number[]>;
  showTrend: boolean;
  isTrendFetching: boolean;
  isInitialLoading: boolean;
  errorMessage: string | null;
  visibleSlots: number;
  addSlots: number;
}>();

const emit = defineEmits<{
  activate: [categoryId: string];
  add: [];
  retry: [];
}>();

const { formatBaseCurrency } = useFormatCurrency();

const getAmountClass = ({ netAmount }: { netAmount: number }) => {
  if (netAmount > 0) return 'text-app-income-color';
  if (netAmount < 0) return 'text-app-expense-color';
  return 'text-muted-foreground';
};

const formatAmount = ({ netAmount }: { netAmount: number }) => {
  if (netAmount > 0) return formatBaseCurrency(netAmount);
  if (netAmount < 0) return `-${formatBaseCurrency(Math.abs(netAmount))}`;
  return formatBaseCurrency(0);
};
</script>

<template>
  <ErrorState v-if="errorMessage !== null" :message="errorMessage" @retry="emit('retry')" />

  <template v-else-if="isInitialLoading">
    <div class="-mx-2 flex flex-col gap-2">
      <div v-for="n in visibleSlots" :key="n" class="flex h-9 items-center gap-2 rounded-md px-3">
        <div class="bg-muted size-5 animate-pulse rounded-full" />
        <div class="bg-muted h-4 flex-1 animate-pulse rounded" :style="{ maxWidth: `${40 + ((n * 4) % 10)}%` }" />
        <div class="bg-muted ml-auto h-4 w-14 animate-pulse rounded" />
      </div>
    </div>
  </template>

  <template v-else>
    <ScrollArea class="-mx-2 min-h-0 flex-1">
      <div class="@container/cst flex flex-col gap-2">
        <slot v-if="$slots.customize" name="customize" />

        <!-- Normal mode: static rows -->
        <template v-else>
          <button
            v-for="item in rows"
            :key="item.id"
            class="hover:bg-muted/50 flex h-9 w-full items-center gap-2 rounded-md px-3 py-0.5 text-left transition-colors"
            @click="emit('activate', item.id)"
          >
            <CategoryCircle :category-id="item.id" />

            <span class="min-w-0 flex-1 truncate text-sm">{{ item.name }}</span>

            <CategoryTrendSparkline
              v-if="showTrend && trendByCategory[item.id]"
              :class="cn('hidden @xs/cst:block', getAmountClass({ netAmount: item.netAmount }))"
              :values="trendByCategory[item.id]!"
              :net-amount="item.netAmount"
            />
            <div
              v-else-if="showTrend && isTrendFetching"
              class="bg-muted hidden h-5 w-16 shrink-0 animate-pulse rounded @xs/cst:block"
            />

            <span class="text-amount shrink-0 text-sm" :class="getAmountClass({ netAmount: item.netAmount })">
              {{ formatAmount({ netAmount: item.netAmount }) }}
            </span>
          </button>
        </template>

        <!-- Ghost rows -->
        <button
          v-for="n in addSlots"
          :key="`ghost-${n}`"
          data-testid="cst-add-slot"
          class="border-muted-foreground/30 hover:bg-muted/50 text-muted-foreground mx-1 flex h-9 items-center gap-2 rounded-md border border-dashed px-2 py-0.5 transition-colors"
          @click="emit('add')"
        >
          <PlusIcon class="size-3.5" />
          <span class="text-sm">{{ $t('dashboard.widgets.categoryTracker.addCategory') }}</span>
        </button>
      </div>
    </ScrollArea>
  </template>
</template>
