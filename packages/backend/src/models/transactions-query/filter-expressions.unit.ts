import { FILTER_OPERATION, SORT_DIRECTIONS, TRANSACTION_SORT_FIELD } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import { ValidationError } from '@js/errors';

import {
  HAS_ATTACHMENTS_SQL,
  buildExcludePaymentLegsCondition,
  buildNoneOrAnyJunctionCondition,
  buildOrderClause,
  buildRefundCondition,
  buildRefundPivotCondition,
  notARefundSql,
  notRefundedSql,
} from './filter-expressions';

const sql = (value: unknown) => (value as { val: string }).val;
const id = '11111111-1111-4111-8111-111111111111';
const junction = { paramName: 'tagIds', junctionTable: 'TransactionTags', alias: 'tt', column: 'tagId' };

describe('transaction filter expressions', () => {
  it.each([SORT_DIRECTIONS.asc, SORT_DIRECTIONS.desc])('preserves stable time sort (%s)', (order) => {
    expect(buildOrderClause({ sortBy: undefined, order })).toEqual([
      ['time', order],
      ['id', order],
    ]);
    expect(buildOrderClause({ sortBy: TRANSACTION_SORT_FIELD.time, order })).toEqual([
      ['time', order],
      ['id', order],
    ]);
  });

  it('sorts notes with empty values last and descending tie breakers', () => {
    const result = buildOrderClause({ sortBy: TRANSACTION_SORT_FIELD.note, order: SORT_DIRECTIONS.asc });
    if (!Array.isArray(result)) throw new Error('Expected an array order clause');
    expect(sql(result[0])).toBe('NULLIF("Transactions"."note", \'\') ASC NULLS LAST');
    expect(result.slice(1)).toEqual([
      ['time', SORT_DIRECTIONS.desc],
      ['id', SORT_DIRECTIONS.desc],
    ]);
  });

  it('preserves explicit refund policy semantics', () => {
    expect(buildRefundCondition(FILTER_OPERATION.exclude)).toEqual({ refundLinked: false });
    expect(buildRefundCondition(FILTER_OPERATION.only)).toEqual({ refundLinked: true });
    expect(buildRefundCondition(undefined)).toBeNull();
  });

  it('builds an empty-selection no-membership expression', () => {
    expect(sql(buildNoneOrAnyJunctionCondition({ ...junction, ids: [] }))).toBe(
      'NOT EXISTS (SELECT 1 FROM "TransactionTags" tt WHERE tt."transactionId" = "Transactions"."id")',
    );
  });

  it('preserves any-membership and optional none expressions', () => {
    const any = sql(buildNoneOrAnyJunctionCondition({ ...junction, ids: [id], allowNone: false }));
    expect(any).toBe(
      'EXISTS (SELECT 1 FROM "TransactionTags" tt WHERE tt."transactionId" = "Transactions"."id" AND tt."tagId" IN (' +
        "'" +
        id +
        "'" +
        '))',
    );
    expect(sql(buildNoneOrAnyJunctionCondition({ ...junction, ids: [id] }))).toBe(
      '(NOT EXISTS (SELECT 1 FROM "TransactionTags" tt WHERE tt."transactionId" = "Transactions"."id") OR ' + any + ')',
    );
  });

  it('rejects invalid raw SQL identifiers before interpolation', () => {
    expect(() => buildNoneOrAnyJunctionCondition({ ...junction, ids: ["invalid'id"] })).toThrow(ValidationError);
    expect(() => buildExcludePaymentLegsCondition({ mainAccountIds: ["invalid'id"] })).toThrow(ValidationError);
    expect(() => notARefundSql({ keepLinksWith: "invalid'id" })).toThrow(ValidationError);
  });

  it('keeps refund directions distinct and filters deleted linked rows', () => {
    expect(notARefundSql({})).toContain('rt."refundTxId" = "Transactions"."id"');
    expect(notARefundSql({})).toContain('lt.id = rt."originalTxId" AND lt."deletedAt" IS NULL');
    expect(notRefundedSql({})).toContain('rt."originalTxId" = "Transactions"."id"');
    expect(notRefundedSql({ keepLinksWith: id })).toContain('rt."refundTxId" = \'' + id + "'");
    expect(sql(buildRefundPivotCondition({ pivotTxId: id }))).toContain(':refundPivotFrom');
    expect(sql(buildRefundPivotCondition({ pivotTxId: id }))).toContain(':refundPivotTo');
  });

  it('only excludes payment legs whose live parent belongs to a selected account', () => {
    const result = sql(buildExcludePaymentLegsCondition({ mainAccountIds: [id] }));
    expect(result).toContain('"Transactions"."paymentParentId" IS NULL OR NOT EXISTS');
    expect(result).toContain('pm."deletedAt" IS NULL AND pm."accountId" IN');
    expect(result).toContain("'" + id + "'");
    expect(HAS_ATTACHMENTS_SQL).toBe(
      'EXISTS (SELECT 1 FROM "TransactionAttachments" ta WHERE ta."transactionId" = "Transactions"."id")',
    );
  });
});
