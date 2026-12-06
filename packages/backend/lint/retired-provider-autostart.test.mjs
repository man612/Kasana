import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

const readSource = (path) => readFileSync(new URL(path, import.meta.url), 'utf8');

test('retiring bank integrations do not schedule automatic sync or recover old queues at startup', () => {
  const backgroundJobs = readSource('../src/background-jobs.ts');
  const initializeProviders = readSource('../src/services/bank-data-providers/initialize-providers.ts');

  assert.doesNotMatch(backgroundJobs, /bankAccountsSyncCron|crons\/bank-accounts-sync/);
  assert.doesNotMatch(initializeProviders, /ensureMonobankQueueRecovery/);
  assert.match(backgroundJobs, /loadCurrencyRatesJob\.start\(\)/);
  assert.match(backgroundJobs, /subscriptionAutoRecordCron/);
});
