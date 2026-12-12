<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { computed } from 'vue';

import { type ChartPoint, sampleBalanceTrendRows } from './balance-trend-series';

const props = defineProps<{
  points: ChartPoint[];
  inspectedDate: number | null;
  formatDate: (date: number, pattern: string) => string;
  formatBaseCurrency: (value: number) => string;
}>();

const emit = defineEmits<{ selectPoint: [point: ChartPoint] }>();

// Keep the alternative data view compact even for multi-year daily series.
const chartTableRows = computed(() =>
  sampleBalanceTrendRows({ rows: props.points, inspectedDate: props.inspectedDate }),
);
</script>

<template>
  <section class="border-border/60 border-t pt-2 text-xs">
    <h3 class="text-foreground mb-1 font-semibold">{{ $t('dashboard.widgets.balanceTrend.table.toggle') }}</h3>
    <ScrollArea class="max-h-56 min-w-0" viewport-class="max-h-56 overscroll-contain" data-vaul-no-drag>
      <table class="w-full table-fixed text-sm tabular-nums">
        <caption class="sr-only">
          {{
            $t('dashboard.widgets.balanceTrend.title')
          }}
        </caption>
        <colgroup>
          <col class="w-26" />
          <col />
        </colgroup>
        <thead class="bg-card sticky top-0 z-1">
          <tr class="text-muted-foreground border-border/50 border-b text-left text-xs">
            <th scope="col" class="px-2 py-2 font-medium">
              {{ $t('dashboard.widgets.balanceTrend.table.date') }}
            </th>
            <th scope="col" class="py-2 pr-3 text-right font-medium">
              {{ $t('dashboard.widgets.balanceTrend.table.amount') }}
            </th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="point in chartTableRows"
            :key="point.date"
            class="border-border/30 hover:bg-muted/40 cursor-pointer border-b transition-colors last:border-0 motion-reduce:transition-none"
            :class="inspectedDate === point.date && 'bg-primary/10'"
            @click.stop="emit('selectPoint', point)"
          >
            <td>
              <Button
                type="button"
                size="sm"
                variant="ghost"
                class="h-auto min-h-9 w-full justify-start px-2 py-1.5 text-xs whitespace-normal"
                :aria-pressed="inspectedDate === point.date"
                @click.stop="emit('selectPoint', point)"
              >
                {{ formatDate(point.date, 'PP') }}
              </Button>
            </td>
            <td class="py-1.5 pr-3 pl-2 text-right font-medium wrap-anywhere">
              {{ formatBaseCurrency(point.value) }}
            </td>
          </tr>
        </tbody>
      </table>
    </ScrollArea>
  </section>
</template>
