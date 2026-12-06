import { API_ERROR_CODES } from '@bt/shared/types';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { LockedError } from '@js/errors';

// ── Mocks (inline jest.fn() so the hoisted factories never reach out-of-scope
//    vars; concrete mock refs are pulled back out with jest.mocked below) ──────

// Importing the module under test constructs a BullMQ queue + worker through this
// factory. Stub it so no real Redis connection / Worker is opened; the returned
// `queue` and `enqueue` are the seams these tests drive.
jest.mock('@services/import-export/core/queue/create-import-job-queue', () => ({
  __esModule: true,
  createImportJobQueue: jest.fn(() => ({
    queue: { getJob: jest.fn(), getJobs: jest.fn() },
    worker: {},
    enqueue: jest.fn(),
  })),
}));

// `@root/redis-client` opens a real ioredis connection at import; stub the
// key/value ops the module uses for the per-user last-restore pointer.
jest.mock('@root/redis-client', () => ({
  __esModule: true,
  redisClient: { get: jest.fn(), set: jest.fn(), eval: jest.fn() },
  REDIS_KEY_PREFIX: undefined,
}));

// Stub to keep the import graph off the DB / base-currency-lock machinery.
jest.mock('./restore-backup.service', () => ({ __esModule: true, restoreUserBackup: jest.fn() }));
jest.mock('@services/currencies/base-currency-lock', () => ({
  __esModule: true,
  acquireBaseCurrencyLock: jest.fn(),
  extendBaseCurrencyLockTtlIfOwned: jest.fn(),
  releaseBaseCurrencyLockIfOwned: jest.fn(),
}));
jest.mock('@i18n/index', () => ({ __esModule: true, t: jest.fn(() => 'translated') }));

/* eslint-disable import/first */
import { t } from '@i18n/index';
import { redisClient } from '@root/redis-client';
import { acquireBaseCurrencyLock, releaseBaseCurrencyLockIfOwned } from '@services/currencies/base-currency-lock';
import { createImportJobQueue } from '@services/import-export/core/queue/create-import-job-queue';

import { restoreUserBackup } from './restore-backup.service';
import { getBackupRestoreStatus, getUserActiveRestoreStatus, queueBackupRestore } from './restore-queue';
/* eslint-enable import/first */

type AsyncMock = jest.Mock<(...args: never[]) => Promise<unknown>>;

// What the module under test passed to and received from the (mocked) factory at
// load time. Captured once here (not per-test) so `resetAllMocks`, which wipes
// `mock.calls` and `mock.results`, can't strand the references.
const factoryParams = jest.mocked(createImportJobQueue).mock.calls[0]![0] as unknown as {
  interruptedMessageKey: string;
  processJob: (params: { job: { id: string; data: { userId: number; fileContent: string } } }) => Promise<unknown>;
};
const factoryBundle = jest.mocked(createImportJobQueue).mock.results[0]!.value as unknown as {
  queue: { getJob: AsyncMock; getJobs: AsyncMock };
  enqueue: AsyncMock;
};
const getJobMock = factoryBundle.queue.getJob;
const getJobsMock = factoryBundle.queue.getJobs;
const enqueueMock = factoryBundle.enqueue;
const redisSetMock = jest.mocked(redisClient.set) as unknown as AsyncMock;
const redisGetMock = jest.mocked(redisClient.get) as unknown as AsyncMock;
const redisEvalMock = jest.mocked(redisClient.eval) as unknown as AsyncMock;
const pointerWrites = () =>
  redisSetMock.mock.calls.filter(([key]) => String(key).startsWith('backup-restore-last-job-'));
const pointerDeletes = () =>
  redisEvalMock.mock.calls.filter(([, , key]) => String(key).startsWith('backup-restore-last-job-'));
const acquireLockMock = jest.mocked(acquireBaseCurrencyLock);
const releaseLockMock = jest.mocked(releaseBaseCurrencyLockIfOwned);
const restoreUserBackupMock = jest.mocked(restoreUserBackup) as unknown as AsyncMock;

const USER_ID = 42;
const FILE_CONTENT = 'base64-encoded-backup-zip';
const STALLED_REASON = 'job stalled more than allowable limit';

const buildJob = ({ state, failedReason }: { state: string; failedReason?: string }) => ({
  data: { userId: USER_ID },
  progress: undefined,
  failedReason,
  getState: async () => state,
});

beforeEach(() => {
  jest.resetAllMocks();
  redisSetMock.mockResolvedValue('OK');
  redisEvalMock.mockResolvedValue(1);
  enqueueMock.mockResolvedValue(undefined);
  releaseLockMock.mockResolvedValue(undefined);
});

describe('queueBackupRestore concurrent-restore enqueue guard', () => {
  it('throws LockedError and never enqueues when a restore is already in flight for the user', async () => {
    // An active/waiting/delayed job owned by the same user is already queued.
    getJobsMock.mockResolvedValue([{ data: { userId: USER_ID } }]);

    const promise = queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT });

    await expect(promise).rejects.toBeInstanceOf(LockedError);
    await expect(promise).rejects.toMatchObject({ code: API_ERROR_CODES.locked });

    // The guard fires before any pointer write or enqueue.
    expect(pointerWrites()).toHaveLength(0);
    expect(enqueueMock).not.toHaveBeenCalled();
    // The in-flight lookup checks exactly the pre-pickup states.
    expect(getJobsMock).toHaveBeenCalledWith(['active', 'waiting', 'delayed']);
    const lease = redisSetMock.mock.calls[0]![1];
    expect(redisEvalMock).toHaveBeenCalledWith(
      expect.stringContaining('ARGV[1]'),
      1,
      `backup-restore-enqueue-${USER_ID}`,
      lease,
    );
  });

  it('enqueues (writing the pointer and returning the job id) when no restore is in flight', async () => {
    getJobsMock.mockResolvedValue([]);

    const jobId = await queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT });

    // Job id is namespaced by the user and carries a random suffix.
    expect(jobId).toMatch(new RegExp(`^backup-restore-${USER_ID}-`));

    // Pointer is written (24h TTL) before the enqueue so a reloaded tab can resolve it.
    expect(redisSetMock).toHaveBeenCalledWith(`backup-restore-enqueue-${USER_ID}`, jobId, 'EX', 5 * 60, 'NX');
    expect(redisSetMock).toHaveBeenCalledWith(`backup-restore-last-job-${USER_ID}`, jobId, 'EX', 24 * 3600);
    expect(redisEvalMock).toHaveBeenCalledWith(
      expect.stringContaining('ARGV[1]'),
      1,
      `backup-restore-enqueue-${USER_ID}`,
      jobId,
    );

    // The job is actually enqueued with the file content re-shipped in its data.
    expect(enqueueMock).toHaveBeenCalledTimes(1);
    expect(enqueueMock).toHaveBeenCalledWith({
      userId: USER_ID,
      jobId,
      data: { userId: USER_ID, fileContent: FILE_CONTENT },
    });
  });

  it("ignores another user's in-flight restore and enqueues normally", async () => {
    // A different user's job must not block this user's restore.
    getJobsMock.mockResolvedValue([{ data: { userId: USER_ID + 1 } }]);

    const jobId = await queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT });

    expect(jobId).toMatch(new RegExp(`^backup-restore-${USER_ID}-`));
    expect(enqueueMock).toHaveBeenCalledTimes(1);
  });
  it('clears the last-job pointer when enqueue fails and propagates the original error', async () => {
    getJobsMock.mockResolvedValue([]);
    const failure = new Error('synthetic queue failure');
    enqueueMock.mockRejectedValueOnce(failure);
    getJobMock.mockResolvedValueOnce(undefined);

    await expect(queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT })).rejects.toBe(failure);
    expect(pointerWrites()).toHaveLength(1);
    expect(enqueueMock).toHaveBeenCalledTimes(1);
    const jobId = pointerWrites()[0]![1];
    expect(getJobMock).toHaveBeenCalledWith(jobId);
    expect(pointerDeletes()).toEqual([
      [expect.stringContaining('ARGV[1]'), 1, `backup-restore-last-job-${USER_ID}`, jobId],
    ]);
    expect(redisEvalMock).toHaveBeenLastCalledWith(
      expect.stringContaining('ARGV[1]'),
      1,
      `backup-restore-enqueue-${USER_ID}`,
      jobId,
    );
  });

  it('permits a normal retry after an enqueue failure and publishes only the accepted job id', async () => {
    getJobsMock.mockResolvedValue([]);
    const failure = new Error('synthetic queue failure');
    enqueueMock.mockRejectedValueOnce(failure);
    getJobMock.mockResolvedValueOnce(undefined);

    await expect(queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT })).rejects.toBe(failure);
    const jobId = await queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT });

    expect(pointerWrites()).toHaveLength(2);
    expect(pointerDeletes()).toHaveLength(1);
    expect(redisSetMock).toHaveBeenLastCalledWith(`backup-restore-last-job-${USER_ID}`, jobId, 'EX', 24 * 3600);
    expect(enqueueMock).toHaveBeenLastCalledWith({
      userId: USER_ID,
      jobId,
      data: { userId: USER_ID, fileContent: FILE_CONTENT },
    });
    expect(redisEvalMock.mock.invocationCallOrder[0]!).toBeLessThan(redisSetMock.mock.invocationCallOrder[3]!);
  });

  it('returns the existing owned job after a rejected enqueue acknowledgement without clearing its pointer', async () => {
    getJobsMock.mockResolvedValue([]);
    enqueueMock.mockRejectedValueOnce(new Error('synthetic lost acknowledgement'));
    getJobMock.mockResolvedValueOnce(buildJob({ state: 'waiting' }));

    const jobId = await queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT });

    expect(pointerWrites()).toEqual([[`backup-restore-last-job-${USER_ID}`, jobId, 'EX', 24 * 3600]]);
    expect(getJobMock).toHaveBeenCalledTimes(1);
    expect(getJobMock).toHaveBeenCalledWith(jobId);
    expect(enqueueMock).toHaveBeenCalledTimes(1);
    expect(pointerDeletes()).toHaveLength(0);
    expect(redisEvalMock).toHaveBeenCalledTimes(1);
    expect(redisEvalMock).toHaveBeenCalledWith(
      expect.stringContaining('ARGV[1]'),
      1,
      `backup-restore-enqueue-${USER_ID}`,
      jobId,
    );

    redisGetMock.mockResolvedValue(jobId);
    getJobMock.mockResolvedValueOnce(buildJob({ state: 'waiting' }));
    expect(await getUserActiveRestoreStatus({ userId: USER_ID })).toEqual({ state: 'queued', jobId });
  });

  it('retains the pointer and propagates the original enqueue error if reconciliation is unavailable', async () => {
    getJobsMock.mockResolvedValue([]);
    const failure = new Error('synthetic enqueue failure');
    enqueueMock.mockRejectedValueOnce(failure);
    getJobMock.mockRejectedValueOnce(new Error('synthetic lookup failure'));

    await expect(queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT })).rejects.toBe(failure);
    const jobId = pointerWrites()[0]![1];
    expect(getJobMock).toHaveBeenCalledWith(jobId);
    expect(enqueueMock).toHaveBeenCalledTimes(1);
    expect(pointerDeletes()).toHaveLength(0);
    expect(redisEvalMock).toHaveBeenCalledTimes(1);

    redisGetMock.mockResolvedValue(jobId);
    getJobMock.mockResolvedValueOnce(buildJob({ state: 'waiting' }));
    expect(await getUserActiveRestoreStatus({ userId: USER_ID })).toEqual({ state: 'queued', jobId });
  });

  it('never treats a foreign job as a successful reconciliation', async () => {
    getJobsMock.mockResolvedValue([]);
    const failure = new Error('synthetic enqueue failure');
    enqueueMock.mockRejectedValueOnce(failure);
    getJobMock.mockResolvedValueOnce({ data: { userId: USER_ID + 1 } });

    await expect(queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT })).rejects.toBe(failure);
    const jobId = pointerWrites()[0]![1];
    expect(getJobMock).toHaveBeenCalledWith(jobId);
    expect(pointerDeletes()).toEqual([
      [expect.stringContaining('ARGV[1]'), 1, `backup-restore-last-job-${USER_ID}`, jobId],
    ]);
  });

  it('does not reconcile a queue write that was never attempted after a pointer write failure', async () => {
    getJobsMock.mockResolvedValue([]);
    const failure = new Error('synthetic pointer write failure');
    redisSetMock.mockResolvedValueOnce('OK').mockRejectedValueOnce(failure);

    await expect(queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT })).rejects.toBe(failure);
    const jobId = pointerWrites()[0]![1];
    expect(enqueueMock).not.toHaveBeenCalled();
    expect(getJobMock).not.toHaveBeenCalled();
    expect(pointerDeletes()).toEqual([
      [expect.stringContaining('ARGV[1]'), 1, `backup-restore-last-job-${USER_ID}`, jobId],
    ]);
    expect(redisEvalMock).toHaveBeenLastCalledWith(
      expect.stringContaining('ARGV[1]'),
      1,
      `backup-restore-enqueue-${USER_ID}`,
      jobId,
    );
  });

  it('rejects an overlapping admission before the first request has finished reading the queue', async () => {
    redisSetMock.mockResolvedValueOnce('OK').mockResolvedValueOnce(null);
    let finishLookup!: () => void;
    let enteredLookup!: () => void;
    const entered = new Promise<void>((resolve) => {
      enteredLookup = resolve;
    });
    getJobsMock.mockImplementationOnce(async () => {
      enteredLookup();
      await new Promise<void>((resolve) => {
        finishLookup = resolve;
      });
      return [];
    });

    const first = queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT });
    await entered;
    try {
      await expect(queueBackupRestore({ userId: USER_ID, fileContent: 'second-backup' })).rejects.toMatchObject({
        code: API_ERROR_CODES.locked,
      });
      expect(getJobsMock).toHaveBeenCalledTimes(1);
      expect(pointerWrites()).toHaveLength(0);
      expect(enqueueMock).not.toHaveBeenCalled();
      expect(redisEvalMock).not.toHaveBeenCalled();
    } finally {
      finishLookup();
    }

    const jobId = await first;
    expect(pointerWrites()).toEqual([[`backup-restore-last-job-${USER_ID}`, jobId, 'EX', 24 * 3600]]);
    expect(enqueueMock).toHaveBeenCalledTimes(1);
    expect(pointerDeletes()).toHaveLength(0);
    expect(redisEvalMock).toHaveBeenCalledTimes(1);
  });

  it('releases admission after a failed queue lookup without writing or clearing a pointer', async () => {
    const failure = new Error('synthetic lookup failure');
    getJobsMock.mockRejectedValueOnce(failure);

    await expect(queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT })).rejects.toBe(failure);
    expect(pointerWrites()).toHaveLength(0);
    expect(pointerDeletes()).toHaveLength(0);
    expect(enqueueMock).not.toHaveBeenCalled();
    expect(redisEvalMock).toHaveBeenCalledWith(
      expect.stringContaining('ARGV[1]'),
      1,
      `backup-restore-enqueue-${USER_ID}`,
      redisSetMock.mock.calls[0]![1],
    );
  });

  it('keeps independent users\' concurrent normal submissions associated with their own pointers', async () => {
    getJobsMock.mockResolvedValue([]);
    const otherUserId = USER_ID + 1;
    const otherFile = 'another-synthetic-backup';
    const [first, second] = await Promise.all([
      queueBackupRestore({ userId: USER_ID, fileContent: FILE_CONTENT }),
      queueBackupRestore({ userId: otherUserId, fileContent: otherFile }),
    ]);

    expect(first).not.toBe(second);
    expect(pointerWrites()).toHaveLength(2);
    expect(redisSetMock).toHaveBeenCalledWith(`backup-restore-last-job-${USER_ID}`, first, 'EX', 24 * 3600);
    expect(redisSetMock).toHaveBeenCalledWith(`backup-restore-last-job-${otherUserId}`, second, 'EX', 24 * 3600);
    expect(enqueueMock).toHaveBeenCalledTimes(2);
    expect(enqueueMock).toHaveBeenCalledWith({
      userId: USER_ID,
      jobId: first,
      data: { userId: USER_ID, fileContent: FILE_CONTENT },
    });
    expect(enqueueMock).toHaveBeenCalledWith({
      userId: otherUserId,
      jobId: second,
      data: { userId: otherUserId, fileContent: otherFile },
    });
    expect(pointerDeletes()).toHaveLength(0);
  });
});

describe('restore processor lock lifecycle', () => {
  const jobId = 'synthetic-restore-job';
  const job = { id: jobId, data: { userId: USER_ID, fileContent: FILE_CONTENT } };

  it('does not restore or release a lock it could not acquire', async () => {
    acquireLockMock.mockResolvedValue(false);
    jest.mocked(t).mockReturnValue('currency change in progress');

    await expect(factoryParams.processJob({ job })).rejects.toThrow('currency change in progress');
    expect(acquireLockMock).toHaveBeenCalledWith({ userId: USER_ID, jobId });
    expect(restoreUserBackupMock).not.toHaveBeenCalled();
    expect(releaseLockMock).not.toHaveBeenCalled();
  });

  it('releases its own lock and preserves the cause when the restore fails', async () => {
    acquireLockMock.mockResolvedValue(true);
    const failure = new Error('synthetic restore failure');
    restoreUserBackupMock.mockRejectedValueOnce(failure);

    await expect(factoryParams.processJob({ job })).rejects.toMatchObject({
      message: 'Backup restore failed: synthetic restore failure',
      cause: failure,
    });
    expect(restoreUserBackupMock).toHaveBeenCalledTimes(1);
    expect(restoreUserBackupMock).toHaveBeenCalledWith({
      userId: USER_ID,
      fileContent: FILE_CONTENT,
      onProgress: expect.any(Function),
    });
    expect(releaseLockMock).toHaveBeenCalledTimes(1);
    expect(releaseLockMock).toHaveBeenCalledWith({ userId: USER_ID, jobId });
  });
});

describe('getBackupRestoreStatus', () => {
  it('does not report completion until the summary is visible in both status projections', async () => {
    const jobId = 'synthetic-completed-job';
    const progress = { phase: 'wiping', insertedRows: 0 };
    const job = { ...buildJob({ state: 'completed' }), progress };
    redisGetMock.mockResolvedValue(jobId);
    getJobMock.mockResolvedValue(job);

    expect(await getBackupRestoreStatus({ userId: USER_ID, jobId })).toEqual({
      jobId,
      status: 'processing',
      progress,
    });
    expect(await getUserActiveRestoreStatus({ userId: USER_ID })).toEqual({
      state: 'running',
      jobId,
      phase: 'wiping',
      insertedRows: 0,
    });

    const summary = { insertedByTable: {}, warnings: [] };
    getJobMock.mockResolvedValue({ ...job, returnvalue: { summary } });
    expect(await getBackupRestoreStatus({ userId: USER_ID, jobId })).toEqual({
      jobId,
      status: 'completed',
      progress,
      summary,
    });
    expect(await getUserActiveRestoreStatus({ userId: USER_ID })).toEqual({
      state: 'completed',
      jobId,
      summary,
    });
    expect(releaseLockMock).not.toHaveBeenCalled();
  });

  it('returns idle for an absent or expired pointer without modifying persistent state', async () => {
    redisGetMock.mockResolvedValueOnce(null);
    expect(await getUserActiveRestoreStatus({ userId: USER_ID })).toEqual({ state: 'idle' });
    expect(getJobMock).not.toHaveBeenCalled();

    redisGetMock.mockResolvedValue('synthetic-expired-job');
    getJobMock.mockResolvedValue(null);
    expect(await getUserActiveRestoreStatus({ userId: USER_ID })).toEqual({ state: 'idle' });
    expect(await getBackupRestoreStatus({ userId: USER_ID, jobId: 'synthetic-expired-job' })).toBeNull();
    expect(pointerWrites()).toHaveLength(0);
    expect(pointerDeletes()).toHaveLength(0);
    expect(releaseLockMock).not.toHaveBeenCalled();
  });

  it('does not expose or release another user’s job even if the local pointer references it', async () => {
    const jobId = 'synthetic-foreign-job';
    const getState = jest.fn(async () => 'failed');
    getJobMock.mockResolvedValue({ data: { userId: USER_ID + 1 }, getState });
    redisGetMock.mockResolvedValue(jobId);

    expect(await getBackupRestoreStatus({ userId: USER_ID, jobId })).toBeNull();
    expect(await getUserActiveRestoreStatus({ userId: USER_ID })).toEqual({ state: 'idle' });
    expect(redisGetMock).toHaveBeenCalledWith(`backup-restore-last-job-${USER_ID}`);
    expect(getState).not.toHaveBeenCalled();
    expect(releaseLockMock).not.toHaveBeenCalled();
  });

  it('reports a stalled job with the translated interrupted message and releases its orphaned lock', async () => {
    const jobId = `backup-restore-${USER_ID}-stalled`;
    getJobMock.mockResolvedValue(buildJob({ state: 'failed', failedReason: STALLED_REASON }));
    jest.mocked(t).mockReturnValue('interrupted message');

    const status = await getBackupRestoreStatus({ userId: USER_ID, jobId });

    expect(t).toHaveBeenCalledWith({ key: 'common.jobInterruptedByServerUpdate' });
    expect(status).toEqual({ jobId, status: 'failed', progress: undefined, error: 'interrupted message' });
    expect(releaseLockMock).toHaveBeenCalledWith({ userId: USER_ID, jobId });
  });

  it('reports any other failure with a translated generic message and the raw reason as detail', async () => {
    const jobId = `backup-restore-${USER_ID}-crashed`;
    const failedReason = 'Backup restore failed: SequelizeUniqueConstraintError: Validation error';
    getJobMock.mockResolvedValue(buildJob({ state: 'failed', failedReason }));
    jest.mocked(t).mockReturnValue('generic failure');

    const status = await getBackupRestoreStatus({ userId: USER_ID, jobId });

    expect(t).toHaveBeenCalledWith({ key: 'backup.restore.errors.failed' });
    expect(status).toEqual({
      jobId,
      status: 'failed',
      progress: undefined,
      error: 'generic failure',
      errorDetail: failedReason,
    });
  });

  it('omits the detail when BullMQ recorded no failure reason', async () => {
    const jobId = `backup-restore-${USER_ID}-empty`;
    getJobMock.mockResolvedValue(buildJob({ state: 'failed', failedReason: '' }));
    jest.mocked(t).mockReturnValue('generic failure');

    const status = await getBackupRestoreStatus({ userId: USER_ID, jobId });

    expect(status).toMatchObject({ status: 'failed', error: 'generic failure', errorDetail: undefined });
  });

  it('builds its queue with the interrupted message of a job that rolls back as a whole', () => {
    expect(factoryParams.interruptedMessageKey).toBe('common.jobInterruptedByServerUpdate');
  });

  it('reports an active job as processing and keeps its lock', async () => {
    const jobId = `backup-restore-${USER_ID}-active`;
    getJobMock.mockResolvedValue(buildJob({ state: 'active' }));

    const status = await getBackupRestoreStatus({ userId: USER_ID, jobId });

    expect(status).toEqual({ jobId, status: 'processing', progress: undefined });
    expect(releaseLockMock).not.toHaveBeenCalled();
  });

  it('keeps the lock of a failed job while its processor still runs in this process', async () => {
    const jobId = `backup-restore-${USER_ID}-live`;
    getJobMock.mockResolvedValue(buildJob({ state: 'failed', failedReason: STALLED_REASON }));
    acquireLockMock.mockResolvedValue(true);
    let finishRestore!: () => void;
    restoreUserBackupMock.mockReturnValue(
      new Promise((resolve) => {
        finishRestore = () => resolve(undefined);
      }),
    );

    const processing = factoryParams.processJob({
      job: { id: jobId, data: { userId: USER_ID, fileContent: FILE_CONTENT } },
    });
    await new Promise((resolve) => setImmediate(resolve));

    const status = await getBackupRestoreStatus({ userId: USER_ID, jobId });

    expect(status?.status).toBe('failed');
    expect(releaseLockMock).not.toHaveBeenCalled();

    finishRestore();
    await processing;
    releaseLockMock.mockClear();
    await getBackupRestoreStatus({ userId: USER_ID, jobId });

    expect(releaseLockMock).toHaveBeenCalledWith({ userId: USER_ID, jobId });
  });
});
