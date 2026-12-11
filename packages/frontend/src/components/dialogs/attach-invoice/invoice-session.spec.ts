import { describe, expect, it, vi } from 'vitest';

import { bindInvoiceCreation, createInvoiceReadback, createInvoiceSession, runInvoiceRead } from './invoice-session';

function deferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (error: unknown) => void;
  const promise = new Promise<T>((yes, no) => {
    resolve = yes;
    reject = no;
  });
  return { promise, resolve, reject };
}

function setup() {
  let open = true;
  const state = { busy: null as string | null, file: null as string | null, result: null as string | null };
  const session = createInvoiceSession({ isOpen: () => open, onBusyChange: (work) => (state.busy = work) });
  const reopen = () => {
    open = false;
    session.invalidate();
    state.file = state.result = null;
    open = true;
    session.invalidate();
  };
  const accepted = vi.fn(async () => {});
  const analyze = ({
    prepare,
    match,
  }: {
    prepare: () => Promise<string>;
    match: (file: string, current: () => boolean) => Promise<string | undefined>;
  }) =>
    session.analyze({
      start: () => (state.file = null),
      prepare,
      prepared: (file) => (state.file = file),
      match,
      success: (result) => (state.result = result),
      failure: () => (state.file = null),
      accepted,
    });
  return { state, session, reopen, analyze, accepted };
}

describe('receipt session lifecycle', () => {
  it('does not dispatch old compression after close/reopen or clear the new spinner', async () => {
    const s = setup();
    const old = deferred<string>();
    const next = deferred<string>();
    const match = vi.fn(async (file: string) => `matched:${file}`);
    const a = s.analyze({ prepare: () => old.promise, match });
    s.reopen();
    const b = s.analyze({ prepare: () => next.promise, match });
    old.resolve('old.jpg');
    await a;
    expect(match).not.toHaveBeenCalled();
    expect(s.state).toEqual({ busy: 'analyze', file: null, result: null });
    next.resolve('new.jpg');
    await b;
    expect(match).toHaveBeenCalledTimes(1);
    expect(s.state).toEqual({ busy: null, file: 'new.jpg', result: 'matched:new.jpg' });
    expect(s.accepted).toHaveBeenCalledTimes(1);
  });

  it.each(['success', 'failure'] as const)(
    'ignores a stale dispatched match %s but accounts for success',
    async (outcome) => {
      const s = setup();
      const old = deferred<string>();
      const next = deferred<string>();
      const match = vi.fn((file: string) => (file === 'old.pdf' ? old.promise : next.promise));
      const a = s.analyze({ prepare: async () => 'old.pdf', match });
      await Promise.resolve();
      s.reopen();
      const b = s.analyze({ prepare: async () => 'new.pdf', match });
      await Promise.resolve();
      expect(match).toHaveBeenCalledTimes(2);
      if (outcome === 'success') old.resolve('old-result');
      else old.reject(new Error('synthetic failure'));
      await a;
      expect(s.state).toEqual({ busy: 'analyze', file: 'new.pdf', result: null });
      next.resolve('new-result');
      await b;
      expect(s.state).toEqual({ busy: null, file: 'new.pdf', result: 'new-result' });
      expect(s.accepted).toHaveBeenCalledTimes(outcome === 'success' ? 2 : 1);
    },
  );

  it.each(['success', 'failure'] as const)(
    'keeps the new file/result pair after a late old match %s',
    async (outcome) => {
      const s = setup();
      const old = deferred<string>();
      const a = s.analyze({ prepare: async () => 'old.pdf', match: () => old.promise });
      await Promise.resolve();
      s.reopen();
      await s.analyze({ prepare: async () => 'new.pdf', match: async () => 'new-result' });
      if (outcome === 'success') old.resolve('old-result');
      else old.reject(new Error('late old match failure'));
      await a;
      expect(s.state).toEqual({ busy: null, file: 'new.pdf', result: 'new-result' });
      expect(s.accepted).toHaveBeenCalledTimes(outcome === 'success' ? 2 : 1);
    },
  );

  it('does not send the fallback file from a failed obsolete compression', async () => {
    const s = setup();
    const old = deferred<string>();
    const match = vi.fn(async (file: string) => `matched:${file}`);
    const a = s.analyze({ prepare: () => old.promise.catch(() => 'fallback.jpg'), match });
    s.reopen();
    old.reject(new Error('synthetic compression failure'));
    await a;
    expect(match).not.toHaveBeenCalled();
    expect(s.state).toEqual({ busy: null, file: null, result: null });
    expect(s.accepted).not.toHaveBeenCalled();
  });

  it('checks identity at scheduled mutation dispatch, not just after preparation', async () => {
    const s = setup();
    const scheduled = deferred<void>();
    const request = vi.fn(async () => 'matched');
    const failure = vi.fn();
    const a = s.analyze({
      prepare: async () => 'old.pdf',
      match: async (_file, current) => {
        await scheduled.promise;
        return runInvoiceRead({ current, request, failure });
      },
    });
    await Promise.resolve();
    expect(s.state.file).toBe('old.pdf');
    s.reopen();
    scheduled.resolve();
    await a;
    expect(request).not.toHaveBeenCalled();
    expect(s.accepted).not.toHaveBeenCalled();
    expect(s.state).toEqual({ busy: null, file: null, result: null });
  });

  it('supersedes a previous input in the same open session and cleans up an active error', async () => {
    const s = setup();
    const old = deferred<string>();
    const next = deferred<string>();
    const match = vi.fn((file: string) => (file === 'old' ? old.promise : next.promise));
    const a = s.analyze({ prepare: async () => 'old', match });
    await Promise.resolve();
    const b = s.analyze({ prepare: async () => 'new', match });
    await Promise.resolve();
    next.reject(new Error('active failure'));
    await b;
    old.resolve('obsolete');
    await a;
    expect(s.state).toEqual({ busy: null, file: null, result: null });
    expect(s.accepted).toHaveBeenCalledTimes(1);
  });

  it.each(['success', 'failure'] as const)(
    'ignores a stale rematch %s and preserves the current editor request',
    async (outcome) => {
      const s = setup();
      const old = deferred<string>();
      const next = deferred<string>();
      const success = vi.fn();
      const request = vi.fn(() => next.promise);
      const a = s.session.rematch({ request: () => old.promise, success });
      s.reopen();
      const b = s.session.rematch({ request, success });
      await s.session.rematch({ request, success });
      expect(request).toHaveBeenCalledTimes(1);
      if (outcome === 'success') old.resolve('old-rematch');
      else old.reject(new Error('old rematch failed'));
      await a;
      expect(success).not.toHaveBeenCalled();
      expect(s.state.busy).toBe('rematch');
      next.resolve('current-rematch');
      await b;
      expect(success).toHaveBeenCalledExactlyOnceWith('current-rematch');
      expect(s.state.busy).toBeNull();
    },
  );

  it('preserves accepted link completion and rejects a duplicate without closing or clearing a new session', async () => {
    const s = setup();
    const old = deferred<void>();
    const next = deferred<void>();
    const firstIntent = { file: 'old.pdf', invoice: 'old-result', transaction: 'old-id' };
    const secondIntent = { file: 'new.pdf', invoice: 'new-result', transaction: 'new-id' };
    const commit = vi.fn((_intent: typeof firstIntent) => old.promise);
    const complete = vi.fn();
    const close = vi.fn();
    const success = (current: () => boolean, intent: typeof firstIntent) => {
      complete(intent);
      if (current()) close();
    };
    const a = s.session.link({ intent: firstIntent, commit, success });
    await s.session.link({ intent: firstIntent, commit, success });
    expect(commit).toHaveBeenCalledExactlyOnceWith(firstIntent);
    s.reopen();
    const nextCommit = vi.fn((_intent: typeof secondIntent) => next.promise);
    const b = s.session.link({ intent: secondIntent, commit: nextCommit, success });
    old.resolve();
    await a;
    expect(complete).toHaveBeenCalledExactlyOnceWith(firstIntent);
    expect(close).not.toHaveBeenCalled();
    expect(s.state.busy).toBe('link');
    next.resolve();
    await b;
    expect(nextCommit).toHaveBeenCalledExactlyOnceWith(secondIntent);
    expect(complete).toHaveBeenCalledTimes(2);
    expect(complete.mock.calls).toEqual([[firstIntent], [secondIntent]]);
    expect(close).toHaveBeenCalledTimes(1);
    expect(s.state.busy).toBeNull();
  });

  it('a rejected old link does not release the current link guard', async () => {
    const s = setup();
    const old = deferred<void>();
    const next = deferred<void>();
    const success = vi.fn();
    const a = s.session.link({ intent: 'old', commit: () => old.promise, success });
    s.reopen();
    const commit = vi.fn((_intent: string) => next.promise);
    const b = s.session.link({ intent: 'new', commit, success });
    old.reject(new Error('synthetic link failure'));
    await a;
    expect(s.state.busy).toBe('link');
    await s.session.link({ intent: 'duplicate', commit, success });
    expect(commit).toHaveBeenCalledExactlyOnceWith('new');
    expect(success).not.toHaveBeenCalled();
    next.resolve();
    await b;
    expect(success).toHaveBeenCalledTimes(1);
    expect(s.state.busy).toBeNull();
  });

  it('releases a failed current link for retry, and a disposed creation intent cannot close another session', async () => {
    const s = setup();
    await s.session.link({
      intent: 'transaction',
      commit: async () => {
        throw new Error('synthetic');
      },
      success: vi.fn(),
    });
    expect(s.state.busy).toBeNull();
    const success = vi.fn();
    await s.session.link({ intent: 'transaction', commit: async () => {}, success });
    expect(success).toHaveBeenCalledTimes(1);
    const creation = s.session.capture();
    expect(creation()).toBe(true);
    s.reopen();
    expect(creation()).toBe(false);
    const active = s.session.capture();
    expect(active()).toBe(true);
    s.session.dispose();
    expect(active()).toBe(false);
  });
});

describe('invoice toast readback', () => {
  it.each(['success', 'failure'] as const)(
    'ignores obsolete readback %s and keeps active readback and cleanup',
    async (outcome) => {
      const readback = createInvoiceReadback();
      const old = deferred<string>();
      const next = deferred<string>();
      const success = vi.fn();
      const failure = vi.fn();
      const a = readback.load({ request: () => old.promise, success, failure });
      const b = readback.load({ request: () => next.promise, success, failure });
      if (outcome === 'success') old.resolve('old-transaction');
      else old.reject(new Error('old read failed'));
      await a;
      expect(success).not.toHaveBeenCalled();
      expect(failure).not.toHaveBeenCalled();
      next.resolve('current-transaction');
      await b;
      expect(success).toHaveBeenCalledExactlyOnceWith('current-transaction');
      const pending = deferred<string>();
      const c = readback.load({ request: () => pending.promise, success, failure });
      readback.invalidate();
      pending.resolve('closed-transaction');
      await c;
      expect(success).toHaveBeenCalledTimes(1);
      const err = new Error('active failure');
      await readback.load({
        request: async () => {
          throw err;
        },
        success,
        failure,
      });
      expect(failure).toHaveBeenCalledExactlyOnceWith(err);
      readback.dispose();
      const request = vi.fn(async () => 'disposed');
      await readback.load({ request, success, failure });
      expect(request).not.toHaveBeenCalled();
    },
  );
});

describe('invoice mutation dispatch', () => {
  it('skips a revoked request before dispatch, suppresses stale errors and reports current errors', async () => {
    const s = setup();
    const previous = s.session.capture();
    const request = vi.fn(async () => 'result');
    const failure = vi.fn();
    s.reopen();
    await expect(runInvoiceRead({ current: previous, request, failure })).resolves.toBeUndefined();
    expect(request).not.toHaveBeenCalled();

    const pending = deferred<string>();
    const current = s.session.capture();
    const error = new Error('synthetic request failure');
    const work = runInvoiceRead({ current, request: () => pending.promise, failure });
    const rejection = expect(work).rejects.toBe(error);
    s.reopen();
    pending.reject(error);
    await rejection;
    expect(failure).not.toHaveBeenCalled();
    await expect(
      runInvoiceRead({
        current: s.session.capture(),
        request: async () => {
          throw error;
        },
        failure,
      }),
    ).rejects.toBe(error);
    expect(failure).toHaveBeenCalledExactlyOnceWith(error);
  });
});

describe('nested invoice creation', () => {
  it('reports an old accepted creation without closing or cleaning up the new child', () => {
    const s = setup();
    const completed = vi.fn();
    const close = vi.fn();
    let active = 'first';
    const first = bindInvoiceCreation<string>({
      current: s.session.capture(),
      isActive: () => active === 'first',
      completed,
      close,
    });
    s.reopen();
    active = 'second';
    const second = bindInvoiceCreation<string>({
      current: s.session.capture(),
      isActive: () => active === 'second',
      completed,
      close,
    });
    first.created('old-transaction');
    first.close();
    expect(completed).toHaveBeenCalledExactlyOnceWith('old-transaction', false);
    expect(close).not.toHaveBeenCalled();
    second.created('current-transaction');
    second.close();
    expect(completed.mock.calls).toEqual([
      ['old-transaction', false],
      ['current-transaction', true],
    ]);
    expect(close).toHaveBeenCalledTimes(1);
  });
});
