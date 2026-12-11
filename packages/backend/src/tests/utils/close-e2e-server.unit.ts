import { test } from '@jest/globals';
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { createServer, get } from 'node:http';
import type { AddressInfo } from 'node:net';

import { closeE2eServer } from './close-e2e-server';
import { runCleanupSteps } from './run-cleanup-steps';

test('waits for an in-flight HTTP response to drain before later cleanup', async () => {
  const release = Promise.withResolvers<void>();
  const requestStarted = Promise.withResolvers<void>();
  const server = createServer(async (_request, response) => {
    requestStarted.resolve();
    await release.promise;
    response.end('ready');
  });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  const { port } = server.address() as AddressInfo;
  const body = new Promise<string>((resolve, reject) => {
    get({ host: '127.0.0.1', port, agent: false }, (response) => {
      let output = '';
      response.setEncoding('utf8');
      response.on('data', (chunk: string) => (output += chunk));
      response.on('end', () => resolve(output));
      response.on('error', reject);
    }).on('error', reject);
  });
  await requestStarted.promise;
  const events: string[] = [];
  const cleanup = runCleanupSteps([
    { name: 'server.close', run: () => closeE2eServer(server) },
    { name: 'later cleanup', run: () => events.push('later') },
  ]);

  try {
    // The legacy fire-and-forget close resolves its step before the socket drains.
    await new Promise<void>((resolve) => setImmediate(resolve));
    assert.deepEqual(events, []);
  } finally {
    release.resolve();
    await Promise.all([cleanup, body]);
  }
  assert.equal(await body, 'ready');
  assert.deepEqual(events, ['later']);
});

test('preserves HTTP close errors and still runs subsequent cleanup', async () => {
  const server = createServer();
  const events: string[] = [];
  await assert.rejects(
    runCleanupSteps([
      { name: 'server.close', run: () => closeE2eServer(server) },
      { name: 'later cleanup', run: () => events.push('later') },
    ]),
    (error: unknown) => {
      assert.ok(error instanceof AggregateError);
      assert.equal(error.errors[0].cause.code, 'ERR_SERVER_NOT_RUNNING');
      return true;
    },
  );
  assert.deepEqual(events, ['later']);
});

test('reports a timed-out HTTP request, closes its socket and continues cleanup', async () => {
  const requestStarted = Promise.withResolvers<void>();
  const server = createServer(() => {
    requestStarted.resolve();
    // Simulate a leaked request that never ends on the disposable test server.
  });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  const { port } = server.address() as AddressInfo;
  const clientClosed = new Promise<string>((resolve, reject) => {
    get({ host: '127.0.0.1', port, agent: false }, () => reject(new Error('Unexpected HTTP response'))).on(
      'error',
      (error: NodeJS.ErrnoException) => resolve(error.code ?? ''),
    );
  });
  await requestStarted.promise;
  const events: string[] = [];
  const serverClosed = once(server, 'close');
  await assert.rejects(
    runCleanupSteps([
      { name: 'server.close', run: () => closeE2eServer(server, { timeoutMs: 30 }) },
      { name: 'later cleanup', run: () => events.push('later') },
    ]),
    (error: unknown) => {
      assert.ok(error instanceof AggregateError);
      assert.match(error.errors[0].cause.message, /did not close within 30 ms/);
      return true;
    },
  );
  assert.deepEqual(events, ['later']);
  assert.equal(await clientClosed, 'ECONNRESET');
  await serverClosed;
});
