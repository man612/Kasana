import {
  API_ERROR_CODES,
  TRANSACTION_TRANSFER_NATURE,
  TRANSACTION_TYPES,
  type RecordId,
} from '@bt/shared/types';
import { authPool } from '@config/auth';
import { describe, expect, it, jest } from '@jest/globals';
import ImportBatches from '@models/import-batches.model';
import { redisClient } from '@root/redis-client';
import {
  acquireBaseCurrencyLock,
  buildLockKey,
  releaseBaseCurrencyLockIfOwned,
} from '@services/currencies/base-currency-lock';
import * as helpers from '@tests/helpers';
import type { ErrorResponse } from '@tests/helpers/common';
import { waitForImportBatchDelete } from '@tests/helpers/import-export';
import { asUser, signUpSecondUser, withoutSession } from '@tests/helpers/share';
import { attachSyntheticBankAccount } from '@tests/helpers/synthetic-bank';
import { randomUUID } from 'node:crypto';

import { csvImportQueue, csvImportWorker } from './csv-import/csv-import-queue';
import { importBatchDeleteQueue, importBatchDeleteWorker, queueImportBatchDelete } from './delete-batch-queue';

describe('DELETE /import/batch/:batchId', () => {
  it('deletes every transaction of the batch and restores the account balance', async () => {
    const account = await helpers.createAccount({ raw: true });
    const balanceBeforeImport = account.currentBalance;

    const summary = await helpers.runCsvImport({
      accountId: account.id,
      currencyCode: account.currencyCode,
      recalculateBalance: true,
    });

    const result = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(result.deletedCount).toBe(2);
    expect(result.deletedIds.toSorted()).toEqual(summary.newTransactionIds.toSorted());

    const remaining = await helpers.getTransactions({ batchId: summary.batchId, raw: true });
    expect(remaining).toHaveLength(0);

    const accountAfterDelete = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterDelete.currentBalance).toBe(balanceBeforeImport);
  });

  it('restores current and initial balance when the import absorbed its rows into the opening balance', async () => {
    const account = await helpers.createAccount({ raw: true });
    const historyBeforeImport = await helpers.getBalanceHistory({ accountId: account.id, raw: true });

    const summary = await helpers.runCsvImport({
      accountId: account.id,
      currencyCode: account.currencyCode,
      recalculateBalance: false,
    });

    const accountAfterImport = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterImport.currentBalance).toBe(account.currentBalance);

    await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });

    const accountAfterDelete = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterDelete.currentBalance).toBe(account.currentBalance);
    expect(accountAfterDelete.initialBalance).toBe(account.initialBalance);

    // Compared as value sets: the days the deleted rows sat on keep flat records.
    const historyAfterDelete = await helpers.getBalanceHistory({ accountId: account.id, raw: true });
    expect(new Set(historyAfterDelete.map((record) => record.amount))).toEqual(
      new Set(historyBeforeImport.map((record) => record.amount)),
    );
  });

  it('restores both balances when a recalculating import absorbed rows older than the latest transaction', async () => {
    const account = await helpers.createAccount({ raw: true });
    // Newer than both CSV rows, so the import classifies them as history and absorbs them.
    await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({ accountId: account.id, time: new Date('2024-06-01').toISOString() }),
      raw: true,
    });
    const accountBeforeImport = await helpers.getAccount({ id: account.id, raw: true });

    const summary = await helpers.runCsvImport({
      accountId: account.id,
      currencyCode: account.currencyCode,
      recalculateBalance: true,
    });

    const accountAfterImport = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterImport.currentBalance).toBe(accountBeforeImport.currentBalance);
    expect(accountAfterImport.initialBalance).not.toBe(accountBeforeImport.initialBalance);

    await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });

    const accountAfterDelete = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterDelete.currentBalance).toBe(accountBeforeImport.currentBalance);
    expect(accountAfterDelete.initialBalance).toBe(accountBeforeImport.initialBalance);
  });

  it('restores the opening balance when every imported row was already deleted by hand', async () => {
    const account = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({ accountId: account.id, currencyCode: account.currencyCode });

    const manualDelete = await helpers.bulkDeleteTransactions({
      payload: { transactionIds: summary.newTransactionIds },
    });
    expect(manualDelete.statusCode).toBe(200);
    const accountAfterManualDelete = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterManualDelete.initialBalance).not.toBe(account.initialBalance);

    expect((await helpers.getTrash({ raw: true })).map((entry) => entry.id).toSorted()).toEqual(
      summary.newTransactionIds.toSorted(),
    );

    // The undo also removes the batch rows sitting in the trash, without moving the balance again.
    const result = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(result.deletedCount).toBe(summary.newTransactionIds.length);
    expect(result.deletedIds.toSorted()).toEqual(summary.newTransactionIds.toSorted());
    expect(await helpers.getTrash({ raw: true })).toEqual([]);

    const accountAfterDelete = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterDelete.currentBalance).toBe(account.currentBalance);
    expect(accountAfterDelete.initialBalance).toBe(account.initialBalance);

    // The batch row is gone with the first undo, so a repeat reverses nothing.
    await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    const accountAfterRepeat = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterRepeat.initialBalance).toBe(account.initialBalance);
  });

  it('undoes one of two imports absorbed into the same account and leaves the other intact', async () => {
    const account = await helpers.createAccount({ raw: true });
    const first = await helpers.runCsvImport({ accountId: account.id, currencyCode: account.currencyCode });
    const accountAfterFirstImport = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterFirstImport.initialBalance).not.toBe(account.initialBalance);
    // Expenses 10 + 20 + 5, so this batch absorbs 35 against the first batch's 30.
    const second = await helpers.runCsvImport({
      accountId: account.id,
      currencyCode: account.currencyCode,
      extraRows: [`2024-01-18,5.00,Snack,,A,${account.currencyCode},expense`],
    });
    expect(second.newTransactionIds).toHaveLength(3);

    await helpers.deleteImportBatch({ batchId: first.batchId, raw: true });

    const accountAfterFirstUndo = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterFirstUndo.currentBalance).toBe(account.currentBalance);
    expect(Number(accountAfterFirstUndo.initialBalance)).toBe(Number(account.initialBalance) + 35);
    const secondBatchRows = await helpers.getTransactions({ batchId: second.batchId, raw: true });
    expect(secondBatchRows.map((tx) => tx.id).toSorted()).toEqual(second.newTransactionIds.toSorted());

    await helpers.deleteImportBatch({ batchId: second.batchId, raw: true });

    const accountAfterSecondUndo = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterSecondUndo.initialBalance).toBe(account.initialBalance);
  });

  it('undoes a batch requested with an upper-cased batchId', async () => {
    const account = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({ accountId: account.id, currencyCode: account.currencyCode });

    const result = await helpers.deleteImportBatch({ batchId: summary.batchId.toUpperCase(), raw: true });
    expect(result.deletedCount).toBe(summary.newTransactionIds.length);

    const accountAfterDelete = await helpers.getAccount({ id: account.id, raw: true });
    expect(accountAfterDelete.currentBalance).toBe(account.currentBalance);
    expect(accountAfterDelete.initialBalance).toBe(account.initialBalance);
  });

  it('deletes an account the import created when it has no other transactions', async () => {
    const summary = await helpers.runCsvImport({ currencyCode: global.BASE_CURRENCY_CODE });
    const created = (await helpers.getAccounts()).find((account) => account.name === 'A')!;
    expect(created).toBeDefined();

    const result = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(result.deletedCount).toBe(2);

    expect((await helpers.getAccounts()).find((account) => account.id === created.id)).toBeUndefined();
  });

  it('keeps an account the import created when the user added a transaction to it', async () => {
    const summary = await helpers.runCsvImport({ currencyCode: global.BASE_CURRENCY_CODE });
    const created = (await helpers.getAccounts()).find((account) => account.name === 'A')!;
    const [manualTx] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({ accountId: created.id, transactionType: TRANSACTION_TYPES.income }),
      raw: true,
    });
    const accountBeforeDelete = await helpers.getAccount({ id: created.id, raw: true });

    await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });

    const remaining = await helpers.getTransactions({ accountIds: [created.id], raw: true });
    expect(remaining.map((tx) => tx.id)).toEqual([manualTx!.id]);

    // Only the two imported expenses (10 + 20) come off the balance.
    const accountAfterDelete = await helpers.getAccount({ id: created.id, raw: true });
    expect(Number(accountAfterDelete.currentBalance)).toBe(Number(accountBeforeDelete.currentBalance) + 30);
    expect(accountAfterDelete.initialBalance).toBe(accountBeforeDelete.initialBalance);
  });

  it('reverts the entered-balance shift on a created account the user added a transaction to', async () => {
    const summary = await helpers.runCsvImport({ currencyCode: global.BASE_CURRENCY_CODE, enteredBalance: 500 });
    const created = (await helpers.getAccounts()).find((account) => account.name === 'A')!;
    expect(Number(created.currentBalance)).toBe(500);
    expect(Number(created.initialBalance)).toBe(530);

    await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: created.id,
        amount: 50,
        transactionType: TRANSACTION_TYPES.expense,
      }),
      raw: true,
    });

    await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });

    const accountAfterDelete = await helpers.getAccount({ id: created.id, raw: true });
    expect(Number(accountAfterDelete.initialBalance)).toBe(0);
    expect(Number(accountAfterDelete.currentBalance)).toBe(-50);
  });

  it('undoes a batch that both created an account and absorbed into a linked one', async () => {
    const linked = await helpers.createAccount({ raw: true });

    const summary = await helpers.runCsvImport({ currencyCode: linked.currencyCode, incomeAccountId: linked.id });
    expect((await helpers.getAccounts()).some((account) => account.name === 'A')).toBe(true);
    const linkedAfterImport = await helpers.getAccount({ id: linked.id, raw: true });
    expect(linkedAfterImport.initialBalance).not.toBe(linked.initialBalance);

    const result = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(result.deletedCount).toBe(3);

    expect((await helpers.getAccounts()).map((account) => account.id)).toEqual([linked.id]);

    const linkedAfterDelete = await helpers.getAccount({ id: linked.id, raw: true });
    expect(linkedAfterDelete.currentBalance).toBe(linked.currentBalance);
    expect(linkedAfterDelete.initialBalance).toBe(linked.initialBalance);
  });

  it('deleting an account removes its batch effects, so a later undo is a no-op', async () => {
    const account = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({
      accountId: account.id,
      currencyCode: account.currencyCode,
      recalculateBalance: false,
    });

    const accountDelete = await helpers.deleteAccount({ id: account.id, raw: false });
    expect(accountDelete.statusCode).toBe(200);

    const response = await helpers.deleteImportBatch({ batchId: summary.batchId });
    expect(response.statusCode).toBe(200);
    expect(response.body.response).toEqual({ deletedCount: 0, deletedIds: [] });
  });

  it('is a no-op success for a batchId with no matching transactions', async () => {
    const result = await helpers.deleteImportBatch({
      batchId: '00000000-0000-0000-0000-000000000000',
      raw: true,
    });

    expect(result).toEqual({ deletedCount: 0, deletedIds: [] });
  });

  it('rejects a non-uuid batchId', async () => {
    const response = await helpers.deleteImportBatch({ batchId: 'not-a-uuid' });

    expect(response.statusCode).toBe(422);
  });

  it('returns 401 for an unauthenticated request', async () => {
    const response = await withoutSession(() =>
      helpers.deleteImportBatch({ batchId: '00000000-0000-0000-0000-000000000000' }),
    );

    expect(response.statusCode).toBe(401);
  });

  it("never deletes another user's batch, even when the batchId is known", async () => {
    const account = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({ accountId: account.id, currencyCode: account.currencyCode });

    const otherUser = await signUpSecondUser();
    const otherResult = await asUser({
      cookies: otherUser.cookies,
      fn: () => helpers.deleteImportBatch({ batchId: summary.batchId, raw: true }),
    });
    // Scoped to the caller, so another user's batchId resolves as the no-op
    // success case (see the "no matching transactions" test above) — not a leak.
    expect(otherResult).toEqual({ deletedCount: 0, deletedIds: [] });

    // The owner's transactions must still be there — the other user's attempt was a no-op.
    const stillThere = await helpers.getTransactions({ batchId: summary.batchId, raw: true });
    expect(stillThere).toHaveLength(2);
  });

  it('rejects undoing a batch whose account was later connected to a bank', async () => {
    await helpers.addUserCurrencies({ currencyCodes: ['USD'], raw: true });
    const account = await helpers.createAccount({
      payload: helpers.buildAccountPayload({ currencyCode: 'USD' }),
      raw: true,
    });
    const summary = await helpers.runCsvImport({ accountId: account.id, currencyCode: 'USD' });

    await attachSyntheticBankAccount({ accountId: account.id });

    const response = await helpers.deleteImportBatch({ batchId: summary.batchId });
    expect(response.statusCode).toBe(422);

    // Blocked before deletion, not partially applied.
    const stillThere = await helpers.getTransactions({ batchId: summary.batchId, raw: true });
    expect(stillThere).toHaveLength(2);
  });

  it('undoes an emptied batch whose created account was later connected to a bank, keeping the account', async () => {
    await helpers.addUserCurrencies({ currencyCodes: ['USD'], raw: true });
    const summary = await helpers.runCsvImport({ currencyCode: 'USD' });
    const created = (await helpers.getAccounts()).find((account) => account.name === 'A')!;
    expect(created).toBeDefined();

    const manualDelete = await helpers.bulkDeleteTransactions({
      payload: { transactionIds: summary.newTransactionIds },
    });
    expect(manualDelete.statusCode).toBe(200);
    await attachSyntheticBankAccount({ accountId: created.id });

    const historyBeforeUndo = await helpers.getBatchesHistory({ raw: true });
    expect(historyBeforeUndo.items.map((item) => item.batchId)).toEqual([summary.batchId]);

    const result = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(result.deletedIds.toSorted()).toEqual(summary.newTransactionIds.toSorted());
    expect(await helpers.getTrash({ raw: true })).toEqual([]);

    expect(await helpers.getBatchesHistory({ raw: true })).toEqual({ items: [], totalCount: 0 });
    expect((await helpers.getAccounts()).some((account) => account.id === created.id)).toBe(true);
  });

  it('unlinks (but does not delete) a transfer leg linked to a transaction outside the batch', async () => {
    const account = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({ accountId: account.id, currencyCode: account.currencyCode });

    const otherAccount = await helpers.createAccount({ raw: true });
    const [manualTx] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: otherAccount.id,
        transactionType: TRANSACTION_TYPES.income,
      }),
      raw: true,
    });

    const linkedBatchTxId = summary.newTransactionIds[0]!;
    await helpers.linkTransactions({
      payload: { ids: [[manualTx!.id as RecordId, linkedBatchTxId as RecordId]] },
      raw: true,
    });

    const result = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(result.deletedCount).toBe(2);
    expect(result.deletedIds.toSorted()).toEqual(summary.newTransactionIds.toSorted());

    const remainingBatchTxs = await helpers.getTransactions({ batchId: summary.batchId, raw: true });
    expect(remainingBatchTxs).toHaveLength(0);

    // The linked transaction survives, demoted to a standalone out-of-wallet row.
    const [manualTxAfter] = await helpers.getTransactions({ accountIds: [otherAccount.id], raw: true });
    expect(manualTxAfter?.id).toBe(manualTx!.id);
    expect(manualTxAfter?.transferNature).toBe(TRANSACTION_TRANSFER_NATURE.transfer_out_wallet);
    expect(manualTxAfter?.transferId).toBeNull();
  });

  it('hard-deletes the linked external transaction too when deleteLinkedTransfers is true', async () => {
    const account = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({ accountId: account.id, currencyCode: account.currencyCode });

    const otherAccount = await helpers.createAccount({ raw: true });
    const [manualTx] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: otherAccount.id,
        transactionType: TRANSACTION_TYPES.income,
      }),
      raw: true,
    });

    const linkedBatchTxId = summary.newTransactionIds[0]!;
    await helpers.linkTransactions({
      payload: { ids: [[manualTx!.id as RecordId, linkedBatchTxId as RecordId]] },
      raw: true,
    });

    const result = await helpers.deleteImportBatch({
      batchId: summary.batchId,
      deleteLinkedTransfers: true,
      raw: true,
    });
    expect(result.deletedCount).toBe(3);
    expect(result.deletedIds.toSorted()).toEqual([...summary.newTransactionIds, manualTx!.id].toSorted());

    const manualTxAfter = await helpers.getTransactions({ accountIds: [otherAccount.id], raw: true });
    expect(manualTxAfter).toHaveLength(0);
  });

  it('deletes a trashed linked external transaction too when deleteLinkedTransfers is true', async () => {
    const account = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({ accountId: account.id, currencyCode: account.currencyCode });

    const otherAccount = await helpers.createAccount({ raw: true });
    const [manualTx] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: otherAccount.id,
        transactionType: TRANSACTION_TYPES.income,
      }),
      raw: true,
    });

    const linkedBatchTxId = summary.newTransactionIds[0]!;
    await helpers.linkTransactions({
      payload: { ids: [[manualTx!.id as RecordId, linkedBatchTxId as RecordId]] },
      raw: true,
    });
    expect((await helpers.deleteTransaction({ id: linkedBatchTxId })).statusCode).toBe(200);
    const [trashEntry, ...otherEntries] = await helpers.getTrash({ raw: true });
    expect(otherEntries).toEqual([]);
    expect(trashEntry!.transactions.map((tx) => tx.id).toSorted()).toEqual([linkedBatchTxId, manualTx!.id].toSorted());

    const result = await helpers.deleteImportBatch({
      batchId: summary.batchId,
      deleteLinkedTransfers: true,
      raw: true,
    });
    expect(result.deletedCount).toBe(3);
    expect(result.deletedIds.toSorted()).toEqual([...summary.newTransactionIds, manualTx!.id].toSorted());
    expect(await helpers.getTrash({ raw: true })).toEqual([]);
  });

  it('deletes an intra-batch transfer pair fully and counts both legs', async () => {
    const account = await helpers.createAccount({ raw: true });
    const otherAccount = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({
      accountId: account.id,
      currencyCode: account.currencyCode,
      incomeAccountId: otherAccount.id,
    });
    expect(summary.newTransactionIds).toHaveLength(3);

    const imported = await helpers.getTransactions({ batchId: summary.batchId, raw: true });
    const income = imported.find((tx) => tx.transactionType === TRANSACTION_TYPES.income)!;
    const expense = imported.find((tx) => tx.transactionType === TRANSACTION_TYPES.expense)!;
    await helpers.linkTransactions({
      payload: { ids: [[income.id as RecordId, expense.id as RecordId]] },
      raw: true,
    });

    const result = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(result.deletedCount).toBe(3);
    expect(result.deletedIds.toSorted()).toEqual(summary.newTransactionIds.toSorted());

    const remaining = await helpers.getTransactions({ batchId: summary.batchId, raw: true });
    expect(remaining).toHaveLength(0);

    for (const linked of [account, otherAccount]) {
      const afterDelete = await helpers.getAccount({ id: linked.id, raw: true });
      expect(afterDelete.currentBalance).toBe(linked.currentBalance);
      expect(afterDelete.initialBalance).toBe(linked.initialBalance);
    }
  });
});

describe('stalled non-import jobs and unfinished import journals', () => {
  it('keeps an unfinished import protected after a batch-delete failure event', async () => {
    const user = (await helpers.makeRequest({ method: 'get', url: '/user', raw: true })) as { id: number };
    const account = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({
      accountId: account.id,
      currencyCode: account.currencyCode,
      recalculateBalance: false,
    });
    const batch = await ImportBatches.findOne({ where: { userId: user.id, batchId: summary.batchId } });
    expect(batch).not.toBeNull();
    // Synthetic unfinished journal, backed by real imported rows and balance effects.
    await batch!.update({ finishedAt: null, importedAt: new Date() });
    const before = await helpers.getAccount({ id: account.id, raw: true });
    expect((await helpers.deleteImportBatch({ batchId: summary.batchId })).statusCode).toBe(423);

    // Inject the retained batch-delete worker's failure event against an isolated job.
    // Never let its destructive processor run: remove the job before resuming.
    const stalled = new Error('job stalled more than allowable limit');
    await importBatchDeleteWorker.pause();
    try {
      const deleteId = `fixture-delete-${randomUUID()}`;
      const deleteJob = await importBatchDeleteQueue.add(
        deleteId,
        { userId: user.id, batchId: randomUUID(), deleteLinkedTransfers: false },
        { jobId: deleteId },
      );
      try {
        const updateSpy = jest.spyOn(ImportBatches, 'update');
        try {
          importBatchDeleteWorker.emit('failed', deleteJob, stalled, 'active');
          await Promise.all(updateSpy.mock.results.map((result) => result.value));
          expect(updateSpy).not.toHaveBeenCalled();
        } finally {
          updateSpy.mockRestore();
        }
      } finally {
        await deleteJob.remove();
      }
    } finally {
      importBatchDeleteWorker.resume();
    }

    await batch!.reload();
    expect(batch!.finishedAt).toBeNull();
    expect((await helpers.deleteImportBatch({ batchId: summary.batchId })).statusCode).toBe(423);
    const remaining = await helpers.getTransactions({ batchId: summary.batchId, raw: true });
    expect(remaining.map((row) => row.id).toSorted()).toEqual(summary.newTransactionIds.toSorted());
    expect(await helpers.getAccount({ id: account.id, raw: true })).toMatchObject({
      currentBalance: before.currentBalance,
      initialBalance: before.initialBalance,
    });

    // Only legitimate completion reopens undo; existing reversal behavior is unchanged.
    await batch!.update({ finishedAt: new Date() });
    const result = await helpers.deleteImportBatch({ batchId: summary.batchId, raw: true });
    expect(result.deletedIds.toSorted()).toEqual(summary.newTransactionIds.toSorted());
    expect(await helpers.getTransactions({ batchId: summary.batchId, raw: true })).toHaveLength(0);
    expect(await helpers.getAccount({ id: account.id, raw: true })).toMatchObject({
      currentBalance: account.currentBalance,
      initialBalance: account.initialBalance,
    });
  }, 60000);
});

describe('stalled importer reports and unfinished import journals', () => {
  it('keeps a different same-user import protected after a late failure event', async () => {
    const user = (await helpers.makeRequest({ method: 'get', url: '/user', raw: true })) as { id: number };
    const previousAccount = await helpers.createAccount({ raw: true });
    const previous = await helpers.runCsvImport({
      accountId: previousAccount.id,
      currencyCode: previousAccount.currencyCode,
    });
    const account = await helpers.createAccount({ raw: true });
    const active = await helpers.runCsvImport({ accountId: account.id, currencyCode: account.currencyCode });
    // Use a real earlier job object to deliver a synthetic late notice; no worker crash or lock loss is simulated.
    const completed = await csvImportQueue.getJobs(['completed'], 0, 99);
    const earlierJob = completed.find(
      (job) => job.data.userId === user.id && job.returnvalue?.summary?.batchId === previous.batchId,
    );
    expect(earlierJob).toBeDefined();
    const batch = await ImportBatches.findOne({ where: { userId: user.id, batchId: active.batchId } });
    expect(batch).not.toBeNull();
    await batch!.update({ finishedAt: null, importedAt: new Date() });
    const before = await helpers.getAccount({ id: account.id, raw: true });
    try {
      const updateSpy = jest.spyOn(ImportBatches, 'update');
      try {
        csvImportWorker.emit('failed', earlierJob!, new Error('job stalled more than allowable limit'), 'active');
        await Promise.all(updateSpy.mock.results.map((result) => result.value));
        expect(updateSpy).not.toHaveBeenCalled();
      } finally {
        updateSpy.mockRestore();
      }
      await batch!.reload();
      expect(batch!.finishedAt).toBeNull();
      expect((await helpers.deleteImportBatch({ batchId: active.batchId })).statusCode).toBe(423);
      const rows = await helpers.getTransactions({ batchId: active.batchId, raw: true });
      expect(rows.map((row) => row.id).toSorted()).toEqual(active.newTransactionIds.toSorted());
      expect(await helpers.getAccount({ id: account.id, raw: true })).toMatchObject({
        currentBalance: before.currentBalance,
        initialBalance: before.initialBalance,
      });
    } finally {
      await batch!.update({ finishedAt: new Date() });
    }
    const reversed = await helpers.deleteImportBatch({ batchId: active.batchId, raw: true });
    expect(reversed.deletedIds.toSorted()).toEqual(active.newTransactionIds.toSorted());
  }, 60000);
});

describe('background delete lock ownership', () => {
  it('keeps the real write lock through failed and missing queue snapshots while its processor is live', async () => {
    const user = (await helpers.makeRequest({ method: 'get', url: '/user', raw: true })) as { id: number };
    const userId = user.id;
    const account = await helpers.createAccount({ raw: true });
    const summary = await helpers.runCsvImport({
      accountId: account.id,
      currencyCode: account.currencyCode,
      recalculateBalance: false,
    });
    const before = await helpers.getAccount({ id: account.id, raw: true });
    const lockKey = buildLockKey(userId);
    let jobId: string | undefined;

    // Pin the real import journal so the delete worker cannot finish its DB
    // transaction. Queue directly to test the worker without another 1001-row
    // fixture; the HTTP threshold and ordinary worker flow have their own tests.
    const blocker = await authPool.connect();
    try {
      await blocker.query('BEGIN');
      await blocker.query("SET LOCAL lock_timeout = '5s'");
      await blocker.query("SET LOCAL idle_in_transaction_session_timeout = '45s'");
      const pinned = await blocker.query(
        'SELECT id FROM "ImportBatches" WHERE "userId" = $1 AND "batchId" = $2 FOR UPDATE',
        [userId, summary.batchId],
      );
      expect(pinned.rowCount).toBe(1);
      jobId = await queueImportBatchDelete({ userId, batchId: summary.batchId, deleteLinkedTransfers: false });
      const deadline = Date.now() + 15_000;
      while ((await redisClient.get(lockKey)) !== jobId) {
        if (Date.now() >= deadline) throw new Error('Delete worker did not acquire its write lock');
        await new Promise((resolve) => setTimeout(resolve, 50));
      }

      const job = await importBatchDeleteQueue.getJob(jobId);
      expect(job).toBeDefined();
      expect(await job!.getState()).toBe('active');

      // Inject only the poll snapshots, not a crash or a state mutation in Redis.
      // The actual worker is live and cannot finish while the journal is pinned.
      const stateSpy = jest.spyOn(job!, 'getState').mockResolvedValue('failed');
      job!.failedReason = 'job stalled more than allowable limit';
      const lookupSpy = jest
        .spyOn(importBatchDeleteQueue, 'getJob')
        .mockResolvedValueOnce(job)
        .mockResolvedValueOnce(job)
        .mockResolvedValueOnce(undefined);
      try {
        expect(await helpers.getImportBatchDeleteStatus({ raw: true })).toMatchObject({ state: 'failed', jobId });
        expect(await redisClient.get(lockKey)).toBe(jobId);
        expect(await helpers.getImportBatchDeleteStatus({ raw: true })).toEqual({ state: 'idle' });
        expect(await redisClient.get(lockKey)).toBe(jobId);
        const guarded = await helpers.makeRequest<ErrorResponse>({
          method: 'post',
          url: '/accounts',
          payload: helpers.buildAccountPayload(),
        });
        expect(guarded.statusCode).toBe(423);
        expect(guarded.body.response.code).toBe(API_ERROR_CODES.baseCurrencyChangeInProgress);
        expect(await helpers.getAccount({ id: account.id, raw: true })).toMatchObject({
          currentBalance: before.currentBalance,
          initialBalance: before.initialBalance,
        });
      } finally {
        lookupSpy.mockRestore();
        stateSpy.mockRestore();
      }
    } finally {
      try {
        await blocker.query('ROLLBACK');
      } finally {
        blocker.release();
      }
      if (jobId) {
        expect(await waitForImportBatchDelete()).toEqual({
          state: 'completed',
          jobId,
          deletedCount: summary.newTransactionIds.length,
        });
      }
    }

    expect(jobId).toBeDefined();
    expect(await redisClient.get(lockKey)).toBeNull();
    expect(await helpers.getTransactions({ batchId: summary.batchId, raw: true })).toHaveLength(0);
    expect(await helpers.getAccount({ id: account.id, raw: true })).toMatchObject({
      currentBalance: account.currentBalance,
      initialBalance: account.initialBalance,
    });

    // The terminal poll still reconciles an orphan with the exact job id,
    // but must never clear a different owner's lock.
    const newerJobId = randomUUID();
    try {
      expect(await acquireBaseCurrencyLock({ userId, jobId: jobId! })).toBe(true);
      expect(await helpers.getImportBatchDeleteStatus({ raw: true })).toMatchObject({ state: 'completed', jobId });
      expect(await redisClient.get(lockKey)).toBeNull();
      expect(await acquireBaseCurrencyLock({ userId, jobId: newerJobId })).toBe(true);
      expect(await helpers.getImportBatchDeleteStatus({ raw: true })).toMatchObject({ state: 'completed', jobId });
      expect(await redisClient.get(lockKey)).toBe(newerJobId);
    } finally {
      await releaseBaseCurrencyLockIfOwned({ userId, jobId: jobId! });
      await releaseBaseCurrencyLockIfOwned({ userId, jobId: newerJobId });
    }
    expect((await helpers.createAccount()).statusCode).toBe(200);
  }, 60000);
});

describe('background delete for batches above the sync cap', () => {
  const OVERSIZED_BATCH_ROWS = 1001;
  const IMPORT_TIMEOUT_MS = 120_000;

  it('reports idle when no delete job exists', async () => {
    const status = await helpers.getImportBatchDeleteStatus({ raw: true });

    expect(status).toEqual({ state: 'idle' });
  });

  it('returns 401 for an unauthenticated status request', async () => {
    const response = await withoutSession(() => helpers.getImportBatchDeleteStatus());

    expect(response.statusCode).toBe(401);
  });

  it(
    'answers 202 with a job id, deletes every row in the background and restores current and initial balance',
    async () => {
      const account = await helpers.createAccount({ raw: true });

      const summary = await helpers.runCsvImport({
        accountId: account.id,
        currencyCode: account.currencyCode,
        recalculateBalance: false,
        extraRows: Array.from(
          { length: OVERSIZED_BATCH_ROWS - 2 },
          (_, i) => `2024-02-01,${(1 + i * 0.01).toFixed(2)},Row ${i},,A,${account.currencyCode},expense`,
        ),
        timeoutMs: IMPORT_TIMEOUT_MS,
      });
      expect(summary.newTransactionIds).toHaveLength(OVERSIZED_BATCH_ROWS);

      const accountAfterImport = await helpers.getAccount({ id: account.id, raw: true });
      expect(accountAfterImport.currentBalance).toBe(account.currentBalance);
      expect(accountAfterImport.initialBalance).not.toBe(account.initialBalance);

      const response = await helpers.deleteImportBatch({ batchId: summary.batchId });
      expect(response.statusCode).toBe(202);
      const { jobId } = response.body.response as unknown as { jobId: string };
      expect(jobId).toEqual(expect.any(String));

      const inflight = await helpers.getImportBatchDeleteStatus({ raw: true });
      expect(inflight.state).not.toBe('idle');

      // Whether the worker already holds the lock (route guard) or not yet (enqueue
      // guard), a second delete is refused while the first is in flight.
      const second = await helpers.deleteImportBatch({ batchId: summary.batchId });
      expect(second.statusCode).toBe(423);

      const status = await waitForImportBatchDelete({ timeoutMs: IMPORT_TIMEOUT_MS });
      expect(status).toEqual({ state: 'completed', jobId, deletedCount: OVERSIZED_BATCH_ROWS });

      // The lock is released with the job, so writes flow again.
      const afterDelete = await helpers.createAccount();
      expect(afterDelete.statusCode).toBe(200);

      const remaining = await helpers.getTransactions({ batchId: summary.batchId, raw: true });
      expect(remaining).toHaveLength(0);

      const accountAfterDelete = await helpers.getAccount({ id: account.id, raw: true });
      expect(accountAfterDelete.currentBalance).toBe(account.currentBalance);
      expect(accountAfterDelete.initialBalance).toBe(account.initialBalance);
    },
    IMPORT_TIMEOUT_MS * 3,
  );

  it(
    'rejects an oversized batch on a now bank-linked account immediately instead of queueing it',
    async () => {
      await helpers.addUserCurrencies({ currencyCodes: ['USD'], raw: true });
      const account = await helpers.createAccount({
        payload: helpers.buildAccountPayload({ currencyCode: 'USD' }),
        raw: true,
      });
      const summary = await helpers.runCsvImport({
        accountId: account.id,
        currencyCode: 'USD',
        extraRows: Array.from(
          { length: OVERSIZED_BATCH_ROWS - 2 },
          (_, i) => `2024-02-01,${(1 + i * 0.01).toFixed(2)},Row ${i},,A,USD,expense`,
        ),
        timeoutMs: IMPORT_TIMEOUT_MS,
      });
      expect(summary.newTransactionIds).toHaveLength(OVERSIZED_BATCH_ROWS);

      await attachSyntheticBankAccount({ accountId: account.id });

      const response = await helpers.deleteImportBatch({ batchId: summary.batchId });
      expect(response.statusCode).toBe(422);

      const status = await helpers.getImportBatchDeleteStatus({ raw: true });
      expect(status).toEqual({ state: 'idle' });

      const [firstPage, secondPage] = await Promise.all([
        helpers.getTransactions({ batchId: summary.batchId, limit: 1000, raw: true }),
        helpers.getTransactions({ batchId: summary.batchId, limit: 1000, offset: 1000, raw: true }),
      ]);
      expect(firstPage.length + secondPage.length).toBe(OVERSIZED_BATCH_ROWS);
    },
    IMPORT_TIMEOUT_MS * 2,
  );
});
