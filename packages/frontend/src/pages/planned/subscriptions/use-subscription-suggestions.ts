import { linkTransactionsToSubscription, loadSuggestedMatches } from '@/api/subscriptions';
import type { TransactionModel } from '@bt/shared/types';
import { onScopeDispose, ref, watch, type Ref } from 'vue';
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
  const isLinking = ref(false);
  let session = 0;
  watch(
    subscriptionId,
    () => {
      session += 1;
      isSuggestDialogOpen.value = false;
      suggestedMatches.value = [];
      selectedSuggestionIds.value = new Set();
      isSuggestLoading.value = false;
      isLinking.value = false;
    },
    { flush: 'sync' },
  );
  onScopeDispose(() => {
    session += 1;
  });

  const handleSuggestMatches = async () => {
    if (isSuggestLoading.value || isLinking.value) return;
    const requestSession = session;
    isSuggestLoading.value = true;
    try {
      const matches = await loadSuggestedMatches({ id: subscriptionId.value });
      if (requestSession !== session) return;
      suggestedMatches.value = matches;
      selectedSuggestionIds.value = new Set();
      isSuggestDialogOpen.value = true;
    } catch {
      if (requestSession === session) addErrorNotification(t('planned.subscriptions.suggestError'));
    } finally {
      if (requestSession === session) isSuggestLoading.value = false;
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
    if (isLinking.value || isSuggestLoading.value || selectedSuggestionIds.value.size === 0) return;
    const requestSession = session;
    isLinking.value = true;
    try {
      await linkTransactionsToSubscription({
        id: subscriptionId.value,
        transactionIds: Array.from(selectedSuggestionIds.value),
      });
      invalidateQueries();
      if (requestSession !== session) return;
      isSuggestDialogOpen.value = false;
      addSuccessNotification(t('planned.subscriptions.linkSuccess'));
    } catch {
      if (requestSession === session) addErrorNotification(t('planned.subscriptions.linkError'));
    } finally {
      if (requestSession === session) isLinking.value = false;
    }
  };

  return {
    isSuggestDialogOpen,
    suggestedMatches,
    selectedSuggestionIds,
    isLinking,
    handleSuggestMatches,
    toggleSuggestionSelection,
    handleLinkSelected,
  };
}
