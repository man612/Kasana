import type { BudgetPlanPeriodView } from '@bt/shared/types';
import { computed, type MaybeRefOrGetter, toValue } from 'vue';

import { groupLines, sumLineTotals } from '../helpers';
import { useCollapsedGroups } from './use-collapsed-groups';

/** Shared group presentation and collapse controls for table rows and mobile cards. */
export const useBudgetGridSections = ({
  view,
  planId,
}: {
  view: MaybeRefOrGetter<BudgetPlanPeriodView>;
  planId: MaybeRefOrGetter<string>;
}) => {
  const sections = computed(() => {
    const { ungrouped, groups } = groupLines({
      lines: toValue(view).lines,
      groups: toValue(view).groups,
    });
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
  const areAllCollapsed = computed(
    () => toValue(view).groups.length > 0 && toValue(view).groups.every((group) => collapsedIds.value.has(group.id)),
  );
  const toggleAllGroups = () =>
    setCollapsed({
      groupIds: toValue(view).groups.map((group) => group.id),
      collapsed: !areAllCollapsed.value,
    });

  return { sections, collapsedIds, toggleGroup, areAllCollapsed, toggleAllGroups };
};
