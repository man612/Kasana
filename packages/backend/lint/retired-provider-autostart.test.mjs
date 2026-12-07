import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { test } from 'node:test';

const readSource = (path) => readFileSync(new URL(path, import.meta.url), 'utf8');

test('retired and inactive bank integrations do not register, schedule or recover workers at startup', () => {
  const app = readSource('../src/app.ts');
  const backgroundJobs = readSource('../src/background-jobs.ts');
  const drain = readSource('../src/services/currencies/base-currency-change-drain.ts');
  const queue = readSource('../src/services/bank-data-providers/sync/account-sync-queue.ts');

  assert.doesNotMatch(app, /initializeBankProviders|initialize-providers/);
  assert.equal(existsSync(new URL('../src/services/bank-data-providers/initialize-providers.ts', import.meta.url)), false);
  assert.doesNotMatch(backgroundJobs, /bankAccountsSyncCron|crons\/bank-accounts-sync|accountSyncWorker/);
  assert.equal(existsSync(new URL('../src/crons/bank-accounts-sync.ts', import.meta.url)), false);
  assert.doesNotMatch(drain, /refreshMonobankBundleDiscovery|removePendingJobsForUser|countUnfinishedMonobankJobsForUser|countUnfinishedAccountSyncJobsForUser/);
  assert.doesNotMatch(queue, /new (Queue|Worker)|from ['"]bullmq['"]/);
  assert.match(queue, /throw new NotAllowedError/);
  assert.match(backgroundJobs, /loadCurrencyRatesJob\.start\(\)/);
  assert.match(backgroundJobs, /subscriptionAutoRecordCron/);
  for (const name of ['csvImportQueue', 'ynabImportQueue', 'budgetBakersWalletImportQueue', 'msMoneyImportQueue', 'ofxImportQueue', 'statementImportQueue']) {
    assert.match(drain, new RegExp(name));
  }
  assert.match(drain, /countActiveImportJobsForUser/);
  assert.match(drain, /await sleep\(GRACE_MS\)/);
});
