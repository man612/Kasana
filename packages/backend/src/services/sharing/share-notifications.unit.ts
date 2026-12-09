import { NOTIFICATION_TYPES, RESOURCE_TYPES, SHARE_PERMISSIONS } from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import type Users from '@models/users.model';
import { createNotification } from '@services/notifications';

import {
  LIFECYCLE_NOTIFIERS,
  notifyHouseholdMemberAccountDeleted,
  notifyHouseholdOwnerAccountDeleted,
  notifyHouseholdPermissionChanged,
  notifyShareOwnerAccountDeleted,
  notifyShareOwnerTrackerDeleted,
} from './share-notifications';

jest.mock('@services/notifications', () => ({ createNotification: jest.fn() }));
const create = jest.mocked(createNotification);
const ownerSnapshot = { id: 7, username: 'owner', avatar: null };
const recipientSnapshot = { id: 13, username: 'recipient', avatar: 'avatar.png' };
const owner = ownerSnapshot as unknown as Users;
const recipient = recipientSnapshot as Users;
const shareId = generateRandomRecordId();
const invitationId = generateRandomRecordId();
const resourceId = generateRandomRecordId();
const expiresAt = new Date('2026-12-10T00:00:00Z');
const permission = SHARE_PERMISSIONS.write;
const missing = { id: 0, username: 'Unknown user', avatar: null };
const expectCall = (expected: unknown) => {
  expect(create).toHaveBeenCalledTimes(1);
  expect(create.mock.calls[0]![0]).toStrictEqual(expected);
  create.mockClear();
};

beforeEach(() => {
  create.mockReset();
});

describe.each([RESOURCE_TYPES.account, RESOURCE_TYPES.tracker, RESOURCE_TYPES.household])(
  'sharing notifications: %s',
  (type) => {
    const household = type === RESOURCE_TYPES.household;
    const resource = { type, id: resourceId, name: 'Shared "resource"' };
    const common = { resourceType: type, resourceId, resourceName: resource.name };
    const args = {
      ownerUserId: 7,
      recipientUserId: 13,
      inviteeUserId: 13,
      owner,
      recipient,
      invitee: recipient,
      shareId,
      invitationId,
      permission,
      resource,
    };

    it('keeps invitation receipt token, expiry and recipient distinct from owner lifecycle payloads', async () => {
      await LIFECYCLE_NOTIFIERS.invitationReceived[type]({
        ...args,
        invitation: {
          invitationId,
          token: 'synthetic-token',
          resourceType: type,
          resourceId,
          resourceName: resource.name,
          permission,
          expiresAt,
        },
      });
      expectCall({
        userId: 13,
        type: household ? NOTIFICATION_TYPES.householdInvitationReceived : NOTIFICATION_TYPES.shareInvitationReceived,
        title: household ? 'owner invited you to their household' : `owner shared "${resource.name}" with you`,
        message: household
          ? 'Joining gives you write access to every account they own. Expires 2026-12-10.'
          : 'Open to accept or decline the invitation. Expires 2026-12-10.',
        payload: {
          invitationId,
          token: 'synthetic-token',
          ...common,
          permission,
          owner: ownerSnapshot,
          expiresAt: expiresAt.toISOString(),
        },
        expiresAt,
      });
    });

    it('keeps accepted, declined and expired payload fields and destinations distinct', async () => {
      await LIFECYCLE_NOTIFIERS.invitationAccepted[type](args);
      expectCall({
        userId: 7,
        type: household ? NOTIFICATION_TYPES.householdAccepted : NOTIFICATION_TYPES.shareAccepted,
        title: household ? 'recipient joined your household' : `recipient accepted your share for "${resource.name}"`,
        payload: { shareId, invitationId, ...common, permission, counterpartUser: recipientSnapshot },
      });
      await LIFECYCLE_NOTIFIERS.invitationDeclined[type]({ ...args, recipient: null });
      expectCall({
        userId: 7,
        type: household ? NOTIFICATION_TYPES.householdDeclined : NOTIFICATION_TYPES.shareDeclined,
        title: household
          ? 'Unknown user declined your household invite'
          : `Unknown user declined your share for "${resource.name}"`,
        payload: { invitationId, ...common, counterpartUser: missing },
      });
      await LIFECYCLE_NOTIFIERS.invitationExpired[type]({ ...args, invitee: null });
      expectCall({
        userId: 7,
        type: household ? NOTIFICATION_TYPES.householdExpired : NOTIFICATION_TYPES.shareExpired,
        title: household ? 'Your household invitation expired' : `Your invitation to "${resource.name}" expired`,
        payload: { invitationId, ...common, permission, counterpartUser: missing },
      });
    });

    it('keeps revoke and leave on opposite sides of the share', async () => {
      await LIFECYCLE_NOTIFIERS.shareRevoked[type]({ ...args, owner: null });
      expectCall({
        userId: 13,
        type: household ? NOTIFICATION_TYPES.householdRevoked : NOTIFICATION_TYPES.shareRevoked,
        title: household
          ? "Your access to Unknown user's household was revoked"
          : `Your access to "${resource.name}" was revoked`,
        payload: { shareId, ...common, permission, counterpartUser: missing },
      });
      await LIFECYCLE_NOTIFIERS.shareLeft[type](args);
      expectCall({
        userId: 7,
        type: household ? NOTIFICATION_TYPES.householdLeft : NOTIFICATION_TYPES.shareLeft,
        title: household ? 'recipient left your household' : `recipient left "${resource.name}"`,
        payload: { shareId, ...common, permission, counterpartUser: recipientSnapshot },
      });
    });

    it('keeps the failed delivery email and nullable invitee snapshot, without a token', async () => {
      const inviteeEmail = 'synthetic@example.invalid';
      for (const invitee of [recipient, null]) {
        await LIFECYCLE_NOTIFIERS.invitationSendFailed[type]({ ...args, invitee, inviteeEmail });
        expectCall({
          userId: 7,
          type: household
            ? NOTIFICATION_TYPES.householdInvitationSendFailed
            : NOTIFICATION_TYPES.shareInvitationSendFailed,
          title: household
            ? "Couldn't deliver your household invitation email"
            : `Couldn't deliver your invitation email for "${resource.name}"`,
          message: household
            ? `We saved the invitation but the email to ${inviteeEmail} didn't go through. You can resend it from Settings → Household.`
            : `We saved the invitation but the email to ${inviteeEmail} didn't go through. You can resend it from the sharing panel.`,
          payload: { invitationId, ...common, inviteeEmail, inviteeSnapshot: invitee ? recipientSnapshot : null },
        });
      }
    });
  },
);

it('keeps permission-change policy present even when omitted, unlike deletion notifications', async () => {
  const resource = { type: RESOURCE_TYPES.household, id: '7', name: "owner's household" };
  await notifyHouseholdPermissionChanged({ recipientUserId: 13, owner, shareId, resource, permission });
  expectCall({
    userId: 13,
    type: NOTIFICATION_TYPES.householdPermissionChanged,
    title: "Your access to owner's household is now write",
    payload: {
      shareId,
      resourceType: resource.type,
      resourceId: resource.id,
      resourceName: resource.name,
      permission,
      policy: null,
      counterpartUser: ownerSnapshot,
    },
  });
  await notifyHouseholdMemberAccountDeleted({ ownerUserId: 7, memberSnapshot: recipientSnapshot, shareId, resource });
  expectCall({
    userId: 7,
    type: NOTIFICATION_TYPES.householdMemberAccountDeleted,
    title: 'recipient is no longer in your household',
    payload: {
      shareId,
      resourceType: resource.type,
      resourceId: resource.id,
      resourceName: resource.name,
      counterpartUser: recipientSnapshot,
    },
  });
});

it('keeps account, tracker and household-account deletion notifications distinct', async () => {
  const account = { type: RESOURCE_TYPES.account, id: resourceId, name: 'account' };
  const tracker = { type: RESOURCE_TYPES.tracker, id: resourceId, name: 'tracker' };
  await notifyShareOwnerAccountDeleted({ recipientUserId: 13, owner, shareId, resource: account, permission });
  expectCall({
    userId: 13,
    type: NOTIFICATION_TYPES.shareOwnerAccountDeleted,
    title: 'The shared account "account" was deleted',
    payload: {
      shareId,
      resourceType: account.type,
      resourceId,
      resourceName: account.name,
      permission,
      counterpartUser: ownerSnapshot,
    },
  });
  await notifyShareOwnerTrackerDeleted({ recipientUserId: 13, owner, shareId, resource: tracker, permission });
  expectCall({
    userId: 13,
    type: NOTIFICATION_TYPES.shareOwnerTrackerDeleted,
    title: 'The shared tracker "tracker" was deleted',
    payload: {
      shareId,
      resourceType: tracker.type,
      resourceId,
      resourceName: tracker.name,
      permission,
      counterpartUser: ownerSnapshot,
    },
  });
  await notifyHouseholdOwnerAccountDeleted({ recipientUserId: 13, owner, shareId, resource: account });
  expectCall({
    userId: 13,
    type: NOTIFICATION_TYPES.householdOwnerAccountDeleted,
    title: 'owner deleted the account "account"',
    payload: {
      shareId,
      resourceType: account.type,
      resourceId,
      resourceName: account.name,
      counterpartUser: ownerSnapshot,
    },
  });
});

it('propagates notification persistence failures to the transaction-owning caller', async () => {
  const failure = new Error('notification persistence failed');
  create.mockRejectedValueOnce(failure);
  const resource = { type: RESOURCE_TYPES.account, id: resourceId, name: 'account' };
  await expect(
    notifyShareOwnerAccountDeleted({ recipientUserId: 13, owner, shareId, resource, permission }),
  ).rejects.toBe(failure);
  expect(create).toHaveBeenCalledTimes(1);
});
