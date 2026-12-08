import { strict as assert } from 'node:assert';
import { describe, it } from 'vitest';

import { createAttachmentPreviewLifecycle, type AttachmentPreviewState } from './attachment-preview-lifecycle';

const fixture = (name: string) => new Blob([name], { type: 'image/png' });
const deferred = () => {
  let resolve!: (blob: Blob) => void;
  let reject!: (error: Error) => void;
  const promise = new Promise<Blob>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
};

const idle = { blobUrl: null, isLoading: false, isError: false };
const loading = { ...idle, isLoading: true };
const error = { ...idle, isError: true };

const setup = () => {
  let state: AttachmentPreviewState = idle;
  const allocated: Blob[] = [];
  const revoked: string[] = [];
  const preview = createAttachmentPreviewLifecycle((next) => (state = next), {
    createObjectURL: (blob) => {
      allocated.push(blob);
      return `blob:synthetic-${allocated.length}`;
    },
    revokeObjectURL: (url) => revoked.push(url),
  });
  return { preview, allocated, revoked, state: () => state };
};

describe('attachment preview URL ownership', () => {
  it('does not allocate after delayed close and can reopen the same attachment', async () => {
    const { preview, allocated, revoked, state } = setup();
    const a = deferred();
    const pending = preview.load(() => a.promise);
    assert.deepEqual(state(), loading);
    preview.clear();
    assert.deepEqual(state(), idle);
    a.resolve(fixture('a'));
    await pending;
    assert.deepEqual(allocated, []);
    assert.deepEqual(revoked, []);
    assert.deepEqual(state(), idle);
    const blob = fixture('a');
    await preview.load(async () => blob);
    assert.equal(allocated.length, 1);
    assert.equal(allocated[0], blob);
    assert.equal(state().blobUrl, 'blob:synthetic-1');
    preview.clear();
    preview.dispose();
    assert.deepEqual(revoked, ['blob:synthetic-1']);
  });

  it('ignores out-of-order success and failure when switching previews', async () => {
    const { preview, allocated, revoked, state } = setup();
    const a = deferred();
    const b = deferred();
    const first = preview.load(() => a.promise);
    const second = preview.load(() => b.promise);
    const c = fixture('c');
    await preview.load(async () => c);
    a.resolve(fixture('a'));
    b.reject(new Error('stale failure'));
    await Promise.all([first, second]);
    assert.equal(allocated.length, 1);
    assert.equal(allocated[0], c);
    assert.deepEqual(state(), { ...idle, blobUrl: 'blob:synthetic-1' });
    preview.dispose();
    assert.deepEqual(revoked, ['blob:synthetic-1']);
  });

  it('keeps the current preview loading when an obsolete request rejects', async () => {
    const { preview, allocated, state } = setup();
    const a = deferred();
    const b = deferred();
    const first = preview.load(() => a.promise);
    const second = preview.load(() => b.promise);
    a.reject(new Error('obsolete failure'));
    await first;
    assert.deepEqual(state(), loading);
    assert.deepEqual(allocated, []);
    const blob = fixture('b');
    b.resolve(blob);
    await second;
    assert.equal(allocated.length, 1);
    assert.equal(allocated[0], blob);
    assert.deepEqual(state(), { ...idle, blobUrl: 'blob:synthetic-1' });
    preview.dispose();
  });

  it('revokes the displayed URL on switch, then exposes a recoverable current failure', async () => {
    const { preview, allocated, revoked, state } = setup();
    await preview.load(async () => fixture('a'));
    const b = deferred();
    const pending = preview.load(() => b.promise);
    assert.deepEqual(revoked, ['blob:synthetic-1']);
    assert.deepEqual(state(), loading);
    b.reject(new Error('current failure'));
    await pending;
    assert.deepEqual(state(), error);
    preview.clear();
    assert.deepEqual(state(), idle);
    await preview.load(async () => fixture('b'));
    assert.equal(allocated.length, 2);
    assert.deepEqual(state(), { ...idle, blobUrl: 'blob:synthetic-2' });
    preview.dispose();
    preview.clear();
    assert.deepEqual(revoked, ['blob:synthetic-1', 'blob:synthetic-2']);
  });

  it('does not allocate or publish a late response after disposal', async () => {
    const { preview, allocated, revoked, state } = setup();
    const a = deferred();
    const pending = preview.load(() => a.promise);
    preview.dispose();
    a.resolve(fixture('a'));
    await pending;
    assert.deepEqual(state(), idle);
    assert.deepEqual(allocated, []);
    assert.deepEqual(revoked, []);
    let read = false;
    await preview.load(async () => {
      read = true;
      return fixture('b');
    });
    assert.equal(read, false);
  });

  it('ignores rejection after disposal and releases a previously displayed URL exactly once', async () => {
    const { preview, revoked, state } = setup();
    await preview.load(async () => fixture('a'));
    const b = deferred();
    const pending = preview.load(() => b.promise);
    preview.dispose();
    b.reject(new Error('late failure'));
    await pending;
    preview.dispose();
    assert.deepEqual(state(), idle);
    assert.deepEqual(revoked, ['blob:synthetic-1']);
  });

  it('handles URL allocation failure and retries successfully', async () => {
    let state: AttachmentPreviewState = idle;
    let fail = true;
    const revoked: string[] = [];
    const preview = createAttachmentPreviewLifecycle((next) => (state = next), {
      createObjectURL: () => {
        if (fail) throw new Error('allocation failed');
        return 'blob:synthetic';
      },
      revokeObjectURL: (url) => revoked.push(url),
    });
    await preview.load(async () => fixture('a'));
    assert.deepEqual(state, error);
    fail = false;
    await preview.load(async () => fixture('a'));
    assert.deepEqual(state, { ...idle, blobUrl: 'blob:synthetic' });
    preview.dispose();
    assert.deepEqual(revoked, ['blob:synthetic']);
  });
});
