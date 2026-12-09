import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { NotFoundError } from '@js/errors';
import TransactionGroups from '@models/transaction-groups.model';

import { findOwnedTransactionGroup } from './find-owned-transaction-group';

jest.mock('@models/transaction-groups.model', () => ({ __esModule: true, default: { findOne: jest.fn() } }));
jest.mock('@i18n/index', () => ({ t: ({ key }: { key: string }) => key }));

const id = '00000000-0000-4000-8000-000000000001';
const userId = 10;
const findOne = jest.mocked(TransactionGroups.findOne);

describe('findOwnedTransactionGroup', () => {
  beforeEach(() => {
    findOne.mockReset();
  });

  it('requires both identifiers without loading transactions by default', async () => {
    const group = { id, userId } as TransactionGroups;
    findOne.mockResolvedValue(group);
    await expect(findOwnedTransactionGroup({ id, userId })).resolves.toBe(group);
    expect(findOne).toHaveBeenCalledTimes(1);
    expect(findOne).toHaveBeenCalledWith({ where: { id, userId } });
  });

  it('forwards the caller-supplied include without replacing the owner predicate', async () => {
    const include = ['transactions'];
    const group = { id, userId } as TransactionGroups;
    findOne.mockResolvedValue(group);
    await expect(findOwnedTransactionGroup({ id, userId, include })).resolves.toBe(group);
    expect(findOne).toHaveBeenCalledTimes(1);
    expect(findOne).toHaveBeenCalledWith({ where: { id, userId }, include });
  });

  it('returns the same not-found error for an absent group or a different owner, without fallback', async () => {
    const group = { id, userId } as TransactionGroups;
    findOne.mockImplementation(async (options) => {
      const where = options?.where as { id?: string; userId?: number } | undefined;
      return where?.id === id && where?.userId === userId ? group : null;
    });
    for (const input of [
      { id: 'missing', userId },
      { id, userId: 11 },
    ]) {
      const result = findOwnedTransactionGroup(input);
      await expect(result).rejects.toBeInstanceOf(NotFoundError);
      await expect(result).rejects.toMatchObject({
        httpCode: 404,
        message: 'transactionGroups.notFound',
      });
    }
    expect(findOne).toHaveBeenCalledTimes(2);
  });

  it('propagates a database rejection unchanged', async () => {
    const error = new Error('synthetic DB failure');
    findOne.mockRejectedValue(error);
    await expect(findOwnedTransactionGroup({ id, userId })).rejects.toBe(error);
    expect(findOne).toHaveBeenCalledTimes(1);
  });
});
