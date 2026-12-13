import { computed, type Ref, ref } from 'vue';

import { clampColumnWidth, type ColumnDefinition, fitColumnWidths, TABLE_COLUMN } from './columns';

const CHECKBOX_COLUMN_WIDTH_PX = 32;
const DETAILS_COLUMN_WIDTH_PX = 40;
const AMOUNT_COLUMNS = new Set([TABLE_COLUMN.amount, TABLE_COLUMN.refAmount, TABLE_COLUMN.originalAmount]);

/** Owns the live drag preview; the calling table owns viewport measurement and persisted widths. */
export function useTransactionTableColumnLayout({
  props,
  viewportWidth,
  checkboxesVisible,
  resizeColumn,
}: {
  props: Readonly<{ visibleColumns: ColumnDefinition[]; isMobileMode: boolean }>;
  viewportWidth: Readonly<Ref<number>>;
  checkboxesVisible: Readonly<Ref<boolean>>;
  resizeColumn: (change: { id: TABLE_COLUMN; widthPx: number }) => void;
}) {
  // Column resizing: the dragged width lives here until pointerup, then goes to the parent to persist.
  const resizing = ref<{ id: TABLE_COLUMN; startX: number; startWidthPx: number; widthPx: number } | null>(null);

  const renderedColumns = computed(() =>
    props.visibleColumns.map((column) => {
      const effective =
        resizing.value?.id === column.id ? { ...column, widthPx: resizing.value.widthPx, isResized: true } : column;
      // Readability wins over squeezing more columns into 320px: scroll the
      // table itself, including on 200%-text mobile devices.
      return props.isMobileMode && AMOUNT_COLUMNS.has(effective.id)
        ? { ...effective, widthPx: Math.max(192, effective.widthPx) }
        : effective;
    }),
  );
  const selectionWidthPx = computed(() => (checkboxesVisible.value ? CHECKBOX_COLUMN_WIDTH_PX : 0));
  const columnLayout = computed(() =>
    fitColumnWidths({
      columns: renderedColumns.value,
      availablePx: viewportWidth.value - selectionWidthPx.value - DETAILS_COLUMN_WIDTH_PX,
    }),
  );
  const detailsColumnWidthPx = computed(() => DETAILS_COLUMN_WIDTH_PX + columnLayout.value.leftoverPx);
  const tableWidthPx = computed(
    () =>
      selectionWidthPx.value + detailsColumnWidthPx.value + columnLayout.value.widths.reduce((sum, w) => sum + w, 0),
  );

  const startResize = ({ event, id }: { event: PointerEvent; id: TABLE_COLUMN }) => {
    const handle = event.currentTarget as HTMLElement;
    handle.setPointerCapture(event.pointerId);
    const startWidthPx = Math.round(handle.parentElement!.getBoundingClientRect().width);
    resizing.value = { id, startX: event.clientX, startWidthPx, widthPx: startWidthPx };
  };

  const moveResize = (event: PointerEvent) => {
    if (!resizing.value) return;
    const { startWidthPx, startX } = resizing.value;
    resizing.value.widthPx = clampColumnWidth({ widthPx: startWidthPx + event.clientX - startX });
  };

  const endResize = () => {
    if (!resizing.value) return;
    const { id, widthPx, startWidthPx } = resizing.value;
    if (widthPx !== startWidthPx) resizeColumn({ id, widthPx });
    resizing.value = null;
  };

  return {
    resizing,
    renderedColumns,
    selectionWidthPx,
    columnLayout,
    detailsColumnWidthPx,
    tableWidthPx,
    startResize,
    moveResize,
    endResize,
  };
}
