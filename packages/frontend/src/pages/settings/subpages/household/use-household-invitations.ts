import {
  type InvitationListItem,
  cancelShareInvitation,
  createShareInvitation,
  listSentShareInvitations,
  resendShareInvitation,
} from '@/api/share';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const/vue-query';
import { useNotificationCenter } from '@/components/notification-center';
import { useCopyInviteLink } from '@/composable/use-copy-invite-link';
import { extractApiErrorMessage } from '@/js/errors';
import { useOnboardingStore } from '@/stores/onboarding';
import {
  RESOURCE_TYPES,
  SHARE_PERMISSIONS,
  type ShareInvitationModel,
  TRANSACTIONS_WRITE_SCOPES,
} from '@bt/shared/types';
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query';
import { computed, ref, watch, type Ref } from 'vue';
import { useI18n } from 'vue-i18n';

import type { PermissionOption, WriteScopeOption } from './household-invite-form.vue';

/** Outgoing invitations only; accepted-member commands and directory stay with their existing owners. */
export function useHouseholdInvitations({
  myHouseholdId,
  isDemo,
}: {
  myHouseholdId: Readonly<Ref<number | null>>;
  isDemo: Readonly<Ref<boolean>>;
}) {
  const { t } = useI18n();
  const { addSuccessNotification, addErrorNotification } = useNotificationCenter();
  const { copyInviteLink } = useCopyInviteLink();
  const queryClient = useQueryClient();
  const onboardingStore = useOnboardingStore();

  const sentInvitationsKey = VUE_QUERY_CACHE_KEYS.shareInvitationsSent;
  const refreshSentInvitations = () => {
    queryClient.invalidateQueries({ queryKey: sentInvitationsKey });
  };

  const sentInvitationsQuery = useQuery({
    queryKey: sentInvitationsKey,
    queryFn: listSentShareInvitations,
    enabled: computed(() => myHouseholdId.value !== null),
  });

  // Household memberships never carry `manage` — DB CHECK constraints enforce this. The
  // owner is implicit (caller) and stays `manage` via the auth resolver, but we don't show
  // it as an assignable option.
  const permissionOptions = computed<PermissionOption[]>(() => [
    { label: t('pages.household.permissions.read'), value: SHARE_PERMISSIONS.read },
    { label: t('pages.household.permissions.write'), value: SHARE_PERMISSIONS.write },
  ]);

  const writeScopeOptions = computed<WriteScopeOption[]>(() => [
    { label: t('pages.household.writeScope.all'), value: TRANSACTIONS_WRITE_SCOPES.all },
    { label: t('pages.household.writeScope.own'), value: TRANSACTIONS_WRITE_SCOPES.own },
  ]);

  const inviteEmail = ref('');
  const invitePermission = ref<PermissionOption>(permissionOptions.value[1]!); // default write
  const inviteWriteScope = ref<WriteScopeOption>(writeScopeOptions.value[0]!);

  const showsWriteScope = computed(() => invitePermission.value.value !== SHARE_PERMISSIONS.read);
  const isInviteEmailValid = computed(() => /.+@.+\..+/.test(inviteEmail.value.trim()));

  const inviteMutation = useMutation({
    mutationFn: () => {
      if (myHouseholdId.value === null) {
        // Guard against a logout race between submit and mutation execute — without this we'd
        // POST `resourceId: null` and surface a 500 from the DB CHECK rather than a clean abort.
        throw new Error('No household context for invite');
      }
      return createShareInvitation({
        inviteeEmail: inviteEmail.value.trim(),
        resourceType: RESOURCE_TYPES.household,
        resourceId: String(myHouseholdId.value),
        permission: invitePermission.value.value,
        policy: showsWriteScope.value ? { transactionsWriteScope: inviteWriteScope.value.value } : null,
      });
    },
    onSuccess: (data) => {
      if (data.emailOutcome === 'failed') {
        addErrorNotification(t('pages.household.invite.emailDeliveryFailed'));
      } else {
        addSuccessNotification(t('pages.household.invite.sent'));
      }
      inviteEmail.value = '';
      refreshSentInvitations();
      onboardingStore.completeTask('invite-household-member');
    },
    onError: (err) => {
      addErrorNotification(extractApiErrorMessage(err) || t('pages.household.invite.error'));
    },
  });

  const submitInvite = () => {
    if (!isInviteEmailValid.value || !myHouseholdId.value) return;
    inviteMutation.mutate();
  };

  const cancelInviteTarget = ref<ShareInvitationModel | null>(null);
  const cancelInviteOpen = ref(false);
  const openCancelInvite = (invitation: ShareInvitationModel) => {
    cancelInviteTarget.value = invitation;
    cancelInviteOpen.value = true;
  };
  const cancelInviteMutation = useMutation({
    mutationFn: (id: string) => cancelShareInvitation(id),
    onSuccess: () => {
      addSuccessNotification(t('pages.household.pending.cancelSuccess'));
      refreshSentInvitations();
      cancelInviteOpen.value = false;
      cancelInviteTarget.value = null;
    },
    onError: (err) => {
      addErrorNotification(extractApiErrorMessage(err) || t('pages.household.pending.cancelError'));
    },
  });
  const confirmCancelInvite = () => {
    if (!cancelInviteTarget.value) return;
    cancelInviteMutation.mutate(cancelInviteTarget.value.id);
  };
  const resendInviteMutation = useMutation({
    mutationFn: (id: string) => resendShareInvitation(id),
    onSuccess: (data) => {
      if (data.emailOutcome === 'failed') {
        addErrorNotification(t('pages.household.pending.resendDeliveryFailed'));
      } else {
        addSuccessNotification(t('pages.household.pending.resendSuccess'));
      }
      refreshSentInvitations();
    },
    onError: (err) => {
      addErrorNotification(extractApiErrorMessage(err) || t('pages.household.pending.resendError'));
    },
  });

  // Keep the permission select default in sync if the i18n labels swap (e.g. on locale change).
  watch(permissionOptions, (next) => {
    invitePermission.value = next.find((o) => o.value === invitePermission.value.value) ?? next[1]!;
  });

  const inviteForm = computed(() => ({
    email: inviteEmail.value,
    permission: invitePermission.value,
    writeScope: inviteWriteScope.value,
    permissionOptions: permissionOptions.value,
    writeScopeOptions: writeScopeOptions.value,
    showsWriteScope: showsWriteScope.value,
    submitDisabled: !isInviteEmailValid.value || inviteMutation.isPending.value || isDemo.value,
    'onUpdate:email': (email: string) => {
      inviteEmail.value = email;
    },
    'onUpdate:permission': (permission: PermissionOption) => {
      invitePermission.value = permission;
    },
    'onUpdate:writeScope': (writeScope: WriteScopeOption) => {
      inviteWriteScope.value = writeScope;
    },
    onSubmit: submitInvite,
  }));

  const pendingActionsFor = (invitation: InvitationListItem) => ({
    isDemo: isDemo.value,
    isResendPending: resendInviteMutation.isPending.value,
    isCancelPending: cancelInviteMutation.isPending.value,
    onCopyLink: () => copyInviteLink({ token: invitation.token, resourceType: invitation.resourceType }),
    onResend: () => resendInviteMutation.mutate(invitation.id),
    onRequestCancel: () => openCancelInvite(invitation),
  });

  const cancelDialog = computed(() => ({
    open: cancelInviteOpen.value,
    confirmLabel: t('pages.household.pending.cancelConfirm'),
    confirmVariant: 'destructive' as const,
    confirmDisabled: cancelInviteMutation.isPending.value || isDemo.value,
    'onUpdate:open': (open: boolean) => {
      cancelInviteOpen.value = open;
    },
    onConfirm: confirmCancelInvite,
  }));

  return {
    sentInvitations: sentInvitationsQuery.data,
    inviteForm,
    pendingActionsFor,
    cancelDialog,
    cancelDescription: () =>
      t('pages.household.pending.cancelDescription', { email: cancelInviteTarget.value?.inviteeEmail ?? '' }),
  };
}
