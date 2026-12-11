import { ResourceType, SHARE_PERMISSIONS } from '@bt/shared/types';
import { NotFoundError } from '@js/errors';
import ResourceShares from '@models/resource-shares.model';
import { Op } from 'sequelize';

import { canUserAccessResource } from '../auth/can-user-access-resource.service';

/** Shared manage gate; action-specific target validation stays in the caller. */
export const requireManagedResourceAccess = async ({
  callerUserId,
  resourceType,
  resourceId,
}: {
  callerUserId: number;
  resourceType: ResourceType;
  resourceId: string | number;
}) => {
  const access = await canUserAccessResource({
    userId: callerUserId,
    resourceType,
    resourceId,
    requiredPermission: SHARE_PERMISSIONS.manage,
  });
  if (!access.granted) {
    throw new NotFoundError({ message: 'Shared resource not found' });
  }
  return access;
};

/** Only a member's accepted share for the resolved resource owner can be mutated. */
export const requireAcceptedMemberShare = async ({
  ownerUserId,
  memberUserId,
  resourceType,
  resourceId,
}: {
  ownerUserId: number;
  memberUserId: number;
  resourceType: ResourceType;
  resourceId: string;
}): Promise<ResourceShares> => {
  const share = await ResourceShares.findOne({
    where: {
      ownerUserId,
      sharedWithUserId: memberUserId,
      resourceType,
      resourceId,
      acceptedAt: { [Op.not]: null },
    },
  });
  if (!share) {
    throw new NotFoundError({ message: 'Member not found on this shared resource.' });
  }
  return share;
};
