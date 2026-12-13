<script setup lang="ts">
import { Card } from '@/components/lib/ui/card';
import type { ColumnDefinition, TABLE_COLUMN, TableSorting } from '@/components/transactions-table/columns';
import TransactionsTable from '@/components/transactions-table/transactions-table.vue';
import type { MatchingTransactions } from '@/composable/use-bulk-transaction-actions';
import type { TransactionModel } from '@bt/shared/types';
import { useTemplateRef } from 'vue';

defineProps<{
  isFullscreen: boolean;
  showTable: boolean;
  transactions: TransactionModel[];
  visibleColumns: ColumnDefinition[];
  sorting: TableSorting;
  hasNextPage: boolean;
  isFetchingNextPage: boolean;
  isFetched: boolean;
  isMobileMode: boolean;
  selectionScopeKey: string;
  matching?: MatchingTransactions;
  alwaysShowLockedCells: boolean;
  showTime: boolean;
  showCheckboxes: boolean;
}>();
const emit = defineEmits<{
  resizeColumn: [value: { id: TABLE_COLUMN; widthPx: number | null }];
  sortingChange: [value: TableSorting];
  fetchNextPage: [];
  resetFilters: [];
}>();

const table = useTemplateRef<InstanceType<typeof TransactionsTable>>('table');
defineExpose({ scrollToTop: () => table.value?.scrollToTop() });
</script>

<template>
  <!-- Disable/enable teleport, never unmount the table to switch focus mode. -->
  <Teleport to="body" :disabled="!isFullscreen">
    <div
      :class="
        isFullscreen ? 'bg-background fixed inset-0 z-40 flex flex-col gap-3 p-4' : showTable ? 'contents' : 'hidden'
      "
    >
      <slot v-if="isFullscreen" name="focus-tools" />
      <slot name="upcoming" />
      <Card
        v-show="showTable"
        class="min-h-0 flex-1 overflow-hidden"
        style="view-transition-name: lajur-transactions-content"
      >
        <TransactionsTable
          ref="table"
          :transactions="transactions"
          :visible-columns="visibleColumns"
          :show-time="showTime"
          :show-checkboxes="showCheckboxes"
          :sorting="sorting"
          :has-next-page="hasNextPage"
          :is-fetching-next-page="isFetchingNextPage"
          :is-fetched="isFetched"
          :is-mobile-mode="isMobileMode"
          :selection-scope-key="selectionScopeKey"
          :matching="matching"
          :always-show-locked-cells="alwaysShowLockedCells"
          @resize-column="(intent) => emit('resizeColumn', intent)"
          @update:sorting="(value) => emit('sortingChange', value)"
          @fetch-next-page="emit('fetchNextPage')"
          @reset-filters="emit('resetFilters')"
        />
      </Card>
    </div>
  </Teleport>
</template>
