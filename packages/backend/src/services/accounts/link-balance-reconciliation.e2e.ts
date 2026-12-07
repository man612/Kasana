import { API_ERROR_CODES, type LinkResidualTarget, TRANSACTION_TYPES, VEHICLE_CLASS } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';
import Accounts from '@models/accounts.model';
import Transactions from '@models/transactions.model';
import { absorbLinkResidual, runPendingLinkAbsorb } from '@services/accounts/absorb-link-residual';
import { writeBankBalanceWithHistory } from '@services/bank-data-providers/utils/write-bank-balance-with-history';
import * as helpers from '@tests/helpers';
import { attachSyntheticBankAccount, persistSyntheticExternalRows, seedSyntheticBankConnection } from '@tests/helpers/synthetic-bank';
import { format, subYears } from 'date-fns';

const extractError = (response: unknown) =>
  (response as helpers.CustomResponse<unknown>).body.response as unknown as { code: string; message: string };

const seedGap = async ({ target, bankBalance, withIncome = false, pendingAbsorb = false }: {
  target: LinkResidualTarget; bankBalance: string; withIncome?: boolean; pendingAbsorb?: boolean;
}) => {
  const owner = await helpers.getUserInfo({ raw: true });
  const manual = await helpers.createAccount({ payload: helpers.buildAccountPayload({ initialBalance: 1000 }), raw: true });
  const { account } = await attachSyntheticBankAccount({ accountId: manual.id });
  await account.update({ externalData: {
    ...account.externalData,
    bankConnection: {
      linkedAt: new Date().toISOString(),
      linkingStrategy: 'forward-only',
      balanceReconciliation: {
        systemBalance: 100000,
        externalBalance: Money.fromDecimal(bankBalance).toCents(),
        difference: Money.fromDecimal(bankBalance).toCents() - 100000,
        adjustmentTransactionId: null,
        residualTarget: target,
        pendingAbsorb,
      },
    },
  } });
  if (withIncome) await persistSyntheticExternalRows({ accountId: account.id, entries: [{ amount: '100', transactionType: TRANSACTION_TYPES.income }] });
  await account.reload();
  await writeBankBalanceWithHistory({ account, balance: Money.fromDecimal(bankBalance) });
  return { account, userId: owner.id };
};

const assertIdentity = async (accountId: string) => {
  const account = (await Accounts.findByPk(accountId))!;
  const rows = await Transactions.findAll({ where: { accountId } });
  const sum = rows.reduce((total, tx) => total + (tx.transactionType === TRANSACTION_TYPES.income ? tx.amount.toCents() : -tx.amount.toCents()), 0);
  expect(account.initialBalance.toCents() + sum).toBe(account.currentBalance.toCents());
  return { account, rows };
};

describe('Normalized ledger residual reconciliation without upstream access', () => {
  it('creates no adjustment when normalized rows explain the whole balance gap', async () => {
    const { account, userId } = await seedGap({ target: 'adjustment', bankBalance: '1100', withIncome: true });
    expect(await absorbLinkResidual({ accountId: account.id, userId })).toEqual({});
    const { rows } = await assertIdentity(account.id);
    expect(rows).toHaveLength(1);
  });

  it('absorbs a residual into opening balance without inventing a transaction', async () => {
    const { account, userId } = await seedGap({ target: 'opening-balance', bankBalance: '1250' });
    expect(await absorbLinkResidual({ accountId: account.id, userId })).toEqual({ absorbedResidual: 25000 });
    const after = await assertIdentity(account.id);
    expect(after.account.initialBalance.toNumber()).toBe(1250);
    expect(after.rows).toHaveLength(0);
    expect(await absorbLinkResidual({ accountId: account.id, userId })).toEqual({});
  });

  it('records the deferred residual once as an adjustment and preserves opening balance', async () => {
    const { account, userId } = await seedGap({ target: 'adjustment', bankBalance: '1250', pendingAbsorb: true });
    const result = await runPendingLinkAbsorb({ accountId: account.id, userId });
    expect(result?.adjustmentTransactionId).toBeDefined();
    const after = await assertIdentity(account.id);
    expect(after.account.initialBalance.toNumber()).toBe(1000);
    expect(after.rows).toHaveLength(1);
    expect(after.rows[0]!.id).toBe(result?.adjustmentTransactionId);
    expect(after.rows[0]!.amount.toCents()).toBe(25000);
    expect(await runPendingLinkAbsorb({ accountId: account.id, userId })).toBeNull();
    expect(await Transactions.count({ where: { accountId: account.id } })).toBe(1);
  });

  // Loan and vehicle balances are owned by their dedicated flows, so a bank sync
  // force-writing `currentBalance` would desync the managed anchor.
  describe('dedicated-flow accounts are rejected up front', () => {
    const connectStoredBank = async () => {
      await helpers.addUserCurrencies({ currencyCodes: ['USD'], raw: true });
      const owner = await helpers.getUserInfo({ raw: true });
      return (await seedSyntheticBankConnection({ userId: owner.id })).id;
    };

    const expectLinkRejected = async ({ accountId, connectionId }: { accountId: string; connectionId: string }) => {
      const response = await helpers.linkAccountToBankConnection({
        id: accountId,
        connectionId,
        externalAccountId: 'synthetic-external',
        raw: false,
      });

      expect(response.statusCode).toBe(422);
      expect(extractError(response).code).toBe(API_ERROR_CODES.validationError);
    };

    it('rejects linking a loan-category account', async () => {
      const connectionId = await connectStoredBank();
      const loan = await helpers.createLoan({
        payload: helpers.buildCreateLoanPayload({
          currencyCode: 'USD',
          initialBalance: 1_000,
          originalPrincipal: 1_000,
        }),
        raw: true,
      });

      await expectLinkRejected({ accountId: loan.id, connectionId });
    });

    it('rejects linking a vehicle-category account', async () => {
      const connectionId = await connectStoredBank();
      const vehicle = await helpers.createVehicle({
        name: 'Toyota Camry 2020',
        currencyCode: 'USD',
        make: 'Toyota',
        model: 'Camry',
        year: 2020,
        vehicleClass: VEHICLE_CLASS.sedan,
        purchasePrice: 25_000,
        purchaseDate: format(subYears(new Date(), 3), 'yyyy-MM-dd'),
        raw: true,
      });

      await expectLinkRejected({ accountId: vehicle.accountId, connectionId });
    });
  });
});
