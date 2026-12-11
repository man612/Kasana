import { afterEach, beforeEach, describe, expect, it, jest } from '@jest/globals';
import type { PostHog } from 'posthog-node';

const originalEnv = process.env;
const capture = jest.fn();
const identify = jest.fn();
const shutdown = jest.fn<() => Promise<void>>();
const mockPostHog = jest.fn<
  (...args: ConstructorParameters<typeof PostHog>) => {
    capture: typeof capture;
    identify: typeof identify;
    shutdown: typeof shutdown;
  }
>(() => ({ capture, identify, shutdown }));

beforeEach(() => {
  jest.resetModules();
  jest.clearAllMocks();
  shutdown.mockResolvedValue(undefined);
  jest.doMock('posthog-node', () => ({ PostHog: mockPostHog }));
  process.env = { ...originalEnv, NODE_ENV: 'production', POSTHOG_KEY: 'synthetic-key' };
  delete process.env.POSTHOG_HOST;
});

afterEach(() => {
  process.env = originalEnv;
  jest.resetModules();
});

describe('PostHog facade and event owner', () => {
  it.each(['test', 'development'] as const)('does not construct or send in %s even with a key', async (nodeEnv) => {
    process.env.NODE_ENV = nodeEnv;
    const facade = await import('./index');
    expect(facade.isPostHogEnabled()).toBe(false);
    facade.initPostHog();
    facade.identifyUser({ userId: 41 });
    facade.trackLogin({ userId: 41, method: 'email' });
    await facade.shutdownPostHog();
    expect(mockPostHog).not.toHaveBeenCalled();
    expect(identify).not.toHaveBeenCalled();
    expect(capture).not.toHaveBeenCalled();
    expect(shutdown).not.toHaveBeenCalled();
  });

  it('retains the key snapshot from module load, even when a key is set later', async () => {
    delete process.env.POSTHOG_KEY;
    const facade = await import('./index');
    process.env.POSTHOG_KEY = 'synthetic-late-key';
    expect(facade.isPostHogEnabled()).toBe(false);
    facade.initPostHog();
    facade.trackLogin({ userId: 41, method: 'email' });
    expect(mockPostHog).not.toHaveBeenCalled();
    expect(capture).not.toHaveBeenCalled();
  });

  it('shares one client through event-first and facade imports and preserves capture order and payloads', async () => {
    process.env.POSTHOG_HOST = 'https://posthog.invalid';
    const direct = await import('./events/login');
    const facade = await import('./index');
    expect(facade.trackLogin).toBe(direct.trackLogin);
    expect(facade.isPostHogEnabled()).toBe(true);
    direct.trackLogin({ userId: 41, method: 'passkey' });
    facade.identifyUser({ userId: 41 });
    await facade.shutdownPostHog();
    expect(mockPostHog).not.toHaveBeenCalled();
    expect(capture).not.toHaveBeenCalled();
    expect(identify).not.toHaveBeenCalled();
    expect(shutdown).not.toHaveBeenCalled();

    // The key and host are captured at module evaluation, not init time.
    process.env.POSTHOG_HOST = 'https://late.invalid';
    process.env.POSTHOG_KEY = 'synthetic-late-key';
    facade.initPostHog();
    expect(mockPostHog).toHaveBeenCalledTimes(1);
    expect(mockPostHog).toHaveBeenCalledWith('synthetic-key', {
      host: 'https://posthog.invalid',
      flushAt: 20,
      flushInterval: 10000,
    });
    facade.identifyUser({ userId: 41, properties: { synthetic: true } });
    direct.trackLogin({ userId: 41, method: 'passkey', sessionId: 'session-1' });
    facade.trackImportCompleted({ userId: '42', importType: 'csv', transactionsCount: 3, sessionId: null });
    facade.trackAiUsageMonthEnd({ userId: 41, plan: 'trial', capUsd: 0, spentUsd: 1, month: '2026-01' });
    facade.trackEvent({
      userId: 41,
      event: 'synthetic',
      properties: { source: 'override', $session_id: 'old' },
      sessionId: 'new',
    });
    await facade.shutdownPostHog();

    expect(identify).toHaveBeenCalledWith({ distinctId: '41', properties: { synthetic: true } });
    expect(capture.mock.calls).toEqual([
      [
        {
          distinctId: '41',
          event: 'user_logged_in',
          properties: { source: 'be', login_method: 'passkey', $session_id: 'session-1' },
        },
      ],
      [
        {
          distinctId: '42',
          event: 'import_completed',
          properties: { source: 'be', import_type: 'csv', transactions_count: 3 },
        },
      ],
      [
        {
          distinctId: '41',
          event: 'ai_usage_month_end',
          properties: {
            source: 'be',
            plan: 'trial',
            cap_usd: 0,
            spent_usd: 1,
            left_usd: 0,
            used_percent: 100,
            month: '2026-01',
          },
        },
      ],
      [{ distinctId: '41', event: 'synthetic', properties: { source: 'override', $session_id: 'new' } }],
    ]);
    expect(shutdown).toHaveBeenCalledTimes(1);
    expect(mockPostHog.mock.invocationCallOrder[0]).toBeLessThan(identify.mock.invocationCallOrder[0]!);
    expect(identify.mock.invocationCallOrder[0]).toBeLessThan(capture.mock.invocationCallOrder[0]!);
    expect(capture.mock.invocationCallOrder.at(-1)).toBeLessThan(shutdown.mock.invocationCallOrder[0]!);
  });

  it('keeps the default host and propagates SDK failures without a retry', async () => {
    const facade = await import('./index');
    facade.initPostHog();
    expect(mockPostHog).toHaveBeenCalledWith('synthetic-key', {
      host: 'https://eu.i.posthog.com',
      flushAt: 20,
      flushInterval: 10000,
    });
    const failure = new Error('synthetic SDK failure');
    capture.mockImplementationOnce(() => {
      throw failure;
    });
    expect(() => facade.trackLogin({ userId: 41, method: 'email' })).toThrow(failure);
    expect(capture).toHaveBeenCalledTimes(1);
    shutdown.mockRejectedValueOnce(failure);
    await expect(facade.shutdownPostHog()).rejects.toBe(failure);
    expect(shutdown).toHaveBeenCalledTimes(1);
  });
});
