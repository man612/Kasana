import { NotFoundError } from '@js/errors';
import ShareInvitations from '@models/share-invitations.model';

/** The same 404 for a missing row and a foreign owner masks invitation existence. */
export const requireOwnedInvitation = async ({
  invitationId,
  ownerUserId,
}: {
  invitationId: string;
  ownerUserId: number;
}): Promise<ShareInvitations> => {
  const invitation = await ShareInvitations.findByPk(invitationId);
  if (!invitation || invitation.ownerUserId !== ownerUserId) {
    throw new NotFoundError({ message: 'Invitation not found' });
  }
  return invitation;
};
