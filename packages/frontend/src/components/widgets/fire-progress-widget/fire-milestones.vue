<script setup lang="ts">
import { cn } from '@/lib/utils';

import type { FireMilestoneNode } from './use-fire-progress-presentation';

defineProps<{
  variant: 'timeline' | 'stepper';
  pct: number;
  milestoneNodes: readonly FireMilestoneNode[];
  balanceOfTarget: string;
  milestonesSummary: string;
  segmentFill: (position: { index: number }) => number;
}>();

const dotClass = ({ done, isFire }: { done: boolean; isFire?: boolean }) =>
  cn(
    'border-muted-foreground/40 size-2.5 shrink-0 rounded-full border-2',
    isFire && 'border-primary-text',
    done && 'bg-success-text border-success-text',
  );
</script>

<template>
  <div v-if="variant === 'timeline'" class="text-muted-foreground relative h-13 text-[11px] leading-tight tabular-nums">
    <span class="border-border absolute inset-x-1.25 top-1 border-t-2 border-dashed" aria-hidden="true" />
    <span
      class="bg-primary-text absolute top-1 left-1.25 h-0.5 rounded-full"
      :style="{ width: `calc((100% - 0.625rem) * ${pct / 100})` }"
      aria-hidden="true"
    />
    <ol class="absolute inset-0" :aria-label="milestonesSummary">
      <li class="absolute top-0 left-0 flex flex-col items-start gap-1.5">
        <span class="bg-primary-text border-primary-text size-2.5 rounded-full border-2" />
        <b class="text-foreground text-xs">{{ $t('widgets.fireProgress.chart.today') }}</b>
        <span>{{ pct }}%</span>
      </li>
      <li
        v-for="(m, i) in milestoneNodes"
        :key="m.pct"
        :class="
          cn(
            'absolute top-0 flex flex-col gap-1.5 text-center whitespace-nowrap',
            i === milestoneNodes.length - 1
              ? '-translate-x-full items-end text-right'
              : '-translate-x-1/2 items-center',
          )
        "
        :style="{ left: `${((i + 1) / milestoneNodes.length) * 100}%` }"
      >
        <span :class="dotClass({ done: m.reached, isFire: m.pct === 100 })" />
        <b class="text-foreground text-xs">{{ m.label }}</b>
        <span>{{ m.month }}</span>
      </li>
    </ol>
  </div>

  <ol v-else class="text-xs tabular-nums" :aria-label="milestonesSummary">
    <li class="relative grid grid-cols-[auto_minmax(0,1fr)] gap-x-3 pb-2.5">
      <span class="border-border absolute top-3.5 bottom-0 left-1 border-l-2 border-dashed" aria-hidden="true" />
      <span
        class="bg-primary-text absolute top-3.5 left-0.75 w-0.5 rounded-full"
        :style="{ height: `calc((100% - 0.875rem) * ${segmentFill({ index: 0 })})` }"
        aria-hidden="true"
      />
      <span class="bg-primary-text border-primary-text mt-0.75 size-2.5 rounded-full border-2" />
      <span>
        <b class="block">{{ $t('widgets.fireProgress.chart.today') }}</b>
        <span class="text-muted-foreground">{{ pct }}% · {{ balanceOfTarget }}</span>
      </span>
    </li>
    <li
      v-for="(m, i) in milestoneNodes"
      :key="m.pct"
      class="relative grid grid-cols-[auto_minmax(0,1fr)] gap-x-3 pb-2.5 last:pb-0"
    >
      <template v-if="i < milestoneNodes.length - 1">
        <span class="border-border absolute top-3.5 bottom-0 left-1 border-l-2 border-dashed" aria-hidden="true" />
        <span
          class="bg-primary-text absolute top-3.5 left-0.75 w-0.5 rounded-full"
          :style="{ height: `calc((100% - 0.875rem) * ${segmentFill({ index: i + 1 })})` }"
          aria-hidden="true"
        />
      </template>
      <span :class="cn(dotClass({ done: m.reached, isFire: m.pct === 100 }), 'mt-0.75')" />
      <span>
        <b class="block">{{ m.eta ?? m.label }}</b>
        <span class="text-muted-foreground">{{ m.month }}</span>
      </span>
    </li>
  </ol>
</template>
