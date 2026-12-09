import { RESOURCE_TYPES, SHARE_PERMISSIONS } from '@bt/shared/types';
import { generateRandomRecordId } from '@common/lib/record-id-helpers';
import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { NotFoundError } from '@js/errors';
import Accounts from '@models/accounts.model';
import ResourceShares from '@models/resource-shares.model';
import ShareInvitations from '@models/share-invitations.model';
import TrackerTransactions from '@models/tracker-transactions.model';
import Trackers from '@models/trackers.model';
import { findTransactions } from '@models/transactions-query';
import { Op } from 'sequelize';

import { canUserAccessResource } from './auth/can-user-access-resource.service';
import { getAccessibleAccountIdsForUser } from './auth/get-accessible-account-ids.service';
import {
  getAccessibleCategoryCatalogScope,
  getAccessibleCategoryOwnerIds,
} from './auth/get-accessible-category-owner-ids.service';
import { getAccessibleTrackerIdsForUser } from './auth/get-accessible-tracker-ids.service';
import { requireOwnedInvitation } from './invitations/require-owned-invitation';
import { requireAcceptedMemberShare, requireManagedResourceAccess } from './members/managed-member-access';

jest.mock('@models/accounts.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));
jest.mock('@models/trackers.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));
jest.mock('@models/tracker-transactions.model', () => ({ __esModule: true, default: { findAll: jest.fn() } }));
jest.mock('@models/resource-shares.model', () => ({
  __esModule: true,
  default: { findAll: jest.fn(), findOne: jest.fn() },
}));
jest.mock('@models/share-invitations.model', () => ({ __esModule: true, default: { findByPk: jest.fn() } }));
jest.mock('@models/transactions-query', () => ({ findTransactions: jest.fn() }));
jest.mock('./auth/can-user-access-resource.service', () => ({ canUserAccessResource: jest.fn() }));

const accounts = jest.mocked(Accounts.findAll);
const trackers = jest.mocked(Trackers.findAll);
const shares = jest.mocked(ResourceShares.findAll);
const member = jest.mocked(ResourceShares.findOne);
const invitation = jest.mocked(ShareInvitations.findByPk);
const junctions = jest.mocked(TrackerTransactions.findAll);
const transactions = jest.mocked(findTransactions);
const authorize = jest.mocked(canUserAccessResource);

const A = generateRandomRecordId();
const B = generateRandomRecordId();
const C = generateRandomRecordId();
const T = generateRandomRecordId();
const TX = generateRandomRecordId();
const CATEGORY = generateRandomRecordId();
const INVITATION = generateRandomRecordId();

beforeEach(() => {
  jest.resetAllMocks();
});

const setupAccessibleResources = () => {
  accounts.mockResolvedValueOnce([{ id: A }] as never);
  trackers.mockResolvedValueOnce([{ id: T }] as never);
  shares.mockResolvedValueOnce([]).mockResolvedValueOnce([]).mockResolvedValueOnce([]);
};

describe('sharing read boundaries', () => {
  it('unions explicit account grants and household accounts without admitting empty ids', async () => {
    accounts.mockResolvedValueOnce([{ id: A }, { id: A }] as never).mockResolvedValueOnce([{ id: C }] as never);
    shares.mockResolvedValueOnce([{ resourceId: B }, { resourceId: A }, { resourceId: '' }] as never);
    shares.mockResolvedValueOnce([{ resourceId: '13' }] as never);

    await expect(getAccessibleAccountIdsForUser({ userId: 7 })).resolves.toEqual([A, B, C].toSorted());
    for (const resourceType of [RESOURCE_TYPES.account, RESOURCE_TYPES.household]) {
      expect(shares).toHaveBeenCalledWith({
        where: { sharedWithUserId: 7, resourceType, acceptedAt: { [Op.not]: null } },
        attributes: ['resourceId'],
        raw: true,
      });
    }
    expect(accounts).toHaveBeenLastCalledWith({
      where: { userId: { [Op.in]: [13] } },
      attributes: ['id'],
      raw: true,
    });
  });

  it('does not grant trackers via household membership', async () => {
    trackers.mockResolvedValueOnce([{ id: T }] as never);
    shares.mockResolvedValueOnce([{ resourceId: B }, { resourceId: T }, { resourceId: '' }] as never);
    await expect(getAccessibleTrackerIdsForUser({ userId: 7 })).resolves.toEqual([B, T].toSorted());
    expect(shares).toHaveBeenCalledTimes(1);
    expect(shares).toHaveBeenCalledWith({
      where: { sharedWithUserId: 7, resourceType: RESOURCE_TYPES.tracker, acceptedAt: { [Op.not]: null } },
      attributes: ['resourceId'],
      raw: true,
    });
  });

  it('includes tracker owners and accepted recipients in the internal category-owner lookup', async () => {
    setupAccessibleResources();
    shares.mockResolvedValueOnce([{ sharedWithUserId: 23 }] as never);
    accounts.mockResolvedValueOnce([{ userId: 13 }] as never);
    trackers.mockResolvedValueOnce([{ userId: 17 }] as never);
    await expect(getAccessibleCategoryOwnerIds({ userId: 7 })).resolves.toEqual([7, 13, 17, 23]);
    expect(accounts).toHaveBeenLastCalledWith({ where: { id: [A] }, attributes: ['userId'] });
    expect(shares).toHaveBeenLastCalledWith({
      where: { ownerUserId: 7, resourceType: RESOURCE_TYPES.tracker, acceptedAt: { [Op.not]: null } },
      attributes: ['sharedWithUserId'],
      raw: true,
    });
  });

  it('keeps the public catalog limited to account owners and referenced tracker categories', async () => {
    setupAccessibleResources();
    accounts.mockResolvedValueOnce([{ userId: 13 }] as never);
    junctions.mockResolvedValueOnce([{ transactionId: TX }] as never);
    transactions.mockResolvedValueOnce([
      { categoryId: CATEGORY },
      { categoryId: CATEGORY },
      { categoryId: null },
    ] as never);
    await expect(getAccessibleCategoryCatalogScope({ userId: 7 })).resolves.toEqual({
      ownerUserIds: [7, 13],
      trackerCategoryIds: [CATEGORY],
    });
    expect(accounts).toHaveBeenLastCalledWith({ where: { id: [A] }, attributes: ['userId'] });
    expect(trackers).toHaveBeenCalledTimes(1);
    expect(shares).toHaveBeenCalledTimes(3);
    expect(junctions).toHaveBeenCalledWith({
      where: { trackerId: { [Op.in]: [T] } },
      attributes: ['transactionId'],
      raw: true,
    });
    expect(transactions).toHaveBeenCalledWith({
      access: 'unscoped-internal',
      planned: 'include',
      balanceAdjustments: 'include',
      completeness: 'all',
      where: { id: { [Op.in]: [TX] }, categoryId: { [Op.not]: null } },
      attributes: ['categoryId'],
      raw: true,
    });
  });

  it('propagates a failed accepted-share lookup rather than widening access', async () => {
    accounts.mockResolvedValueOnce([{ id: A }] as never);
    shares.mockRejectedValueOnce(new Error('share query failed')).mockResolvedValueOnce([]);
    await expect(getAccessibleAccountIdsForUser({ userId: 7 })).rejects.toThrow('share query failed');
    expect(accounts).toHaveBeenCalledTimes(1);
  });

  it('does not run the category expansion queries on empty access sets', async () => {
    accounts.mockResolvedValueOnce([]);
    trackers.mockResolvedValueOnce([]);
    shares.mockResolvedValue([]);
    await expect(getAccessibleCategoryCatalogScope({ userId: 7 })).resolves.toEqual({
      ownerUserIds: [7],
      trackerCategoryIds: [],
    });
    expect(accounts).toHaveBeenCalledTimes(1);
    expect(junctions).not.toHaveBeenCalled();
    expect(transactions).not.toHaveBeenCalled();
  });
});

describe('sharing mutation lookup boundaries', () => {
  it.each([null, { ownerUserId: 8 }])('masks missing and foreign invitations with the same error: %j', async (row) => {
    invitation.mockResolvedValueOnce(row as never);
    const result = requireOwnedInvitation({ invitationId: INVITATION, ownerUserId: 7 });
    await expect(result).rejects.toBeInstanceOf(NotFoundError);
    await expect(result).rejects.toThrow('Invitation not found');
    expect(invitation).toHaveBeenCalledWith(INVITATION);
  });

  it('returns the original owned model without updating its lifecycle status', async () => {
    const row = { ownerUserId: 7, status: 'expired' };
    invitation.mockResolvedValueOnce(row as never);
    await expect(requireOwnedInvitation({ invitationId: INVITATION, ownerUserId: 7 })).resolves.toBe(row);
  });

  it('requires manage permission and masks denial before any member lookup', async () => {
    authorize.mockResolvedValueOnce({ granted: false, ownerUserId: 13 } as never);
    const result = requireManagedResourceAccess({
      callerUserId: 7,
      resourceType: RESOURCE_TYPES.account,
      resourceId: A,
    });
    await expect(result).rejects.toBeInstanceOf(NotFoundError);
    await expect(result).rejects.toThrow('Shared resource not found');
    expect(authorize).toHaveBeenCalledWith({
      userId: 7,
      resourceType: RESOURCE_TYPES.account,
      resourceId: A,
      requiredPermission: SHARE_PERMISSIONS.manage,
    });
    expect(member).not.toHaveBeenCalled();
  });

  it('returns the exact authorized owner and scopes the member lookup to all accepted-share keys', async () => {
    const access = { granted: true, ownerUserId: 13 };
    authorize.mockResolvedValueOnce(access as never);
    await expect(
      requireManagedResourceAccess({ callerUserId: 7, resourceType: RESOURCE_TYPES.tracker, resourceId: T }),
    ).resolves.toBe(access);
    const row = { id: B };
    member.mockResolvedValueOnce(row as never);
    await expect(
      requireAcceptedMemberShare({
        ownerUserId: 13,
        memberUserId: 23,
        resourceType: RESOURCE_TYPES.tracker,
        resourceId: T,
      }),
    ).resolves.toBe(row);
    expect(member).toHaveBeenCalledWith({
      where: {
        ownerUserId: 13,
        sharedWithUserId: 23,
        resourceType: RESOURCE_TYPES.tracker,
        resourceId: T,
        acceptedAt: { [Op.not]: null },
      },
    });
  });

  it('masks a missing or unaccepted member and never broadens the query', async () => {
    member.mockResolvedValueOnce(null);
    const result = requireAcceptedMemberShare({
      ownerUserId: 13,
      memberUserId: 23,
      resourceType: RESOURCE_TYPES.account,
      resourceId: A,
    });
    await expect(result).rejects.toBeInstanceOf(NotFoundError);
    await expect(result).rejects.toThrow('Member not found on this shared resource.');
    expect(member).toHaveBeenCalledTimes(1);
  });
});
