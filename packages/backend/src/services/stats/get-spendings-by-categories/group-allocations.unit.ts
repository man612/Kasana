import { TRANSACTION_TYPES, type RecordId } from '@bt/shared/types';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { getAccessibleCategoryMap } from '@services/categories/get-accessible-category-map.service';

import { computeCategoryAllocations, type CategoryAllocationLeg } from '../category-allocation';
import { getExpensesHistory } from '../get-expenses-history';
import { getSpendingsByCategories } from './index';

jest.mock('@services/common/with-transaction', () => ({ withTransaction: (handler: unknown) => handler }));
jest.mock('@services/categories/get-accessible-category-map.service', () => ({ getAccessibleCategoryMap: jest.fn() }));
jest.mock('../category-allocation', () => ({ computeCategoryAllocations: jest.fn() }));
jest.mock('../get-expenses-history', () => ({ getExpensesHistory: jest.fn() }));
// This suite exercises the single-period path; monthly bucket generation is independent.
jest.mock('../utils', () => ({}));

const categories = [
  { id: 'root' as RecordId, name: 'Root', color: '#123456', parentId: null },
  { id: 'visible' as RecordId, name: 'Visible', color: '#111111', parentId: 'root' as RecordId },
  { id: 'hidden' as RecordId, name: 'Hidden', color: '#222222', parentId: 'root' as RecordId },
  { id: 'hidden-child' as RecordId, name: 'Hidden child', color: '#333333', parentId: 'hidden' as RecordId },
  { id: 'other' as RecordId, name: 'Other', color: '#444444', parentId: null },
  { id: 'refund-only' as RecordId, name: 'Refund only', color: '#555555', parentId: null },
];

const leg = (categoryId: string | null, cents: number): CategoryAllocationLeg => ({
  categoryId,
  cents,
  transactionType: TRANSACTION_TYPES.expense,
  time: new Date('2024-02-29T13:00:00Z'),
});

describe('getSpendingsByCategories allocation groups', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    jest.mocked(getAccessibleCategoryMap).mockResolvedValue({
      categories,
      byId: new Map(categories.map((category) => [category.id, category])),
    });
    jest.mocked(getExpensesHistory).mockResolvedValue([]);
  });

  it('routes both signs to the nearest selected ancestor and drops hidden, uncategorized and unselected legs', async () => {
    jest.mocked(computeCategoryAllocations).mockResolvedValue({
      base: [leg('visible', 125), leg('hidden-child', 90), leg('other', 200), leg(null, 800)],
      refunds: [leg('visible', -25), leg('hidden-child', -50), leg('other', -80), leg(null, -100)],
    });
    const params = {
      userId: 42,
      categoryIds: ['root'],
      excludedCategoryIds: ['hidden'],
      transactionType: TRANSACTION_TYPES.expense,
    };

    expect(await getSpendingsByCategories(params)).toStrictEqual({
      root: { amount: 100, name: 'Root', color: '#123456' },
    });
    expect(getExpensesHistory).toHaveBeenCalledWith(params);
    expect(getAccessibleCategoryMap).toHaveBeenCalledWith({ userId: 42 });
    expect(computeCategoryAllocations).toHaveBeenCalledWith({
      transactions: [],
      applyRefunds: true,
      refundSide: TRANSACTION_TYPES.expense,
    });
  });

  it('keeps root spending nonnegative and omits groups that only received refunds', async () => {
    jest.mocked(computeCategoryAllocations).mockResolvedValue({
      base: [leg('visible', 25), leg('other', 75)],
      refunds: [leg('visible', -75), leg('refund-only', -55)],
    });

    expect(await getSpendingsByCategories({ userId: 42 })).toStrictEqual({
      root: { amount: 0, name: 'Root', color: '#123456' },
      other: { amount: 75, name: 'Other', color: '#444444' },
    });
  });
});
