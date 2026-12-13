import type { BudgetPlanLineGroup, BudgetPlanPeriodView, BudgetPlanPeriodViewLine } from '@bt/shared/types';
import { computed, type MaybeRefOrGetter, toValue } from 'vue';

import { groupLines } from '../helpers';

export type GroupedBudgetRows = ReturnType<typeof groupLines<BudgetPlanPeriodViewLine, BudgetPlanLineGroup>>;

/** A single period projection for displayed row section order and range-selection order. */
export const useBudgetPeriodRows = ({ view }: { view: MaybeRefOrGetter<BudgetPlanPeriodView | undefined> }) => {
  const groupedRows = computed(() => {
    const current = toValue(view);
    return groupLines({ lines: current?.lines ?? [], groups: current?.groups ?? [] });
  });

  // Collapse only hides cards; it must not change range or group selection membership.
  const orderedLineIds = computed(() => {
    const { ungrouped, groups } = groupedRows.value;
    return [...ungrouped, ...groups.flatMap((section) => section.lines)].map((line) => line.lineId);
  });

  return { groupedRows, orderedLineIds };
};
