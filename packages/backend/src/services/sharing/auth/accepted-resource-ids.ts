import { ResourceType } from '@bt/shared/types';
import ResourceShares from '@models/resource-shares.model';
import { Op } from 'sequelize';

/** Read only accepted grants addressed to this recipient, for the requested resource type. */
export const loadAcceptedResourceIds = ({
  userId,
  resourceType,
}: {
  userId: number;
  resourceType: ResourceType;
}): Promise<{ resourceId: string }[]> =>
  ResourceShares.findAll({
    where: { sharedWithUserId: userId, resourceType, acceptedAt: { [Op.not]: null } },
    attributes: ['resourceId'],
    raw: true,
  }) as unknown as Promise<{ resourceId: string }[]>;

/** Household grantor ids are deliberately not passed here as resource ids. */
export const buildExplicitResourceIdSet = ({
  ownedRows,
  perResourceRows,
}: {
  ownedRows: { id: string }[];
  perResourceRows: { resourceId: string }[];
}): Set<string> => {
  const ids = new Set<string>();
  for (const row of ownedRows) ids.add(row.id);
  for (const row of perResourceRows) {
    if (row.resourceId) ids.add(row.resourceId);
  }
  return ids;
};
