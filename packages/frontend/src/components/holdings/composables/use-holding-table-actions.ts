import { useNotificationCenter } from '@/components/notification-center';
import { useDeleteHolding } from '@/composable/data-queries/holdings';
import { getApiErrorMessage } from '@/js/errors';
import { captureException } from '@/lib/sentry';
import type { HoldingModel } from '@bt/shared/types/investments';
import { ref } from 'vue';
import { useI18n } from 'vue-i18n';

/** Own the table's action targets and mutation lifecycle; dialogs and form focus stay in the view. */
export const useHoldingTableActions = ({
  props,
  collapseIfMatches,
}: {
  props: Readonly<{ portfolioId: string }>;
  collapseIfMatches: (securityId: string) => void;
}) => {
  const { t } = useI18n();
  const { addSuccessNotification, addErrorNotification } = useNotificationCenter();

  const isTransactionModalOpen = ref(false);
  const selectedHolding = ref<HoldingModel | null>(null);

  const openTransactionModal = (holding: HoldingModel | null = null) => {
    selectedHolding.value = holding;
    isTransactionModalOpen.value = true;
  };

  // Delete holding flow
  const deleteHoldingMutation = useDeleteHolding();
  const deleteConfirmOpen = ref(false);
  const holdingPendingDelete = ref<HoldingModel | null>(null);

  const openDeleteConfirm = (holding: HoldingModel) => {
    holdingPendingDelete.value = holding;
    deleteConfirmOpen.value = true;
  };

  // The dialog disables confirmation while pending; also reject synchronous duplicate calls.
  let deleteInFlight = false;
  const confirmDeleteHolding = async () => {
    const target = holdingPendingDelete.value;
    if (!target || deleteInFlight || deleteHoldingMutation.isPending.value) return;
    deleteInFlight = true;
    try {
      await deleteHoldingMutation.mutateAsync({
        portfolioId: props.portfolioId,
        securityId: target.securityId,
        force: true,
      });
      addSuccessNotification(t('portfolioDetail.holdingsTable.deleteHolding.success'));
      collapseIfMatches(target.securityId);
    } catch (err) {
      const message = getApiErrorMessage({
        e: err,
        t,
        conflictKey: 'portfolioDetail.holdingsTable.deleteHolding.error',
        fallbackKey: 'portfolioDetail.holdingsTable.deleteHolding.error',
      });
      addErrorNotification(message);
      captureException({
        error: err,
        context: { source: 'confirmDeleteHolding', portfolioId: props.portfolioId, securityId: target.securityId },
      });
    } finally {
      deleteConfirmOpen.value = false;
      holdingPendingDelete.value = null;
      deleteInFlight = false;
    }
  };

  return {
    isTransactionModalOpen,
    selectedHolding,
    openTransactionModal,
    deleteHoldingMutation,
    deleteConfirmOpen,
    holdingPendingDelete,
    openDeleteConfirm,
    confirmDeleteHolding,
  };
};
