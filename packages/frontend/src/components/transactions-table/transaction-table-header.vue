<script setup lang="ts">
import { Checkbox } from '@/components/lib/ui/checkbox';
import { cn } from '@/lib/utils';
import { SORT_DIRECTIONS } from '@bt/shared/types';
import { ArrowDownIcon, ArrowUpIcon } from '@lucide/vue';

import type { ColumnDefinition, TABLE_COLUMN, TableSorting } from './columns';

defineProps<{
  columns: ColumnDefinition[];
  columnWidths: number[];
  detailsColumnWidthPx: number;
  resizingId?: TABLE_COLUMN;
  checkboxesVisible: boolean;
  selectAllState: boolean | 'indeterminate';
  sorting: TableSorting;
}>();

// Pointer events are forwarded synchronously so currentTarget is the native resize grip.
const emit = defineEmits<{
  'select-all': [checked: boolean | 'indeterminate'];
  'sort-column': [column: ColumnDefinition];
  'resize-start': [target: { event: PointerEvent; id: TABLE_COLUMN }];
  'resize-move': [event: PointerEvent];
  'resize-end': [];
  'resize-cancel': [];
  'resize-reset': [id: TABLE_COLUMN];
}>();
</script>

<template>
  <thead class="sticky top-0 z-2">
    <tr class="text-muted-foreground divide-x text-xs font-medium tracking-wider uppercase">
      <th
        class="bg-muted sticky left-0 z-1 w-(--selection-width) overflow-hidden border-b motion-safe:transition-[width] motion-safe:duration-(--kasana-motion-normal) motion-safe:ease-(--kasana-motion-ease)"
        :aria-hidden="!checkboxesVisible"
      >
        <label
          class="flex h-full w-8 items-center justify-center motion-safe:transition-opacity"
          :class="!checkboxesVisible && 'opacity-0'"
          :inert="!checkboxesVisible"
        >
          <Checkbox
            :aria-label="$t('transactions.bulkEdit.selectAll')"
            :model-value="selectAllState"
            @update:model-value="emit('select-all', $event)"
          />
        </label>
      </th>
      <th
        v-for="(column, index) in columns"
        :key="column.id"
        :class="[
          'bg-muted relative overflow-hidden border-b px-3 py-2 whitespace-nowrap',
          resizingId === undefined &&
            'motion-safe:transition-[width] motion-safe:duration-(--kasana-motion-normal) motion-safe:ease-(--kasana-motion-ease)',
          column.align === 'right' ? 'text-right' : 'text-left',
        ]"
        :style="{ width: `${columnWidths[index]}px` }"
      >
        <component
          :is="column.sortField ? 'button' : 'span'"
          :class="[
            'inline-flex max-w-full items-center gap-1',
            column.sortField && 'hover:text-foreground cursor-pointer transition-colors',
            column.align === 'right' && 'justify-end',
          ]"
          v-on="column.sortField ? { click: () => emit('sort-column', column) } : {}"
        >
          <span class="truncate">{{ $t(column.labelKey) }}</span>
          <template v-if="column.sortField && sorting.sortBy === column.sortField">
            <ArrowUpIcon v-if="sorting.order === SORT_DIRECTIONS.asc" class="size-3 shrink-0" />
            <ArrowDownIcon v-else class="size-3 shrink-0" />
          </template>
        </component>
        <!-- Drag to resize, double-click to return the column to its flexible default width. -->
        <div
          aria-hidden="true"
          :class="
            cn(
              'hover:bg-primary/50 absolute inset-y-0 right-0 w-1.5 cursor-col-resize touch-none',
              resizingId === column.id && 'bg-primary/50',
            )
          "
          @pointerdown.left.prevent="emit('resize-start', { event: $event, id: column.id })"
          @pointermove="emit('resize-move', $event)"
          @pointerup="emit('resize-end')"
          @lostpointercapture="emit('resize-cancel')"
          @dblclick="emit('resize-reset', column.id)"
        />
      </th>
      <th class="bg-muted border-b sm:sticky sm:right-0 sm:z-1" :style="{ width: `${detailsColumnWidthPx}px` }" />
    </tr>
  </thead>
</template>
