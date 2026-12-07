import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';
import Balances from '@models/balances.model';
import { connection } from '@models/connection';
import * as helpers from '@tests/helpers';
import { attachSyntheticBankAccount } from '@tests/helpers/synthetic-bank';

import { writeBankBalanceWithHistory } from './write-bank-balance-with-history';

describe('writeBankBalanceWithHistory (normalized balance writer)', () => {
  it.each(['USD', 'PLN', 'UAH'])('writes today history and reference balance for %s', async (currencyCode) => {
    const { account: manual } = await helpers.createAccountWithNewCurrency({ currency: currencyCode });
    const { account } = await attachSyntheticBankAccount({ accountId: manual.id });
    await writeBankBalanceWithHistory({ account, balance: Money.fromDecimal('1500') });
    const refreshed = await helpers.getAccount({ id: account.id, raw: true });
    expect(Number(refreshed.currentBalance)).toBe(1500);
    expect(Number(refreshed.refCurrentBalance)).toBeGreaterThan(0);
    const balances = await Balances.findAll({ where: { accountId: account.id } });
    expect(balances.some((b) => new Date(b.date).toISOString().slice(0, 10) === new Date().toISOString().slice(0, 10))).toBe(true);
  });

  it('re-measures refCreditLimit at the same rate as refCurrentBalance', async () => {
    const { account: manual } = await helpers.createAccountWithNewCurrency({ currency: 'UAH' });
    const { account } = await attachSyntheticBankAccount({ accountId: manual.id });
    await account.update({ creditLimit: Money.fromDecimal('2000') });
    await writeBankBalanceWithHistory({ account, balance: Money.fromDecimal('1500') });
    const before = await helpers.getAccount({ id: account.id, raw: true });
    expect(Number(before.refCreditLimit)).toBeGreaterThan(0);
    await connection.sequelize.query('UPDATE "Accounts" SET "refCreditLimit" = 1 WHERE "id" = :id', { replacements: { id: account.id } });
    await writeBankBalanceWithHistory({ account, balance: Money.fromDecimal('1500') });
    const after = await helpers.getAccount({ id: account.id, raw: true });
    expect(Number(after.currentBalance)).toBe(1500);
    expect(Number(after.refCreditLimit)).toBe(Number(before.refCreditLimit));
    expect(Number(after.refCurrentBalance)).toBe(Number(before.refCurrentBalance));
  });
});
