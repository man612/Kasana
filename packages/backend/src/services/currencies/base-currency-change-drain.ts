import { t } from '@i18n/index';
import { budgetBakersWalletImportQueue } from '@services/import-export/budget-bakers-wallet-import';
import { csvImportQueue } from '@services/import-export/csv-import/csv-import-queue';
import { msMoneyImportQueue } from '@services/import-export/ms-money-import';
import { ofxImportQueue } from '@services/import-export/ofx-import';
import { statementImportQueue } from '@services/import-export/statement-parser/statement-import-queue';
import { ynabImportQueue } from '@services/import-export/ynab-import';
import { Queue } from 'bullmq';

// Real drain windows in prod, compressed in tests so the e2e suites that enqueue a
// genuine job don't each pay the full grace/timeout. The 5s grace covers in-flight
// HTTP writes and cron iterations, which resolve FX from the DB and commit sub-second.
const IS_TEST = process.env.NODE_ENV === 'test';
const POLL_INTERVAL_MS = IS_TEST ? 250 : 2000;
const GRACE_MS = IS_TEST ? 100 : 5000;
const TIMEOUT_MS = IS_TEST ? 3000 : 5 * 60 * 1000;

const sleep = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

// Typed as the base `Queue` so the importers' distinct generic data types
// collapse to one callable `getJobs` signature.
const importQueues: Queue[] = [
  csvImportQueue,
  ynabImportQueue,
  budgetBakersWalletImportQueue,
  msMoneyImportQueue,
  ofxImportQueue,
  statementImportQueue,
];

/** Import workers write transactions row-by-row; an active job for this user could
 *  commit rows against the old base. Count active jobs across every importer. */
async function countActiveImportJobsForUser({ userId }: { userId: number }): Promise<number> {
  const jobsPerQueue = await Promise.all(importQueues.map((queue) => queue.getJobs(['active'])));
  return jobsPerQueue.flat().filter((job) => (job.data as { userId?: number }).userId === userId).length;
}

/**
 * Drain retained import writers before changing the base currency.
 * Bank queues are retired and must not be discovered or restarted here.
 * Keep the existing timeout and grace for current import, HTTP and cron writes.
 */
export async function drainUserWriters({ userId }: { userId: number }): Promise<void> {
  const deadline = Date.now() + TIMEOUT_MS;

  while (Date.now() < deadline) {
    if ((await countActiveImportJobsForUser({ userId })) === 0) {
      await sleep(GRACE_MS);
      return;
    }

    await sleep(POLL_INTERVAL_MS);
  }

  throw new Error(t({ key: 'currencies.baseCurrencyChangeSyncInProgress' }));
}
