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

test('Enable Banking source and user-IP forwarding are absent while stored ledger consumers remain local', () => {
  for (const path of ['../src/services/bank-data-providers/enablebanking', '../src/middlewares/attach-psu-context.ts', '../src/tests/helpers/enablebanking.ts', '../src/tests/mocks/enablebanking']) {
    assert.equal(existsSync(new URL(path, import.meta.url)), false, path);
  }
  for (const path of ['../src/routes/accounts.route.ts', '../src/routes/bank-data-providers.route.ts']) {
    assert.doesNotMatch(readSource(path), /attachPsuContext|attach-psu-context/);
  }
  for (const path of ['../src/serializers/transactions.serializer.ts', '../src/services/transactions/payment-legs/payment-leg-row-writes.ts', '../src/services/transactions/payment-legs/sync-payment-legs.ts']) {
    assert.match(readSource(path), /stored-transaction-metadata/);
    assert.doesNotMatch(readSource(path), /enablebanking\/utils/);
  }
});

test('retired provider implementations, API clients and Monobank worker are absent', () => {
  for (const path of [
    'monobank/monobank.provider.ts',
    'monobank/api-client.ts',
    'monobank/transaction-sync-queue.ts',
    'simplefin/simplefin.provider.ts',
    'simplefin/api-client.ts',
    'walutomat/walutomat.provider.ts',
    'walutomat/api-client.ts',
    'walutomat/cross-provider-linking.ts',
  ]) {
    assert.equal(existsSync(new URL('../src/services/bank-data-providers/' + path, import.meta.url)), false, path);
  }
  for (const path of [
    '../src/services/mcp/tools/get-bank-sync-status.ts',
    '../src/services/user/user-destroy-lifecycle.ts',
    '../src/tests/setupIntegrationTests.ts',
  ]) {
    assert.doesNotMatch(readSource(path), /monobank\/transaction-sync-queue/);
  }
});
