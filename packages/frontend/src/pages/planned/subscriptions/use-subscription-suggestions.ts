import { linkTransactionsToSubscription, loadSuggestedMatches } from '@/api/subscriptions';
import type { TransactionModel } from '@bt/shared/types';
import { ref, type Ref } from 'vue';
import type { useI18n } from 'vue-i18n';

/** Owns the suggested-transaction dialog, selection and link request lifecycle. */
export function useSubscriptionSuggestions({
  subscriptionId,
  invalidateQueries,
  addSuccessNotification,
  addErrorNotification,
  t,
}: {
  subscriptionId: Readonly<Ref<string>>;
  invalidateQueries: () => void;
  addSuccessNotification: (message: string) => void;
  addErrorNotification: (message: string) => void;
  t: ReturnType<typeof useI18n>['t'];
}) {
  const isSuggestDialogOpen = ref(false);
  const suggestedMatches = ref<TransactionModel[]>([]);
  const selectedSuggestionIds = ref<Set<string>>(new Set());
  const isSuggestLoading = ref(false);

  const handleSuggestMatches = async () => {
    if (isSuggestLoading.value) return;
    isSuggestLoading.value = true;
    try {
      suggestedMatches.value = await loadSuggestedMatches({ id: subscriptionId.value });
      selectedSuggestionIds.value = new Set();
      isSuggestDialogOpen.value = true;
    } catch {
      addErrorNotification(t('planned.subscriptions.suggestError'));
    } finally {
      isSuggestLoading.value = false;
    }
  };

  const toggleSuggestionSelection = ({ transactionId }: { transactionId: string }) => {
    const newSet = new Set(selectedSuggestionIds.value);
    if (newSet.has(transactionId)) {
      newSet.delete(transactionId);
    } else {
      newSet.add(transactionId);
    }
    selectedSuggestionIds.value = newSet;
  };

  const handleLinkSelected = async () => {
    if (selectedSuggestionIds.value.size === 0) return;
    try {
      await linkTransactionsToSubscription({
        id: subscriptionId.value,
        transactionIds: Array.from(selectedSuggestionIds.value),
      });
      invalidateQueries();
      isSuggestDialogOpen.value = false;
      addSuccessNotification(t('planned.subscriptions.linkSuccess'));
    } catch {
      addErrorNotification(t('planned.subscriptions.linkError'));
    }
  };

  return {
    isSuggestDialogOpen,
    suggestedMatches,
    selectedSuggestionIds,
    handleSuggestMatches,
    toggleSuggestionSelection,
    handleLinkSelected,
  };
}
