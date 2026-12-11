import type { FormattedCategory } from '@/common/types';
import { CATEGORY_TYPES, type RecordId } from '@bt/shared/types';
import { describe, expect, it } from 'vitest';

import { flattenCategories, flattenCategoryTree, sortInternalLast } from './combobox-categories.helpers';

const category = ({
  id,
  name,
  type = CATEGORY_TYPES.custom,
  subCategories = [],
}: {
  id: string;
  name: string;
  type?: CATEGORY_TYPES;
  subCategories?: FormattedCategory[];
}): FormattedCategory => ({
  id: id as RecordId,
  key: null,
  name,
  color: '#000',
  icon: null,
  parentId: null,
  type,
  userId: 1,
  defaultTagIds: [],
  applyDefaultTagsOnAiCategorization: false,
  subCategories,
});

describe('shared category traversal', () => {
  it('preserves picker order, hierarchy and the exact single-select row shape without mutating input', () => {
    const roots = [
      category({ id: 'internal', name: 'Transfer', type: CATEGORY_TYPES.internal }),
      category({
        id: 'food',
        name: 'Makanan',
        subCategories: [category({ id: 'cafe', name: 'Kafe', subCategories: [category({ id: 'tea', name: 'Teh' })] })],
      }),
      category({ id: 'rent', name: 'Sewa' }),
    ];
    const before = structuredClone(roots);
    const rows = flattenCategoryTree({ categories: sortInternalLast({ roots }) });
    expect(
      rows.map(({ id, depth, rootParentId, rootParentName }) => [id, depth, rootParentId, rootParentName]),
    ).toEqual([
      ['food', 0, 'food', 'Makanan'],
      ['cafe', 1, 'food', 'Makanan'],
      ['tea', 2, 'food', 'Makanan'],
      ['rent', 0, 'rent', 'Sewa'],
      ['internal', 0, 'internal', 'Transfer'],
    ]);
    expect(rows.every((row) => !('descendantIds' in row))).toBe(true);
    expect(roots).toEqual(before);
    const multi = flattenCategories({ categories: sortInternalLast({ roots }) });
    expect(multi.map(({ descendantIds: _descendantIds, ...row }) => row)).toEqual(rows);
    expect(multi.map(({ descendantIds }) => descendantIds)).toEqual([['cafe', 'tea'], ['tea'], [], [], []]);
  });

  it('preserves explicit root/depth metadata and an empty tree', () => {
    const leaf = category({ id: 'tea', name: 'Teh' });
    expect(flattenCategoryTree({ categories: [] })).toEqual([]);
    expect(flattenCategoryTree({ categories: [leaf], depth: 3, rootParent: { id: 'food', name: 'Makanan' } })).toEqual([
      { ...leaf, depth: 3, rootParentId: 'food', rootParentName: 'Makanan' },
    ]);
  });
});
