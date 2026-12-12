import type { InvitationListItem, ShareMemberRow, SharedWithMeRow } from '@/api/share';
import { RESOURCE_TYPES, SHARE_INVITATION_STATUSES, SHARE_PERMISSIONS } from '@bt/shared/types';
import { computed, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

/** Projects already-scoped API results for the Household settings display, not for access grants. */
export function useHouseholdDirectory({
  householdId,
  members,
  receivedShares,
  sentInvitations,
  t,
}: {
  householdId: Readonly<Ref<number | null>>;
  members: () => ShareMemberRow[] | undefined;
  receivedShares: () => SharedWithMeRow[] | undefined;
  sentInvitations: () => InvitationListItem[] | undefined;
  t: ReturnType<typeof useI18n>['t'];
}) {
  const ownerMember = computed(() => (members() ?? []).find((row) => row.role === 'owner') ?? null);
  const recipientMembers = computed(() => (members() ?? []).filter((row) => row.role === 'recipient'));
  const householdsImIn = computed(() =>
    (receivedShares() ?? []).filter((row) => row.resourceType === RESOURCE_TYPES.household),
  );
  const pendingInvitations = computed(() => {
    // Sent invitations are caller-scoped; show only pending offers for this household.
    if (householdId.value === null) return [];
    const resourceId = String(householdId.value);
    return (sentInvitations() ?? []).filter(
      (row) =>
        row.resourceType === RESOURCE_TYPES.household &&
        String(row.resourceId) === resourceId &&
        row.status === SHARE_INVITATION_STATUSES.pending,
    );
  });

  const permissionLabel = (permission: string): string => {
    // Household writes only offer read/write; preserve a safe display for other legacy values.
    if (permission === SHARE_PERMISSIONS.read) return t('pages.household.permissions.read');
    if (permission === SHARE_PERMISSIONS.write) return t('pages.household.permissions.write');
    return permission;
  };

  const memberInitial = (username: string) => username.slice(0, 1).toUpperCase();
  const joinedHouseholdName = ({ resourceName, owner }: SharedWithMeRow) =>
    resourceName ?? t('pages.household.imIn.unnamedHousehold', { handle: owner.username });

  return {
    ownerMember,
    recipientMembers,
    householdsImIn,
    pendingInvitations,
    permissionLabel,
    memberInitial,
    joinedHouseholdName,
  };
}
