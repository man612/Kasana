<script setup lang="ts">
import FitAmount from '@/components/common/fit-amount.vue';
import { ArrowDownRightIcon, ArrowUpRightIcon } from '@lucide/vue';

interface AnimatedAmount {
  display: number;
  target: number;
}

export interface CashFlowSummary {
  net: { display: number; positive: boolean };
  periodLabel: string;
  comparison: { available: boolean; diff: number } | null;
  proportions: { income: number; expenses: number } | null;
  stats: { income: AnimatedAmount; expenses: AnimatedAmount; savingsRate: number };
}

defineProps<{ summary: CashFlowSummary; formatBaseCurrency: (amount: number) => string }>();
</script>

<template>
  <!-- Header: net flow amount + period -->
  <div class="mb-4">
    <div class="flex items-start justify-between gap-2">
      <div>
        <p
          class="text-2xl font-bold tracking-tight"
          :class="summary.net.positive ? 'text-app-income-color' : 'text-app-expense-color'"
        >
          {{ summary.net.positive ? '+' : '' }}{{ formatBaseCurrency(summary.net.display) }}
        </p>
        <p class="text-muted-foreground mt-0.5 text-xs font-medium tracking-tight uppercase">
          {{ summary.periodLabel }}
        </p>
      </div>

      <!-- Comparison badge -->
      <div v-if="summary.comparison" class="flex flex-col items-end gap-0.5">
        <span
          v-if="!summary.comparison.available"
          class="bg-muted text-muted-foreground inline-flex items-center rounded-full px-2 py-0.5 text-xs font-semibold"
        >
          {{ $t('dashboard.widgets.cashFlow.notAvailable') }}
        </span>
        <span
          v-else
          class="inline-flex items-center gap-0.5 rounded-full px-2 py-0.5 text-xs font-semibold"
          :class="{
            'bg-success-text/15 text-success-text': summary.comparison.diff > 0,
            'bg-destructive-text/15 text-destructive-text': summary.comparison.diff < 0,
            'bg-muted text-muted-foreground': summary.comparison.diff === 0,
          }"
        >
          <ArrowUpRightIcon v-if="summary.comparison.diff > 0" class="size-3" />
          <ArrowDownRightIcon v-else-if="summary.comparison.diff < 0" class="size-3" />
          {{ summary.comparison.diff > 0 ? '+' : '' }}{{ summary.comparison.diff }}%
        </span>
        <span class="text-muted-foreground text-[10px]">
          {{ $t('dashboard.widgets.cashFlow.vsPrevious') }}
        </span>
      </div>
    </div>
  </div>

  <!-- Flow bar visualization -->
  <div>
    <div class="bg-muted flex h-3 w-full overflow-hidden rounded-full">
      <template v-if="summary.proportions">
        <div
          class="bg-app-income-color transition-all duration-500 ease-out"
          :style="{ width: `${summary.proportions.income}%` }"
        />
        <div class="bg-muted w-px shrink-0" />
        <div
          class="bg-app-expense-color transition-all duration-500 ease-out"
          :style="{ width: `${summary.proportions.expenses}%` }"
        />
      </template>
    </div>
  </div>

  <!-- Stats grid -->
  <div class="grid grid-cols-3 gap-3">
    <!-- Income -->
    <div class="rounded-lg border p-3">
      <div class="text-muted-foreground mb-1 text-[11px] font-medium tracking-wider uppercase">
        {{ $t('dashboard.widgets.cashFlow.income') }}
      </div>
      <FitAmount
        :value="summary.stats.income.display"
        :target="summary.stats.income.target"
        class="text-app-income-color text-amount text-sm"
      />
    </div>

    <!-- Expenses -->
    <div class="rounded-lg border p-3">
      <div class="text-muted-foreground mb-1 text-[11px] font-medium tracking-wider uppercase">
        {{ $t('dashboard.widgets.cashFlow.expenses') }}
      </div>
      <FitAmount
        :value="summary.stats.expenses.display"
        :target="summary.stats.expenses.target"
        class="text-app-expense-color text-amount text-sm"
      />
    </div>

    <!-- Savings rate -->
    <div class="rounded-lg border p-3">
      <div class="text-muted-foreground mb-1 text-[11px] font-medium tracking-wider uppercase">
        {{ $t('dashboard.widgets.cashFlow.saved') }}
      </div>
      <div
        class="text-amount text-sm"
        :class="summary.stats.savingsRate >= 0 ? 'text-app-income-color' : 'text-app-expense-color'"
      >
        {{ summary.stats.savingsRate }}%
      </div>
    </div>
  </div>
</template>
