import { API_ERROR_CODES, TRANSACTION_TYPES } from '@bt/shared/types';
import { beforeEach, describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import Transactions from '@models/transactions.model';
import { csvImportQueue, csvImportWorker } from '@services/import-export/csv-import/csv-import-queue';
import * as helpers from '@tests/helpers';
import { Job, Queue, Worker } from 'bullmq';
import { randomUUID } from 'node:crypto';

// Hold a real active BullMQ job in the retained, Jest-namespaced CSV queue.
// A controlled test worker owns the fixture, not the production import processor:
// it performs no financial writes and resolves only when the test releases it.
const withActiveImportWriter = async ({
  userId,
  fn,
}: {
  userId: number;
  fn: (releaseWriter: () => Promise<void>) => Promise<void>;
}) => {
  await csvImportWorker.pause();
  const redisConnection = { host: process.env.APPLICATION_REDIS_HOST, maxRetriesPerRequest: null };
  const queue = new Queue<{ userId: number }>(csvImportQueue.name, { connection: redisConnection });
  const jobId = `drain-fixture-${randomUUID()}`;
  let release!: () => void;
  const held = new Promise<void>((resolve) => {
    release = resolve;
  });
  let job: Job<{ userId: number }> | undefined;
  let worker: Worker<{ userId: number }> | undefined;
  try {
    // Never let this controlled worker consume any unrelated fixture.
    expect(await queue.getJobs(['active', 'waiting', 'delayed', 'paused', 'prioritized'])).toHaveLength(0);
    job = await queue.add('drain-fixture', { userId }, { jobId, attempts: 1 });
    worker = new Worker<{ userId: number }>(
      queue.name,
      async (activeJob) => {
        if (activeJob.id !== jobId) throw new Error('Unexpected job in isolated drain fixture');
        await held;
      },
      { connection: redisConnection },
    );
    const deadline = Date.now() + 5000;
    while (Date.now() < deadline && (await job.getState()) !== 'active') {
      await helpers.sleep(25);
    }
    expect(await job.getState()).toBe('active');
    expect((await csvImportQueue.getJobs(['active'])).map((activeJob) => activeJob.id)).toContain(jobId);

    await fn(async () => {
      release();
      await worker!.close();
      expect(await job!.getState()).toBe('completed');
    });
  } finally {
    release();
    try {
      await worker?.close();
      await job?.remove();
    } finally {
      try {
        await queue.close();
      } finally {
        csvImportWorker.resume();
      }
    }
  }
};

/**
 * GET /user/currencies/change-base/status. The change runs as a background job any
 * device polls to drive the blocking overlay. These tests drive the full lifecycle
 * (idle → queued/running → completed) through the HTTP helpers, plus the
 * double-enqueue 423 and a deterministic failure.
 */
describe('Base-currency change status endpoint', () => {
  let seededBaseCode: string;
  const readBaseCode = async () =>
    (await helpers.getUserCurrencies()).find((currency) => currency.isDefaultCurrency)?.currency.code;

  beforeEach(async () => {
    // Onboarding already assigned the test owner's base. The initial-base route
    // rejects reassignment (and non-IDR beta selection); do not ignore that error.
    // Snapshot the real seeded base, require that it matches the test harness,
    // and make sure the requested USD conversion is a genuine change.
    seededBaseCode = global.BASE_CURRENCY.code;
    expect(await readBaseCode()).toBe(seededBaseCode);
    expect(seededBaseCode).not.toBe('USD');
    await helpers.addUserCurrencies({
      currencyCodes: ['EUR', 'USD'],
      raw: true,
    });
  });

  it('walks idle → queued/running → completed and actually changes refAmounts', async () => {
    const account = await helpers.createAccount({
      payload: helpers.buildAccountPayload({
        currencyCode: 'EUR',
        initialBalance: 10000,
      }),
      raw: true,
    });
    const [tx] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: account.id,
        amount: 5000,
        transactionType: TRANSACTION_TYPES.expense,
        time: new Date('2024-01-15').toISOString(),
      }),
      raw: true,
    });
    const originalRefAmount = tx.refAmount;

    const before = await helpers.getBaseCurrencyChangeStatus({ raw: true });
    expect(before.state).toEqual('idle');

    const enqueue = await helpers.changeBaseCurrency({
      newCurrencyCode: 'USD',
    });
    expect(enqueue.statusCode).toEqual(202);
    expect(enqueue.body.response.jobId).toBeTruthy();
    expect(enqueue.body.response.state).toEqual('queued');

    // The 5s (test: 100ms) drain grace keeps the job non-terminal long enough to
    // observe it in-flight right after enqueue.
    const inFlight = await helpers.getBaseCurrencyChangeStatus({ raw: true });
    expect(['queued', 'running']).toContain(inFlight.state);

    const settled = await helpers.waitForBaseCurrencyChangeSettled();
    helpers.expectBaseCurrencyChangeCompleted(settled);
    expect(settled.result.transactionsUpdated).toBeGreaterThan(0);
    expect(settled.jobId).toEqual(enqueue.body.response.jobId);

    // refAmount was actually rewritten into the new base (EUR→USD ≠ EUR→AED).
    // No `raw: true` here — it would bypass the Money getter and yield cents,
    // making the inequality against the API's decimal trivially (vacuously) true.
    const updatedTx = await Transactions.findByPk(tx.id);
    expect(updatedTx!.refCurrencyCode).toEqual('USD');
    expect(updatedTx!.refAmount.toNumber()).not.toEqual(originalRefAmount);
  });

  it('holds the job non-terminal while an import writer is active, then completes when it clears', async () => {
    const account = await helpers.createAccount({
      payload: helpers.buildAccountPayload({
        currencyCode: 'EUR',
        initialBalance: 10000,
      }),
      raw: true,
    });
    await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: account.id,
        amount: 5000,
        transactionType: TRANSACTION_TYPES.expense,
        time: new Date('2024-01-15').toISOString(),
      }),
      raw: true,
    });

    const owner = await helpers.getUserInfo({ raw: true });
    await withActiveImportWriter({
      userId: owner.id,
      fn: async (releaseWriter) => {
        const enqueue = await helpers.changeBaseCurrency({ newCurrencyCode: 'USD' });
        expect(enqueue.statusCode).toEqual(202);

        for (let i = 0; i < 3; i++) {
          await helpers.sleep(150);
          const status = await helpers.getBaseCurrencyChangeStatus({ raw: true });
          expect(['queued', 'running']).toContain(status.state);
        }
        expect(await readBaseCode()).toBe(seededBaseCode);

        await releaseWriter();
        const settled = await helpers.waitForBaseCurrencyChangeSettled();
        helpers.expectBaseCurrencyChangeCompleted(settled);
        expect(settled.result.transactionsUpdated).toBeGreaterThan(0);
        expect(settled.jobId).toEqual(enqueue.body.response.jobId);
        expect(await readBaseCode()).toBe('USD');
      },
    });
  });

  it('rejects a second enqueue while a change is already in progress', async () => {
    const first = await helpers.changeBaseCurrency({ newCurrencyCode: 'USD' });
    expect(first.statusCode).toEqual(202);

    // The lock is taken synchronously at enqueue (before the job is even queued),
    // so a second enqueue is rejected immediately — no wait for worker pickup.
    const second = await helpers.changeBaseCurrency({ newCurrencyCode: 'USD' });
    expect(second.statusCode).toEqual(ERROR_CODES.Locked);
    expect((second.body.response as unknown as { code: string }).code).toEqual(
      API_ERROR_CODES.baseCurrencyChangeInProgress,
    );

    // Drain the first job to terminal so it doesn't run against the next test's
    // truncated DB.
    const settled = await helpers.waitForBaseCurrencyChangeSettled();
    helpers.expectBaseCurrencyChangeCompleted(settled);
  });

  it('reports failed without mutating ledger values when an import writer blocks the drain past its timeout', async () => {
    const owner = await helpers.getUserInfo({ raw: true });
    const account = await helpers.createAccount({
      payload: helpers.buildAccountPayload({ currencyCode: 'EUR', initialBalance: 10000 }),
      raw: true,
    });
    const [tx] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: account.id,
        amount: 5000,
        transactionType: TRANSACTION_TYPES.expense,
        time: new Date('2024-01-15').toISOString(),
      }),
      raw: true,
    });
    const before = await helpers.getAccount({ id: account.id, raw: true });
    const beforeRow = (await Transactions.findByPk(tx.id))!;
    expect(beforeRow.refCurrencyCode).toBe(seededBaseCode);
    await withActiveImportWriter({
      userId: owner.id,
      fn: async () => {
        const status = await helpers.changeBaseCurrencyAndWait({ newCurrencyCode: 'USD' });
        helpers.expectBaseCurrencyChangeFailed(status);
        expect(status.error).toBeTruthy();
        const after = await helpers.getAccount({ id: account.id, raw: true });
        const afterRow = (await Transactions.findByPk(tx.id))!;
        expect(after.currentBalance).toBe(before.currentBalance);
        expect(after.refCurrentBalance).toBe(before.refCurrentBalance);
        expect(afterRow.amount.toCents()).toBe(beforeRow.amount.toCents());
        expect(afterRow.refAmount.toCents()).toBe(beforeRow.refAmount.toCents());
        expect(afterRow.refCurrencyCode).toBe(beforeRow.refCurrencyCode);
        expect(await readBaseCode()).toBe(seededBaseCode);
      },
    });

    const retry = await helpers.changeBaseCurrency({ newCurrencyCode: 'USD' });
    expect(retry.statusCode).toEqual(202);
    helpers.expectBaseCurrencyChangeCompleted(await helpers.waitForBaseCurrencyChangeSettled());
  }, 30000);

  it('does not wait for a different owner’s active import writer', async () => {
    const foreign = await helpers.provisionSecondUserWithBaseCurrency();
    const foreignApp = await helpers.findAppUserByEmail({ email: foreign.email });
    await withActiveImportWriter({
      userId: foreignApp.id,
      fn: async () => {
        const status = await helpers.changeBaseCurrencyAndWait({ newCurrencyCode: 'USD' });
        helpers.expectBaseCurrencyChangeCompleted(status);
      },
    });
  }, 30000);
});
