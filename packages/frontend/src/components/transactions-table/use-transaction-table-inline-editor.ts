import type { TransactionModel, UpdateTransactionBody } from '@bt/shared/types';
import { useEventListener } from '@vueuse/core';
import type { ReferenceElement } from 'reka-ui';
import { nextTick, type Ref, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import type { ColumnDefinition } from './columns';
import type { ClaimedCellMode, InlineEditableColumn } from './inline-cell-mode';
import { inlineCellKey, useInlineTransactionEdit } from './use-inline-transaction-edit';

/** Owns the sole editor position/focus and refetch handoff, not cell claims or mutation policy. */
export function useTransactionTableInlineEditor({
  getVisibleColumns,
  displayTransactions,
  getScrollElement,
  handleRecordClick,
}: {
  getVisibleColumns: () => ColumnDefinition[];
  displayTransactions: Readonly<Ref<TransactionModel[]>>;
  getScrollElement: () => HTMLElement | null;
  handleRecordClick: (pair: [TransactionModel, TransactionModel | undefined]) => void;
}) {
  // One editor for the whole table, anchored by lookup: saves change updatedAt, which remounts the row's cells.
  const { t } = useI18n();
  const { cellStates, save } = useInlineTransactionEdit();

  const editTarget = ref<{
    tx: TransactionModel;
    oppositeTx: TransactionModel | undefined;
    column: InlineEditableColumn;
    label: string;
    mode: ClaimedCellMode;
    anchor: ReferenceElement;
  } | null>(null);

  const findCell = ({ key }: { key: string }) => document.querySelector<HTMLElement>(`[data-inline-cell="${key}"]`);

  const cellAnchor = ({ key }: { key: string }): ReferenceElement => {
    let lastRect = new DOMRect();
    return {
      getBoundingClientRect: () => {
        lastRect = findCell({ key })?.getBoundingClientRect() ?? lastRect;
        return lastRect;
      },
    };
  };

  // preventScroll: scrolling the table closes the editor.
  const refocusCell = ({ key }: { key: string }) =>
    nextTick(() => {
      const active = document.activeElement;
      if (active && active !== document.body) return;
      findCell({ key })?.focus({ preventScroll: true });
    });

  const closeCellEditor = () => {
    if (!editTarget.value) return;
    const { tx, column } = editTarget.value;
    editTarget.value = null;
    refocusCell({ key: inlineCellKey({ txId: tx.id, column }) });
  };

  const openCellEditor = ({
    tx,
    oppositeTx,
    column,
    mode,
  }: {
    tx: TransactionModel;
    oppositeTx: TransactionModel | undefined;
    column: InlineEditableColumn;
    mode: ClaimedCellMode;
  }) => {
    if (editTarget.value?.tx.id === tx.id && editTarget.value.column === column) {
      closeCellEditor();
      return;
    }
    const labelKey = getVisibleColumns().find((item) => item.id === column)?.labelKey;
    editTarget.value = {
      tx,
      oppositeTx,
      column,
      label: labelKey ? t(labelKey) : '',
      mode,
      anchor: cellAnchor({ key: inlineCellKey({ txId: tx.id, column }) }),
    };
  };

  const saveCellEdit = async (body: UpdateTransactionBody) => {
    if (!editTarget.value) return;
    const { tx, column, label } = editTarget.value;
    const key = inlineCellKey({ txId: tx.id, column });
    closeCellEditor();
    const currentTx = displayTransactions.value.find((item) => item.id === tx.id) ?? tx;
    await save({ tx: currentTx, column, columnLabel: label, body });
    // The refetch remounts the row, which drops focus.
    refocusCell({ key });
  };

  const openDetailsFromEditor = () => {
    if (!editTarget.value) return;
    const { tx, oppositeTx } = editTarget.value;
    editTarget.value = null;
    handleRecordClick([tx, oppositeTx]);
  };

  // Discards the open edit once the table scrolls: the popover isn't pinned to a row that may virtualize away.
  useEventListener(getScrollElement, 'scroll', () => (editTarget.value = null), { passive: true });

  watch(displayTransactions, (list) => {
    const editedId = editTarget.value?.tx.id;
    if (editedId && !list.some((item) => item.id === editedId)) editTarget.value = null;
  });

  return { cellStates, editTarget, closeCellEditor, openCellEditor, saveCellEdit, openDetailsFromEditor };
}
