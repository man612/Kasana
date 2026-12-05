import type { HoldingModel } from '@bt/shared/types/investments';
import { computed, ref } from 'vue';

import { type HoldingSortKey, groupHoldings, sortHoldings } from '../utils/holding-display';

/** Sort controls and visible rows; never rewrites holding or currency values. */
export const useHoldingTableRows = ({
  props,
}: {
  props: Readonly<{
    holdings: HoldingModel[];
    isFiltering?: boolean;
    justAddedIds?: ReadonlySet<string>;
  }>;
}) => {
  const sortKey = ref<HoldingSortKey>('totalCost');
  const sortDir = ref<'asc' | 'desc'>('desc');

  const toggleSort = (key: HoldingSortKey) => {
    if (sortKey.value === key) {
      sortDir.value = sortDir.value === 'asc' ? 'desc' : 'asc';
    } else {
      sortKey.value = key;
      sortDir.value = 'asc';
    }
  };

  // Collapsible "Closed positions" section, collapsed by default.
  const closedExpanded = ref(false);

  const groupedHoldings = computed(() =>
    groupHoldings({
      holdings: props.holdings ?? [],
      sortKey: sortKey.value,
      sortDir: sortDir.value,
      justAddedIds: props.justAddedIds,
    }),
  );

  type DisplayRow = { kind: 'holding'; holding: HoldingModel } | { kind: 'closedToggle'; count: number };

  /**
   * Flat list of rows to render. While filtering we show every match in one
   * combined sorted list; otherwise just-added rows lead, then active, then a
   * collapsible "Closed positions" toggle and (when expanded) the closed ones.
   */
  const displayRows = computed<DisplayRow[]>(() => {
    if (props.isFiltering) {
      return sortHoldings({ holdings: props.holdings ?? [], sortKey: sortKey.value, sortDir: sortDir.value }).map(
        (holding) => ({ kind: 'holding', holding }),
      );
    }

    const { justAdded, active, closed } = groupedHoldings.value;
    const rows: DisplayRow[] = [
      ...justAdded.map((holding) => ({ kind: 'holding', holding }) as const),
      ...active.map((holding) => ({ kind: 'holding', holding }) as const),
    ];

    if (closed.length > 0) {
      rows.push({ kind: 'closedToggle', count: closed.length });
      if (closedExpanded.value) {
        rows.push(...closed.map((holding) => ({ kind: 'holding', holding }) as const));
      }
    }

    return rows;
  });

  return { sortKey, sortDir, toggleSort, closedExpanded, displayRows };
};
