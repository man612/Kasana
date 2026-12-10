import { describe, expect, it } from 'vitest';

import { sanitizeColumnOrder, toggleColumnVisibility } from './table-column-preferences';

describe.each([
  ['amount', 'payee', 'date'],
  ['price', 'security', 'market'],
] as const)('column preference registry %s/%s/%s', (first, second, last) => {
  const defaults = [first, second, last];
  const isKnownColumnId = (id: string): id is (typeof defaults)[number] => defaults.some((x) => x === id);

  it('keeps the known order and repeats, drops obsolete IDs, then appends missing defaults in registry order', () => {
    expect(sanitizeColumnOrder({ storedOrder: [last, 'retired', last], defaults, isKnownColumnId })).toEqual([
      last,
      last,
      first,
      second,
    ]);
  });

  it('does not persist invalid edits or hide the last visible column', () => {
    const visible = [first];
    expect(toggleColumnVisibility({ id: 'retired', visible, isKnownColumnId })).toBeNull();
    expect(toggleColumnVisibility({ id: first, visible, isKnownColumnId })).toBeNull();
    expect(toggleColumnVisibility({ id: second, visible, isKnownColumnId })).toEqual([first, second]);
    expect(toggleColumnVisibility({ id: first, visible: [first, last], isKnownColumnId })).toEqual([last]);
    expect(visible).toEqual([first]);
  });
});
