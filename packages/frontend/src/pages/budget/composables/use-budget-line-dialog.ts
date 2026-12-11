import type { BudgetPlanLineEntry, BudgetPlanPeriodViewLine } from '@bt/shared/types';
import { type MaybeRefOrGetter, ref, toValue } from 'vue';

/** Owns editor visibility and the initial line/group/category inputs, not saves. */
export const useBudgetLineDialog = ({
  lines,
}: {
  lines: MaybeRefOrGetter<BudgetPlanLineEntry[] | undefined>;
}) => {
  const isLineDialogOpen = ref(false);
  const lineToEdit = ref<Pick<BudgetPlanLineEntry, 'id' | 'name' | 'groupId' | 'categoryIds'> | undefined>();
  const lineGroupId = ref<string | null>(null);
  const lineCategoryIds = ref<string[]>([]);

  const openLineDialog = ({
    line,
    groupId = null,
    categoryIds = [],
  }: {
    line?: BudgetPlanPeriodViewLine;
    groupId?: string | null;
    categoryIds?: string[];
  }) => {
    lineToEdit.value = line && {
      id: line.lineId,
      name: line.name,
      groupId: line.groupId,
      categoryIds: line.categoryIds,
      ...toValue(lines)?.find((entry) => entry.id === line.lineId),
    };
    lineGroupId.value = groupId;
    lineCategoryIds.value = categoryIds;
    isLineDialogOpen.value = true;
  };

  return { isLineDialogOpen, lineToEdit, lineGroupId, lineCategoryIds, openLineDialog };
};
