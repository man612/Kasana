<script setup lang="ts">
import FitAmount from '@/components/common/fit-amount.vue';

defineProps<{
  animatedBalance: number;
  balanceTarget: number;
  periodLabel: string;
  balancesDiffAbsolute: number | null;
  balancesDiff: number | null;
  comparisonTone: number;
}>();
</script>

<template>
  <div class="min-w-0">
    <FitAmount
      :value="animatedBalance"
      :target="balanceTarget"
      class="text-xl leading-tight font-bold tracking-tight tabular-nums sm:text-3xl"
    />
    <p class="text-muted-foreground mt-1 text-xs" data-testid="balance-trend-as-of">{{ periodLabel }}</p>
  </div>

  <!-- Right: Comparison -->
  <div class="flex min-w-0 flex-col items-start gap-1 sm:items-end">
    <div v-if="balancesDiffAbsolute !== null" class="flex max-w-full items-center gap-1.5">
      <FitAmount
        :value="balancesDiffAbsolute"
        signed
        class="max-w-full text-sm font-semibold tracking-tight sm:flex-1 sm:text-right"
        :class="{
          'text-app-expense-color': comparisonTone < 0,
          'text-success-text': comparisonTone > 0,
          'text-muted-foreground': comparisonTone === 0,
        }"
      />

      <span
        v-if="balancesDiff !== null"
        class="inline-flex shrink-0 items-center rounded-full px-2 py-0.5 text-xs font-semibold"
        :class="{
          'bg-app-expense-color/15 text-app-expense-color': comparisonTone < 0,
          'bg-success-text/15 text-success-text': comparisonTone > 0,
          'bg-muted text-muted-foreground': comparisonTone === 0,
        }"
      >
        {{ balancesDiff === null ? '—' : `${balancesDiff > 0 ? '+' : ''}${balancesDiff}%` }}
      </span>
    </div>
    <div v-if="balancesDiffAbsolute !== null" class="text-muted-foreground text-xs">
      {{ $t('dashboard.widgets.balanceTrend.vsPreviousPeriod') }}
    </div>
  </div>
</template>
