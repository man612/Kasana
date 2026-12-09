import { SSE_EVENT_TYPES } from '@bt/shared/types';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { useImportJobProgress } from './use-import-job-progress';

vi.mock('@/composable/use-sse', () => ({
  useSSE: () => ({ connect: async () => {}, on: () => () => {} }),
}));
vi.mock('@/lib/sentry', () => ({ captureException: vi.fn() }));

type Progress =
  | { jobId: string; status: 'queued' | 'running'; processedCount: number; totalCount: number }
  | { jobId: string; status: 'completed'; processedCount: number; totalCount: number; summary: Record<string, never> };

function queued(jobId: string): Progress {
  return { jobId, status: 'queued', processedCount: 0, totalCount: 1 };
}
function completed(jobId: string): Progress {
  return { jobId, status: 'completed', processedCount: 1, totalCount: 1, summary: {} };
}
function pending<T>() {
  let resolve!: (response: T) => void;
  let reject!: (error: Error) => void;
  const reply = new Promise<T>((yes, no) => {
    resolve = yes;
    reject = no;
  });
  return { reply, resolve, reject };
}

describe('import status polling ownership', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-01-01T00:00:00.000Z'));
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  it.each(['success', 'failure'] as const)('ignores an old poll %s when a new job owns progress', async (outcome) => {
    const old = pending<Progress>();
    const next = pending<Progress>();
    const fetchStatus = vi.fn(({ jobId }: { jobId: string }) => (jobId === 'old' ? old.reply : next.reply));
    const onComplete = vi.fn();
    const progress = useImportJobProgress<Progress>({
      sseEventType: SSE_EVENT_TYPES.CSV_IMPORT_PROGRESS,
      fetchStatus,
      onComplete,
      onFailure: vi.fn(),
      onLostContact: vi.fn(),
    });
    try {
      progress.start({ initialProgress: queued('old') });
      await vi.advanceTimersByTimeAsync(2000);
      expect(fetchStatus).toHaveBeenCalledWith({ jobId: 'old' });
      progress.start({ initialProgress: queued('new') });
      if (outcome === 'success') old.resolve(completed('old'));
      else old.reject(new Error('obsolete request'));
      await vi.advanceTimersByTimeAsync(0);
      expect(progress.progress.value).toEqual(queued('new'));
      expect(onComplete).not.toHaveBeenCalled();
      expect(progress.executeError.value).toBeNull();
      await vi.advanceTimersByTimeAsync(2000);
      expect(fetchStatus).toHaveBeenCalledWith({ jobId: 'new' });
      next.resolve(completed('new'));
      await vi.advanceTimersByTimeAsync(0);
      expect(onComplete).toHaveBeenCalledExactlyOnceWith(completed('new'));
    } finally {
      progress.stop();
    }
  });

  it('does not restore progress after stop clears tracking', async () => {
    const wire = pending<Progress>();
    const fetchStatus = vi.fn(() => wire.reply);
    const onComplete = vi.fn();
    const progress = useImportJobProgress<Progress>({
      sseEventType: SSE_EVENT_TYPES.CSV_IMPORT_PROGRESS,
      fetchStatus,
      onComplete,
      onFailure: vi.fn(),
      onLostContact: vi.fn(),
    });
    progress.start({ initialProgress: queued('old') });
    await vi.advanceTimersByTimeAsync(2000);
    expect(fetchStatus).toHaveBeenCalledOnce();
    progress.stop();
    progress.progress.value = null;
    wire.resolve(completed('old'));
    await vi.advanceTimersByTimeAsync(2000);
    expect(progress.progress.value).toBeNull();
    expect(onComplete).not.toHaveBeenCalled();
    expect(fetchStatus).toHaveBeenCalledOnce();
  });
});
