import { sleep } from '@common/helpers';

/**
 * Pacing for one sequential historical-price batch. Daily caps, clock windows
 * and request payloads belong to each provider, not to this local counter.
 */
export const createBulkHistoryPacer = ({
  requestsPerBatch,
  batchPauseMs,
  requestGapMs,
  onBatchWait,
}: {
  requestsPerBatch: number;
  batchPauseMs: number;
  requestGapMs: number;
  onBatchWait: (waitTime: number) => void;
}) => {
  let requestsThisBatch = 0;
  let lastRequestTime = 0;

  return async <T>(startRequest: () => Promise<T>): Promise<T> => {
    if (requestsThisBatch >= requestsPerBatch) {
      const elapsed = Date.now() - lastRequestTime;
      if (elapsed < batchPauseMs) {
        const waitTime = batchPauseMs - elapsed;
        onBatchWait(waitTime);
        await sleep({ ms: waitTime });
      }
      requestsThisBatch = 0;
    }

    if (lastRequestTime > 0) {
      const elapsed = Date.now() - lastRequestTime;
      if (elapsed < requestGapMs) {
        await sleep({ ms: requestGapMs - elapsed });
      }
    }

    lastRequestTime = Date.now();
    requestsThisBatch++;
    return startRequest();
  };
};
