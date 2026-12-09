type ScanItem = {
  expense: { id: string };
  matches: { transaction: { id: string } }[];
};

type Value<T> = { value: T };
type Snapshot<T> = { items: T[]; total: number; offset: number; selected: number };
type Action = { expenseId: string; incomeId: string; action: 'link' | 'skip' };

/** Owns only the local optimistic scan state. API calls, dialogs and rescans stay with the caller. */
export const createTransferSuggestionState = <T extends ScanItem>({
  items,
  total,
  offset,
  selected,
}: {
  items: Value<T[]>;
  total: Value<number>;
  offset: Value<number>;
  selected: Value<number>;
}) => {
  const snapshot = (): Snapshot<T> => ({
    items: items.value,
    total: total.value,
    offset: offset.value,
    selected: selected.value,
  });

  const apply = ({ expenseId, incomeId, action }: Action): Snapshot<T> => {
    const previous = snapshot();
    // Linking consumes both transactions; skipping dismisses only this pair.
    const candidates = action === 'link' ? items.value.filter((item) => item.expense.id !== expenseId) : items.value;
    items.value = candidates
      .map((item) => {
        if (action === 'skip' && item.expense.id !== expenseId) return item;
        return { ...item, matches: item.matches.filter((match) => match.transaction.id !== incomeId) };
      })
      .filter((item) => item.matches.length > 0);

    const removed = previous.items.length - items.value.length;
    if (action === 'link' || removed > 0) {
      // Preserve the existing skip policy: one dismissed expense can decrement the count once.
      const count = action === 'link' ? removed : 1;
      total.value = Math.max(0, total.value - count);
      offset.value = Math.max(0, offset.value - count);
    }
    if (selected.value >= items.value.length) {
      selected.value = Math.max(0, items.value.length - 1);
    }
    return previous;
  };

  const restore = (previous: Snapshot<T> | undefined) => {
    if (!previous) return;
    items.value = previous.items;
    total.value = previous.total;
    offset.value = previous.offset;
    selected.value = previous.selected;
  };

  return { apply, restore };
};
