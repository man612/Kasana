
import { getUserAccountsSyncStatus } from '@services/bank-data-providers/sync/get-user-sync-status';
import { z } from 'zod';

import { defineTool } from '../define-tool';
import { presentBankSyncStatus } from './bank-connection-output';
import { assertNotDemoUser } from './helpers';

export const getBankSyncStatusTool = defineTool({
  name: 'get_bank_sync_status',
  toolset: 'imports',
  access: 'read',
  description:
    "Read the sync state of the bank-connected accounts: the last automatic sync, a summary (total, syncing, queued, completed, failed, idle), per account its status, startedAt, completedAt and error, the connections that need reconnecting (connectionsNeedingReauth) and the consent state of every connection (connectionStatuses). Retired providers have no active jobs; the optional jobGroupId is accepted for compatibility but no job progress is returned. Read-only: stored account state is also visible in the app. Not available to demo users.",
  input: {
    jobGroupId: z
      .string()
      .min(1)
      .max(255)
      .optional()
      .describe('Legacy job group id, accepted for compatibility'),
  },
  run: async ({ userId, extra }) => {
    // GET /bank-data-providers/sync/status carries blockDemoUsers.
    assertNotDemoUser({ extra });

    const status = await getUserAccountsSyncStatus(userId);

    // No retired-provider queue is instantiated or inspected, even when an
    // arbitrary legacy job group ID is supplied by a caller.
    return { status: presentBankSyncStatus({ status }), activeJobs: [] };
  },
});
