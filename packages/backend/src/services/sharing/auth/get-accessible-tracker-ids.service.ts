import { RESOURCE_TYPES } from '@bt/shared/types';
import Trackers from '@models/trackers.model';

import { buildExplicitResourceIdSet, loadAcceptedResourceIds } from './accepted-resource-ids';

/**
 * Returns the union of tracker ids the user has read access to:
 *   - their owned trackers
 *   - trackers shared with them via an accepted per-resource `ResourceShares` row
 *
 * Trackers are explicit-share only (household auto-grant is NOT wired for this
 * resource type — see {@link can-user-access-resource.service}). Mirrors
 * {@link get-accessible-account-ids.service} in shape so the public tx read-path
 * can use the same scoping pattern.
 *
 * Used by `getTransactions` to expand visibility when a caller filters by
 * `trackerIds`: anything in an accessible tracker is visible regardless of which
 * underlying account the tx lives in, since tracker-share confers per-tracker
 * visibility independent of account-share.
 */
export const getAccessibleTrackerIdsForUser = async ({ userId }: { userId: number }): Promise<string[]> => {
  const [ownedRows, perResourceRows] = await Promise.all([
    Trackers.findAll({
      where: { userId },
      attributes: ['id'],
      raw: true,
    }) as unknown as Promise<{ id: string }[]>,
    loadAcceptedResourceIds({ userId, resourceType: RESOURCE_TYPES.tracker }),
  ]);

  const ids = buildExplicitResourceIdSet({ ownedRows, perResourceRows });

  return Array.from(ids).toSorted();
};
