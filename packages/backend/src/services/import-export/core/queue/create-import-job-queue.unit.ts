import { SSE_EVENT_TYPES } from '@bt/shared/types';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { logger } from '@js/utils/logger';
import { type SentryTraceData, withQueueProcessSpan, withQueuePublishSpan } from '@js/utils/sentry';
import { runWithBalanceRevalueBatch } from '@services/balances/revalue-balance-history.service';
import { sseManager } from '@services/common/sse';
import { isBaseCurrencyChangeLocked } from '@services/currencies/base-currency-lock';
import { Worker } from 'bullmq';

import { createImportJobQueue } from './create-import-job-queue';
import { ImportJobError } from './import-job-error';

jest.mock('bullmq', () => ({
  __esModule: true,
  Queue: jest.fn().mockImplementation(() => ({ on: jest.fn(), getJob: jest.fn(), add: jest.fn() })),
  Worker: jest.fn().mockImplementation(() => ({ on: jest.fn() })),
}));
jest.mock('@js/utils/logger', () => ({ __esModule: true, logger: { error: jest.fn(), warn: jest.fn() } }));
jest.mock('@i18n/index', () => ({ __esModule: true, t: ({ key }: { key: string }) => key }));
jest.mock('@services/common/sse', () => ({ __esModule: true, sseManager: { sendToUser: jest.fn() } }));
jest.mock('@services/balances/revalue-balance-history.service', () => ({
  __esModule: true,
  runWithBalanceRevalueBatch: jest.fn(),
}));
jest.mock('@services/currencies/base-currency-lock', () => ({
  __esModule: true,
  isBaseCurrencyChangeLocked: jest.fn(),
}));
const batchUpdateMock = jest.fn<(values: unknown, options: unknown) => Promise<unknown>>();
jest.mock('@models/import-batches.model', () => ({
  __esModule: true,
  default: { update: (values: unknown, options: unknown) => batchUpdateMock(values, options) },
}));
jest.mock('@js/utils/sentry', () => ({
  __esModule: true,
  withQueueProcessSpan: jest.fn(),
  withQueuePublishSpan: jest.fn(),
}));

interface TestJobData extends SentryTraceData {
  userId: number;
}

const STALLED_REASON = 'job stalled more than allowable limit';
const DEFAULT_INTERRUPTED_KEY = 'importExport.importInterruptedByServerUpdate';
const USER_ID = 42;
const JOB_ID = 'job-1';

const buildBundle = ({ interruptedMessageKey }: { interruptedMessageKey?: string } = {}) =>
  createImportJobQueue<TestJobData, typeof SSE_EVENT_TYPES.IMPORT_BATCH_DELETE_PROGRESS>({
    baseName: 'unit-test-import',
    sseEventType: SSE_EVENT_TYPES.IMPORT_BATCH_DELETE_PROGRESS,
    logLabel: 'Unit Test',
    interruptedMessageKey,
    processJob: async () => ({ deletedCount: 0 }),
  });

const failJob = ({ bundle, error }: { bundle: ReturnType<typeof buildBundle>; error: Error }) => {
  const onMock = bundle.worker.on as unknown as jest.Mock;
  const handler = onMock.mock.calls.find(([event]) => event === 'failed')![1] as (job: unknown, err: Error) => void;
  handler({ id: JOB_ID, data: { userId: USER_ID } }, error);
};

const INTERRUPTED_FAILURE = { code: 'interrupted' } as const;

const expectFailedPayload = ({ error, failure }: { error: string; failure?: object }) =>
  expect(sseManager.sendToUser).toHaveBeenCalledWith({
    userId: USER_ID,
    event: SSE_EVENT_TYPES.IMPORT_BATCH_DELETE_PROGRESS,
    data: { jobId: JOB_ID, status: 'failed', processedCount: 0, totalCount: 0, error, ...(failure && { failure }) },
  });

beforeEach(() => {
  jest.clearAllMocks();
  batchUpdateMock.mockResolvedValue([0]);
});

describe('createImportJobQueue failure reporting', () => {
  it('warns and sends the default interrupted message for a stalled job', () => {
    failJob({ bundle: buildBundle(), error: new Error(STALLED_REASON) });

    expect(logger.warn).toHaveBeenCalledWith(expect.any(String), { jobId: JOB_ID, userId: USER_ID });
    expect(logger.error).not.toHaveBeenCalled();
    expectFailedPayload({ error: DEFAULT_INTERRUPTED_KEY, failure: INTERRUPTED_FAILURE });
  });

  it('reports a stalled importer without finishing any journal it cannot identify', () => {
    failJob({ bundle: buildBundle(), error: new Error(STALLED_REASON) });

    expect(batchUpdateMock).not.toHaveBeenCalled();
    expectFailedPayload({ error: DEFAULT_INTERRUPTED_KEY, failure: INTERRUPTED_FAILURE });
  });

  it('reports a stalled non-import job without finishing any import batch', () => {
    const interruptedMessageKey = 'common.jobInterruptedByServerUpdate';
    failJob({
      bundle: buildBundle({ interruptedMessageKey }),
      error: new Error(STALLED_REASON),
    });

    expect(batchUpdateMock).not.toHaveBeenCalled();
    expect(logger.warn).toHaveBeenCalledWith(expect.any(String), { jobId: JOB_ID, userId: USER_ID });
    expect(logger.error).not.toHaveBeenCalled();
    expectFailedPayload({ error: interruptedMessageKey, failure: INTERRUPTED_FAILURE });
  });

  it('leaves import batches alone on an ordinary failure', () => {
    failJob({ bundle: buildBundle(), error: new Error('boom') });

    expect(batchUpdateMock).not.toHaveBeenCalled();
  });

  it('sends the interrupted message of the key the queue was built with', () => {
    const interruptedMessageKey = 'common.jobInterruptedByServerUpdate';

    failJob({ bundle: buildBundle({ interruptedMessageKey }), error: new Error(STALLED_REASON) });

    expectFailedPayload({ error: interruptedMessageKey, failure: INTERRUPTED_FAILURE });
  });

  it('logs an ordinary failure as an error and sends its message', () => {
    failJob({ bundle: buildBundle(), error: new Error('boom') });

    expect(logger.error).toHaveBeenCalled();
    expect(logger.warn).not.toHaveBeenCalled();
    expectFailedPayload({ error: 'boom' });
  });

  it('forwards the failure code of an ImportJobError so the UI can translate it', () => {
    const failure = { code: 'category-name-too-long', params: { name: 'A…', length: 300, max: 255 } } as const;

    failJob({ bundle: buildBundle(), error: new ImportJobError({ message: 'too long', failure }) });

    expectFailedPayload({ error: 'too long', failure });
  });

  it('reports a stalled job as interrupted on the status poll', async () => {
    const bundle = buildBundle();
    const getJobMock = bundle.queue.getJob as unknown as jest.Mock<() => Promise<unknown>>;
    getJobMock.mockResolvedValue({
      data: { userId: USER_ID },
      failedReason: STALLED_REASON,
      getState: async () => 'failed',
    });

    const progress = await bundle.getImportProgress({ userId: USER_ID, jobId: JOB_ID });

    expect(progress).toEqual({
      jobId: JOB_ID,
      status: 'failed',
      processedCount: 0,
      totalCount: 0,
      error: DEFAULT_INTERRUPTED_KEY,
      failure: INTERRUPTED_FAILURE,
    });
  });

  it('reports the failure code recorded on the job progress on the status poll', async () => {
    const bundle = buildBundle();
    const failure = { code: 'base-currency-change-in-progress' } as const;
    const getJobMock = bundle.queue.getJob as unknown as jest.Mock<() => Promise<unknown>>;
    getJobMock.mockResolvedValue({
      data: { userId: USER_ID },
      progress: { processedCount: 0, totalCount: 0, failure },
      failedReason: 'locked',
      getState: async () => 'failed',
    });

    const progress = await bundle.getImportProgress({ userId: USER_ID, jobId: JOB_ID });

    expect(progress).toEqual({
      jobId: JOB_ID,
      status: 'failed',
      processedCount: 0,
      totalCount: 0,
      error: 'locked',
      failure,
    });
  });
});

function lookup(bundle: ReturnType<typeof buildBundle>) {
  return bundle.queue.getJob as unknown as jest.Mock<() => Promise<unknown>>;
}

describe('createImportJobQueue progress across enqueue, SSE and polling', () => {
  const event = SSE_EVENT_TYPES.IMPORT_BATCH_DELETE_PROGRESS;

  it('keeps one accepted job identity even if the initial SSE delivery fails', async () => {
    const bundle = buildBundle();
    jest.mocked(withQueuePublishSpan).mockImplementation(async ({ fn }) => fn({ sentryTrace: 'fixture-trace' }));
    jest.mocked(sseManager.sendToUser).mockImplementationOnce(() => {
      throw new Error('synthetic SSE send failure');
    });

    await bundle.enqueue({ userId: USER_ID, jobId: JOB_ID, data: { userId: USER_ID } });

    expect(bundle.queue.add).toHaveBeenCalledTimes(1);
    expect(bundle.queue.add).toHaveBeenCalledWith(
      JOB_ID,
      { userId: USER_ID, sentryTrace: 'fixture-trace' },
      { jobId: JOB_ID },
    );
    const queued = { jobId: JOB_ID, status: 'queued', processedCount: 0, totalCount: 0 } as const;
    expect(sseManager.sendToUser).toHaveBeenCalledWith({ userId: USER_ID, event, data: queued });
    expect(logger.warn).toHaveBeenCalled();
    lookup(bundle).mockResolvedValue({ data: { userId: USER_ID }, getState: async () => 'waiting' });
    await expect(bundle.getImportProgress({ userId: USER_ID, jobId: JOB_ID })).resolves.toStrictEqual(queued);
  });

  it.each([
    { state: 'delayed', status: 'queued' },
    { state: 'active', status: 'running' },
    { state: 'completed', status: 'running' },
  ])('polls $state as $status when a result is not present', async ({ state, status }) => {
    const bundle = buildBundle();
    lookup(bundle).mockResolvedValue({
      data: { userId: USER_ID },
      progress: { processedCount: 7, totalCount: 11 },
      getState: async () => state,
    });

    await expect(bundle.getImportProgress({ userId: USER_ID, jobId: JOB_ID })).resolves.toStrictEqual({
      jobId: JOB_ID,
      status,
      processedCount: 7,
      totalCount: 11,
    });
  });

  it('persists each processor tick while throttling running SSE and treating progress failure as best-effort', async () => {
    jest.mocked(withQueueProcessSpan).mockImplementation(async ({ fn }) => fn());
    jest.mocked(runWithBalanceRevalueBatch).mockImplementation(async (fn) => fn());
    jest.mocked(isBaseCurrencyChangeLocked).mockResolvedValue(false);
    const updateProgress = jest
      .fn<(progress: { processedCount: number; totalCount: number }) => Promise<void>>()
      .mockResolvedValue(undefined)
      .mockRejectedValueOnce(new Error('synthetic progress write failure'));
    const job = { id: JOB_ID, data: { userId: USER_ID }, updateProgress };

    createImportJobQueue<TestJobData, typeof SSE_EVENT_TYPES.IMPORT_BATCH_DELETE_PROGRESS>({
      baseName: 'unit-test-import',
      sseEventType: event,
      logLabel: 'Unit Test',
      processJob: async ({ onProgress }) => {
        for (let processedCount = 1; processedCount <= 28; processedCount++) {
          await onProgress(processedCount, 28);
        }
        return { deletedCount: 28 };
      },
    });
    const process = jest.mocked(Worker).mock.calls[0]![1] as (input: unknown) => Promise<unknown>;

    await expect(process(job)).resolves.toStrictEqual({ summary: { deletedCount: 28 }, totalCount: 28 });
    expect(updateProgress).toHaveBeenCalledTimes(28);
    expect(updateProgress).toHaveBeenLastCalledWith({ processedCount: 28, totalCount: 28 });
    expect(logger.error).toHaveBeenCalledTimes(1);
    expect(jest.mocked(sseManager.sendToUser).mock.calls.map(([{ data }]) => data)).toStrictEqual(
      [0, 25, 28].map((processedCount) => ({
        jobId: JOB_ID,
        status: 'running',
        processedCount,
        totalCount: processedCount ? 28 : 0,
      })),
    );
  });

  it('uses the completed job result for the same terminal SSE and polling payload', async () => {
    const bundle = buildBundle();
    const returnvalue = { summary: { deletedCount: 10 }, totalCount: 0 };
    const onMock = bundle.worker.on as unknown as jest.Mock;
    const finished = onMock.mock.calls.find(([name]) => name === 'completed')![1] as (
      job: unknown,
      result: typeof returnvalue,
    ) => void;
    finished({ id: JOB_ID, data: { userId: USER_ID } }, returnvalue);
    lookup(bundle).mockResolvedValue({
      data: { userId: USER_ID },
      progress: { processedCount: 2, totalCount: 7 },
      returnvalue,
      getState: async () => 'completed',
    });

    const settled = {
      jobId: JOB_ID,
      status: 'completed',
      processedCount: 0,
      totalCount: 0,
      summary: returnvalue.summary,
    } as const;
    expect(sseManager.sendToUser).toHaveBeenCalledWith({ userId: USER_ID, event, data: settled });
    await expect(bundle.getImportProgress({ userId: USER_ID, jobId: JOB_ID })).resolves.toStrictEqual(settled);
  });

  it('re-reads a failed reason and code once while preserving the first snapshot’s partial counters', async () => {
    const bundle = buildBundle();
    const jobLookup = lookup(bundle);
    jobLookup
      .mockResolvedValueOnce({
        data: { userId: USER_ID },
        progress: { processedCount: 4, totalCount: 8 },
        getState: async () => 'failed',
      })
      .mockResolvedValueOnce({
        failedReason: 'late failure',
        progress: { processedCount: 5, totalCount: 9, failure: { code: 'base-currency-change-in-progress' } },
      });

    await expect(bundle.getImportProgress({ userId: USER_ID, jobId: JOB_ID })).resolves.toStrictEqual({
      jobId: JOB_ID,
      status: 'failed',
      processedCount: 4,
      totalCount: 8,
      error: 'late failure',
      failure: { code: 'base-currency-change-in-progress' },
    });
    expect(jobLookup.mock.calls).toEqual([[JOB_ID], [JOB_ID]]);
  });
});
