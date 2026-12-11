import type { TransactionModel, TransactionTimeGrouping } from '@bt/shared/types';
import { useDocumentVisibility, useIntervalFn } from '@vueuse/core';
import { startOfDay } from 'date-fns';
import { computed, ref, watch } from 'vue';

import {
  buildTimeSectionRows,
  isTimeSection,
  isTransactionTimeInRange,
  type TransactionTimeRange,
  type TransactionTimeSection,
} from './time-sections';
import { PLANNED_HEADER, useCollapsedPlanned } from './use-collapsed-planned';
import { getDisplayItemKey, isGroupRow, useTransactionsDisplay } from './use-transactions-display';

type DisplayItem = ReturnType<typeof useTransactionsDisplay>['displayTransactions']['value'][number];
export type TransactionListRow = DisplayItem | TransactionTimeSection | typeof PLANNED_HEADER;

interface TransactionListRowsProps {
  transactions: TransactionModel[];
  contentFiltersActive: boolean;
  disableGrouping: boolean;
  maxDisplay?: number;
  rawList?: boolean;
  timeGrouping: TransactionTimeGrouping;
  timeAscending?: boolean;
  timeGroupRange?: TransactionTimeRange;
}

/** Builds the visible sequence and stable keys consumed by both rendering paths. */
export function useTransactionListRows(props: Readonly<TransactionListRowsProps>) {
  // Transaction display (deduplication, grouping, transfer normalization)
  const { displayTransactions } = useTransactionsDisplay({
    transactions: () => props.transactions,
    contentFiltersActive: () => props.contentFiltersActive,
    disableGrouping: () => props.disableGrouping,
    maxDisplay: () => props.maxDisplay,
  });

  // Raw lists are narrow slices (e.g. the planned-overview widget), where collapsing would hide everything.
  const {
    rows: collapsedRows,
    visibleItems,
    isPlannedExpanded,
    plannedCount,
  } = useCollapsedPlanned({
    items: displayTransactions,
    isPlanned: (item) => !isGroupRow(item) && item.isPlanned,
    enabled: () => !props.rawList,
  });
  const today = ref(startOfDay(new Date()));
  const documentVisibility = useDocumentVisibility();
  const { resume: watchDayBoundary, pause: pauseDayBoundary } = useIntervalFn(
    () => {
      const localDay = startOfDay(new Date());
      if (+localDay !== +today.value) today.value = localDay;
    },
    60_000,
    { immediate: false, immediateCallback: true },
  );
  watch(
    () => props.timeGrouping !== 'none' && documentVisibility.value === 'visible',
    (active) => (active ? watchDayBoundary() : pauseDayBoundary()),
    { immediate: true },
  );

  const rows = computed<TransactionListRow[]>(() => {
    const mode = props.timeGrouping;
    if (mode === 'none') return collapsedRows.value;
    const sections = buildTimeSectionRows({
      items: visibleItems.value,
      mode,
      ascending: props.timeAscending,
      getTime: (item) => {
        if (!isGroupRow(item)) return new Date(item.time);
        const date = item.latestTime ? new Date(item.latestTime) : item.dateTo;
        return props.timeGroupRange && !isTransactionTimeInRange(date, props.timeGroupRange) ? item.dateTo : date;
      },
    });
    return collapsedRows.value.includes(PLANNED_HEADER) ? [PLANNED_HEADER, ...sections] : sections;
  });
  const keyForRow = ({ row, index }: { row: (typeof rows.value)[number] | undefined; index: number }) => {
    if (row === PLANNED_HEADER) return 'planned-header';
    if (isTimeSection(row)) return row.key;
    return getDisplayItemKey(row, index);
  };
  const rowKey = (index: number) => keyForRow({ row: rows.value[index], index });
  const hasRowDivider = (index: number) => {
    const nextRow = rows.value[index + 1];
    return Boolean(nextRow && nextRow !== PLANNED_HEADER && !isTimeSection(nextRow) && !isGroupRow(nextRow));
  };

  const sectionByRow = computed(() => {
    let section: TransactionTimeSection | undefined;
    return rows.value.map((row) => {
      if (isTimeSection(row)) section = row;
      return section;
    });
  });

  return {
    displayTransactions,
    visibleItems,
    rows,
    isPlannedExpanded,
    plannedCount,
    today,
    keyForRow,
    rowKey,
    hasRowDivider,
    sectionByRow,
  };
}
