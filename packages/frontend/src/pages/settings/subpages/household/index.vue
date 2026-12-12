<script setup lang="ts">
import {
  type ShareMemberRow,
  leaveShare,
  listShareMembers,
  listSharedWithMe,
  revokeShareMember,
  updateShareMember,
} from '@/api/share';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const/vue-query';
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import DemoRestricted from '@/components/demo/demo-restricted.vue';
import { Button } from '@/components/lib/ui/button';
import { Card, CardContent, CardHeader } from '@/components/lib/ui/card';
import { Separator } from '@/components/lib/ui/separator';
import { useNotificationCenter } from '@/components/notification-center';
import { extractApiErrorMessage } from '@/js/errors';
import { useUserStore } from '@/stores/user';
import { RESOURCE_TYPES, SHARE_PERMISSIONS, type SharePermission } from '@bt/shared/types';
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query';
import { LogOutIcon, UserMinusIcon } from '@lucide/vue';
import { storeToRefs } from 'pinia';
import { computed, ref } from 'vue';
import { useI18n } from 'vue-i18n';

import HouseholdInviteForm from './household-invite-form.vue';
import HouseholdPendingInvitationRow from './household-pending-invitation-row.vue';
import { useHouseholdDirectory } from './use-household-directory';
import { useHouseholdInvitations } from './use-household-invitations';

const { t } = useI18n();
const { user, isDemo } = storeToRefs(useUserStore());
const { addSuccessNotification, addErrorNotification } = useNotificationCenter();
const queryClient = useQueryClient();

// "My household" = the household I own. Identified by my own userId in the resource shape.
const myHouseholdId = computed(() => user.value?.id ?? null);

const membersQuery = useQuery({
  queryKey: computed(() => [...VUE_QUERY_CACHE_KEYS.shareMembers, RESOURCE_TYPES.household, myHouseholdId.value]),
  queryFn: () =>
    listShareMembers({
      resourceType: RESOURCE_TYPES.household,
      resourceId: String(myHouseholdId.value),
    }),
  enabled: computed(() => myHouseholdId.value !== null),
});

const sharedWithMeQuery = useQuery({
  queryKey: VUE_QUERY_CACHE_KEYS.sharedWithMe,
  queryFn: listSharedWithMe,
});

const { sentInvitations, inviteForm, pendingActionsFor, cancelDialog, cancelDescription } = useHouseholdInvitations({
  myHouseholdId,
  isDemo,
});

const {
  ownerMember,
  recipientMembers,
  householdsImIn,
  pendingInvitations,
  permissionLabel,
  memberInitial,
  joinedHouseholdName,
} = useHouseholdDirectory({
  householdId: myHouseholdId,
  members: () => membersQuery.data.value?.members,
  receivedShares: () => sharedWithMeQuery.data.value,
  sentInvitations: () => sentInvitations.value,
  t,
});

// ─── Revoke ──────────────────────────────────────────────────────────────
const revokeTarget = ref<ShareMemberRow | null>(null);
const revokeOpen = ref(false);
const openRevoke = (member: ShareMemberRow) => {
  revokeTarget.value = member;
  revokeOpen.value = true;
};
const revokeMutation = useMutation({
  mutationFn: () => {
    if (myHouseholdId.value === null || !revokeTarget.value) {
      // Guard against a logout race where the user store cleared between open + confirm —
      // without this we'd POST `resourceId: "null"` which the DB CHECK rejects with a 500.
      throw new Error('No household context for revoke');
    }
    return revokeShareMember({
      resourceType: RESOURCE_TYPES.household,
      resourceId: String(myHouseholdId.value),
      userId: revokeTarget.value.user.id,
    });
  },
  onSuccess: () => {
    addSuccessNotification(t('pages.household.revoke.success'));
    queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.shareMembers });
    revokeOpen.value = false;
    revokeTarget.value = null;
  },
  onError: (err) => {
    addErrorNotification(extractApiErrorMessage(err) || t('pages.household.revoke.error'));
  },
});
const confirmRevoke = () => {
  if (!revokeTarget.value) return;
  revokeMutation.mutate();
};

// ─── Permission change ────────────────────────────────────────────────────
const changePermissionMutation = useMutation({
  mutationFn: ({ userId, permission }: { userId: number; permission: SharePermission }) => {
    if (myHouseholdId.value === null) {
      throw new Error('No household context for permission change');
    }
    return updateShareMember({
      resourceType: RESOURCE_TYPES.household,
      resourceId: String(myHouseholdId.value),
      userId,
      permission,
    });
  },
  onSuccess: () => {
    addSuccessNotification(t('pages.household.permissionChange.success'));
    queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.shareMembers });
  },
  onError: (err) => {
    addErrorNotification(extractApiErrorMessage(err) || t('pages.household.permissionChange.error'));
  },
});

// ─── Leave (recipient side) ──────────────────────────────────────────────
const leaveTarget = ref<{ resourceId: string; ownerName: string } | null>(null);
const leaveOpen = ref(false);
const openLeave = ({ resourceId, ownerName }: { resourceId: string; ownerName: string }) => {
  leaveTarget.value = { resourceId, ownerName };
  leaveOpen.value = true;
};
const leaveMutation = useMutation({
  mutationFn: () =>
    leaveShare({
      resourceType: RESOURCE_TYPES.household,
      resourceId: leaveTarget.value!.resourceId,
    }),
  onSuccess: () => {
    addSuccessNotification(t('pages.household.leave.success'));
    queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.sharedWithMe });
    queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.allAccounts });
    leaveOpen.value = false;
    leaveTarget.value = null;
  },
  onError: (err) => {
    addErrorNotification(extractApiErrorMessage(err) || t('pages.household.leave.error'));
  },
});
const confirmLeave = () => {
  if (!leaveTarget.value) return;
  leaveMutation.mutate();
};
</script>

<template>
  <div class="grid gap-6">
    <Card class="@container/household max-w-4xl">
      <CardHeader class="border-b">
        <h2 class="mb-2 text-2xl font-semibold">{{ $t('pages.household.title') }}</h2>
        <p class="text-sm opacity-80">{{ $t('pages.household.description') }}</p>
      </CardHeader>

      <CardContent class="mt-6 flex flex-col gap-6">
        <!-- ─── My household ─── -->
        <section>
          <h3 class="mb-2 text-lg font-medium">{{ $t('pages.household.myHousehold.title') }}</h3>
          <p class="text-muted-foreground mb-4 text-sm leading-relaxed">
            {{ $t('pages.household.myHousehold.description') }}
          </p>

          <!-- Invite form -->
          <HouseholdInviteForm v-bind="inviteForm" />

          <!-- Member list -->
          <div v-if="membersQuery.isLoading.value" class="grid gap-2">
            <div v-for="i in 2" :key="i" class="bg-muted h-14 w-full animate-pulse rounded-md" />
          </div>
          <div v-else-if="membersQuery.isError.value" class="text-destructive-text text-sm">
            {{ $t('pages.household.loadMembersError') }}
          </div>
          <template v-else>
            <div v-if="ownerMember" class="border-border bg-card/60 mb-2 flex items-center gap-3 rounded-md border p-3">
              <div
                class="bg-primary/10 text-primary-text flex size-9 shrink-0 items-center justify-center rounded-full"
              >
                {{ memberInitial(ownerMember.user.username) }}
              </div>
              <div class="min-w-0 flex-1">
                <p class="truncate text-sm font-medium">@{{ ownerMember.user.username }}</p>
                <p class="text-muted-foreground text-xs">{{ $t('pages.household.youOwner') }}</p>
              </div>
            </div>

            <div
              v-if="!recipientMembers.length && !pendingInvitations.length"
              class="text-muted-foreground py-4 text-sm"
            >
              {{ $t('pages.household.noMembers') }}
            </div>
            <ul v-else class="grid gap-2">
              <li
                v-for="member in recipientMembers"
                :key="`member-${member.shareId ?? member.user.id}`"
                class="border-border bg-card flex flex-col gap-3 rounded-md border p-3 @sm/household:flex-row @sm/household:items-center"
              >
                <div class="flex min-w-0 flex-1 items-center gap-3">
                  <div
                    class="bg-primary/10 text-primary-text flex size-9 shrink-0 items-center justify-center rounded-full"
                  >
                    {{ memberInitial(member.user.username) }}
                  </div>
                  <div class="min-w-0">
                    <p class="truncate text-sm font-medium">@{{ member.user.username }}</p>
                    <p class="text-muted-foreground text-xs">
                      {{ permissionLabel(member.permission) }}
                    </p>
                  </div>
                </div>
                <div class="flex flex-wrap items-center gap-2">
                  <DemoRestricted feature="household_change_permission">
                    <Button
                      v-if="member.permission !== SHARE_PERMISSIONS.read"
                      size="sm"
                      variant="outline"
                      :disabled="changePermissionMutation.isPending.value || isDemo"
                      @click="
                        changePermissionMutation.mutate({ userId: member.user.id, permission: SHARE_PERMISSIONS.read })
                      "
                    >
                      {{ $t('pages.household.permissionChange.setRead') }}
                    </Button>
                    <Button
                      v-else
                      size="sm"
                      variant="outline"
                      :disabled="changePermissionMutation.isPending.value || isDemo"
                      @click="
                        changePermissionMutation.mutate({ userId: member.user.id, permission: SHARE_PERMISSIONS.write })
                      "
                    >
                      {{ $t('pages.household.permissionChange.setWrite') }}
                    </Button>
                  </DemoRestricted>
                  <DemoRestricted feature="household_revoke_member">
                    <Button
                      size="sm"
                      variant="soft-destructive"
                      :disabled="revokeMutation.isPending.value || isDemo"
                      @click="openRevoke(member)"
                    >
                      <UserMinusIcon class="mr-2 size-4" />
                      {{ $t('pages.household.revoke.action') }}
                    </Button>
                  </DemoRestricted>
                </div>
              </li>
              <HouseholdPendingInvitationRow
                v-for="invitation in pendingInvitations"
                :key="`invite-${invitation.id}`"
                :invitee-email="invitation.inviteeEmail"
                :permission-label="permissionLabel(invitation.permission)"
                :email-configured="invitation.emailConfigured"
                v-bind="pendingActionsFor(invitation)"
              />
            </ul>
          </template>
        </section>

        <Separator />

        <!-- ─── Households I'm in ─── -->
        <section>
          <h3 class="mb-2 text-lg font-medium">{{ $t('pages.household.imIn.title') }}</h3>
          <p class="text-muted-foreground mb-4 text-sm leading-relaxed">
            {{ $t('pages.household.imIn.description') }}
          </p>

          <div v-if="sharedWithMeQuery.isLoading.value" class="grid gap-2">
            <div v-for="i in 2" :key="`sw-${i}`" class="bg-muted h-14 w-full animate-pulse rounded-md" />
          </div>
          <div v-else-if="sharedWithMeQuery.isError.value" class="text-destructive-text py-4 text-sm">
            {{ $t('pages.household.imIn.loadError') }}
          </div>
          <div v-else-if="!householdsImIn.length" class="text-muted-foreground py-4 text-sm">
            {{ $t('pages.household.imIn.empty') }}
          </div>
          <ul v-else class="grid gap-2">
            <li
              v-for="row in householdsImIn"
              :key="row.shareId"
              class="border-border bg-card flex flex-col gap-3 rounded-md border p-3 @sm/household:flex-row @sm/household:items-center"
            >
              <div class="flex min-w-0 flex-1 items-center gap-3">
                <div
                  class="bg-primary/10 text-primary-text flex size-9 shrink-0 items-center justify-center rounded-full"
                >
                  {{ memberInitial(row.owner.username) }}
                </div>
                <div class="min-w-0">
                  <p class="truncate text-sm font-medium">
                    {{ joinedHouseholdName(row) }}
                  </p>
                  <p class="text-muted-foreground text-xs">
                    {{ permissionLabel(row.permission) }}
                  </p>
                </div>
              </div>
              <DemoRestricted feature="household_leave">
                <Button
                  size="sm"
                  variant="soft-destructive"
                  :disabled="leaveMutation.isPending.value || isDemo"
                  @click="openLeave({ resourceId: row.resourceId, ownerName: row.owner.username })"
                >
                  <LogOutIcon class="mr-2 size-4" />
                  {{ $t('pages.household.leave.action') }}
                </Button>
              </DemoRestricted>
            </li>
          </ul>
        </section>
      </CardContent>
    </Card>

    <ResponsiveAlertDialog
      v-model:open="revokeOpen"
      :confirm-label="$t('pages.household.revoke.confirm')"
      confirm-variant="destructive"
      :confirm-disabled="revokeMutation.isPending.value || isDemo"
      @confirm="confirmRevoke"
    >
      <template #title>{{ $t('pages.household.revoke.title') }}</template>
      <template #description>
        {{ $t('pages.household.revoke.description', { handle: revokeTarget?.user.username ?? '' }) }}
      </template>
    </ResponsiveAlertDialog>

    <ResponsiveAlertDialog
      v-model:open="leaveOpen"
      :confirm-label="$t('pages.household.leave.confirm')"
      confirm-variant="destructive"
      :confirm-disabled="leaveMutation.isPending.value || isDemo"
      @confirm="confirmLeave"
    >
      <template #title>{{ $t('pages.household.leave.title') }}</template>
      <template #description>
        {{ $t('pages.household.leave.description', { owner: leaveTarget?.ownerName ?? '' }) }}
      </template>
    </ResponsiveAlertDialog>

    <ResponsiveAlertDialog v-bind="cancelDialog">
      <template #title>{{ $t('pages.household.pending.cancelTitle') }}</template>
      <template #description>{{ cancelDescription() }}</template>
    </ResponsiveAlertDialog>
  </div>
</template>
