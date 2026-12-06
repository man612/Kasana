import { BLANK_FILTER_VALUE, FILTER_OPERATION, TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { Money } from '@common/types/money';
import { describe, expect, it, jest } from '@jest/globals';
import { Op } from 'sequelize';

import { buildFindWithFiltersWhere, type FindWithFiltersWhereOptions } from './find-with-filters-where';

const baseFilters: FindWithFiltersWhereOptions = {
  planned: 'include',
  access: { creator: 7 },
  balanceAdjustments: 'include',
};
const id = '11111111-1111-4111-8111-111111111111';
const sql = (value: unknown) => (value as { val: string }).val;
const and = (value: unknown) => (value as { [Op.and]: unknown[] })[Op.and];
type ReadLookup = Parameters<typeof buildFindWithFiltersWhere>[0]['lookups']['findSplits'];
const lookup = () => jest.fn<ReadLookup>().mockResolvedValue([]);
const setup = () => ({ findSplits: lookup(), findTrackers: lookup(), findTags: lookup() });

describe('findWithFilters where assembly', () => {
  it('keeps creator scope and leaves unrestricted pre-scoped predicates empty without lookups', async () => {
    const lookups = setup();
    expect(await buildFindWithFiltersWhere({ filters: baseFilters, lookups })).toEqual({
      whereClause: { userId: 7 },
      refundPivotReplacements: undefined,
    });
    expect(
      await buildFindWithFiltersWhere({ filters: { ...baseFilters, access: 'pre-scoped' }, lookups }),
    ).toEqual({ whereClause: {}, refundPivotReplacements: undefined });
    expect(lookups.findSplits).not.toHaveBeenCalled();
    expect(lookups.findTrackers).not.toHaveBeenCalled();
    expect(lookups.findTags).not.toHaveBeenCalled();
  });

  it('retains creator-scoped split lookup, deduplication, and sequential junction queries with independent OR branches', async () => {
    const lookups = setup();
    const order: string[] = [];
    const splitId = generateRandomRecordId();
    const includedId = generateRandomRecordId();
    const excludedId = generateRandomRecordId();
    const tagExcludedId = generateRandomRecordId();
    lookups.findSplits.mockImplementation(async () => {
      order.push('splits');
      return [{ transactionId: splitId }, { transactionId: splitId }];
    });
    lookups.findTrackers.mockImplementation(async (options) => {
      const where = options.where as { trackerId: { [Op.in]: string[] } };
      const included = where.trackerId[Op.in][0] === 'tracker-in';
      order.push(included ? 'tracker-in' : 'tracker-out');
      return included ? [{ transactionId: includedId }] : [{ transactionId: excludedId }];
    });
    lookups.findTags.mockImplementation(async () => {
      order.push('tag-out');
      return [{ transactionId: excludedId }, { transactionId: tagExcludedId }];
    });
    const result = await buildFindWithFiltersWhere({
      filters: {
        ...baseFilters,
        planned: { visibleTo: 7 },
        balanceAdjustments: 'exclude',
        transferFilter: FILTER_OPERATION.only,
        refundFilter: FILTER_OPERATION.only,
        categoryIds: ['cat1'],
        payeeIds: [BLANK_FILTER_VALUE, 'payee1'],
        accountIds: ['acc1'],
        excludeAccountIds: ['acc2'],
        trackerIds: ['tracker-in'],
        excludedTrackerIds: ['tracker-out'],
        tagIds: [id],
        excludedTagIds: ['tag-out'],
        amountGte: Money.zero(),
        refAmountLte: Money.fromDecimal('12.345'),
        noteSearch: ['kopi'],
      },
      lookups,
    });
    expect(order).toEqual(['splits', 'tracker-in', 'tracker-out', 'tag-out']);
    expect(lookups.findSplits).toHaveBeenCalledWith({
      attributes: ['transactionId'], where: { categoryId: { [Op.in]: ['cat1'] }, userId: 7 }, raw: true,
    });
    expect(lookups.findTrackers).toHaveBeenNthCalledWith(1, {
      attributes: ['transactionId'], where: { trackerId: { [Op.in]: ['tracker-in'] } }, raw: true,
    });
    expect(lookups.findTrackers).toHaveBeenNthCalledWith(2, {
      attributes: ['transactionId'], where: { trackerId: { [Op.in]: ['tracker-out'] } }, raw: true,
    });
    expect(lookups.findTags).toHaveBeenCalledWith({
      attributes: ['transactionId'], where: { tagId: { [Op.in]: ['tag-out'] } }, raw: true,
    });
    expect(result.whereClause).toEqual({
      userId: 7,
      [Op.or]: [{ categoryId: { [Op.in]: ['cat1'] } }, { id: { [Op.in]: [splitId] } }],
      [Op.and]: [
        { [Op.or]: [{ transferNature: { [Op.ne]: TRANSACTION_TRANSFER_NATURE.not_transfer } }, { refundLinked: true }] },
        { [Op.or]: [{ payeeId: null }, { payeeId: { [Op.in]: ['payee1'] } }] },
        expect.anything(),
        { [Op.or]: [{ isPlanned: false }, { userId: 7 }] },
        expect.anything(),
      ],
      accountId: { [Op.in]: ['acc1'], [Op.notIn]: ['acc2'] },
      amount: { [Op.gte]: 0 },
      refAmount: { [Op.lte]: 1235 },
      id: { [Op.in]: [includedId], [Op.notIn]: [excludedId, tagExcludedId] },
      note: { [Op.or]: [{ [Op.iLike]: '%kopi%' }] },
    });
    const conditions = and(result.whereClause);
    expect(sql(conditions[2])).toContain('EXISTS (SELECT 1 FROM "TransactionTags" tt');
    expect(sql(conditions[2])).toContain(id);
    expect(sql(conditions[4])).toContain('"balanceAdjustment": true');
  });

  it('keeps pre-scoped split lookup unconstrained by creator and no matching tracker IDs restrictive', async () => {
    const lookups = setup();
    const result = await buildFindWithFiltersWhere({
      filters: {
        ...baseFilters,
        access: 'pre-scoped',
        categoryIds: ['cat1'],
        accountIds: ['acc1'],
        trackerIds: ['tracker-in'],
        excludedTrackerIds: ['tracker-out'],
        excludedTagIds: ['tag-out'],
      },
      lookups,
    });
    expect(lookups.findSplits).toHaveBeenCalledWith({
      attributes: ['transactionId'], where: { categoryId: { [Op.in]: ['cat1'] } }, raw: true,
    });
    expect(result.whereClause).toEqual({
      categoryId: { [Op.in]: ['cat1'] },
      accountId: { [Op.in]: ['acc1'] },
      id: { [Op.in]: [] },
    });
  });

  it('uses correlated SQL for blank tracker and tag selection without extra lookups', async () => {
    const lookups = setup();
    const result = await buildFindWithFiltersWhere({
      filters: { ...baseFilters, trackerIds: [BLANK_FILTER_VALUE, id], tagIds: [BLANK_FILTER_VALUE] },
      lookups,
    });
    expect(lookups.findTrackers).not.toHaveBeenCalled();
    expect(lookups.findTags).not.toHaveBeenCalled();
    const conditions = and(result.whereClause);
    expect(conditions).toHaveLength(2);
    expect(sql(conditions[0])).toContain('NOT EXISTS (SELECT 1 FROM "TrackerTransactions" bt');
    expect(sql(conditions[0])).toContain(id);
    expect(sql(conditions[1])).toBe(
      'NOT EXISTS (SELECT 1 FROM "TransactionTags" tt WHERE tt."transactionId" = "Transactions"."id")',
    );
  });

  it('keeps refund pivot replacements paired and refund, payment, attachment and policy clauses in order', async () => {
    const lookups = setup();
    const result = await buildFindWithFiltersWhere({
      filters: {
        ...baseFilters,
        planned: 'exclude',
        excludeRefundTxs: true,
        excludeRefundedTxs: true,
        keepRefundsForTxId: id,
        refundPivotFrom: '2026-12-06T00:00:00+07:00',
        refundPivotTo: '2026-12-06T23:59:59.999+07:00',
        excludePaymentLegsWithMainIn: [id],
        hasAttachment: false,
        batchId: 'batch1',
      },
      lookups,
    });
    expect(result.refundPivotReplacements).toEqual({
      refundPivotFrom: new Date('2026-12-05T17:00:00Z'),
      refundPivotTo: new Date('2026-12-06T16:59:59.999Z'),
    });
    const conditions = and(result.whereClause);
    expect(conditions).toHaveLength(7);
    expect(sql(conditions[0])).toContain('rt."refundTxId" = "Transactions"."id"');
    expect(sql(conditions[1])).toContain('rt."originalTxId" = "Transactions"."id"');
    expect(sql(conditions[2])).toContain(':refundPivotFrom');
    expect(sql(conditions[3])).toContain('"Transactions"."paymentParentId" IS NULL');
    expect(sql(conditions[4])).toBe(
      'NOT EXISTS (SELECT 1 FROM "TransactionAttachments" ta WHERE ta."transactionId" = "Transactions"."id")',
    );
    expect(conditions[5]).toEqual({ isPlanned: false });
    expect(conditions[6]).toMatchObject({
      attribute: { val: '"Transactions"."externalData"->\'importDetails\'->>\'batchId\'' },
      logic: 'batch1',
    });
    expect(
      await buildFindWithFiltersWhere({ filters: { ...baseFilters, refundPivotFrom: '2026-12-06' }, lookups }),
    ).toEqual({ whereClause: { userId: 7 }, refundPivotReplacements: undefined });
  });

  it('propagates lookup failure without running later junction reads', async () => {
    const lookups = setup();
    const error = new Error('split lookup failed');
    lookups.findSplits.mockRejectedValueOnce(error);
    await expect(
      buildFindWithFiltersWhere({
        filters: { ...baseFilters, categoryIds: ['cat1'], trackerIds: ['tracker1'], excludedTagIds: ['tag1'] },
        lookups,
      }),
    ).rejects.toBe(error);
    expect(lookups.findTrackers).not.toHaveBeenCalled();
    expect(lookups.findTags).not.toHaveBeenCalled();
  });
});
