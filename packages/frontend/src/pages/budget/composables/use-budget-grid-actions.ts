import { archiveBudgetPlanLine, deleteBudgetLineGroup } from '@/api/budget-plans';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import { useInvalidatingMutation } from '@/composable/data-queries/use-invalidating-mutation';
import type { BudgetPlanLineEntry, BudgetPlanLineGroup, BudgetPlanPeriodViewLine } from '@bt/shared/types';
import { useQueryClient } from '@tanstack/vue-query';
import { computed, ref } from 'vue';
import type { useI18n } from 'vue-i18n';

/** Group and line action dialogs, including partial-success bulk archive handling. */
export const useBudgetGridActions = ({
  props,
  onAddLine,
  onEdit,
  onToggleMany,
  onClearSelection,
  addSuccessNotification,
  t,
}: {
  props: Readonly<{
    planId: string;
    archivedLines: BudgetPlanLineEntry[];
    historyLineIds: Set<string>;
    selectedIds: string[];
  }>;
  onAddLine: (groupId: string) => void;
  onEdit: (line: BudgetPlanPeriodViewLine) => void;
  onToggleMany: (lineIds: string[]) => void;
  onClearSelection: () => void;
  addSuccessNotification: (message: string) => void;
  t: ReturnType<typeof useI18n>['t'];
}) => {
  const queryClient = useQueryClient();
  const archivedLineIds = computed(() => new Set(props.archivedLines.map((line) => line.id)));

  const isArchiveOpen = ref(false);
  const isDeleteOpen = ref(false);
  const isArchivedListOpen = ref(false);
  // Kept after close so the title does not flash empty while the dialog animates out.
  const targetLine = ref<BudgetPlanPeriodViewLine | null>(null);
  const targetHasHistory = ref(false);
  // Keyed per layout: the table row and the mobile card both render a menu for the same group.
  const openMenuKey = ref<string | null>(null);

  const isGroupDialogOpen = ref(false);
  const isGroupDeleteOpen = ref(false);
  const targetGroup = ref<BudgetPlanLineGroup | null>(null);

  const openGroupDialog = ({ group }: { group: BudgetPlanLineGroup | null }) => {
    targetGroup.value = group;
    isGroupDialogOpen.value = true;
  };

  const pickGroupAction = ({ group, action }: { group: BudgetPlanLineGroup; action: 'addLine' | 'edit' | 'delete' }) => {
    openMenuKey.value = null;
    if (action === 'addLine') return onAddLine(group.id);
    if (action === 'edit') return openGroupDialog({ group });
    targetGroup.value = group;
    isGroupDeleteOpen.value = true;
  };

  const { isPending: isDeletingGroup, mutate: deleteGroup } = useInvalidatingMutation({
    mutationFn: deleteBudgetLineGroup,
    invalidateKeys: [VUE_QUERY_CACHE_KEYS.budgetPlans],
    successKey: 'budgetPlans.groups.deleted',
    errorKey: 'budgetPlans.groups.deleteError',
    onSuccess: () => {
      isGroupDeleteOpen.value = false;
    },
  });

  const deleteTargetGroup = () => {
    if (!targetGroup.value || isDeletingGroup.value) return;
    deleteGroup({ planId: props.planId, groupId: targetGroup.value.id });
  };

  const { isPending: isArchiving, mutate: archive } = useInvalidatingMutation({
    mutationFn: archiveBudgetPlanLine,
    invalidateKeys: [VUE_QUERY_CACHE_KEYS.budgetPlans],
    successKey: 'budgetPlans.line.archived',
    errorKey: 'budgetPlans.line.archiveError',
    onSuccess: () => {
      isArchiveOpen.value = false;
      isDeleteOpen.value = false;
    },
  });

  const pickMenuAction = ({
    line,
    action,
  }: {
    line: BudgetPlanPeriodViewLine;
    action: 'edit' | 'archive' | 'delete';
  }) => {
    if (action === 'edit') return onEdit(line);
    targetLine.value = line;
    targetHasHistory.value = props.historyLineIds.has(line.lineId);
    if (action === 'archive') isArchiveOpen.value = true;
    else isDeleteOpen.value = true;
  };

  const archiveTargetLine = () => {
    if (!targetLine.value || isArchiving.value) return;
    archive({ planId: props.planId, lineId: targetLine.value.lineId });
  };

  const isArchiveManyOpen = ref(false);
  const archivableSelectedIds = computed(() => props.selectedIds.filter((id) => !archivedLineIds.value.has(id)));
  const { isPending: isArchivingMany, mutate: archiveMany } = useInvalidatingMutation({
    mutationFn: async ({ lineIds }: { lineIds: string[] }) => {
      const results = await Promise.allSettled(
        lineIds.map((lineId) => archiveBudgetPlanLine({ planId: props.planId, lineId })),
      );
      const failed = results.find((result) => result.status === 'rejected');
      if (!failed) return;
      const archivedIds = lineIds.filter((_, index) => results[index]?.status === 'fulfilled');
      if (archivedIds.length) onToggleMany(archivedIds);
      throw failed.reason;
    },
    invalidateKeys: [VUE_QUERY_CACHE_KEYS.budgetPlans],
    errorKey: 'budgetPlans.line.archiveError',
  });

  const archiveSelected = () => {
    if (isArchivingMany.value) return;
    const lineIds = archivableSelectedIds.value;
    archiveMany(
      { lineIds },
      {
        onSuccess: () => {
          isArchiveManyOpen.value = false;
          addSuccessNotification(t('budgetPlans.line.archivedMany', lineIds.length));
          onClearSelection();
        },
        // A partial failure still archived some lines, so the list must refetch either way.
        onError: () =>
          queryClient.invalidateQueries({
            queryKey: VUE_QUERY_CACHE_KEYS.budgetPlans,
          }),
      },
    );
  };

  return {
    archivedLineIds,
    isArchiveOpen,
    isDeleteOpen,
    isArchivedListOpen,
    targetLine,
    targetHasHistory,
    openMenuKey,
    isGroupDialogOpen,
    isGroupDeleteOpen,
    targetGroup,
    openGroupDialog,
    pickGroupAction,
    isDeletingGroup,
    deleteTargetGroup,
    isArchiving,
    pickMenuAction,
    archiveTargetLine,
    isArchiveManyOpen,
    archivableSelectedIds,
    isArchivingMany,
    archiveSelected,
  };
};
