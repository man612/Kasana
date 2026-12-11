import { strict as assert } from 'node:assert';
import { describe, it } from 'vitest';

import {
  runAttachmentUploadBatch,
  uploadAttachmentAndShow,
  type PersistedAttachmentUpload,
} from './attachment-upload-ownership';

const fixture = (name: string, size = 1) => ({ name, size, type: 'application/pdf' }) as File;
const deferred = <T>() => {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((res) => (resolve = res));
  return { promise, resolve };
};

const setup = () => {
  const calls: PersistedAttachmentUpload[] = [];
  const pending: File[] = [];
  const tooLarge: File[] = [];
  let finished = 0;
  let current = true;
  const dependencies = {
    prepare: async ({ files }: { files: File[] }) => files,
    isCurrent: () => current,
    maxFileBytes: 10,
    onTooLarge: (file: File) => tooLarge.push(file),
    appendPending: (file: File) => pending.push(file),
    upload: async (variables: PersistedAttachmentUpload) => {
      calls.push(variables);
    },
    finishRow: () => {
      finished += 1;
    },
  };
  const retire = () => {
    current = false;
  };
  return { dependencies, calls, pending, tooLarge, finished: () => finished, retire };
};

describe('attachment upload ownership', () => {
  it('keeps the initiating primary and mirror for a started file and publishes only its primary', async () => {
    const file = fixture('receipt.pdf');
    const primary = deferred<string>();
    const mirror = deferred<string>();
    const mirrorStarted = deferred<void>();
    const variables = { transactionId: 'primary', mirrorTransactionId: 'mirror', file };
    const requests: { transactionId: string; file: File }[] = [];
    const published: [string, string][] = [];
    let completed = false;
    const result = uploadAttachmentAndShow({
      variables,
      upload: (args) => {
        requests.push(args);
        if (requests.length === 1) return primary.promise;
        mirrorStarted.resolve(undefined);
        return mirror.promise;
      },
      onPrimaryCreated: (id, created) => published.push([id, created]),
    }).then((created) => {
      completed = true;
      return created;
    });
    assert.deepEqual(requests, [{ transactionId: 'primary', file }]);
    assert.deepEqual(published, []);
    variables.transactionId = 'other-primary';
    variables.mirrorTransactionId = 'other-mirror';
    primary.resolve('stored-primary');
    await mirrorStarted.promise;
    await Promise.resolve();
    assert.equal(completed, false);
    assert.deepEqual(published, [['primary', 'stored-primary']]);
    assert.deepEqual(requests, [
      { transactionId: 'primary', file },
      { transactionId: 'mirror', file },
    ]);
    mirror.resolve('stored-mirror');
    assert.equal(await result, 'stored-primary');
    assert.deepEqual(published, [['primary', 'stored-primary']]);
  });

  it('uploads a non-transfer file only once and returns the primary result', async () => {
    const file = fixture('receipt.pdf');
    const requests: string[] = [];
    const published: [string, string][] = [];
    const result = await uploadAttachmentAndShow({
      variables: { transactionId: 'primary', file },
      upload: async ({ transactionId }) => {
        requests.push(transactionId);
        return 'stored-primary';
      },
      onPrimaryCreated: (id, created) => published.push([id, created]),
    });
    assert.equal(result, 'stored-primary');
    assert.deepEqual(requests, ['primary']);
    assert.deepEqual(published, [['primary', 'stored-primary']]);
  });

  it('does not publish or start a mirror if primary fails', async () => {
    const requests: string[] = [];
    const published: string[] = [];
    await assert.rejects(
      uploadAttachmentAndShow({
        variables: { transactionId: 'primary', mirrorTransactionId: 'mirror', file: fixture('receipt.pdf') },
        upload: async ({ transactionId }) => {
          requests.push(transactionId);
          throw new Error('primary failed');
        },
        onPrimaryCreated: (id) => published.push(id),
      }),
      /primary failed/,
    );
    assert.deepEqual(requests, ['primary']);
    assert.deepEqual(published, []);
  });

  it('keeps the primary publication and propagates a mirror failure', async () => {
    const requests: string[] = [];
    const published: [string, string][] = [];
    await assert.rejects(
      uploadAttachmentAndShow({
        variables: { transactionId: 'primary', mirrorTransactionId: 'mirror', file: fixture('receipt.pdf') },
        upload: async ({ transactionId }) => {
          requests.push(transactionId);
          if (transactionId === 'mirror') throw new Error('mirror failed');
          return 'stored-primary';
        },
        onPrimaryCreated: (id, created) => published.push([id, created]),
      }),
      /mirror failed/,
    );
    assert.deepEqual(requests, ['primary', 'mirror']);
    assert.deepEqual(published, [['primary', 'stored-primary']]);
  });

  it('sends a batch serially with the same initiating target and continues after a file failure', async () => {
    const { dependencies, calls, finished } = setup();
    const files = [fixture('one.pdf'), fixture('two.pdf'), fixture('three.pdf')];
    const first = deferred<void>();
    const firstStarted = deferred<void>();
    const target = { transactionId: 'primary', mirrorTransactionId: 'mirror' };
    const initiatingTarget = { ...target };
    const result = runAttachmentUploadBatch({
      ...dependencies,
      files,
      target,
      upload: async (variables) => {
        calls.push(variables);
        if (calls.length === 1) {
          firstStarted.resolve(undefined);
          await first.promise;
          throw new Error('file failed');
        }
      },
    });
    await firstStarted.promise;
    assert.deepEqual(calls, [{ ...initiatingTarget, file: files[0] }]);
    target.transactionId = 'other-primary';
    target.mirrorTransactionId = 'other-mirror';
    first.resolve(undefined);
    await result;
    assert.deepEqual(
      calls,
      files.map((file) => ({ ...initiatingTarget, file })),
    );
    assert.equal(finished(), 1);
  });

  it('does not start remaining files when the initiating context has retired', async () => {
    const { dependencies, calls, retire } = setup();
    const files = [fixture('one.pdf'), fixture('two.pdf')];
    const first = deferred<void>();
    const firstStarted = deferred<void>();
    const result = runAttachmentUploadBatch({
      ...dependencies,
      files,
      target: { transactionId: 'primary', mirrorTransactionId: 'mirror' },
      upload: async (variables) => {
        calls.push(variables);
        firstStarted.resolve(undefined);
        await first.promise;
      },
    });
    await firstStarted.promise;
    retire();
    first.resolve(undefined);
    await result;
    assert.deepEqual(calls, [{ transactionId: 'primary', mirrorTransactionId: 'mirror', file: files[0] }]);
  });

  it('keeps pending files local, preserves fallback order, and rejects oversized prepared files', async () => {
    const { dependencies, calls, pending, tooLarge, finished } = setup();
    const files = [fixture('one.pdf'), fixture('large.pdf', 11), fixture('two.pdf', 10)];
    await runAttachmentUploadBatch({
      ...dependencies,
      files,
      target: {},
      prepare: async () => {
        throw new Error('compression unavailable');
      },
    });
    assert.deepEqual(calls, []);
    assert.deepEqual(pending, [files[0], files[2]]);
    assert.deepEqual(tooLarge, [files[1]]);
    assert.equal(finished(), 3);
  });

  it('does not start a persisted file after its context has retired during preparation', async () => {
    const { dependencies, calls, pending, retire } = setup();
    const files = [fixture('receipt.pdf')];
    const prepared = deferred<File[]>();
    const result = runAttachmentUploadBatch({
      ...dependencies,
      files,
      target: { transactionId: 'primary' },
      prepare: () => prepared.promise,
    });
    retire();
    prepared.resolve(files);
    await result;
    assert.deepEqual(calls, []);
    assert.deepEqual(pending, []);
  });

  it('does not append pending files after the initiating context has retired during preparation', async () => {
    const { dependencies, calls, pending, retire, finished } = setup();
    const files = [fixture('receipt.pdf')];
    const prepared = deferred<File[]>();
    const result = runAttachmentUploadBatch({ ...dependencies, files, target: {}, prepare: () => prepared.promise });
    retire();
    prepared.resolve(files);
    await result;
    assert.deepEqual(pending, []);
    assert.deepEqual(calls, []);
    assert.equal(finished(), 0);
  });
});
