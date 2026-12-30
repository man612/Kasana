import { USER_ROLES } from '@bt/shared/types';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { logger } from '@js/utils/logger';
import Users from '@models/users.model';
import { cleanupDemoUser } from '@services/demo/cleanup-demo-users.service';
import type { Pool } from 'pg';

import { createSessionHooks } from './session-hooks';

jest.mock('@models/users.model', () => ({
  __esModule: true,
  default: { findOne: jest.fn() },
}));
jest.mock('@services/demo/cleanup-demo-users.service', () => ({
  cleanupDemoUser: jest.fn(),
}));
jest.mock('@js/utils/logger', () => ({ logger: { info: jest.fn(), error: jest.fn() } }));
jest.mock('@js/utils/posthog', () => ({
  identifyUser: jest.fn(),
  isPostHogEnabled: () => false,
  trackLogin: jest.fn(),
}));

const findUser = jest.mocked(Users.findOne) as unknown as jest.Mock<
  (options: {
    where: { authUserId: string };
    attributes: string[];
    raw: boolean;
  }) => Promise<{ id: number; role: string } | null>
>;
const cleanup = jest.mocked(cleanupDemoUser);
const session = { userId: 'synthetic-auth-user' };
const appUserId = 42;

// The deletion hook deliberately dispatches fire-and-forget work. Drain the
// mocked dynamic imports and promise continuations; no real DB or auth server
// is opened. This tests the application hook, not better-auth's HTTP lifecycle.
async function runDeletionHook() {
  const hooks = createSessionHooks({ pool: {} as Pool });
  await hooks.delete.after(session);
  await new Promise<void>((resolve) => setImmediate(resolve));
}

beforeEach(() => {
  jest.resetAllMocks();
  cleanup.mockResolvedValue(undefined);
});

describe('session deletion hook demo cleanup', () => {
  it('looks up the session owner and dispatches cleanup for the corresponding demo user', async () => {
    findUser.mockResolvedValue({ id: appUserId, role: USER_ROLES.demo });

    await runDeletionHook();

    expect(findUser).toHaveBeenCalledWith({
      where: { authUserId: session.userId },
      attributes: ['id', 'role'],
      raw: true,
    });
    expect(cleanup).toHaveBeenCalledTimes(1);
    expect(cleanup).toHaveBeenCalledWith({ userId: appUserId });
    expect(logger.error).not.toHaveBeenCalled();
  });

  it.each([{ id: appUserId, role: USER_ROLES.common }, null])(
    'does not dispatch cleanup for non-demo or missing users (%j)',
    async (user) => {
      findUser.mockResolvedValue(user);

      await runDeletionHook();

      expect(findUser).toHaveBeenCalledTimes(1);
      expect(cleanup).not.toHaveBeenCalled();
      expect(logger.error).not.toHaveBeenCalled();
    },
  );

  it('logs cleanup failure without rejecting the session deletion hook', async () => {
    findUser.mockResolvedValue({ id: appUserId, role: USER_ROLES.demo });
    const error = new Error('synthetic cleanup failure');
    cleanup.mockRejectedValueOnce(error);

    await runDeletionHook();

    expect(cleanup).toHaveBeenCalledWith({ userId: appUserId });
    expect(logger.error).toHaveBeenCalledWith({ message: 'Failed to cleanup demo user on signout', error });
  });
});

it('does not query login analytics when tracking is disabled', async () => {
  const query = jest.fn();
  await createSessionHooks({ pool: { query } as unknown as Pool }).create.after({ id: 'fixture', userId: 'synthetic' });
  await new Promise<void>((resolve) => setImmediate(resolve));
  expect(query).not.toHaveBeenCalled();
  expect(logger.error).not.toHaveBeenCalled();
});
