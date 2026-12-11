import type { BudgetPlanLineEntry, BudgetPlanPeriodViewLine } from '@bt/shared/types';
import { ref } from 'vue';

import { useBudgetLineDialog } from './use-budget-line-dialog';

const viewLine: BudgetPlanPeriodViewLine = {
  lineId: 'line-1',
  name: 'Period name',
  sortOrder: 0,
  groupId: 'old-group',
  categoryIds: ['old-category'],
  assigned: 250000,
  poolAssigned: 250000,
  assignedSource: 'override',
  activity: -100000,
  carriedIn: 0,
  available: 150000,
  carryPolicy: 'floor',
  goal: null,
};

const entry: BudgetPlanLineEntry = {
  id: 'line-1',
  name: 'Current name',
  groupId: 'current-group',
  categoryIds: ['current-category'],
  sortOrder: 1,
  activeFrom: '2026-12-01',
  activeUntil: null,
};

describe('budget line dialog ownership', () => {
  it('opens an ungrouped new line and clears stale editor inputs', () => {
    const state = useBudgetLineDialog({ lines: [entry] });
    state.openLineDialog({ line: viewLine, groupId: 'old-group', categoryIds: ['old-category'] });
    state.isLineDialogOpen.value = false;
    state.openLineDialog({});
    expect(state.isLineDialogOpen.value).toBe(true);
    expect(state.lineToEdit.value).toBeUndefined();
    expect(state.lineGroupId.value).toBeNull();
    expect(state.lineCategoryIds.value).toEqual([]);
  });

  it('retains group and category prefills from grid and unbudgeted entry points', () => {
    const state = useBudgetLineDialog({ lines: [] });
    state.openLineDialog({ groupId: 'bills' });
    expect(state.lineGroupId.value).toBe('bills');
    expect(state.lineCategoryIds.value).toEqual([]);
    expect(state.lineToEdit.value).toBeUndefined();
    state.openLineDialog({ categoryIds: ['unbudgeted'] });
    expect(state.lineGroupId.value).toBeNull();
    expect(state.lineCategoryIds.value).toEqual(['unbudgeted']);
  });

  it('uses current plan metadata for edits and reacts to later plan data', () => {
    const lines = ref<BudgetPlanLineEntry[] | undefined>();
    const state = useBudgetLineDialog({ lines });
    state.openLineDialog({ line: viewLine });
    expect(state.lineToEdit.value).toEqual({
      id: viewLine.lineId,
      name: viewLine.name,
      groupId: viewLine.groupId,
      categoryIds: viewLine.categoryIds,
    });
    lines.value = [entry];
    state.openLineDialog({ line: viewLine });
    expect(state.lineToEdit.value).toEqual(entry);
    expect(state.isLineDialogOpen.value).toBe(true);
    expect(viewLine.assigned).toBe(250000);
    expect(viewLine.available).toBe(150000);
  });

  it('falls back to period metadata when the current plan lacks the line', () => {
    const state = useBudgetLineDialog({ lines: [{ ...entry, id: 'another-line' }] });
    state.openLineDialog({ line: viewLine });
    expect(state.lineToEdit.value).toEqual({
      id: 'line-1',
      name: 'Period name',
      groupId: 'old-group',
      categoryIds: ['old-category'],
    });
  });
});
