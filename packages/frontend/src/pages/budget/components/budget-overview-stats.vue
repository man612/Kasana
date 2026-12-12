<script setup lang="ts">
import { cn } from '@/lib/utils';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import { amountToneClass, type headerStats } from '../helpers';

const props = defineProps<{
  overviewStats: ReturnType<typeof headerStats>;
  placement: 'strip' | 'drawer';
  hasPool?: boolean;
  formatBaseCurrency: (amount: number) => string;
}>();

const { t } = useI18n();
const isStrip = computed(() => props.placement === 'strip');
const isPooledStrip = computed(() => isStrip.value && props.hasPool);
const overspentLabel = computed(() =>
  t('budgetPlans.tiles.overspentLines', { count: props.overviewStats.overspentLineCount }),
);
</script>

<template>
  <dl
    :key="placement"
    :class="
      isStrip
        ? cn(
            'min-w-0',
            isPooledStrip
              ? 'border-border grid max-w-130 grid-cols-2 gap-x-7 gap-y-1 border-x px-5'
              : 'divide-border flex flex-1 divide-x',
          )
        : 'grid grid-cols-2 gap-3'
    "
  >
    <div
      v-for="stat in overviewStats.stats"
      :key="stat.key"
      :class="
        isStrip
          ? cn('min-w-0', isPooledStrip ? 'flex items-baseline justify-between gap-3' : 'flex-1 px-4 first:pl-0')
          : 'border-border bg-muted/40 rounded-lg border px-3 py-2'
      "
    >
      <dt
        :class="
          cn('text-muted-foreground text-[11px] font-medium tracking-wide uppercase', isStrip && 'flex min-w-0 gap-1')
        "
      >
        <template v-if="isStrip">
          <span class="truncate">{{ $t(stat.labelKey) }}</span>
          <span v-if="stat.key === 'overspent'" class="shrink-0">· {{ overspentLabel }}</span>
        </template>
        <template v-else>{{ $t(stat.labelKey) }}</template>
      </dt>
      <dd
        :class="
          cn(
            'font-bold tabular-nums',
            isPooledStrip ? 'text-sm' : 'text-lg',
            stat.toned && amountToneClass({ amount: stat.amount }),
          )
        "
      >
        {{ formatBaseCurrency(stat.amount) }}
      </dd>
      <dd v-if="!isStrip && stat.key === 'overspent'" class="text-muted-foreground text-[11px]">
        {{ overspentLabel }}
      </dd>
    </div>
  </dl>
</template>
