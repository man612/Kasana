import {
  ImportSource,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type TransactionImportDetails,
} from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { Money } from '@common/types/money';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES, ValidationError } from '@js/errors';
import Accounts from '@models/accounts.model';
import Balances from '@models/balances.model';
import ImportBatchAccountEffects from '@models/import-batch-account-effects.model';
import ImportBatches from '@models/import-batches.model';
import { findTransactions } from '@models/transactions-query';
import * as helpers from '@tests/helpers';
import { UniqueConstraintError } from 'sequelize';

import { type OpenImportBatch, withImportBatchRecord } from './import-batch-record';
import { createAccountsAndOpenImportBatch } from './resolve/create-accounts-if-needed';

const newImportDetails = (): TransactionImportDetails => ({
  batchId: generateRandomRecordId(),
  source: ImportSource.csv,
  importedAt: new Date().toISOString(),
});

const bootstrap = withImportBatchRecord(
  async ({
    userId,
    importDetails,
    openImportBatch,
    duplicateEffect = false,
    foreignAccountId,
  }: {
    userId: number;
    importDetails: TransactionImportDetails;
    openImportBatch: OpenImportBatch;
    duplicateEffect?: boolean;
    foreignAccountId?: string;
  }) =>
    createAccountsAndOpenImportBatch({
      userId,
      importDetails,
      openImportBatch: duplicateEffect
        ? (params) =>
            openImportBatch({
              ...params,
              // Induce a real composite-PK violation during effect insertion,
              // after the accounts and batch have been inserted.
              createdAccountIds: [...params.createdAccountIds!, params.createdAccountIds![0]!],
            })
        : openImportBatch,
      accountNames: foreignAccountId ? ['A', 'B', 'foreign'] : ['A', 'B'],
      accountMapping: {
        A: { action: 'create-new', currentBalance: null },
        B: { action: 'create-new', currentBalance: null },
        ...(foreignAccountId ? { foreign: { action: 'link-existing' as const, accountId: foreignAccountId } } : {}),
      },
      resolveCurrencyCode: () => global.BASE_CURRENCY_CODE,
      resolveFxDate: () => new Date(),
    }),
);

const accountIdsFor = async ({ userId }: { userId: number }) =>
  (await Accounts.findAll({ where: { userId }, attributes: ['id'] })).map((account) => account.id).toSorted();

describe('Import account and undo-record persistence boundary', () => {
  it('rolls back accounts on a duplicate batch key without replacing the original batch or its effects', async () => {
    const { id: userId } = await helpers.getUserInfo({ raw: true });
    const importDetails = newImportDetails();
    const original = await bootstrap({ userId, importDetails });
    const before = await accountIdsFor({ userId });
    const batchBefore = await ImportBatches.findByPk(original.importBatchId);
    const effectsBefore = await ImportBatchAccountEffects.findAll({
      where: { importBatchId: original.importBatchId },
      order: [['accountId', 'ASC']],
    });
    expect(original.accountsCreated).toBe(2);
    expect(effectsBefore.map((effect) => effect.accountId).toSorted()).toEqual(
      [...original.accountNameToId.values()].toSorted(),
    );
    expect(batchBefore!.finishedAt).not.toBeNull();

    await expect(bootstrap({ userId, importDetails })).rejects.toBeInstanceOf(UniqueConstraintError);

    expect(await accountIdsFor({ userId })).toEqual(before);
    expect(await ImportBatches.count({ where: { userId, batchId: importDetails.batchId } })).toBe(1);
    expect((await ImportBatches.findByPk(original.importBatchId))!.get({ plain: true })).toEqual(
      batchBefore!.get({ plain: true }),
    );
    const effectsAfter = await ImportBatchAccountEffects.findAll({
      where: { importBatchId: original.importBatchId },
      order: [['accountId', 'ASC']],
    });
    expect(effectsAfter.map((effect) => effect.get({ plain: true }))).toEqual(
      effectsBefore.map((effect) => effect.get({ plain: true })),
    );
  });

  it('rolls back both accounts and the batch on effect insertion failure, then allows a clean retry', async () => {
    const { id: userId } = await helpers.getUserInfo({ raw: true });
    const importDetails = newImportDetails();
    const before = await accountIdsFor({ userId });
    const effectsBefore = await ImportBatchAccountEffects.count();

    await expect(bootstrap({ userId, importDetails, duplicateEffect: true })).rejects.toBeInstanceOf(
      UniqueConstraintError,
    );

    expect(await accountIdsFor({ userId })).toEqual(before);
    expect(await ImportBatches.findOne({ where: { userId, batchId: importDetails.batchId } })).toBeNull();
    expect(await ImportBatchAccountEffects.count()).toBe(effectsBefore);

    const retry = await bootstrap({ userId, importDetails });
    expect(retry.accountsCreated).toBe(2);
    const createdIds = [...retry.accountNameToId.values()];
    expect(await accountIdsFor({ userId })).toEqual([...before, ...createdIds].toSorted());
    const effects = await ImportBatchAccountEffects.findAll({ where: { importBatchId: retry.importBatchId } });
    expect(effects.map((effect) => effect.accountId).toSorted()).toEqual(createdIds.toSorted());
    expect(effects.every((effect) => effect.createdByImport && effect.absorbedAmount.isZero())).toBe(true);
    expect((await ImportBatches.findByPk(retry.importBatchId))!.finishedAt).not.toBeNull();

    // An effect-only batch is visible and can undo its two empty accounts.
    const history = await helpers.getBatchesHistory({ raw: true });
    expect(history.items).toContainEqual(
      expect.objectContaining({ batchId: importDetails.batchId, transactionCount: 0, createdAccountCount: 2 }),
    );
    expect(await helpers.deleteImportBatch({ batchId: importDetails.batchId, raw: true })).toEqual({
      deletedCount: 0,
      deletedIds: [],
    });
    expect(await accountIdsFor({ userId })).toEqual(before);
    expect(await ImportBatches.findByPk(retry.importBatchId)).toBeNull();
    expect(await ImportBatchAccountEffects.count({ where: { importBatchId: retry.importBatchId } })).toBe(0);
    expect(await helpers.deleteImportBatch({ batchId: importDetails.batchId, raw: true })).toEqual({
      deletedCount: 0,
      deletedIds: [],
    });
  });

  it('rejects a foreign existing target before creating accounts or recording a batch', async () => {
    const { id: userId } = await helpers.getUserInfo({ raw: true });
    const foreign = await helpers.provisionSecondUserWithBaseCurrency();
    const account = await helpers.asUser({
      cookies: foreign.cookies,
      fn: () => helpers.createAccount({ payload: helpers.buildAccountPayload({ initialBalance: 42.25 }), raw: true }),
    });
    const before = await accountIdsFor({ userId });
    const importDetails = newImportDetails();
    const effectsBefore = await ImportBatchAccountEffects.count();

    await expect(bootstrap({ userId, importDetails, foreignAccountId: account.id })).rejects.toBeInstanceOf(
      ValidationError,
    );
    expect(await accountIdsFor({ userId })).toEqual(before);
    expect(await ImportBatches.findOne({ where: { userId, batchId: importDetails.batchId } })).toBeNull();
    expect(await ImportBatchAccountEffects.count()).toBe(effectsBefore);
    expect((await Accounts.findByPk(account.id))!.currentBalance.toCents()).toBe(4225);
  });

  it('rolls back row deletion, external pair unlink and the journal when an effect cannot be reversed', async () => {
    const { id: userId } = await helpers.getUserInfo({ raw: true });
    const account = await helpers.createAccount({
      payload: helpers.buildAccountPayload({ initialBalance: 1000 }),
      raw: true,
    });
    const summary = await helpers.runCsvImport({ accountId: account.id, currencyCode: account.currencyCode });
    const other = await helpers.createAccount({
      payload: helpers.buildAccountPayload({ initialBalance: 2000 }),
      raw: true,
    });
    const [manual] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: other.id,
        amount: 10,
        transactionType: TRANSACTION_TYPES.income,
      }),
      raw: true,
    });
    const imported = await findTransactions({
      planned: 'exclude',
      access: { creator: userId },
      balanceAdjustments: 'include',
      completeness: 'all',
      where: { id: summary.newTransactionIds },
    });
    const expense = imported.find((row) => row.amount.toCents() === 1000)!;
    await helpers.linkTransactions({ payload: { ids: [[expense.id, manual.id]] }, raw: true });
    const batch = await ImportBatches.findOne({ where: { userId, batchId: summary.batchId } });
    const foreign = await helpers.provisionSecondUserWithBaseCurrency();
    const foreignAccount = await helpers.asUser({
      cookies: foreign.cookies,
      fn: () => helpers.createAccount({ payload: helpers.buildAccountPayload({ initialBalance: 42.25 }), raw: true }),
    });
    // Synthetic inconsistent journal entry: the FK resolves, but this batch's owner
    // cannot absorb a balance adjustment on the foreign account. Reversal happens
    // after unlink/deletion, so the rejection must roll back those earlier writes.
    await ImportBatchAccountEffects.create({
      importBatchId: batch!.id,
      accountId: foreignAccount.id,
      absorbedAmount: Money.fromCents(100),
    });
    const snapshot = async () => ({
      accounts: (
        await Accounts.findAll({
          where: { id: [account.id, other.id, foreignAccount.id] },
          order: [['id', 'ASC']],
        })
      ).map((row) => row.get({ plain: true })),
      rows: (
        await findTransactions({
          planned: 'include',
          access: { creator: userId },
          balanceAdjustments: 'include',
          completeness: 'all',
          paranoid: false,
          where: { id: [...summary.newTransactionIds, manual.id] },
          order: [['id', 'ASC']],
        })
      ).map((row) => row.get({ plain: true })),
      history: (
        await Balances.findAll({
          where: { accountId: [account.id, other.id, foreignAccount.id] },
          order: [['id', 'ASC']],
        })
      ).map((row) => row.get({ plain: true })),
      batch: (await ImportBatches.findByPk(batch!.id))!.get({ plain: true }),
      effects: (
        await ImportBatchAccountEffects.findAll({
          where: { importBatchId: batch!.id },
          order: [['accountId', 'ASC']],
        })
      ).map((row) => row.get({ plain: true })),
    });
    const before = await snapshot();
    expect(before.rows).toHaveLength(3);
    const response = await helpers.deleteImportBatch({ batchId: summary.batchId });
    expect(response.statusCode).toBe(ERROR_CODES.ValidationError);
    expect(await snapshot()).toEqual(before);

    // Remove only the deliberately injected invalid effect, then retry the same
    // undo. The valid import effect is reversed, the external leg survives.
    await ImportBatchAccountEffects.destroy({ where: { importBatchId: batch!.id, accountId: foreignAccount.id } });
    const result = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(result.deletedIds.toSorted()).toEqual([...summary.newTransactionIds].toSorted());
    expect(result.deletedCount).toBe(2);
    const retained = await findTransactions({
      planned: 'include',
      access: { creator: userId },
      balanceAdjustments: 'include',
      completeness: 'all',
      paranoid: false,
      where: { id: [...summary.newTransactionIds, manual.id] },
    });
    expect(retained).toHaveLength(1);
    expect(retained[0]).toMatchObject({
      id: manual.id,
      transferId: null,
      transferNature: TRANSACTION_TRANSFER_NATURE.transfer_out_wallet,
    });
    expect(retained[0]!.amount.toCents()).toBe(1000);
    expect((await Accounts.findByPk(account.id))!.currentBalance.toCents()).toBe(100000);
    expect((await Accounts.findByPk(account.id))!.initialBalance.toCents()).toBe(100000);
    expect((await Accounts.findByPk(other.id))!.currentBalance.toCents()).toBe(201000);
    expect((await Accounts.findByPk(foreignAccount.id))!.currentBalance.toCents()).toBe(4225);
    expect(await ImportBatches.findByPk(batch!.id)).toBeNull();
    expect(await ImportBatchAccountEffects.count({ where: { importBatchId: batch!.id } })).toBe(0);
  });

  it('undoes an IDR import exactly once, preserving a later manual row and masking the batch from another user', async () => {
    const owner = await helpers.provisionSecondUserWithBaseCurrency({ currencyCode: 'IDR' });
    const ownerUser = await helpers.findAppUserByEmail({ email: owner.email });
    const summary = await helpers.asUser({
      cookies: owner.cookies,
      fn: () =>
        helpers.runCsvImport({
          currencyCode: 'IDR',
          enteredBalance: 1_000_000,
          extraRows: ['2024-01-18,123456.78,Imported expense,,A,IDR,expense'],
        }),
    });
    expect(summary.newTransactionIds).toHaveLength(3);
    const batch = await ImportBatches.findOne({ where: { userId: ownerUser.id, batchId: summary.batchId } });
    expect(batch!.finishedAt).not.toBeNull();
    const effect = await ImportBatchAccountEffects.findOne({ where: { importBatchId: batch!.id } });
    expect(effect!.createdByImport).toBe(true);
    // 10 + 20 + 123456.78 expenses = 123486.78; force target to 1000000.
    expect(effect!.absorbedAmount.toCents()).toBe(112_348_678);
    const accountId = effect!.accountId;
    const created = await Accounts.findByPk(accountId);
    expect(created).toMatchObject({ userId: ownerUser.id, currencyCode: 'IDR' });
    expect(created!.initialBalance.toCents()).toBe(112_348_678);
    expect(created!.currentBalance.toCents()).toBe(100_000_000);
    expect(created!.refCurrentBalance.toCents()).toBe(100_000_000);

    const manualCategory = await helpers.asUser({
      cookies: owner.cookies,
      fn: () => helpers.addCustomCategory({ name: 'Manual income after IDR import', color: '#008800', raw: true }),
    });
    const manualResponse = await helpers.asUser({
      cookies: owner.cookies,
      fn: () =>
        helpers.makeRequest<[{ id: string }]>({
          method: 'post',
          url: '/transactions',
          payload: helpers.buildTransactionPayload({
            accountId,
            categoryId: manualCategory.id,
            amount: 125.25,
            transactionType: TRANSACTION_TYPES.income,
          }),
        }),
    });
    expect(manualResponse.statusCode).toBe(200);
    const [manual] = manualResponse.body.response;
    const foreignUndo = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(foreignUndo).toEqual({ deletedCount: 0, deletedIds: [] });
    expect(await ImportBatches.findByPk(batch!.id)).not.toBeNull();
    expect((await Accounts.findByPk(accountId))!.currentBalance.toCents()).toBe(100_012_525);

    const result = await helpers.asUser({
      cookies: owner.cookies,
      fn: () => helpers.deleteImportBatch({ batchId: summary.batchId, raw: true }),
    });
    expect(result.deletedCount).toBe(3);
    expect(result.deletedIds.toSorted()).toEqual([...summary.newTransactionIds].toSorted());
    const remaining = await findTransactions({
      planned: 'include',
      access: { creator: ownerUser.id },
      balanceAdjustments: 'include',
      completeness: 'all',
      paranoid: false,
      where: { accountId },
    });
    expect(remaining.map((row) => row.id)).toEqual([manual.id]);
    expect(remaining[0]!.amount.toCents()).toBe(12525);
    const after = await Accounts.findByPk(accountId);
    expect(after!.initialBalance.toCents()).toBe(0);
    expect(after!.currentBalance.toCents()).toBe(12525);
    expect(after!.refCurrentBalance.toCents()).toBe(12525);
    expect(await ImportBatches.findByPk(batch!.id)).toBeNull();
    expect(await ImportBatchAccountEffects.count({ where: { importBatchId: batch!.id } })).toBe(0);
    const again = await helpers.asUser({
      cookies: owner.cookies,
      fn: () => helpers.deleteImportBatch({ batchId: summary.batchId, raw: true }),
    });
    expect(again).toEqual({ deletedCount: 0, deletedIds: [] });
    expect((await Accounts.findByPk(accountId))!.currentBalance.toCents()).toBe(12525);
  }, 30000);
});
