import { describe, expect, it } from 'vitest';

import { filterCategoriesByName } from './combobox-categories.helpers';

const rows = [
  { id: 'a', name: 'Makanan', ancestorIds: [] },
  { id: 'b', name: 'KAFE', ancestorIds: ['a'] },
  { id: 'c', name: 'Kafe susu', ancestorIds: ['a'] },
  { id: 'd', name: 'Café', ancestorIds: [] },
];

describe('category name filtering', () => {
  it.each(['kafe', 'KAFE', ' susu', ' cafe', 'café', '', ' '])('matches legacy search for %j', (query) => {
    const expected = rows.filter((row) => row.name.toLowerCase().includes(query.toLowerCase()));
    const actual = filterCategoriesByName({ categories: rows, query });
    expect(actual).toEqual(expected);
    actual.forEach((row, index) => expect(row).toBe(expected[index]));
    expect(rows.map((row) => row.id)).toEqual(['a', 'b', 'c', 'd']);
  });
});
