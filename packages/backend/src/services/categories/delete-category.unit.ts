import type { RecordId } from '@bt/shared/types';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { ConflictError } from '@js/errors';
import * as Categories from '@models/categories.model';
import TrackerCategories from '@models/tracker-categories.model';
import TrackerLineCategories from '@models/tracker-line-categories.model';
import TrackerLines from '@models/tracker-lines.model';
import TransactionTemplates from '@models/transaction-templates.model';
import { updateTransactions } from '@models/transactions-query';
import { mergeLinesOnCategoryDelete } from '@services/budget-plans/merge-lines-on-category-delete';
import { disableEmptyTrackerRules } from '@services/trackers/rules/disable-empty-tracker-rules';
import { pauseAutomationsReferencing, rewriteAutomationRef } from '@services/transaction-automations/references';
import { repointSplits } from '@services/transactions/splits/repoint-splits';
import { Op } from 'sequelize';

import { countCategoryTransactions } from './count-category-transactions';
import { deleteCategory } from './delete-category';

jest.mock('@models/categories.model', () => ({
  __esModule: true,
  default: { findOne: jest.fn() },
  deleteCategory: jest.fn(),
}));
jest.mock('@models/tracker-categories.model', () => ({
  __esModule: true,
  default: { findAll: jest.fn(), update: jest.fn() },
}));
jest.mock('@models/tracker-line-categories.model', () => ({
  __esModule: true,
  default: { findAll: jest.fn(), update: jest.fn() },
}));
jest.mock('@models/tracker-lines.model', () => ({
  __esModule: true,
  default: { destroy: jest.fn() },
}));
jest.mock('@models/transaction-templates.model', () => ({
  __esModule: true,
  default: { update: jest.fn() },
}));
jest.mock('@models/transactions-query', () => ({ updateTransactions: jest.fn() }));
jest.mock('@services/budget-plans/merge-lines-on-category-delete', () => ({ mergeLinesOnCategoryDelete: jest.fn() }));
jest.mock('@services/common/with-transaction', () => ({
  withTransaction: <T extends (...args: never[]) => unknown>(fn: T) => fn,
}));
jest.mock('@services/trackers/rules/disable-empty-tracker-rules', () => ({ disableEmptyTrackerRules: jest.fn() }));
jest.mock('@services/transaction-automations/references', () => ({
  pauseAutomationsReferencing: jest.fn(),
  rewriteAutomationRef: jest.fn(),
}));
jest.mock('@services/transactions/splits/repoint-splits', () => ({ repointSplits: jest.fn() }));
jest.mock('./count-category-transactions', () => ({ countCategoryTransactions: jest.fn() }));

const categoryId = '11111111-1111-4111-8111-111111111111' as RecordId;
const replacementCategoryId = '22222222-2222-4222-8222-222222222222' as RecordId;
const userId = 42;
const category = { id: categoryId, name: 'Removed category' };
const readCategories = jest.mocked(Categories.default.findOne);
const readTrackerLines = jest.mocked(TrackerLineCategories.findAll);
const readRuleCategories = jest.mocked(TrackerCategories.findAll);

beforeEach(() => {
  jest.resetAllMocks();
  readCategories.mockResolvedValueOnce(category as never).mockResolvedValueOnce(null);
  jest.mocked(countCategoryTransactions).mockResolvedValue(0);
  readTrackerLines.mockResolvedValue([]);
  readRuleCategories.mockResolvedValue([]);
});

describe('category deletion tracker references', () => {
  it('repoints tracker lines and rule memberships without colliding with existing replacement rows', async () => {
    readCategories.mockResolvedValueOnce({ id: replacementCategoryId } as never);
    jest.mocked(countCategoryTransactions).mockResolvedValue(2);
    readTrackerLines
      .mockResolvedValueOnce([{ lineId: 'repoint' }, { lineId: 'already-tracked' }] as never)
      .mockResolvedValueOnce([{ lineId: 'already-tracked' }] as never);
    readRuleCategories.mockResolvedValueOnce([{ trackerId: 'rule-already-tracked' }] as never);

    await deleteCategory({ categoryId, replaceWithCategoryId: replacementCategoryId, userId });

    expect(updateTransactions).toHaveBeenCalledWith({
      values: { categoryId: replacementCategoryId },
      where: { categoryId },
      planned: 'include',
      access: { creator: userId },
      balanceAdjustments: 'include',
      paranoid: false,
    });
    expect(repointSplits).toHaveBeenCalledWith({ from: categoryId, to: replacementCategoryId });
    expect(rewriteAutomationRef).toHaveBeenCalledWith({
      userId,
      refType: 'category',
      from: categoryId,
      to: replacementCategoryId,
    });
    expect(TransactionTemplates.update).toHaveBeenCalledWith(
      { categoryId: replacementCategoryId },
      { where: { userId, categoryId } },
    );
    expect(readTrackerLines).toHaveBeenNthCalledWith(2, {
      where: { lineId: { [Op.in]: ['repoint', 'already-tracked'] }, categoryId: replacementCategoryId },
      attributes: ['lineId'],
    });
    expect(TrackerLineCategories.update).toHaveBeenCalledWith(
      { categoryId: replacementCategoryId },
      { where: { categoryId, lineId: { [Op.in]: ['repoint'] } } },
    );
    expect(TrackerCategories.update).toHaveBeenCalledWith(
      { categoryId: replacementCategoryId },
      { where: { categoryId, trackerId: { [Op.notIn]: ['rule-already-tracked'] } } },
    );
    expect(TrackerLines.destroy).not.toHaveBeenCalled();

    const order = [
      mergeLinesOnCategoryDelete,
      TrackerLineCategories.update,
      TrackerCategories.update,
      Categories.deleteCategory,
      disableEmptyTrackerRules,
    ].map((operation) => jest.mocked(operation).mock.invocationCallOrder[0]);
    expect(order).toEqual(order.toSorted((a, b) => a! - b!));
    expect(order.every((step) => step !== undefined)).toBe(true);
  });

  it('deletes only emptied tracker lines and lets the category deletion cascade rule memberships', async () => {
    readTrackerLines
      .mockResolvedValueOnce([{ lineId: 'emptied' }, { lineId: 'survives' }] as never)
      .mockResolvedValueOnce([{ lineId: 'survives' }] as never);

    await deleteCategory({ categoryId, userId });

    expect(pauseAutomationsReferencing).toHaveBeenCalledWith({
      userId,
      refType: 'category',
      refId: categoryId,
      label: category.name,
    });
    expect(readTrackerLines).toHaveBeenNthCalledWith(2, {
      where: { lineId: { [Op.in]: ['emptied', 'survives'] }, categoryId: { [Op.ne]: categoryId } },
      attributes: ['lineId'],
    });
    expect(TrackerLines.destroy).toHaveBeenCalledWith({ where: { id: { [Op.in]: ['emptied'] } } });
    expect(TrackerLineCategories.update).not.toHaveBeenCalled();
    expect(readRuleCategories).not.toHaveBeenCalled();
    expect(TrackerCategories.update).not.toHaveBeenCalled();
    const order = [TrackerLines.destroy, Categories.deleteCategory, disableEmptyTrackerRules].map(
      (operation) => jest.mocked(operation).mock.invocationCallOrder[0],
    );
    expect(order).toEqual(order.toSorted((a, b) => a! - b!));
    expect(order.every((step) => step !== undefined)).toBe(true);
  });

  it('still repoints rule memberships when no tracker lines referenced the category', async () => {
    readCategories.mockResolvedValueOnce({ id: replacementCategoryId } as never);

    await deleteCategory({ categoryId, replaceWithCategoryId: replacementCategoryId, userId });

    expect(readTrackerLines).toHaveBeenCalledTimes(1);
    expect(TrackerLineCategories.update).not.toHaveBeenCalled();
    expect(TrackerCategories.update).toHaveBeenCalledTimes(1);
  });

  it('does not touch tracker references or delete while category transactions still require a replacement', async () => {
    jest.mocked(countCategoryTransactions).mockResolvedValue(1);

    await expect(deleteCategory({ categoryId, userId })).rejects.toBeInstanceOf(ConflictError);

    expect(readTrackerLines).not.toHaveBeenCalled();
    expect(readRuleCategories).not.toHaveBeenCalled();
    expect(mergeLinesOnCategoryDelete).not.toHaveBeenCalled();
    expect(Categories.deleteCategory).not.toHaveBeenCalled();
    expect(disableEmptyTrackerRules).not.toHaveBeenCalled();
  });
});
