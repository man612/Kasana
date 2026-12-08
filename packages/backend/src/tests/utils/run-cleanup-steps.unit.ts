import { test } from '@jest/globals';
import assert from 'node:assert/strict';

import { runCleanupSteps } from './run-cleanup-steps';

test('awaits each cleanup step before starting the next', async () => {
  const events: string[] = [];
  const { promise, resolve } = Promise.withResolvers<void>();

  const cleanup = runCleanupSteps([
    {
      name: 'first',
      run: async () => {
        events.push('first:start');
        await promise;
        events.push('first:end');
      },
    },
    { name: 'second', run: () => events.push('second') },
    { name: 'third', run: () => events.push('third') },
  ]);

  try {
    await Promise.resolve();
    assert.deepEqual(events, ['first:start']);
  } finally {
    resolve();
    await cleanup;
  }

  assert.deepEqual(events, ['first:start', 'first:end', 'second', 'third']);
});

test('attempts all steps and aggregates synchronous and asynchronous failures with their original causes', async () => {
  const events: string[] = [];
  const syncCause = new Error('sync failure');
  const asyncCause = new Error('async failure');

  const cleanup = runCleanupSteps([
    {
      name: 'worker.close',
      run: () => {
        events.push('worker.close');
        throw syncCause;
      },
    },
    {
      name: 'queue.close',
      run: async () => {
        events.push('queue.close:start');
        await Promise.resolve();
        events.push('queue.close:reject');
        throw asyncCause;
      },
    },
    { name: 'redis.quit', run: () => events.push('redis.quit') },
    { name: 'scheduler.stop', run: () => events.push('scheduler.stop') },
  ]);

  await assert.rejects(cleanup, (error: unknown) => {
    assert.ok(error instanceof AggregateError);
    assert.match(error.message, /worker\.close/);
    assert.match(error.message, /queue\.close/);
    assert.equal(error.errors.length, 2);
    assert.equal(error.errors[0].message, 'Cleanup step failed: worker.close');
    assert.strictEqual(error.errors[0].cause, syncCause);
    assert.equal(error.errors[1].message, 'Cleanup step failed: queue.close');
    assert.strictEqual(error.errors[1].cause, asyncCause);
    assert.deepEqual(events, [
      'worker.close',
      'queue.close:start',
      'queue.close:reject',
      'redis.quit',
      'scheduler.stop',
    ]);
    return true;
  });
});
