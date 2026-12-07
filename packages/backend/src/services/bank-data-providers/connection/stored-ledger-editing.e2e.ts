import { ACCOUNT_TYPES, TRANSACTION_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import Accounts from '@models/accounts.model';
import Transactions from '@models/transactions.model';
import * as helpers from '@tests/helpers';
import { seedSyntheticExternalLedger } from '@tests/helpers/synthetic-bank';

describe('Stored external ledger editing', () => {
  it('permits a note edit but rejects an amount edit until unlinking, without losing ledger identity', async () => {
    const { account, transactions } = await seedSyntheticExternalLedger({
      entries: [{ amount: '12.35', transactionType: TRANSACTION_TYPES.expense }],
    });
    const tx = transactions[0]!;
    const edited = await helpers.updateTransaction({
      id: tx.id,
      payload: { note: 'Custom note for stored transaction' },
      raw: true,
    });
    expect(edited[0]!.note).toBe('Custom note for stored transaction');
    const rejected = await helpers.updateTransaction({ id: tx.id, payload: { amount: 1012.35 } });
    expect(rejected.status).toBe(ERROR_CODES.ValidationError);
    const row = (await Transactions.findByPk(tx.id))!;
    expect(row.accountId).toBe(account.id);
    expect(row.amount.toCents()).toBe(1235);
    expect(row.note).toBe('Custom note for stored transaction');

    await helpers.unlinkAccountFromBankConnection({ id: account.id, raw: true });
    const unlinked = (await Accounts.findByPk(account.id))!;
    expect(unlinked.bankDataProviderConnectionId).toBeNull();
    expect(unlinked.externalId).toBeNull();
    expect(unlinked.type).toBe(ACCOUNT_TYPES.system);
    const before = unlinked.currentBalance.toCents();
    const modified = await helpers.updateTransaction({ id: tx.id, payload: { amount: 15.35 }, raw: true });
    expect(modified[0]!.amount).toBe(15.35);
    await unlinked.reload();
    expect(unlinked.currentBalance.toCents()).toBe(before - 300);
    await row.reload();
    expect(row.accountType).toBe(ACCOUNT_TYPES.system);
    expect(row.amount.toCents()).toBe(1535);
  });
});
