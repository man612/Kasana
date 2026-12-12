<template>
  <div class="col-start-3 row-start-1 min-w-0 self-center">
    <div
      :class="[
        'text-amount truncate text-right tabular-nums',
        compact && 'text-sm',
        tone && (tone === 'income' ? 'text-app-income-color' : 'text-app-expense-color'),
      ]"
      :title="amount"
    >
      {{ amount }}
    </div>
    <time
      v-if="timeLabel || dateLabel"
      :datetime="dateTime"
      class="text-muted-foreground block text-right text-xs tabular-nums"
      :class="compact && 'flex flex-wrap items-baseline justify-end gap-x-1'"
    >
      <span v-if="dateLabel" class="block">{{ dateLabel }}</span>
      <Transition v-if="compact" name="lajur-info-reveal">
        <span v-if="timeLabel" class="whitespace-nowrap">{{ timeLabel }}</span>
      </Transition>
      <Transition v-else name="lajur-flow-row">
        <span v-if="timeLabel" class="lajur-flow-row">
          <span>{{ timeLabel }}</span>
        </span>
      </Transition>
    </time>
  </div>
</template>

<script setup lang="ts">
defineProps<{
  amount: string;
  dateLabel: string;
  timeLabel: string;
  dateTime?: string;
  compact: boolean;
  tone: 'income' | 'expense' | null;
}>();
</script>
