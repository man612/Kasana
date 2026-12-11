<script setup lang="ts">
import { cn } from '@/lib/utils';

import { amountToneClass, type headerStats } from '../helpers';

defineProps<{
  overviewStats: ReturnType<typeof headerStats>;
  placement: 'strip' | 'drawer';
  hasPool?: boolean;
  formatBaseCurrency: (amount: number) => string;
}>();
</script>

<template>
  <dl
    v-if="placement === 'strip'"
    :class="
      cn(
        'min-w-0',
        hasPool
          ? 'border-border grid max-w-130 grid-cols-2 gap-x-7 gap-y-1 border-x px-5'
          : 'divide-border flex flex-1 divide-x',
      )
    "
  >
    <div
      v-for="stat in overviewStats.stats"
      :key="stat.key"
      :class="cn('min-w-0', hasPool ? 'flex items-baseline justify-between gap-3' : 'flex-1 px-4 first:pl-0')"
    >
      <dt class="text-muted-foreground flex min-w-0 gap-1 text-[11px] font-medium tracking-wide uppercase">
        <span class="truncate">{{ $t(stat.labelKey) }}</span>
        <span v-if="stat.key === 'overspent'" class="shrink-0">
          ·
          {{
            $t('budgetPlans.tiles.overspentLines', {
              count: overviewStats.overspentLineCount,
            })
          }}
        </span>
      </dt>
      <dd
        :class="
          cn(
            'font-bold tabular-nums',
            hasPool ? 'text-sm' : 'text-lg',
            stat.toned && amountToneClass({ amount: stat.amount }),
          )
        "
      >
        {{ formatBaseCurrency(stat.amount) }}
      </dd>
    </div>
  </dl>
  <dl v-else class="grid grid-cols-2 gap-3">
    <div
      v-for="stat in overviewStats.stats"
      :key="stat.key"
      class="border-border bg-muted/40 rounded-lg border px-3 py-2"
    >
      <dt class="text-muted-foreground text-[11px] font-medium tracking-wide uppercase">
        {{ $t(stat.labelKey) }}
      </dt>
      <dd :class="cn('text-lg font-bold tabular-nums', stat.toned && amountToneClass({ amount: stat.amount }))">
        {{ formatBaseCurrency(stat.amount) }}
      </dd>
      <dd v-if="stat.key === 'overspent'" class="text-muted-foreground text-[11px]">
        {{
          $t('budgetPlans.tiles.overspentLines', {
            count: overviewStats.overspentLineCount,
          })
        }}
      </dd>
    </div>
  </dl>
</template>
