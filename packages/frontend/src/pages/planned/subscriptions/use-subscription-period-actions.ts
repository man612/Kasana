import { revertSubscriptionPeriod, skipSubscriptionPeriod, unlinkSubscriptionPeriodTransaction } from '@/api/subscriptions';
import { ApiErrorResponseError } from '@/js/errors';
import type { SubscriptionPeriodModel } from '@bt/shared/types';
import { useMutation } from '@tanstack/vue-query';
import { computed, ref, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

export function useSubscriptionPeriodActions({
  isMarkingPaid,
  invalidateQueries,
  addSuccessNotification,
  addErrorNotification,
  t,
}: {
  isMarkingPaid: Readonly<Ref<boolean>>;
  invalidateQueries: () => void;
  addSuccessNotification: (message: string) => void;
  addErrorNotification: (message: string) => void;
  t: ReturnType<typeof useI18n>['t'];
}) {
  // Skip period
  const { mutate: skipMutation, isPending: isSkipping } = useMutation({
    mutationFn: skipSubscriptionPeriod,
    onSuccess: () => {
      invalidateQueries();
      addSuccessNotification(t('planned.subscriptions.periods.notifications.periodSkipped'));
    },
    onError(err) {
      const message =
        err instanceof ApiErrorResponseError
          ? err.data.message
          : t('planned.subscriptions.periods.notifications.skipFailed');
      addErrorNotification(message ?? t('planned.subscriptions.periods.notifications.skipFailed'));
    },
  });

  // Unlink period transaction
  const { mutate: unlinkPeriodMutation, isPending: isUnlinkingPeriod } = useMutation({
    mutationFn: unlinkSubscriptionPeriodTransaction,
    onSuccess: () => {
      invalidateQueries();
      addSuccessNotification(t('planned.subscriptions.periods.notifications.transactionUnlinked'));
    },
    onError(err) {
      const message =
        err instanceof ApiErrorResponseError
          ? err.data.message
          : t('planned.subscriptions.periods.notifications.unlinkFailed');
      addErrorNotification(message ?? t('planned.subscriptions.periods.notifications.unlinkFailed'));
    },
  });

  // Revert period
  const revertTarget = ref<SubscriptionPeriodModel | null>(null);
  const { mutate: revertMutation, isPending: isReverting } = useMutation({
    mutationFn: revertSubscriptionPeriod,
    onSuccess: () => {
      invalidateQueries();
      revertTarget.value = null;
      addSuccessNotification(t('planned.subscriptions.periods.notifications.periodReverted'));
    },
    onError(err) {
      const message =
        err instanceof ApiErrorResponseError
          ? err.data.message
          : t('planned.subscriptions.periods.notifications.revertFailed');
      addErrorNotification(message ?? t('planned.subscriptions.periods.notifications.revertFailed'));
    },
  });

  /**
   * Reverting behaves differently depending on the period's transaction link:
   * - App-generated transaction → deleted (balance restored)
   * - User-linked transaction → only detached
   * - No transaction → period simply returns to unpaid
   */
  const revertDescriptionKey = computed(() => {
    const period = revertTarget.value;
    if (period?.transactionId && period.transactionAutoCreated) {
      return 'planned.subscriptions.periods.dialogs.revertDescriptionDeletesTransaction';
    }
    if (period?.transactionId) {
      return 'planned.subscriptions.periods.dialogs.revertDescriptionUnlinksTransaction';
    }
    return 'planned.subscriptions.periods.dialogs.revertDescription';
  });

  const isPeriodActionPending = computed(
    () => isMarkingPaid.value || isSkipping.value || isUnlinkingPeriod.value || isReverting.value,
  );

  return {
    skipMutation,
    unlinkPeriodMutation,
    revertMutation,
    revertTarget,
    revertDescriptionKey,
    isPeriodActionPending,
  };
}
