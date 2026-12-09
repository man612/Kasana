import { describe, expect, it } from 'vitest';

import { createTransferSuggestionState } from './transfer-suggestion-state';

const item = (id: string, incomes: string[]) => ({
  expense: { id },
  matches: incomes.map((income) => ({ transaction: { id: income }, confidence: 80 })),
});
const box = <T>(value: T) => ({ value });
const setup = ({
  rows = [item('a', ['x', 'y']), item('b', ['x']), item('c', ['z'])],
  total = 12,
  offset = 3,
  selected = 2,
} = {}) => {
  const state = { items: box(rows), total: box(total), offset: box(offset), selected: box(selected) };
  return { ...state, ...createTransferSuggestionState(state) };
};

describe('transfer suggestion optimistic state', () => {
  it('links an expense and removes the consumed income from every remaining row', () => {
    const state = setup();
    const original = state.items.value;
    const previous = state.apply({ action: 'link', expenseId: 'a', incomeId: 'x' });
    expect(state.items.value).toEqual([item('c', ['z'])]);
    expect([state.total.value, state.offset.value, state.selected.value]).toEqual([10, 1, 0]);
    expect(previous.items).toBe(original);
    expect(original).toEqual([item('a', ['x', 'y']), item('b', ['x']), item('c', ['z'])]);
    state.restore(previous);
    expect(state.items.value).toBe(original);
    expect([state.total.value, state.offset.value, state.selected.value]).toEqual([12, 3, 2]);
  });

  it('skips just one pair without consuming the same income in other rows', () => {
    const state = setup();
    const original = state.items.value;
    const previous = state.apply({ action: 'skip', expenseId: 'a', incomeId: 'x' });
    expect(state.items.value).toEqual([item('a', ['y']), item('b', ['x']), item('c', ['z'])]);
    expect(state.items.value[1]).toBe(original[1]);
    expect([state.total.value, state.offset.value, state.selected.value]).toEqual([12, 3, 2]);
    state.restore(previous);
    expect(state.items.value).toBe(original);
  });

  it('decrements once when skip removes the last match, and restores on failure', () => {
    const state = setup();
    const original = state.items.value;
    const previous = state.apply({ action: 'skip', expenseId: 'b', incomeId: 'x' });
    expect(state.items.value).toEqual([item('a', ['x', 'y']), item('c', ['z'])]);
    expect([state.total.value, state.offset.value, state.selected.value]).toEqual([11, 2, 1]);
    state.restore(previous);
    expect(state.items.value).toBe(original);
    expect([state.total.value, state.offset.value, state.selected.value]).toEqual([12, 3, 2]);
  });

  it.each(['link', 'skip'] as const)('clamps counters and selection to zero for %s', (action) => {
    const state = setup({ rows: [item('a', ['x'])], total: 0, offset: 0, selected: 0 });
    state.apply({ action, expenseId: 'a', incomeId: 'x' });
    expect(state.items.value).toEqual([]);
    expect([state.total.value, state.offset.value, state.selected.value]).toEqual([0, 0, 0]);
  });

  it('keeps the selected index when it still fits and preserves surviving match metadata', () => {
    const state = setup({ selected: 0 });
    const remainingMatch = state.items.value[2]!.matches[0];
    state.apply({ action: 'link', expenseId: 'a', incomeId: 'x' });
    expect(state.selected.value).toBe(0);
    expect(state.items.value[0]!.matches[0]).toBe(remainingMatch);
  });

  it('does not change anything when an error has no optimistic snapshot', () => {
    const state = setup();
    const original = state.items.value;
    state.restore(undefined);
    expect(state.items.value).toBe(original);
    expect([state.total.value, state.offset.value, state.selected.value]).toEqual([12, 3, 2]);
  });
});
