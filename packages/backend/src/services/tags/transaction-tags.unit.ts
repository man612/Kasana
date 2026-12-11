import type { RecordId } from '@bt/shared/types';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { NotFoundError, ValidationError } from '@js/errors';
import Tags from '@models/tags.model';
import TransactionTags from '@models/transaction-tags.model';
import { findTransactions } from '@models/transactions-query';
import { DOMAIN_EVENTS, eventBus } from '@services/common/event-bus';
import { syncLegsOfMains } from '@services/transactions/payment-legs';
import { Op } from 'sequelize';

import { addTransactionsToTag, removeTransactionsFromTag } from './transaction-tags';

jest.mock('@i18n/index', () => ({ t: ({ key }: { key: string }) => key }));
jest.mock('@models/tags.model', () => ({ __esModule: true, default: { findOne: jest.fn() } }));
jest.mock('@models/transaction-tags.model', () => ({
  __esModule: true,
  default: { findAll: jest.fn(), bulkCreate: jest.fn(), destroy: jest.fn() },
}));
jest.mock('@models/transactions-query', () => ({ findTransactions: jest.fn() }));
jest.mock('@services/common/event-bus', () => ({
  DOMAIN_EVENTS: { TRANSACTIONS_TAGGED: 'transactions:tagged' },
  eventBus: { emit: jest.fn() },
}));
// These are service-boundary unit tests; the E2E suite owns actual DB transactions.
jest.mock('@services/common/with-transaction', () => ({ withTransaction: (fn: unknown) => fn }));
jest.mock('@services/transactions/payment-legs', () => ({ syncLegsOfMains: jest.fn() }));

const id = (suffix: string) => `00000000-0000-4000-8000-${suffix.padStart(12, '0')}` as RecordId;
const tagId = id('1');
const mainId = id('2');
const legId = id('3');
const otherId = id('4');
const foreignId = id('5');
const userId = 10;
const ownerLookup = jest.mocked(Tags.findOne);
const lookup = jest.mocked(findTransactions);
const links = jest.mocked(TransactionTags.findAll);
const insert = jest.mocked(TransactionTags.bulkCreate);
const destroy = jest.mocked(TransactionTags.destroy);
const sync = jest.mocked(syncLegsOfMains);
const emit = jest.mocked(eventBus.emit);
const request = (transactionIds: RecordId[]) => ({ tagId, userId, transactionIds });
const rows = [
  { id: legId, paymentParentId: mainId },
  { id: mainId, paymentParentId: null },
  { id: otherId, paymentParentId: null },
];

beforeEach(() => {
  jest.resetAllMocks();
  ownerLookup.mockResolvedValue({ id: tagId, userId } as Tags);
  lookup.mockResolvedValue(rows as never);
  links.mockResolvedValue([]);
  insert.mockResolvedValue([]);
  destroy.mockResolvedValue(2);
  sync.mockResolvedValue(undefined);
});

const expectNoMutation = () => {
  expect(links).not.toHaveBeenCalled();
  expect(insert).not.toHaveBeenCalled();
  expect(destroy).not.toHaveBeenCalled();
  expect(sync).not.toHaveBeenCalled();
  expect(emit).not.toHaveBeenCalled();
};

describe.each([
  { name: 'add', command: addTransactionsToTag },
  { name: 'remove', command: removeTransactionsFromTag },
])('$name tag payment target validation', ({ command }) => {
  it('checks the tag owner before reading transactions and hides absent or foreign tags', async () => {
    ownerLookup.mockResolvedValue(null);
    const result = command(request([foreignId]));
    await expect(result).rejects.toBeInstanceOf(NotFoundError);
    await expect(result).rejects.toMatchObject({ httpCode: 404, message: 'tags.tagNotFound' });
    expect(ownerLookup).toHaveBeenCalledWith({ where: { id: tagId, userId } });
    expect(lookup).not.toHaveBeenCalled();
    expectNoMutation();
  });

  it.each([{ ids: [mainId, foreignId] }, { ids: [mainId, mainId] }])(
    'rejects inaccessible or repeated requested rows: $ids',
    async ({ ids }) => {
      lookup.mockResolvedValue([{ id: mainId, paymentParentId: null }] as never);
      const result = command(request(ids));
      await expect(result).rejects.toBeInstanceOf(ValidationError);
      await expect(result).rejects.toMatchObject({ httpCode: 422, message: 'tags.someTransactionIdsInvalid' });
      expect(lookup).toHaveBeenCalledWith({
        planned: 'include',
        access: { creator: userId },
        balanceAdjustments: 'include',
        completeness: 'all',
        where: { id: { [Op.in]: ids } },
      });
      expect(ownerLookup.mock.invocationCallOrder[0]!).toBeLessThan(lookup.mock.invocationCallOrder[0]!);
      expectNoMutation();
    },
  );

  it('propagates lookup failures without entering the mutation', async () => {
    const error = new Error('synthetic lookup failure');
    lookup.mockRejectedValue(error);
    await expect(command(request([mainId]))).rejects.toBe(error);
    expectNoMutation();
  });

  it('propagates synchronization failure and never emits a success event', async () => {
    const error = new Error('synthetic sync failure');
    sync.mockRejectedValue(error);
    await expect(command(request([legId, mainId, otherId]))).rejects.toBe(error);
    expect(sync).toHaveBeenCalledWith({ mainIds: [mainId, otherId] });
    expect(emit).not.toHaveBeenCalled();
  });
});

describe('distinct tag mutation contracts', () => {
  it('adds only new mains, synchronizes only changed mains, then emits once', async () => {
    links.mockResolvedValue([{ transactionId: otherId }] as TransactionTags[]);
    await expect(addTransactionsToTag(request([legId, mainId, otherId]))).resolves.toEqual({
      message: 'tags.transactionsAddedSuccessfully',
      addedCount: 1,
      skippedCount: 1,
    });
    expect(links).toHaveBeenCalledWith({ where: { tagId, transactionId: { [Op.in]: [mainId, otherId] } } });
    expect(insert).toHaveBeenCalledWith([{ tagId, transactionId: mainId }]);
    expect(sync).toHaveBeenCalledWith({ mainIds: [mainId] });
    expect(emit).toHaveBeenCalledTimes(1);
    expect(emit).toHaveBeenCalledWith(DOMAIN_EVENTS.TRANSACTIONS_TAGGED, { tagIds: [tagId], userId });
    expect(insert.mock.invocationCallOrder[0]!).toBeLessThan(sync.mock.invocationCallOrder[0]!);
    expect(sync.mock.invocationCallOrder[0]!).toBeLessThan(emit.mock.invocationCallOrder[0]!);
    expect(destroy).not.toHaveBeenCalled();
  });

  it('does not insert, synchronize or emit when all mains are already tagged', async () => {
    links.mockResolvedValue([{ transactionId: mainId }, { transactionId: otherId }] as TransactionTags[]);
    await expect(addTransactionsToTag(request([legId, mainId, otherId]))).resolves.toEqual({
      message: 'tags.transactionsAddedSuccessfully',
      addedCount: 0,
      skippedCount: 2,
    });
    expect(insert).not.toHaveBeenCalled();
    expect(sync).not.toHaveBeenCalled();
    expect(emit).not.toHaveBeenCalled();
  });

  it.each([2, 0])('removes mains and synchronizes even when the delete count is %i', async (count) => {
    destroy.mockResolvedValue(count);
    await expect(removeTransactionsFromTag(request([legId, mainId, otherId]))).resolves.toEqual({
      message: 'tags.transactionsRemovedSuccessfully',
      removedCount: count,
    });
    expect(destroy).toHaveBeenCalledWith({ where: { tagId, transactionId: { [Op.in]: [mainId, otherId] } } });
    expect(sync).toHaveBeenCalledWith({ mainIds: [mainId, otherId] });
    expect(destroy.mock.invocationCallOrder[0]!).toBeLessThan(sync.mock.invocationCallOrder[0]!);
    expect(links).not.toHaveBeenCalled();
    expect(insert).not.toHaveBeenCalled();
    expect(emit).not.toHaveBeenCalled();
  });

  it('preserves the internal empty-input behavior for both commands', async () => {
    lookup.mockResolvedValue([]);
    destroy.mockResolvedValue(0);
    await expect(addTransactionsToTag(request([]))).resolves.toMatchObject({ addedCount: 0, skippedCount: 0 });
    expect(sync).not.toHaveBeenCalled();
    await expect(removeTransactionsFromTag(request([]))).resolves.toMatchObject({ removedCount: 0 });
    expect(destroy).toHaveBeenCalledWith({ where: { tagId, transactionId: { [Op.in]: [] } } });
    expect(sync).toHaveBeenCalledWith({ mainIds: [] });
    expect(emit).not.toHaveBeenCalled();
  });

  it('propagates insert and delete failures without sync or emission', async () => {
    const error = new Error('synthetic mutation failure');
    insert.mockRejectedValue(error);
    destroy.mockRejectedValue(error);
    await expect(addTransactionsToTag(request([legId, mainId, otherId]))).rejects.toBe(error);
    await expect(removeTransactionsFromTag(request([legId, mainId, otherId]))).rejects.toBe(error);
    expect(sync).not.toHaveBeenCalled();
    expect(emit).not.toHaveBeenCalled();
  });
});
