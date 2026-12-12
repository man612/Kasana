<template>
  <div class="flex h-full min-h-0 flex-col">
    <slot
      name="toolbar"
      :selected-count="selectedCount"
      :get-selected-transaction-ids="getSelectedTransactionIds"
      :clear-selection="clearSelection"
      :is-bulk-loading="isBulkLoading"
    >
      <TransactionTableBulkToolbar
        :checkboxes-visible="checkboxesVisible"
        :is-mobile-mode="isMobileMode"
        :selected-count="selectedCount"
        :selected-totals="selectedTotals"
        :matching-summary="matching?.summary"
        :is-bulk-loading="isBulkLoading"
        :is-grouping-blocked="isGroupingBlocked"
        :has-external-selected="hasExternalSelected"
        @request-edit="isBulkEditDialogOpen = true"
        @request-create-group="isCreateGroupDialogOpen = true"
        @request-add-to-group="isAddToGroupDialogOpen = true"
        @request-delete="isBulkDeleteDialogOpen = true"
        @clear-selection="clearSelection"
      />
    </slot>

    <!-- Empty state -->
    <div
      v-if="isFetched && displayTransactions.length === 0"
      class="flex flex-1 flex-col items-center justify-center gap-3 py-16"
    >
      <div class="bg-muted flex size-12 items-center justify-center rounded-full">
        <SearchXIcon class="text-muted-foreground size-6" />
      </div>
      <p class="text-foreground font-medium">{{ $t('transactions.table.emptyTitle') }}</p>
      <p class="text-muted-foreground text-sm">{{ $t('transactions.table.emptyDescription') }}</p>
      <Button variant="outline" size="sm" @click="emit('reset-filters')">
        {{ $t('transactions.filters.reset') }}
      </Button>
    </div>

    <!-- overscroll-none disables the rubber-band bounce and scroll chaining past the table's edges -->
    <ScrollArea
      v-else
      ref="scrollAreaRef"
      class="min-h-0 min-w-0 flex-1"
      viewport-class="overscroll-x-contain"
      data-no-nav-swipe
      with-horizontal-scrollbar
    >
      <p
        v-if="isMobileMode && tableWidthPx > viewportWidth + 8"
        class="text-muted-foreground sticky left-0 w-fit max-w-full px-3 py-1 text-[11px]"
        role="note"
      >
        {{ $t('transactions.table.horizontalScrollHint') }}
      </p>
      <!-- table-fixed: column widths come from the header only, so rows mounted
           mid-scroll by the virtualizer can never widen the table. The explicit
           width overflows into horizontal scroll when columns don't fit. -->
      <table
        class="table-fixed border-separate border-spacing-0"
        :class="
          !resizing &&
          'motion-safe:transition-[width] motion-safe:duration-(--kasana-motion-normal) motion-safe:ease-(--kasana-motion-ease)'
        "
        :style="{ width: `${tableWidthPx}px`, '--selection-width': `${selectionWidthPx}px` }"
        :data-always-show-locked-cells="alwaysShowLockedCells || undefined"
      >
        <TransactionTableHeader
          :columns="renderedColumns"
          :column-widths="columnLayout.widths"
          :details-column-width-px="detailsColumnWidthPx"
          :resizing-id="resizing?.id"
          :checkboxes-visible="checkboxesVisible"
          :select-all-state="selectAllState"
          :sorting="sorting"
          @select-all="checkboxesVisible && handleSelectAllToggle($event)"
          @sort-column="onHeaderClick"
          @resize-start="startResize"
          @resize-move="moveResize"
          @resize-end="endResize"
          @resize-cancel="resizing = null"
          @resize-reset="emit('resize-column', { id: $event, widthPx: null })"
        />

        <tbody>
          <tr v-if="paddingTop > 0" aria-hidden="true">
            <td :colspan="columnCount" :style="{ height: `${paddingTop}px` }" class="p-0" />
          </tr>

          <template v-for="virtualRow in virtualRows" :key="rowKey(virtualRow.index)">
            <tr v-if="rows[virtualRow.index] === PLANNED_HEADER" class="h-10">
              <td :colspan="columnCount" class="border-b p-0">
                <PlannedRowsToggle
                  v-model="isPlannedExpanded"
                  :count="plannedCount"
                  class="border-l-primary sticky left-0 border-l-[3px]"
                />
              </td>
            </tr>
            <TransactionTableRow
              v-else-if="txAt(virtualRow.index)"
              :tx="txAt(virtualRow.index)!"
              :show-time="showTime"
              :visible-columns="visibleColumns"
              :index="virtualRow.index"
              :is-selected="isTransactionSelected(txAt(virtualRow.index)!.id)"
              :is-selectable="isTransactionSelectable(txAt(virtualRow.index)!)"
              :unselectable-reason="getUnselectableReason(txAt(virtualRow.index)!)"
              :payee="payeeById.get(txAt(virtualRow.index)!.payeeId ?? '')"
              :cell-states="cellStates"
              :row-click-selects="checkboxesVisible && rowClickSelects"
              :show-checkbox="checkboxesVisible"
              :editing-column="editTarget?.tx.id === txAt(virtualRow.index)!.id ? editTarget.column : null"
              @record-click="
                editTarget = null;
                handleRecordClick($event);
              "
              @selection-change="
                editTarget = null;
                if (checkboxesVisible) toggleTransaction($event);
              "
              @cell-click="openCellEditor"
            />
            <TableLoaderRow v-else :columns="visibleColumns" />
          </template>

          <TableLoaderRow
            v-for="index in initialSkeletonRowCount"
            :key="`initial-skeleton-${index}`"
            :columns="visibleColumns"
          />

          <tr v-if="paddingBottom > 0" aria-hidden="true">
            <td :colspan="columnCount" :style="{ height: `${paddingBottom}px` }" class="p-0" />
          </tr>
        </tbody>
      </table>
    </ScrollArea>

    <InlineCellEditor
      v-if="editTarget"
      :key="inlineCellKey({ txId: editTarget.tx.id, column: editTarget.column })"
      :tx="editTarget.tx"
      :column="editTarget.column"
      :label="editTarget.label"
      :mode="editTarget.mode"
      :anchor="editTarget.anchor"
      @close="closeCellEditor"
      @save="saveCellEdit"
      @open-details="openDetailsFromEditor"
    />

    <BulkActionDialogs v-if="checkboxesVisible" :actions="bulkActions" />

    <TransactionDetailsModal
      v-slot="{ requestClose, transaction, oppositeTransaction, committed, finish }"
      v-model:open="isDialogVisible"
      v-bind="dialogProps"
      :session="editSession"
      :mobile="isMobileMode"
      :is-compact="isCompactDialog"
    >
      <ManageTransactionDialogContent
        ref="editSession"
        :transaction="transaction"
        :opposite-transaction="oppositeTransaction"
        @committed="committed"
        @deleted="closeDialog"
        @close-modal="finish"
        @request-close="requestClose"
      />
    </TransactionDetailsModal>
  </div>
</template>

<script lang="ts" setup>
import { Button } from '@/components/lib/ui/button';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import BulkActionDialogs from '@/components/transactions-list/bulk-action-dialogs.vue';
import PlannedRowsToggle from '@/components/transactions-list/planned-rows-toggle.vue';
import TransactionDetailsModal from '@/components/transactions-list/transaction-details-modal.vue';
import { PLANNED_HEADER, useCollapsedPlanned } from '@/components/transactions-list/use-collapsed-planned';
import { useManageTransactionDialog } from '@/components/transactions-list/use-manage-transaction-dialog';
import { useTransactionsDisplay } from '@/components/transactions-list/use-transactions-display';
import { usePayeeLookup } from '@/composable/data-queries/payees';
import { type MatchingTransactions, useBulkTransactionActions } from '@/composable/use-bulk-transaction-actions';
import { SORT_DIRECTIONS, TRANSACTION_SORT_FIELD, TransactionModel } from '@bt/shared/types';
import { useVirtualizer } from '@tanstack/vue-virtual';
import { useElementSize } from '@vueuse/core';
import { SearchXIcon } from '@lucide/vue';
import { type ComputedRef, computed, defineAsyncComponent, ref, watch, watchEffect } from 'vue';

import type { ColumnDefinition, TABLE_COLUMN, TableSorting } from './columns';
import InlineCellEditor from './inline-cell-editor.vue';
import TableLoaderRow from './table-loader-row.vue';
import TransactionTableRow from './transaction-table-row.vue';
import TransactionTableBulkToolbar from './transaction-table-bulk-toolbar.vue';
import TransactionTableHeader from './transaction-table-header.vue';
import { inlineCellKey } from './use-inline-transaction-edit';
import { useTransactionTableColumnLayout } from './use-transaction-table-column-layout';
import { useTransactionTableInlineEditor } from './use-transaction-table-inline-editor';

const ROW_HEIGHT_PX = 40;

const ManageTransactionDialogContent = defineAsyncComponent(
  () => import('@/components/dialogs/manage-transaction/dialog-content.vue'),
);

const props = withDefaults(
  defineProps<{
    transactions: TransactionModel[];
    visibleColumns: ColumnDefinition[];
    sorting: TableSorting;
    hasNextPage: boolean;
    isFetchingNextPage: boolean;
    isFetched: boolean;
    /**
     * Container-based narrow-layout flag from the page (the sidebar makes viewport
     * breakpoints unreliable here) — drives Drawer-vs-Dialog for the detail panel.
     */
    isMobileMode: boolean;
    selectionScopeKey?: string;
    /** Totals and filters of the whole result set; enables "select all" beyond the loaded rows. */
    matching?: MatchingTransactions;
    alwaysShowLockedCells?: boolean;
    showTime?: boolean;
    rowClickSelects?: boolean;
    showCheckboxes?: boolean;
  }>(),
  { showCheckboxes: true },
);

const emit = defineEmits<{
  'fetch-next-page': [];
  'update:sorting': [value: TableSorting];
  'reset-filters': [];
  /** `widthPx: null` returns the column to its flexible default width. */
  'resize-column': [value: { id: TABLE_COLUMN; widthPx: number | null }];
}>();

// Table view always flattens groups (one row per record); passing
// contentFiltersActive=true gives transfer dedup without group rows, so the
// display list never contains GroupRowData entries.
const { displayTransactions } = useTransactionsDisplay({
  transactions: () => props.transactions,
  contentFiltersActive: () => true,
}) as { displayTransactions: ComputedRef<TransactionModel[]> };

const {
  rows,
  itemAt: txAt,
  visibleItems,
  isPlannedExpanded,
  plannedCount,
} = useCollapsedPlanned({ items: displayTransactions, isPlanned: (tx) => tx.isPlanned });

// Checkbox and details columns on top of the configurable ones.
const columnCount = computed(() => props.visibleColumns.length + 2);

// Payee name + logo: transactions carry only payeeId; resolve from the full
// payee lookup so any payee resolves, not just the truncated top-50 dropdown list.
const { byId: payeeById } = usePayeeLookup();

// Transaction detail dialog; transfer_to_loan rows route to the loan dialog instead
const { isDialogVisible, editSession, dialogProps, isCompactDialog, handleRecordClick, closeDialog } =
  useManageTransactionDialog();

// Selection, eligibility, bulk mutations and dialog state — shared with the list view.
const bulkActions = useBulkTransactionActions({
  getTransactions: () => visibleItems.value,
  getScopeKey: () => props.selectionScopeKey,
  getMatching: () => props.matching,
  getHasNextPage: () => props.hasNextPage,
});
const {
  selectedCount,
  isGroupingBlocked,
  getSelectedTransactionIds,
  isTransactionSelectable,
  isTransactionSelected,
  toggleTransaction,
  clearSelection,
  getUnselectableReason,
  hasExternalSelected,
  selectedTotals,
  selectAllState,
  handleSelectAllToggle,
  isBulkEditDialogOpen,
  isCreateGroupDialogOpen,
  isAddToGroupDialogOpen,
  isBulkDeleteDialogOpen,
  isBulkLoading,
} = bulkActions;
const checkboxesVisible = computed(() => props.showCheckboxes);
watch(
  checkboxesVisible,
  (visible) => {
    if (visible) return;
    clearSelection();
    isBulkEditDialogOpen.value = false;
    isCreateGroupDialogOpen.value = false;
    isAddToGroupDialogOpen.value = false;
    isBulkDeleteDialogOpen.value = false;
  },
  { flush: 'sync' },
);

// Sorting: click cycles asc → desc; switching column starts at asc; Date is the
// default sort so its cycle is desc → asc (matches the list default).
const onHeaderClick = (column: ColumnDefinition) => {
  if (!column.sortField) return;

  if (props.sorting.sortBy !== column.sortField) {
    const initialOrder = column.sortField === TRANSACTION_SORT_FIELD.time ? SORT_DIRECTIONS.desc : SORT_DIRECTIONS.asc;
    emit('update:sorting', { sortBy: column.sortField, order: initialOrder });
    return;
  }

  emit('update:sorting', {
    sortBy: column.sortField,
    order: props.sorting.order === SORT_DIRECTIONS.asc ? SORT_DIRECTIONS.desc : SORT_DIRECTIONS.asc,
  });
};

// Virtualization (fixed 40px rows, padding-row technique for <table>)
const scrollAreaRef = ref<InstanceType<typeof ScrollArea> | null>(null);
const getScrollElement = () => scrollAreaRef.value?.viewportRef?.viewportElement ?? null;

// The virtualizer has nothing to render before the first fetch resolves, which
// would leave a bare header row over empty space; skeleton rows fill the viewport instead.
const { width: viewportWidth, height: viewportHeight } = useElementSize(() => getScrollElement());
const initialSkeletonRowCount = computed(() =>
  !props.isFetched && displayTransactions.value.length === 0 ? Math.ceil(viewportHeight.value / ROW_HEIGHT_PX) : 0,
);

const virtualizer = useVirtualizer(
  computed(() => ({
    count: rows.value.length + (props.hasNextPage ? 1 : 0),
    getScrollElement,
    estimateSize: () => ROW_HEIGHT_PX,
    overscan: 15,
  })),
);

const virtualRows = computed(() => virtualizer.value.getVirtualItems());
const totalSize = computed(() => virtualizer.value.getTotalSize());

const paddingTop = computed(() => (virtualRows.value.length > 0 ? virtualRows.value[0]!.start : 0));
const paddingBottom = computed(() =>
  virtualRows.value.length > 0 ? totalSize.value - virtualRows.value[virtualRows.value.length - 1]!.end : 0,
);

const {
  resizing,
  renderedColumns,
  selectionWidthPx,
  columnLayout,
  detailsColumnWidthPx,
  tableWidthPx,
  startResize,
  moveResize,
  endResize,
} = useTransactionTableColumnLayout({
  props,
  viewportWidth,
  checkboxesVisible,
  resizeColumn: (change) => emit('resize-column', change),
});

const { cellStates, editTarget, closeCellEditor, openCellEditor, saveCellEdit, openDetailsFromEditor } =
  useTransactionTableInlineEditor({
    getVisibleColumns: () => props.visibleColumns,
    displayTransactions,
    getScrollElement,
    handleRecordClick,
  });

const rowKey = (index: number) => {
  const row = rows.value[index];
  if (row === PLANNED_HEADER) return 'planned-header';
  return row ? `${row.id}-${row.updatedAt}` : `loader-${index}`;
};

// Infinite scroll: request the next page once the loader row becomes visible.
watchEffect(() => {
  const lastItem = virtualRows.value[virtualRows.value.length - 1];
  if (!lastItem) return;

  if (lastItem.index >= rows.value.length - 1 && props.hasNextPage && !props.isFetchingNextPage) {
    emit('fetch-next-page');
  }
});

defineExpose({
  scrollToTop: () => virtualizer.value.scrollToIndex(0),
});
</script>
