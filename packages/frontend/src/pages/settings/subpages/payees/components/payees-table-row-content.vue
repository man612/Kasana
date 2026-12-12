<script setup lang="ts">
import type { PayeeWithStats } from '@/api/payees';
import BrandLogo from '@/components/common/brand-logo.vue';
import { toEntityLogoDisplayProps } from '@/components/common/logo-selection';
import TagsIndicator from '@/components/common/tags-indicator.vue';
import type { TagModel } from '@bt/shared/types';
import { computed } from 'vue';

import CategoryDisplay from './category-display.vue';

const props = defineProps<{
  payee: PayeeWithStats;
  tags: TagModel[];
  desktopGrid: string;
  formatNetFlow: (value: number) => string;
}>();

// Both layouts consume the same derived readouts. Neither owns the native row.
const logo = computed(() => toEntityLogoDisplayProps(props.payee));
const categoryId = computed(() => props.payee.defaultCategoryId ?? props.payee.stats?.topCategoryId ?? null);
const transactionCount = computed(() => props.payee.stats?.transactionCount ?? 0);
const netFlow = computed(() => props.payee.stats?.netFlowRef ?? 0);
const formattedNetFlow = computed(() => props.formatNetFlow(netFlow.value));
const netFlowClass = computed(() => {
  if (netFlow.value > 0) return 'text-app-income-color';
  if (netFlow.value < 0) return 'text-app-expense-color';
  return '';
});
</script>

<template>
  <!-- Compact (two-line row) -->
  <div class="flex items-center gap-2.5 @3xl/payees-table:hidden">
    <BrandLogo v-bind="logo" :name="payee.name" class="size-7 shrink-0" />
    <div class="flex min-w-0 flex-1 flex-col gap-0.5">
      <div class="flex items-center gap-2">
        <span class="text-foreground truncate text-sm font-medium">
          {{ payee.name }}
        </span>
        <span class="ml-auto flex shrink-0 flex-col items-end leading-tight">
          <span class="text-base font-medium tabular-nums" :class="netFlowClass">
            {{ formattedNetFlow }}
          </span>
          <span class="text-muted-foreground text-xs tabular-nums">
            {{ $t('payees.txCount', { count: transactionCount }) }}
          </span>
        </span>
      </div>
      <div class="flex min-w-0 items-center gap-2">
        <CategoryDisplay :category-id="categoryId" />
        <TagsIndicator :tags="tags" />
      </div>
    </div>
  </div>

  <!-- Wide (grid row) -->
  <div :class="['hidden items-center gap-3 text-sm @3xl/payees-table:grid', desktopGrid]">
    <div class="flex min-w-0 items-center gap-2">
      <BrandLogo v-bind="logo" :name="payee.name" class="size-7 shrink-0" />
      <span class="truncate font-medium">{{ payee.name }}</span>
    </div>
    <span class="text-right tabular-nums">
      {{ transactionCount }}
    </span>
    <span class="text-right tabular-nums" :class="netFlowClass">
      {{ formattedNetFlow }}
    </span>
    <CategoryDisplay :category-id="categoryId" />
    <span class="flex min-w-0 items-center">
      <TagsIndicator :tags="tags" />
      <span v-if="payee.defaultTagIds.length === 0" class="text-muted-foreground text-sm">—</span>
    </span>
  </div>
</template>
