import type { BudgetPlanPeriodView, BudgetPlanPeriodViewLine, RecordId } from '@bt/shared/types';
import { effectScope, type MaybeRefOrGetter, nextTick, ref } from 'vue';

import { useBudgetGridSections } from './use-budget-grid-sections';
import { useBudgetPeriodRows } from './use-budget-period-rows';

const useSectionsForView = ({
  view,
  planId,
}: {
  view: MaybeRefOrGetter<BudgetPlanPeriodView>;
  planId: MaybeRefOrGetter<string>;
}) => useBudgetGridSections({ groupedRows: useBudgetPeriodRows({ view }).groupedRows, planId });

const line = (
  lineId: string,
  groupId: string | null,
  assigned: number,
  activity: number,
): BudgetPlanPeriodViewLine => ({
  lineId,
  name: lineId,
  sortOrder: 0,
  groupId,
  categoryIds: [],
  assigned,
  poolAssigned: assigned,
  assignedSource: 'override',
  activity,
  carriedIn: 0,
  available: assigned + activity,
  carryPolicy: 'floor',
  goal: null,
});

const makeView = (): BudgetPlanPeriodView => ({
  period: { id: 'period', startDate: '2026-12-01', endDate: '2027-01-01', isCurrent: true },
  header: { totalAssigned: 0, totalActivity: 0, totalAvailable: 0, totalCarriedIn: 0 },
  groups: [
    { id: 'bills' as RecordId, name: 'Tagihan', sortOrder: 0 },
    { id: 'empty' as RecordId, name: 'Kosong', sortOrder: 1 },
  ],
  lines: [
    line('rent', 'bills', 1500000, -1000000),
    line('misc', null, 50000, -10000),
    line('power', 'bills', 125000, -150000),
    line('orphan', 'missing', 10000, 0),
  ],
  pool: null,
  unbudgeted: [],
  goals: null,
  coverage: null,
});

let scope: ReturnType<typeof effectScope>;
beforeEach(() => {
  localStorage.clear();
  scope = effectScope();
});
afterEach(() => scope.stop());

describe('budget grid section ownership', () => {
  it('preserves row order, unknown group fallback, empty groups and base-currency totals', () => {
    const state = scope.run(() => useSectionsForView({ view: makeView(), planId: 'sections' }))!;
    expect(state.sections.value.ungrouped.map((row) => row.lineId)).toEqual(['misc', 'orphan']);
    expect(state.sections.value.groups.map(({ group, lines }) => [group.id, lines.map((row) => row.lineId)])).toEqual([
      ['bills', ['rent', 'power']],
      ['empty', []],
    ]);
    expect(state.sections.value.groups.map(({ totals }) => totals)).toEqual([
      { carriedIn: 0, assigned: 1625000, activity: -1150000, available: 475000 },
      { carriedIn: 0, assigned: 0, activity: 0, available: 0 },
    ]);
  });

  it('recomputes on view replacement without rewriting assignment or goal values', () => {
    const view = ref(makeView());
    const state = scope.run(() => useSectionsForView({ view, planId: 'reactive' }))!;
    const newLine = line('new', 'bills', 20000, -30000);
    view.value = { ...makeView(), lines: [newLine] };
    expect(state.sections.value.groups[0]!.totals.available).toBe(-10000);
    expect(state.sections.value.groups[0]!.lines).toEqual([newLine]);
    expect(view.value.lines).toEqual([newLine]);
    expect(state.sections.value.ungrouped).toEqual([]);
  });

  it('shares collapse-all and single-group controls and scopes storage to the current plan', async () => {
    const planId = ref('first');
    const state = scope.run(() => useSectionsForView({ view: makeView(), planId }))!;
    expect(state.areAllCollapsed.value).toBe(false);
    state.toggleGroup({ groupId: 'bills' });
    expect(state.areAllCollapsed.value).toBe(false);
    state.toggleAllGroups();
    await nextTick();
    expect(state.areAllCollapsed.value).toBe(true);
    expect(JSON.parse(localStorage.getItem('budget-plan:first:collapsed-groups')!)).toEqual(['bills', 'empty']);
    planId.value = 'second';
    await nextTick();
    expect(state.areAllCollapsed.value).toBe(false);
    expect(state.collapsedIds.value.size).toBe(0);
    planId.value = 'first';
    await nextTick();
    expect(state.areAllCollapsed.value).toBe(true);
    state.toggleAllGroups();
    expect(state.collapsedIds.value.size).toBe(0);
  });

  it('does not report every group collapsed when there are no groups', () => {
    const state = scope.run(() => useSectionsForView({ view: { ...makeView(), groups: [] }, planId: 'none' }))!;
    expect(state.areAllCollapsed.value).toBe(false);
    state.toggleAllGroups();
    expect(state.collapsedIds.value.size).toBe(0);
    expect(state.sections.value.ungrouped).toHaveLength(4);
  });
});
