import { computed, type MaybeRefOrGetter, toValue } from 'vue';

import { sumLineTotals } from '../helpers';
import type { GroupedBudgetRows } from './use-budget-period-rows';
import { useCollapsedGroups } from './use-collapsed-groups';

/** Shared group presentation and collapse controls for table rows and mobile cards. */
export const useBudgetGridSections = ({
  groupedRows,
  planId,
}: {
  groupedRows: MaybeRefOrGetter<GroupedBudgetRows>;
  planId: MaybeRefOrGetter<string>;
}) => {
  const sections = computed(() => {
    const { ungrouped, groups } = toValue(groupedRows);
    return {
      ungrouped,
      groups: groups.map((section) => ({
        ...section,
        totals: sumLineTotals({ lines: section.lines }),
      })),
    };
  });

  const { collapsedIds, setCollapsed, toggleGroup } = useCollapsedGroups({
    planId,
  });
  const groupIds = computed(() => toValue(groupedRows).groups.map(({ group }) => group.id));
  const areAllCollapsed = computed(
    () => groupIds.value.length > 0 && groupIds.value.every((id) => collapsedIds.value.has(id)),
  );
  const toggleAllGroups = () =>
    setCollapsed({
      groupIds: groupIds.value,
      collapsed: !areAllCollapsed.value,
    });

  return { sections, collapsedIds, toggleGroup, areAllCollapsed, toggleAllGroups };
};
