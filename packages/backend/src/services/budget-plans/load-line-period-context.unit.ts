import type { RecordId } from '@bt/shared/types';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';

import { findLine, findPlan } from './find-plan';
import { loadLinePeriodContext } from './load-line-period-context';
import { ensureCurrentPeriods } from './periods/ensure-periods';

jest.mock('./find-plan', () => ({ findPlan: jest.fn(), findLine: jest.fn() }));
jest.mock('./periods/ensure-periods', () => ({ ensureCurrentPeriods: jest.fn() }));

const input = {
  userId: 10,
  planId: '00000000-0000-4000-8000-000000000001' as RecordId,
  lineId: '00000000-0000-4000-8000-000000000002' as RecordId,
};
const plan = { id: input.planId } as Awaited<ReturnType<typeof findPlan>>;
const line = { id: input.lineId } as Awaited<ReturnType<typeof findLine>>;
const periodContext: Awaited<ReturnType<typeof ensureCurrentPeriods>> = {
  periods: [],
  currentStart: '2026-01-01',
  startsThroughCurrent: [],
};

const findPlanMock = jest.mocked(findPlan);
const ensurePeriodsMock = jest.mocked(ensureCurrentPeriods);
const findLineMock = jest.mocked(findLine);

describe('loadLinePeriodContext', () => {
  beforeEach(() => {
    findPlanMock.mockReset().mockResolvedValue(plan);
    ensurePeriodsMock.mockReset().mockResolvedValue(periodContext);
    findLineMock.mockReset().mockResolvedValue(line);
  });

  it('locks the owned plan before ensuring periods, then awaits periods before reading its line', async () => {
    const lock = Promise.withResolvers<typeof plan>();
    const started = Promise.withResolvers<void>();
    const materialized = Promise.withResolvers<typeof periodContext>();
    findPlanMock.mockReturnValue(lock.promise);
    ensurePeriodsMock.mockImplementation(() => {
      started.resolve();
      return materialized.promise;
    });

    const result = loadLinePeriodContext(input);
    try {
      expect(findPlanMock).toHaveBeenCalledWith({ planId: input.planId, userId: input.userId, lock: true });
      expect(ensurePeriodsMock).not.toHaveBeenCalled();
      expect(findLineMock).not.toHaveBeenCalled();
      lock.resolve(plan);
      await started.promise;
      expect(ensurePeriodsMock).toHaveBeenCalledWith({ plan });
      expect(findLineMock).not.toHaveBeenCalled();
    } finally {
      lock.resolve(plan);
      materialized.resolve(periodContext);
      await result;
    }

    const context = await result;
    expect(findLineMock).toHaveBeenCalledWith({ planId: plan.id, lineId: input.lineId });
    expect(context.plan).toBe(plan);
    expect(context.line).toBe(line);
    expect(context.periods).toBe(periodContext.periods);
    expect(context.currentStart).toBe(periodContext.currentStart);
    expect(findPlanMock).toHaveBeenCalledTimes(1);
    expect(ensurePeriodsMock).toHaveBeenCalledTimes(1);
    expect(findLineMock).toHaveBeenCalledTimes(1);
  });

  it('does not materialize periods or look up a line when the owned plan lookup fails', async () => {
    const failure = new Error('plan lookup rejected');
    findPlanMock.mockRejectedValue(failure);

    await expect(loadLinePeriodContext(input)).rejects.toBe(failure);
    expect(ensurePeriodsMock).not.toHaveBeenCalled();
    expect(findLineMock).not.toHaveBeenCalled();
  });

  it('does not look up a line when period materialization fails', async () => {
    const failure = new Error('period materialization rejected');
    ensurePeriodsMock.mockRejectedValue(failure);

    await expect(loadLinePeriodContext(input)).rejects.toBe(failure);
    expect(findLineMock).not.toHaveBeenCalled();
  });

  it('propagates a line lookup rejection without retrying or returning a partial context', async () => {
    const failure = new Error('line lookup rejected');
    findLineMock.mockRejectedValue(failure);

    await expect(loadLinePeriodContext(input)).rejects.toBe(failure);
    expect(findPlanMock).toHaveBeenCalledTimes(1);
    expect(ensurePeriodsMock).toHaveBeenCalledTimes(1);
    expect(findLineMock).toHaveBeenCalledTimes(1);
  });
});
