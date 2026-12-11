<script setup lang="ts">
import { loadSubscriptionById } from '@/api/subscriptions';
import { VUE_QUERY_CACHE_KEYS, VUE_QUERY_GLOBAL_PREFIXES } from '@/common/const';
import ResourceNotFound from '@/components/common/resource-not-found.vue';
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import Button from '@/components/lib/ui/button/Button.vue';
import { useNotificationCenter } from '@/components/notification-center';
import TransactionDetailsModal from '@/components/transactions-list/transaction-details-modal.vue';
import { useManageTransactionDialog } from '@/components/transactions-list/use-manage-transaction-dialog';
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
import { usePayeeLookup } from '@/composable/data-queries/payees';
import { useInvalidateSubscriptionQueries } from '@/composable/data-queries/subscriptions';
import { CUSTOM_BREAKPOINTS, useWindowBreakpoints } from '@/composable/window-breakpoints';
import { useFormatCurrency } from '@/composable/formatters';
import { isNotFoundError } from '@/js/errors';
import { captureException } from '@/lib/sentry';
import { ROUTES_NAMES } from '@/routes';
import { useTagsStore } from '@/stores/tags';
import { useQuery, useQueryClient } from '@tanstack/vue-query';
import { useNow } from '@vueuse/core';
import { LinkIcon, SettingsIcon } from '@lucide/vue';
import { computed, defineAsyncComponent, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRoute, useRouter } from 'vue-router';

import EditAutomationDialog from './components/edit-automation-dialog.vue';
import EditBasicsDialog from './components/edit-basics-dialog.vue';
import EditOrganizeDialog from './components/edit-organize-dialog.vue';
import EditScheduleDialog from './components/edit-schedule-dialog.vue';
import LinkedTransactionsSection from './components/linked-transactions-section.vue';
import SubscriptionDetailHeader from './components/subscription-detail-header.vue';
import SubscriptionPeriodTimeline from './components/subscription-period-timeline.vue';
import SubscriptionMarkPaidDialog from './components/subscription-mark-paid-dialog.vue';
import SubscriptionSummaryCards from './components/subscription-summary-cards.vue';
import { useSubscriptionDetailActions } from './use-subscription-detail-actions';
import { useSubscriptionDetailPresentation } from './use-subscription-detail-presentation';
import { useSubscriptionPeriodActions } from './use-subscription-period-actions';
import { useSubscriptionPeriodPresentation } from './use-subscription-period-presentation';
import { useSubscriptionSuggestions } from './use-subscription-suggestions';

const ManageTransactionDialogContent = defineAsyncComponent(
  () => import('@/components/dialogs/manage-transaction/dialog-content.vue'),
);

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const queryClient = useQueryClient();
const { addSuccessNotification, addErrorNotification } = useNotificationCenter();
const { formatAmountByCurrencyCode } = useFormatCurrency();

const subscriptionId = computed(() => route.params.id as string);

// Single clock for the page, so every "in N days" readout ticks past midnight together.
const now = useNow({ interval: 60_000 });

const tagsStore = useTagsStore();
tagsStore
  .loadTags()
  .catch((error) => captureException({ error, context: { scope: 'subscription-details:load-tags' } }));

const {
  data: subscription,
  isLoading,
  isError,
  error,
} = useQuery({
  queryFn: () => loadSubscriptionById({ id: subscriptionId.value }),
  queryKey: [...VUE_QUERY_CACHE_KEYS.subscriptionDetails, subscriptionId],
  staleTime: Infinity,
  retry: false,
});

const isNotFound = computed(() => isError.value && isNotFoundError(error.value));

watch(
  isError,
  (errored) => {
    if (!errored || isNotFound.value) return;
    addErrorNotification(t('errors.api.unexpectedError'));
    router.replace({ name: ROUTES_NAMES.plannedSubscriptions });
  },
  { immediate: true },
);

const isActionsOpen = ref(false);
const isBasicsEditorOpen = ref(false);
const isScheduleEditorOpen = ref(false);
const isAutomationEditorOpen = ref(false);
const isOrganizeEditorOpen = ref(false);

const editorOpenBySection = {
  basics: isBasicsEditorOpen,
  schedule: isScheduleEditorOpen,
  automation: isAutomationEditorOpen,
  organize: isOrganizeEditorOpen,
};
type SummaryEditor = keyof typeof editorOpenBySection;
const summaryEditorOpeners = new Map<SummaryEditor, HTMLButtonElement>();

const openSummaryEditor = (section: SummaryEditor, trigger: HTMLButtonElement) => {
  summaryEditorOpeners.set(section, trigger);
  editorOpenBySection[section].value = true;
};

// These controlled dialogs are opened outside their primitive trigger. Restore
// focus at the primitive's close lifecycle, not while its focus trap is active.
const restoreSummaryEditorFocus = (section: SummaryEditor, event: Event) => {
  if (editorOpenBySection[section].value) return;
  const trigger = summaryEditorOpeners.get(section);
  summaryEditorOpeners.delete(section);
  if (
    !trigger?.isConnected ||
    trigger.disabled ||
    !trigger.getClientRects().length ||
    trigger.closest('[inert]') ||
    Object.values(editorOpenBySection).some((open) => open.value)
  ) {
    return;
  }
  event.preventDefault();
  trigger.focus({ preventScroll: true });
};

const invalidateSubscriptionQueries = useInvalidateSubscriptionQueries();

// Period actions create/delete/link transactions, so transaction views refresh too.
const invalidateQueries = () => {
  invalidateSubscriptionQueries();
  queryClient.invalidateQueries({ queryKey: [VUE_QUERY_GLOBAL_PREFIXES.transactionChange] });
};

const {
  isSuggestDialogOpen,
  suggestedMatches,
  selectedSuggestionIds,
  isLinking,
  handleSuggestMatches,
  toggleSuggestionSelection,
  handleLinkSelected,
} = useSubscriptionSuggestions({
  subscriptionId,
  invalidateQueries,
  addSuccessNotification,
  addErrorNotification,
  t,
});

const { byId: payeesById } = usePayeeLookup();
const {
  currencyFlagFailed,
  hasMatchingRules,
  KIND_LABEL_KEYS,
  formattedAmount,
  remindersSummary,
  automationMode,
  AUTOMATION_MODE_LABEL_KEYS,
  resolvedTags,
  visibleTags,
  hiddenTagsCount,
  resolvedPayee,
} = useSubscriptionDetailPresentation({
  subscription,
  getTagById: tagsStore.getTagById,
  payeesById,
  t,
  formatAmountByCurrencyCode,
});

const {
  isScheduled,
  periods,
  isInstallment,
  isCompleted,
  installmentProgress,
  upcomingPeriod,
  getDaysUntilDue,
  effectivePeriodStatus,
  currentPeriodStatus,
  periodGroups,
  getStatusBadge,
  isStatusActionable,
  isStatusRevertable,
} = useSubscriptionPeriodPresentation({
  subscription,
  now,
  t,
  formatAmountByCurrencyCode,
});

const periodRules = { getDaysUntilDue, effectivePeriodStatus, getStatusBadge, isStatusActionable, isStatusRevertable };

// Mark paid dialog
const markPaidRef = ref<InstanceType<typeof SubscriptionMarkPaidDialog>>();
const isMarkingPaid = computed(() => markPaidRef.value?.isPending ?? false);

function payPeriod({ periodId }: { periodId: string }) {
  if (!subscription.value) return;
  markPaidRef.value?.triggerPay({ subscription: subscription.value, periodId });
}

const {
  skipMutation,
  unlinkPeriodMutation,
  revertMutation,
  revertTarget,
  revertDescriptionKey,
  isPeriodActionPending,
} = useSubscriptionPeriodActions({
  isMarkingPaid,
  invalidateQueries,
  addSuccessNotification,
  addErrorNotification,
  t,
});

// Open the transaction linked to a period in the canonical manage-transaction dialog.
const isMobileView = useWindowBreakpoints(CUSTOM_BREAKPOINTS.uiMobile);
const { isDialogVisible, editSession, dialogProps, isCompactDialog, handleRecordClick, closeDialog } =
  useManageTransactionDialog();
const {
  isDeleteDialogOpen,
  isDeleting,
  isToggling,
  isOpeningTransaction,
  handleToggleActive,
  handleDelete,
  openTransaction,
} = useSubscriptionDetailActions({
  subscriptionId,
  subscription,
  invalidateQueries,
  invalidateAfterDelete: () => {
    queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.subscriptionsList });
    queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.subscriptionsSummary });
  },
  navigateAfterDelete: () => {
    router.push({ name: ROUTES_NAMES.plannedSubscriptions });
  },
  openLinkedTransaction: (tx) => handleRecordClick([tx, undefined]),
  addSuccessNotification,
  addErrorNotification,
  t,
});

watch(
  subscriptionId,
  () => {
    isActionsOpen.value = false;
    summaryEditorOpeners.clear();
    isBasicsEditorOpen.value = false;
    isScheduleEditorOpen.value = false;
    isAutomationEditorOpen.value = false;
    isOrganizeEditorOpen.value = false;
    revertTarget.value = null;
    closeDialog();
  },
  { flush: 'sync' },
);
</script>

<template>
  <ResourceNotFound
    v-if="isNotFound"
    :title="t('planned.subscriptions.notFound')"
    :description="t('planned.subscriptions.notFoundDescription')"
    :link-label="t('planned.subscriptions.backToList')"
    :link-to="{ name: ROUTES_NAMES.plannedSubscriptions }"
  />

  <!-- Loading -->
  <div v-else-if="isLoading" class="mr-auto w-full max-w-5xl animate-pulse">
    <div class="bg-muted mb-4 h-8 w-1/3 rounded" />
    <div class="bg-muted mb-2 h-5 w-2/3 rounded" />
    <div class="bg-muted mb-6 h-5 w-1/2 rounded" />
    <div class="bg-muted h-40 rounded-lg" />
  </div>

  <div v-else-if="subscription" class="mr-auto w-full max-w-5xl">
    <SubscriptionDetailHeader
      v-model:actions-open="isActionsOpen"
      :subscription="subscription"
      :is-completed="isCompleted"
      :is-toggling="isToggling"
      @toggle-active="handleToggleActive"
      @delete="isDeleteDialogOpen = true"
    />

    <SubscriptionSummaryCards
      :subscription="subscription"
      :kind-label-key="KIND_LABEL_KEYS[subscription.type]"
      :formatted-amount="formattedAmount"
      :currency-flag-failed="currencyFlagFailed"
      :reminders-summary="remindersSummary"
      :automation-mode="automationMode"
      :automation-mode-label-key="AUTOMATION_MODE_LABEL_KEYS[automationMode]"
      :resolved-payee="resolvedPayee"
      :has-resolved-tags="resolvedTags.length > 0"
      :visible-tags="visibleTags"
      :hidden-tags-count="hiddenTagsCount"
      @edit="openSummaryEditor"
      @currency-flag-error="currencyFlagFailed = true"
    />

    <SubscriptionPeriodTimeline
      :view="{
        installmentProgress,
        isInstallment,
        isCompleted,
        isScheduled,
        upcomingPeriod,
        currentPeriodStatus,
        hasPeriods: periods.length > 0,
        periodGroups,
      }"
      :rules="periodRules"
      :is-period-action-pending="isPeriodActionPending"
      :is-opening-transaction="isOpeningTransaction"
      @pay="(periodId) => payPeriod({ periodId })"
      @skip="(periodId) => skipMutation({ id: subscription.id, periodId })"
      @unlink="(periodId) => unlinkPeriodMutation({ id: subscription.id, periodId })"
      @revert="(period) => (revertTarget = period)"
      @open-transaction="(transactionId) => openTransaction({ transactionId })"
    />

    <LinkedTransactionsSection
      :subscription="subscription"
      @suggest-matches="handleSuggestMatches"
      @open-automation="isAutomationEditorOpen = true"
    />

    <!-- Focused editors: each one owns and sends only its own field slice. -->
    <EditBasicsDialog
      v-model:open="isBasicsEditorOpen"
      :subscription="subscription"
      @close-auto-focus="restoreSummaryEditorFocus('basics', $event)"
    />
    <EditScheduleDialog
      v-model:open="isScheduleEditorOpen"
      :subscription="subscription"
      @close-auto-focus="restoreSummaryEditorFocus('schedule', $event)"
    />
    <EditAutomationDialog
      v-model:open="isAutomationEditorOpen"
      :subscription="subscription"
      @close-auto-focus="restoreSummaryEditorFocus('automation', $event)"
    />
    <EditOrganizeDialog
      v-model:open="isOrganizeEditorOpen"
      :subscription="subscription"
      @close-auto-focus="restoreSummaryEditorFocus('organize', $event)"
    />

    <!-- Delete Confirmation -->
    <ResponsiveAlertDialog
      v-model:open="isDeleteDialogOpen"
      :confirm-disabled="isDeleting"
      confirm-variant="destructive"
      :confirm-label="$t('planned.subscriptions.deleteConfirm')"
      @confirm="handleDelete"
      @cancel="isDeleteDialogOpen = false"
    >
      <template #title>{{ $t('planned.subscriptions.deleteConfirmTitle') }}</template>
      <template #description>{{ $t('planned.subscriptions.deleteConfirmDescription') }}</template>
    </ResponsiveAlertDialog>

    <!-- Suggest Matches Dialog -->
    <ResponsiveDialog v-model:open="isSuggestDialogOpen" dialog-content-class="max-w-2xl max-h-[80vh]">
      <template #title>{{ $t('planned.subscriptions.suggestMatchesTitle') }}</template>
      <template #description>{{ $t('planned.subscriptions.suggestMatchesDescription') }}</template>

      <div v-if="suggestedMatches.length" class="max-h-[50vh] overflow-y-auto">
        <div class="divide-border divide-y">
          <TransactionRecord
            v-for="(tx, i) in suggestedMatches"
            :key="tx.id"
            :tx="tx"
            :as-button="false"
            show-checkbox
            :is-selected="selectedSuggestionIds.has(tx.id)"
            :index="i"
            @selection-change="({ id }) => toggleSuggestionSelection({ transactionId: id })"
            @record-click="() => toggleSuggestionSelection({ transactionId: tx.id })"
          />
        </div>
      </div>

      <div v-else class="py-8 text-center">
        <p class="text-muted-foreground text-sm">{{ $t('planned.subscriptions.noSuggestedMatches') }}</p>
        <Button
          type="button"
          variant="outline"
          size="sm"
          class="mt-3"
          @click="
            isSuggestDialogOpen = false;
            isAutomationEditorOpen = true;
          "
        >
          <SettingsIcon class="size-4" />
          {{
            hasMatchingRules
              ? $t('planned.subscriptions.updateMatchingRules')
              : $t('planned.subscriptions.addMatchingRules')
          }}
        </Button>
      </div>

      <template #footer>
        <div class="flex justify-end gap-2">
          <Button variant="outline" @click="isSuggestDialogOpen = false">
            {{ $t('planned.subscriptions.cancel') }}
          </Button>
          <Button :disabled="isLinking || selectedSuggestionIds.size === 0" @click="handleLinkSelected">
            <LinkIcon class="size-4" />
            {{ $t('planned.subscriptions.linkSelected', { count: selectedSuggestionIds.size }) }}
          </Button>
        </div>
      </template>
    </ResponsiveDialog>

    <!-- Revert period confirmation -->
    <ResponsiveAlertDialog
      :open="!!revertTarget"
      :confirm-label="$t('planned.subscriptions.periods.dialogs.revertConfirm')"
      confirm-variant="default"
      @update:open="
        (val: boolean) => {
          if (!val) revertTarget = null;
        }
      "
      @confirm="revertTarget && revertMutation({ id: subscription.id, periodId: revertTarget.id })"
      @cancel="revertTarget = null"
    >
      <template #title>{{ $t('planned.subscriptions.periods.dialogs.revertTitle') }}</template>
      <template #description>
        {{ $t(revertDescriptionKey, { date: revertTarget?.dueDate }) }}
      </template>
    </ResponsiveAlertDialog>

    <!-- Mark-paid flow (decides instant vs. amount dialog internally) -->
    <SubscriptionMarkPaidDialog ref="markPaidRef" @paid="invalidateQueries" />

    <!-- Linked-transaction detail dialog -->
    <TransactionDetailsModal
      v-slot="{ requestClose, transaction, oppositeTransaction, committed, finish }"
      v-model:open="isDialogVisible"
      v-bind="dialogProps"
      :session="editSession"
      :mobile="isMobileView"
      :is-compact="isCompactDialog"
    >
      <ManageTransactionDialogContent
        ref="editSession"
        :transaction="transaction"
        :opposite-transaction="oppositeTransaction"
        @committed="committed"
        @deleted="closeDialog"
        @close-modal="finish"
        @request-close="requestClose"
      />
    </TransactionDetailsModal>
  </div>
</template>
