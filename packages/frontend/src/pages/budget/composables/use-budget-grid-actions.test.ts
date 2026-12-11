import { archiveBudgetPlanLine, deleteBudgetLineGroup } from '@/api/budget-plans';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import type { BudgetPlanLineEntry, BudgetPlanLineGroup, BudgetPlanPeriodViewLine, RecordId } from '@bt/shared/types';
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query';
import { mount } from '@vue/test-utils';
import { defineComponent, reactive } from 'vue';
import { createI18n, useI18n } from 'vue-i18n';

import { useBudgetGridActions } from './use-budget-grid-actions';

const { notify, success } = vi.hoisted(() => ({ notify: vi.fn(), success: vi.fn() }));
vi.mock('@/api/budget-plans', () => ({ archiveBudgetPlanLine: vi.fn(), deleteBudgetLineGroup: vi.fn() }));
vi.mock('@/components/notification-center', () => ({
  NotificationType: { error: 'error' },
  useNotificationCenter: () => ({ addNotification: notify, addSuccessNotification: success }),
}));
vi.mock('@/i18n', () => ({ i18n: { global: { t: (key: string) => key } } }));

const group: BudgetPlanLineGroup = { id: 'group-1' as RecordId, name: 'Tagihan', sortOrder: 0 };
const line: BudgetPlanPeriodViewLine = {
  lineId: 'line-1',
  name: 'Sewa',
  sortOrder: 0,
  groupId: group.id,
  categoryIds: [],
  assigned: 250000,
  poolAssigned: 250000,
  assignedSource: 'override',
  activity: -100000,
  carriedIn: 0,
  available: 150000,
  carryPolicy: 'floor',
  goal: null,
};
const archived: BudgetPlanLineEntry = {
  id: 'archived',
  name: 'Archived',
  sortOrder: 0,
  groupId: null,
  categoryIds: [],
  activeFrom: '2026-01-01',
  activeUntil: '2026-02-01',
};
const cleanup: Array<() => void> = [];
beforeEach(() => {
  vi.resetAllMocks();
});
afterEach(() => cleanup.splice(0).forEach((dispose) => dispose()));

function setup() {
  const props = reactive({
    planId: 'plan-1',
    archivedLines: [archived],
    historyLineIds: new Set(['line-1']),
    selectedIds: ['line-1', 'line-2', 'archived'],
  });
  const queryClient = new QueryClient({ defaultOptions: { mutations: { retry: false } } });
  const invalidate = vi.spyOn(queryClient, 'invalidateQueries');
  const onAddLine = vi.fn();
  const onEdit = vi.fn();
  const onToggleMany = vi.fn();
  const onClearSelection = vi.fn();
  let state!: ReturnType<typeof useBudgetGridActions>;
  const wrapper = mount(
    defineComponent({
      setup() {
        const { t } = useI18n();
        state = useBudgetGridActions({
          props,
          onAddLine,
          onEdit,
          onToggleMany,
          onClearSelection,
          addSuccessNotification: success,
          t,
        });
        return () => null;
      },
    }),
    {
      global: {
        plugins: [
          [VueQueryPlugin, { queryClient }],
          createI18n({ legacy: false, locale: 'en', missingWarn: false, fallbackWarn: false, messages: { en: {} } }),
        ],
      },
    },
  );
  cleanup.push(() => {
    wrapper.unmount();
    queryClient.clear();
  });
  return { state, props, invalidate, onAddLine, onEdit, onToggleMany, onClearSelection };
}

describe('budget grid action ownership', () => {
  it('routes group and line menu actions without issuing writes', () => {
    const { state, onAddLine, onEdit } = setup();
    state.openMenuKey.value = 'group-card-group-1';
    state.pickGroupAction({ group, action: 'addLine' });
    expect(onAddLine).toHaveBeenCalledExactlyOnceWith(group.id);
    expect(state.openMenuKey.value).toBeNull();
    state.pickGroupAction({ group, action: 'edit' });
    expect(state.targetGroup.value).toEqual(group);
    expect(state.isGroupDialogOpen.value).toBe(true);
    state.pickMenuAction({ line, action: 'edit' });
    expect(onEdit).toHaveBeenCalledExactlyOnceWith(line);
    state.pickMenuAction({ line, action: 'delete' });
    expect(state.targetHasHistory.value).toBe(true);
    expect(state.isDeleteOpen.value).toBe(true);
    expect(archiveBudgetPlanLine).not.toHaveBeenCalled();
    expect(deleteBudgetLineGroup).not.toHaveBeenCalled();
  });

  it('deletes a group only once while pending and retains the target for closing motion', async () => {
    const { state, props, invalidate } = setup();
    state.deleteTargetGroup();
    expect(deleteBudgetLineGroup).not.toHaveBeenCalled();
    state.pickGroupAction({ group, action: 'delete' });
    props.planId = 'plan-2';
    const pending = Promise.withResolvers<Awaited<ReturnType<typeof deleteBudgetLineGroup>>>();
    vi.mocked(deleteBudgetLineGroup).mockReturnValueOnce(pending.promise);
    state.deleteTargetGroup();
    try {
      await vi.waitFor(() => {
        expect(state.isDeletingGroup.value).toBe(true);
        expect(deleteBudgetLineGroup).toHaveBeenCalledTimes(1);
      });
      expect(vi.mocked(deleteBudgetLineGroup).mock.calls[0]?.[0]).toEqual({ planId: 'plan-2', groupId: group.id });
      state.deleteTargetGroup();
      expect(deleteBudgetLineGroup).toHaveBeenCalledTimes(1);
      expect(invalidate).not.toHaveBeenCalled();
      expect(state.isGroupDeleteOpen.value).toBe(true);
    } finally {
      pending.resolve(undefined as Awaited<ReturnType<typeof deleteBudgetLineGroup>>);
      await vi.waitFor(() => expect(state.isDeletingGroup.value).toBe(false));
    }
    expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: VUE_QUERY_CACHE_KEYS.budgetPlans });
    expect(success).toHaveBeenCalledExactlyOnceWith('budgetPlans.groups.deleted');
    expect(state.isGroupDeleteOpen.value).toBe(false);
    expect(state.targetGroup.value).toEqual(group);
  });

  it('archives the targeted line and retains confirmation data on failure', async () => {
    const { state, invalidate } = setup();
    state.pickMenuAction({ line, action: 'archive' });
    vi.mocked(archiveBudgetPlanLine).mockRejectedValueOnce(new Error('offline'));
    state.archiveTargetLine();
    await vi.waitFor(() => expect(notify).toHaveBeenCalled());
    await vi.waitFor(() => expect(state.isArchiving.value).toBe(false));
    expect(vi.mocked(archiveBudgetPlanLine).mock.calls[0]?.[0]).toEqual({ planId: 'plan-1', lineId: 'line-1' });
    expect(state.isArchiveOpen.value).toBe(true);
    expect(state.targetLine.value).toEqual(line);
    expect(invalidate).not.toHaveBeenCalled();
    vi.mocked(archiveBudgetPlanLine).mockResolvedValueOnce(undefined as Awaited<ReturnType<typeof archiveBudgetPlanLine>>);
    state.archiveTargetLine();
    await vi.waitFor(() => expect(state.isArchiveOpen.value).toBe(false));
    await vi.waitFor(() => expect(state.isArchiving.value).toBe(false));
    expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: VUE_QUERY_CACHE_KEYS.budgetPlans });
    expect(success).toHaveBeenCalledExactlyOnceWith('budgetPlans.line.archived');
    expect(state.targetLine.value).toEqual(line);
  });

  it.each([false, true])('preserves bulk archive selection and invalidation contract (partial failure=%s)', async (partial) => {
    const { state, invalidate, onToggleMany, onClearSelection } = setup();
    state.isArchiveManyOpen.value = true;
    expect(state.archivableSelectedIds.value).toEqual(['line-1', 'line-2']);
    const mock = vi.mocked(archiveBudgetPlanLine);
    mock.mockResolvedValueOnce(undefined as Awaited<ReturnType<typeof archiveBudgetPlanLine>>);
    if (partial) mock.mockRejectedValueOnce(new Error('offline'));
    else mock.mockResolvedValueOnce(undefined as Awaited<ReturnType<typeof archiveBudgetPlanLine>>);
    state.archiveSelected();
    await vi.waitFor(() => expect(mock).toHaveBeenCalledTimes(2));
    await vi.waitFor(() => expect(state.isArchivingMany.value).toBe(false));
    expect(mock.mock.calls.map(([payload]) => payload)).toEqual([
      { planId: 'plan-1', lineId: 'line-1' },
      { planId: 'plan-1', lineId: 'line-2' },
    ]);
    expect(invalidate).toHaveBeenCalledExactlyOnceWith({ queryKey: VUE_QUERY_CACHE_KEYS.budgetPlans });
    expect(state.isArchiveManyOpen.value).toBe(partial);
    if (partial) {
      expect(onToggleMany).toHaveBeenCalledExactlyOnceWith(['line-1']);
      expect(onClearSelection).not.toHaveBeenCalled();
      expect(notify).toHaveBeenCalledTimes(1);
      expect(success).not.toHaveBeenCalled();
    } else {
      expect(onToggleMany).not.toHaveBeenCalled();
      expect(onClearSelection).toHaveBeenCalledTimes(1);
      expect(success).toHaveBeenCalledTimes(1);
      expect(notify).not.toHaveBeenCalled();
    }
  });
});
