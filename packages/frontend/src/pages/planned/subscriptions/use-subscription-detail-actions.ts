import { deleteSubscription, toggleSubscriptionActive, type SubscriptionDetail } from '@/api/subscriptions';
import { loadTransactionById } from '@/api/transactions';
import type { TransactionModel } from '@bt/shared/types';
import { onScopeDispose, ref, watch, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

export function useSubscriptionDetailActions({
  subscriptionId,
  subscription,
  invalidateQueries,
  invalidateAfterDelete,
  navigateAfterDelete,
  openLinkedTransaction,
  addSuccessNotification,
  addErrorNotification,
  t,
}: {
  subscriptionId: Readonly<Ref<string>>;
  subscription: Readonly<Ref<SubscriptionDetail | undefined>>;
  invalidateQueries: () => void;
  invalidateAfterDelete: () => void;
  navigateAfterDelete: () => void;
  openLinkedTransaction: (transaction: TransactionModel) => void;
  addSuccessNotification: (message: string) => void;
  addErrorNotification: (message: string) => void;
  t: ReturnType<typeof useI18n>['t'];
}) {
  const isDeleteDialogOpen = ref(false);
  const isDeleting = ref(false);
  const isToggling = ref(false);
  const isOpeningTransaction = ref(false);
  let session = 0;
  watch(
    subscriptionId,
    () => {
      session += 1;
      isDeleteDialogOpen.value = false;
      isDeleting.value = false;
      isToggling.value = false;
      isOpeningTransaction.value = false;
    },
    { flush: 'sync' },
  );
  onScopeDispose(() => {
    session += 1;
  });

  const handleToggleActive = async () => {
    const sub = subscription.value;
    if (!sub || sub.id !== subscriptionId.value || isToggling.value) return;
    const requestSession = session;
    isToggling.value = true;
    try {
      await toggleSubscriptionActive({ id: sub.id, isActive: !sub.isActive });
      invalidateQueries();
    } catch {
      if (requestSession === session) addErrorNotification(t('planned.subscriptions.toggleError'));
    } finally {
      if (requestSession === session) isToggling.value = false;
    }
  };

  const handleDelete = async () => {
    if (subscription.value?.id !== subscriptionId.value || isDeleting.value) return;
    const id = subscriptionId.value;
    const requestSession = session;
    isDeleting.value = true;
    try {
      await deleteSubscription({ id });
      invalidateAfterDelete();
      addSuccessNotification(t('planned.subscriptions.deleteSuccess'));
      if (requestSession === session) navigateAfterDelete();
    } catch {
      if (requestSession === session) addErrorNotification(t('planned.subscriptions.deleteError'));
    } finally {
      if (requestSession === session) {
        isDeleting.value = false;
        isDeleteDialogOpen.value = false;
      }
    }
  };

  const openTransaction = async ({ transactionId }: { transactionId: string }) => {
    if (subscription.value?.id !== subscriptionId.value || isOpeningTransaction.value) return;
    const requestSession = session;
    isOpeningTransaction.value = true;
    try {
      const tx = await loadTransactionById({ id: transactionId });
      if (requestSession !== session) return;
      if (tx) openLinkedTransaction(tx);
      else addErrorNotification(t('planned.subscriptions.periods.notifications.transactionLoadFailed'));
    } catch {
      if (requestSession === session) {
        addErrorNotification(t('planned.subscriptions.periods.notifications.transactionLoadFailed'));
      }
    } finally {
      if (requestSession === session) isOpeningTransaction.value = false;
    }
  };

  return {
    isDeleteDialogOpen,
    isDeleting,
    isToggling,
    isOpeningTransaction,
    handleToggleActive,
    handleDelete,
    openTransaction,
  };
}
