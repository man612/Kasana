import type { BudgetPlanPeriodView, BudgetPlanPeriodViewLine, RecordId } from '@bt/shared/types';
import { effectScope, nextTick, ref } from 'vue';

import { useBudgetPeriodRows } from './use-budget-period-rows';
import { useBudgetSelectionPanel } from './use-budget-selection-panel';

const line = (lineId: string, groupId: string | null, available: number): BudgetPlanPeriodViewLine => ({
  lineId,
  name: lineId,
  sortOrder: 0,
  groupId,
  categoryIds: [],
  assigned: available,
  poolAssigned: available,
  assignedSource: 'override',
  activity: 0,
  carriedIn: 0,
  available,
  carryPolicy: 'floor',
  goal: null,
});
const makeView = (): BudgetPlanPeriodView => ({
  period: { id: 'period', startDate: '2026-12-01', endDate: '2027-01-01', isCurrent: true },
  header: { totalAssigned: 150000, totalActivity: 0, totalAvailable: 150000, totalCarriedIn: 0 },
  groups: [{ id: 'bills' as RecordId, name: 'Tagihan', sortOrder: 0 }],
  lines: [line('rent', 'bills', 100000), line('misc', null, 50000)],
  pool: null,
  unbudgeted: [],
  goals: null,
  coverage: null,
});
let scope: ReturnType<typeof effectScope>;
beforeEach(() => {
  scope = effectScope();
});
afterEach(() => scope.stop());

function setup(narrow = true) {
  const view = ref<BudgetPlanPeriodView | undefined>(makeView());
  const isNarrow = ref(narrow);
  const panelOpen = ref(false);
  const { state, orderedLineIds } = scope.run(() => {
    const rows = useBudgetPeriodRows({ view });
    return {
      state: useBudgetSelectionPanel({ view, orderedLineIds: rows.orderedLineIds, isNarrow, panelOpen }),
      ...rows,
    };
  })!;
  return { state, orderedLineIds, view, isNarrow, panelOpen };
}

describe('budget selection panel ownership', () => {
  it('keeps visible order and base-currency totals while opening the narrow drawer', () => {
    const { state, orderedLineIds, panelOpen } = setup();
    expect(orderedLineIds.value).toEqual(['misc', 'rent']);
    expect(state.panelTabAvailable.value).toBe(150000);
    state.toggleLine({ lineId: 'misc' });
    expect(state.isPanelSheetOpen.value).toBe(true);
    expect(panelOpen.value).toBe(false);
    expect(state.selectedLine.value?.lineId).toBe('misc');
    expect(state.selectionAvailable.value).toBe(50000);
    state.selection.toggle({ lineId: 'rent' });
    expect(state.selectedLine.value).toBeUndefined();
    expect(state.selectionAvailable.value).toBe(150000);
  });

  it('clears ordinary selection on drawer close but retains it in select mode', async () => {
    const { state } = setup();
    state.toggleLine({ lineId: 'rent' });
    await nextTick();
    state.isPanelSheetOpen.value = false;
    await nextTick();
    expect(state.selection.count.value).toBe(0);
    state.selectMode.value = true;
    state.toggleLine({ lineId: 'rent' });
    await nextTick();
    state.isPanelSheetOpen.value = false;
    await nextTick();
    expect(state.selection.selectedIds.value).toEqual(['rent']);
    state.exitSelectMode();
    expect(state.selection.count.value).toBe(0);
    expect(state.selectMode.value).toBe(false);
  });

  it('opens overview without selection except in select mode', () => {
    const { state } = setup();
    state.selection.select({ lineId: 'misc' });
    state.openOverviewSheet();
    expect(state.selection.count.value).toBe(0);
    expect(state.isPanelSheetOpen.value).toBe(true);
    state.selectMode.value = true;
    state.selection.select({ lineId: 'misc' });
    state.openOverviewSheet();
    expect(state.selection.selectedIds.value).toEqual(['misc']);
  });

  it('switches to desktop panel and responds to view changes without changing assignments', async () => {
    const { state, isNarrow, panelOpen, view } = setup();
    state.selectMode.value = true;
    isNarrow.value = false;
    await nextTick();
    expect(state.selectMode.value).toBe(false);
    state.toggleLine({ lineId: 'rent' });
    expect(panelOpen.value).toBe(true);
    expect(state.isPanelSheetOpen.value).toBe(false);
    view.value = { ...makeView(), lines: [line('rent', 'bills', 200000)] };
    expect(state.selectionAvailable.value).toBe(200000);
    expect(view.value.lines[0]?.assigned).toBe(200000);
    state.togglePanel();
    expect(panelOpen.value).toBe(false);
    view.value = undefined;
    expect(state.selection.count.value).toBe(0);
    expect(state.panelTabAvailable.value).toBe(0);
  });
});
