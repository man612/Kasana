import { useNotificationCenter } from '@/components/notification-center';
import { useDeleteHolding } from '@/composable/data-queries/holdings';
import { getApiErrorMessage } from '@/js/errors';
import { captureException } from '@/lib/sentry';
import type { HoldingModel } from '@bt/shared/types/investments';
import { computed, onScopeDispose, ref, shallowRef, watch } from 'vue';
import { useI18n } from 'vue-i18n';

type TransactionIntent = {
  portfolioId: string;
  securityId: string | undefined;
  holding: HoldingModel | null;
  close: () => void;
  setOpen: (open: boolean) => void;
};

type DeleteIntent = {
  portfolioId: string;
  securityId: string;
  holding: HoldingModel;
  generation: number;
  confirm: () => Promise<void>;
  setOpen: (open: boolean) => void;
};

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

  let generation = 0;
  let disposed = false;
  const isTransactionModalOpen = ref(false);
  // Keep the closed form target for its exit transition; a new open always replaces it.
  const transactionIntent = shallowRef<TransactionIntent | null>(null);
  const selectedHolding = computed(() => transactionIntent.value?.holding ?? null);
  // Fresh dialog instances prevent delayed child events and form state from crossing intents.
  const transactionDialogKey = ref(0);

  const openTransactionModal = (holding: HoldingModel | null = null) => {
    const portfolioId = props.portfolioId;
    if (disposed || (holding && holding.portfolioId !== portfolioId)) return;
    const intent: TransactionIntent = {
      portfolioId,
      securityId: holding ? String(holding.securityId) : undefined,
      holding,
      close: () => intent.setOpen(false),
      setOpen: (open) => {
        if (!open && transactionIntent.value === intent && !disposed && props.portfolioId === portfolioId) {
          isTransactionModalOpen.value = false;
        }
      },
    };
    transactionDialogKey.value++;
    transactionIntent.value = intent;
    isTransactionModalOpen.value = true;
  };

  // Delete holding flow
  const deleteHoldingMutation = useDeleteHolding();
  const deleteConfirmOpen = ref(false);
  const deleteIntent = shallowRef<DeleteIntent | null>(null);
  const holdingPendingDelete = computed(() => deleteIntent.value?.holding ?? null);
  const deleteDialogKey = ref(0);

  const revokeIntents = () => {
    generation++;
    transactionIntent.value = null;
    isTransactionModalOpen.value = false;
    deleteIntent.value = null;
    deleteConfirmOpen.value = false;
    transactionDialogKey.value++;
    deleteDialogKey.value++;
  };
  // Route-param changes can retain this table instance, including A -> B -> A.
  watch(() => props.portfolioId, revokeIntents, { flush: 'sync' });
  onScopeDispose(() => {
    disposed = true;
    revokeIntents();
  });

  // The dialog disables confirmation while pending; also reject synchronous duplicate calls.
  let acceptedDelete: DeleteIntent | null = null;
  watch(
    deleteConfirmOpen,
    (open) => {
      if (!open && deleteIntent.value !== acceptedDelete) deleteIntent.value = null;
    },
    { flush: 'sync' },
  );

  const confirmDeleteHolding = async (target = deleteIntent.value) => {
    if (
      !target ||
      target !== deleteIntent.value ||
      !deleteConfirmOpen.value ||
      disposed ||
      target.portfolioId !== props.portfolioId ||
      acceptedDelete ||
      deleteHoldingMutation.isPending.value
    ) {
      return;
    }
    acceptedDelete = target;
    try {
      await deleteHoldingMutation.mutateAsync({
        portfolioId: target.portfolioId,
        securityId: target.securityId,
        force: true,
      });
      addSuccessNotification(t('portfolioDetail.holdingsTable.deleteHolding.success'));
      if (!disposed && target.generation === generation && target.portfolioId === props.portfolioId) {
        collapseIfMatches(target.securityId);
      }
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
        context: { source: 'confirmDeleteHolding', portfolioId: target.portfolioId, securityId: target.securityId },
      });
    } finally {
      // A completed request still reports its outcome, but cannot dismiss another intent.
      if (deleteIntent.value === target) {
        deleteConfirmOpen.value = false;
        deleteIntent.value = null;
      }
      acceptedDelete = null;
    }
  };

  const openDeleteConfirm = (holding: HoldingModel) => {
    const portfolioId = props.portfolioId;
    if (disposed || holding.portfolioId !== portfolioId) return;
    const intent: DeleteIntent = {
      portfolioId,
      securityId: holding.securityId,
      holding,
      generation,
      confirm: () => confirmDeleteHolding(intent),
      setOpen: (open) => {
        if (!open && deleteIntent.value === intent && !disposed && props.portfolioId === portfolioId) {
          deleteConfirmOpen.value = false;
        }
      },
    };
    deleteDialogKey.value++;
    deleteIntent.value = intent;
    deleteConfirmOpen.value = true;
  };

  return {
    isTransactionModalOpen,
    transactionIntent,
    transactionDialogKey,
    selectedHolding,
    openTransactionModal,
    deleteHoldingMutation,
    deleteConfirmOpen,
    deleteIntent,
    deleteDialogKey,
    holdingPendingDelete,
    openDeleteConfirm,
    confirmDeleteHolding,
  };
};
