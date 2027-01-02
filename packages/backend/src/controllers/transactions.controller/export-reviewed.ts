import { ACCOUNT_TYPES } from '@bt/shared/types';
import { booleanQuery, withDateOrder } from '@common/lib/zod/custom-types';
import { createController } from '@controllers/helpers/controller-factory';
import Accounts from '@models/accounts.model';
import { findWithFilters } from '@models/transactions.model';
import { withTransaction } from '@services/common/with-transaction';
import { Transaction } from 'sequelize';
import { z } from 'zod';

import {
  amountRangeIssue,
  isAmountRangeOrdered,
  toServiceFilters,
  transactionFilterFields,
} from './transaction-filters';

const schema = z.object({
  query: withDateOrder(
    z
      .object({
        from: transactionFilterFields.from,
        to: transactionFilterFields.to,
        accountIds: transactionFilterFields.accountIds,
        amountGte: transactionFilterFields.amountGte,
        amountLte: transactionFilterFields.amountLte,
        noteSearch: transactionFilterFields.noteSearch,
        notes: booleanQuery().optional(),
      })
      .strict()
      .refine(isAmountRangeOrdered, amountRangeIssue),
  ),
});

const readExport = withTransaction(
  async (actor: number, query: z.infer<typeof schema>['query']) => {
    const { accountIds, notes, ...filters } = query;
    const accounts = await Accounts.findAll({
      where: {
        userId: actor,
        type: ACCOUNT_TYPES.system,
        currencyCode: 'IDR',
        status: 'active',
        ...(accountIds ? { id: accountIds } : {}),
      },
      attributes: ['id', 'name'],
    });
    if (!accounts.length) return [];
    const names = new Map(accounts.map((account) => [account.id, account.name]));
    const rows = await findWithFilters({
      ...toServiceFilters(filters),
      access: { creator: actor },
      accountIds: accounts.map((account) => account.id),
      planned: 'exclude',
      balanceAdjustments: 'include',
      completeness: 'all',
      attributes: [
        'id',
        'accountId',
        'currencyCode',
        'time',
        'transactionType',
        'amount',
        ...(notes ? (['note'] as const) : []),
      ],
    });
    return rows
      .filter((row) => row.currencyCode === 'IDR')
      .map((row) => ({
        id: row.id,
        accountId: row.accountId,
        account: names.get(row.accountId),
        time: row.time,
        transactionType: row.transactionType,
        amount: row.amount.toDecimalString(2),
        ...(notes ? { note: row.note } : {}),
      }));
  },
  {
    isolationLevel: Transaction.ISOLATION_LEVELS.REPEATABLE_READ,
    readOnly: true,
  },
);

export default createController(schema, async ({ user, query, res }) => {
  res.set('Cache-Control', 'private, no-store');
  return { data: await readExport(user.id, query) };
});
