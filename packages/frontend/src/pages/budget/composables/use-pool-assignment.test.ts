import type { BudgetPlanPeriodView, BudgetPlanPeriodViewLine } from '@bt/shared/types';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { computed, reactive, ref } from 'vue';

import { buildPoolAssignPayload, buildPoolTakeBackPayload, takeBackCandidates } from '../helpers/assignment';
import { usePoolAssignment } from './use-pool-assignment';
import { useSetAssignment } from './use-set-assignment';

vi.mock('./use-set-assignment', () => ({ useSetAssignment: vi.fn() }));

const makeLine = (lineId: string, poolAssigned: number): BudgetPlanPeriodViewLine => ({
  lineId,
  name: lineId,
  sortOrder: 0,
  groupId: null,
  categoryIds: [],
  assigned: 100.3,
  poolAssigned,
  assignedSource: 'baseline',
  activity: 0,
  carriedIn: 0,
  available: 100.3,
  carryPolicy: 'floor',
  goal: null,
});

function setup(takeBack = false) {
  const props = reactive({
    planId: 'plan-a',
    view: { period: { id: 'period-a' }, lines: [makeLine('a', 100.3), makeLine('b', 0)] } as BudgetPlanPeriodView,
  });
  const candidates = computed(() => takeBackCandidates({ lines: props.view.lines }));
  const mutate = vi.fn();
  const isPending = ref(false);
  let onSuccess: (() => void) | undefined;
  vi.mocked(useSetAssignment).mockImplementation((options) => {
    onSuccess = options?.onSuccess;
    return { mutate, isPending } as unknown as ReturnType<typeof useSetAssignment>;
  });
  const state = usePoolAssignment({
    props,
    getLines: () => (takeBack ? candidates.value : props.view.lines),
    buildPayload: takeBack ? buildPoolTakeBackPayload : buildPoolAssignPayload,
  });
  return { props, state, mutate, isPending, succeed: () => onSuccess?.() };
}

beforeEach(() => vi.resetAllMocks());

describe('pool assignment form dispatch', () => {
  it('uses the current plan, period, selection and exact existing assign payload', () => {
    const { props, state, mutate } = setup();
    state.isOpen.value = true;
    state.lineId.value = 'a';
    state.amount.value = 0.2;
    props.planId = 'plan-b';
    props.view.period.id = 'period-b';
    state.submit();
    expect(mutate).toHaveBeenCalledExactlyOnceWith({
      planId: 'plan-b',
      periodId: 'period-b',
      lineId: 'a',
      payload: { scope: 'this_period', amount: 100.5 },
    });
    expect(state.isOpen.value).toBe(true);
  });

  it('keeps take-back eligibility and full-return-to-zero separate from assign', () => {
    const { state, mutate } = setup(true);
    state.lineId.value = 'b';
    state.amount.value = 0.2;
    state.submit();
    expect(mutate).not.toHaveBeenCalled();
    state.lineId.value = 'a';
    state.amount.value = 100.31;
    state.submit();
    expect(mutate).not.toHaveBeenCalled();
    state.amount.value = 100.3;
    state.submit();
    expect(mutate).toHaveBeenCalledExactlyOnceWith({
      planId: 'plan-a',
      periodId: 'period-a',
      lineId: 'a',
      payload: { scope: 'this_period', amount: 0 },
    });
  });

  it('blocks pending, invalid and removed lines; permits retry without closing the draft', () => {
    const { props, state, mutate, isPending, succeed } = setup();
    state.isOpen.value = true;
    state.lineId.value = 'a';
    for (const amount of [null, 0, -1]) {
      state.amount.value = amount;
      state.submit();
    }
    state.amount.value = 10;
    isPending.value = true;
    state.submit();
    isPending.value = false;
    props.view.lines = [];
    state.submit();
    expect(mutate).not.toHaveBeenCalled();
    props.view.lines = [makeLine('a', 100.3)];
    state.submit();
    expect(state.isOpen.value).toBe(true);
    // No success callback on failure; the original draft remains retryable.
    state.submit();
    expect(mutate).toHaveBeenCalledTimes(2);
    expect(state.amount.value).toBe(10);
    succeed();
    expect(state.isOpen.value).toBe(false);
  });

  it('owns independent state for each popover', () => {
    const assign = setup();
    const fix = setup(true);
    assign.state.isOpen.value = true;
    assign.state.lineId.value = 'a';
    assign.state.amount.value = 5;
    expect(fix.state.isOpen.value).toBe(false);
    expect(fix.state.lineId.value).toBeNull();
    expect(fix.state.amount.value).toBeNull();
  });
});
