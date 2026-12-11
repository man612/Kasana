<script setup lang="ts">
import { loadTransactionById } from '@/api/transactions';
import { compressImages } from '@/common/utils/compress-image';
import PlanRestricted from '@/components/billing/plan-restricted.vue';
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import type { TransactionPrefill } from '@/components/dialogs/manage-transaction/types';
import PickTransactionDialog from '@/components/dialogs/pick-transaction-dialog.vue';
import { Button } from '@/components/lib/ui/button';
import { NotificationType, useNotificationCenter } from '@/components/notification-center';
import TransactionDetailsModal from '@/components/transactions-list/transaction-details-modal.vue';
import { useExchangeRates } from '@/composable/data-queries/currencies';
import { useAccountDropdownPrefs } from '@/composable/use-account-dropdown-prefs';
import { useAiAllowance } from '@/composable/use-ai-allowance';
import { useIsAiUsageExitPage } from '@/composable/use-close-dialog-when';
import { CUSTOM_BREAKPOINTS, useWindowBreakpoints } from '@/composable/window-breakpoints';
import { formatUIAmount } from '@/js/helpers';
import { trackAnalyticsEvent } from '@/lib/posthog';
import { captureException } from '@/lib/sentry';
import { useAccountsStore } from '@/stores/accounts';
import { useCurrenciesStore } from '@/stores/currencies';
import { useUserStore } from '@/stores/user';
import {
  AI_FEATURE,
  type ExtractedInvoice,
  FEATURES,
  type InvoiceMatchResult,
  type RecordId,
  TRANSACTION_TYPES,
  type TransactionModel,
} from '@bt/shared/types';
import { LoaderCircleIcon, PlusIcon, SearchIcon } from '@lucide/vue';
import { storeToRefs } from 'pinia';
import { computed, defineAsyncComponent, onScopeDispose, ref, shallowRef, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import InvoiceCandidateList from './invoice-candidate-list.vue';
import InvoiceDetailsForm from './invoice-details-form.vue';
import InvoiceIntake from './invoice-intake.vue';
import InvoiceLinkConfirmation from './invoice-link-confirmation.vue';
import InvoiceResultSummary from './invoice-result-summary.vue';
import { type InvoiceWork, bindInvoiceCreation, createInvoiceReadback, createInvoiceSession } from './invoice-session';
import { buildInvoiceTransactionPrefill } from './invoice-transaction-prefill';
import { MATCH_ERROR_TOAST_ID, useInvoiceRequests } from './use-invoice-requests';

const LINKED_TOAST_ID = 'attach-invoice-linked';

const ManageTransactionDialogContent = defineAsyncComponent(
  () => import('@/components/dialogs/manage-transaction/dialog-content.vue'),
);
const editSession = ref<InstanceType<typeof ManageTransactionDialogContent> | null>(null);

const open = defineModel<boolean>('open', { default: false });

const { t } = useI18n();
const { addNotification, addErrorNotification, addWarningNotification, removeNotification } = useNotificationCenter();
const isMobile = useWindowBreakpoints(CUSTOM_BREAKPOINTS.uiMobile);
const isExitPage = useIsAiUsageExitPage();
const { isReached } = useAiAllowance();
const isReceiptParsingPaused = computed(() => isReached({ feature: AI_FEATURE.receiptParsing }));
const userStore = useUserStore();
const { txTargetableSourceAccountsActiveFirst } = storeToRefs(useAccountsStore());
const { systemCurrencies } = storeToRefs(useCurrenciesStore());
const { resolveDefaultAccount } = useAccountDropdownPrefs();
const { convert } = useExchangeRates();

const triesLeft = computed(() => userStore.featureTriesLeft({ feature: FEATURES.invoice_matching }));
// Matching uploads the file first, so the attachments gate blocks the flow before the free tries do.
const isAttachmentsGated = computed(() => userStore.isFeatureGated(FEATURES.attachments));
const isTrialSpent = computed(() => triesLeft.value === 0);
// The last free try hits zero while its own result is still open, so only the upload step is walled.
const isPaywalled = computed(() => isAttachmentsGated.value || (isTrialSpent.value && !result.value));

const file = ref<File | null>(null);
const busy = ref<InvoiceWork | null>(null);
let receiptActive = open.value;
const session = createInvoiceSession({
  isOpen: () => receiptActive && open.value,
  onBusyChange: (work) => (busy.value = work),
});
const readback = createInvoiceReadback();
const isLinking = computed(() => busy.value === 'link');
const isRematching = computed(() => busy.value === 'rematch');
onScopeDispose(() => {
  session.dispose();
  readback.dispose();
});
const transactionType = ref(TRANSACTION_TYPES.expense);
const result = ref<InvoiceMatchResult | null>(null);
const selectedId = ref<RecordId | null>(null);
const pendingTransaction = ref<TransactionModel | null>(null);
const isPickerOpen = ref(false);
const isEditing = ref(false);
const reviewedTransaction = ref<TransactionModel | null>(null);
type CreatedEvent = { transaction: TransactionModel | undefined; attachmentsFailed: boolean };
type CreateIntent = {
  key: number;
  prefill: TransactionPrefill;
  attachments: File[];
  created: (event: CreatedEvent) => void;
  close: () => void;
};
const createIntent = shallowRef<CreateIntent | null>(null);
let createKey = 0;

const { matchMutation, rematchMutation, linkMutation } = useInvoiceRequests();

const showResult = ({ matched }: { matched: InvoiceMatchResult }) => {
  result.value = matched;
  selectedId.value = matched.candidates[0]?.transaction.id ?? null;
  isEditing.value = false;
};

const searchAgain = ({ invoice }: { invoice: ExtractedInvoice }) => {
  if (!result.value || !isEditing.value) return;
  return session.rematch({
    request: (current) => rematchMutation.mutateAsync({ invoice, current }),
    success: (matched) => showResult({ matched }),
  });
};

const reset = () => {
  file.value = null;
  transactionType.value = TRANSACTION_TYPES.expense;
  result.value = null;
  selectedId.value = null;
  pendingTransaction.value = null;
  isPickerOpen.value = false;
  createIntent.value = null;
  isEditing.value = false;
};

// A controlled model can update its prop on the next render. Revoke the
// current work synchronously when the child requests dismissal.
const setReceiptOpen = (isOpen: boolean) => {
  if (!isOpen) {
    receiptActive = false;
    session.invalidate();
    reset();
  }
  open.value = isOpen;
};

watch(
  open,
  (isOpen) => {
    receiptActive = isOpen;
    session.invalidate();
    if (isOpen) {
      readback.invalidate();
      trackAnalyticsEvent({
        event: 'ai_feature_used',
        properties: { feature: 'invoice_matching' },
      });
    } else reset();
  },
  { flush: 'sync' },
);

// Serialize successful trial refreshes so an older response cannot overwrite a newer counter.
let trialRefresh = Promise.resolve();
const analyze = ({ selected }: { selected: File | null }) => {
  if (!selected || result.value) return;
  const direction = transactionType.value;
  let onTrial = false;
  let trialUserId: NonNullable<typeof userStore.user>['id'] | undefined;
  return session.analyze({
    start: () => {
      removeNotification(MATCH_ERROR_TOAST_ID);
      file.value = null;
    },
    prepare: async () => {
      // A failed compression still sends the original.
      const [prepared = selected] = await compressImages({ files: [selected] }).catch((error) => {
        captureException({ error, context: { scope: 'attach-invoice:compress' } });
        return [selected];
      });
      return prepared;
    },
    prepared: (prepared) => (file.value = prepared),
    match: (prepared, current) => {
      onTrial = triesLeft.value !== null;
      trialUserId = userStore.user?.id;
      return matchMutation.mutateAsync({ file: prepared, transactionType: direction, current });
    },
    success: (matched) => showResult({ matched }),
    failure: () => (file.value = null),
    accepted: async () => {
      if (!onTrial) return;
      trialRefresh = trialRefresh
        .then(() => {
          if (userStore.user?.id === trialUserId) return userStore.loadUser();
        })
        .catch((error) => {
          captureException({ error, context: { scope: 'attach-invoice:tries-refresh' } });
        });
      await trialRefresh;
    },
  });
};

const progressText = computed(() => {
  if (busy.value === 'analyze') return t('dialogs.attachInvoice.analyzing');
  if (isLinking.value) return t('dialogs.attachInvoice.attaching');
  return '';
});

const isIncomeInvoice = computed(() => result.value?.invoice.transactionType === TRANSACTION_TYPES.income);

const candidatesCount = computed(() => result.value?.candidates.length ?? 0);

// The empty state explains a zero-match result itself, and the uk plural rules have no zero form.
const dialogDescription = computed(() => {
  if (!result.value) return t('dialogs.attachInvoice.description');
  if (!candidatesCount.value) return '';
  return t('dialogs.attachInvoice.resultsDescription', { count: candidatesCount.value }, candidatesCount.value);
});

const selectedCandidate = computed(() =>
  result.value?.candidates.find((candidate) => candidate.transaction.id === selectedId.value),
);

const invoiceTotal = computed(() =>
  result.value
    ? formatUIAmount(result.value.invoice.totalAmount, {
        currency: result.value.invoice.currencyCode,
      })
    : '',
);

// Refetched so the dialog shows the fields the invoice just filled in.
const reviewTransaction = ({ transaction }: { transaction: TransactionModel }) => {
  if (createIntent.value) return;
  return readback.load({
    request: () => loadTransactionById({ id: transaction.id }),
    success: (loaded) => (reviewedTransaction.value = loaded),
    failure: (error) => {
      captureException({ error, context: { scope: 'attach-invoice:open-transaction' } });
      addErrorNotification(t('dialogs.attachInvoice.errors.openTransaction'));
    },
  });
};

const startCreate = () => {
  if (
    !receiptActive ||
    !open.value ||
    !result.value ||
    !file.value ||
    busy.value ||
    createIntent.value ||
    reviewedTransaction.value
  )
    return;
  readback.invalidate();
  const current = session.capture();
  const accounts = txTargetableSourceAccountsActiveFirst.value;
  const intent: CreateIntent = {
    key: ++createKey,
    prefill: buildInvoiceTransactionPrefill({
      invoice: result.value.invoice,
      accounts,
      defaultAccount: resolveDefaultAccount({ accounts }),
      convert,
      currencies: systemCurrencies.value,
    }),
    attachments: [file.value],
    ...bindInvoiceCreation<CreatedEvent>({
      current,
      isActive: () => createIntent.value === intent,
      completed: (event, closeReceipt) => onTransactionCreated({ ...event, closeReceipt }),
      close: closeTransactionModal,
    }),
  };
  createIntent.value = intent;
};

const notifyLinked = ({
  transaction,
  text,
  closeReceipt,
}: {
  transaction: TransactionModel;
  text: string;
  closeReceipt: boolean;
}) => {
  if (closeReceipt) setReceiptOpen(false);
  addNotification({
    id: LINKED_TOAST_ID,
    text,
    type: NotificationType.success,
    persistent: true,
    action: {
      label: t('dialogs.attachInvoice.openTransaction'),
      onClick: () => reviewTransaction({ transaction }),
    },
  });
};

const link = ({ transaction }: { transaction: TransactionModel }) => {
  if (!file.value || !result.value) return;
  return session.link({
    intent: { file: file.value, invoice: { ...result.value.invoice }, transaction: { ...transaction } },
    commit: (intent) => linkMutation.mutateAsync(intent),
    success: (current, intent) => {
      trackAnalyticsEvent({ event: 'invoice_attached', properties: { method: 'link' } });
      notifyLinked({
        transaction: intent.transaction,
        text: t('dialogs.attachInvoice.linked'),
        closeReceipt: current(),
      });
    },
  });
};

const onTransactionCreated = ({
  transaction,
  attachmentsFailed,
  closeReceipt,
}: CreatedEvent & { closeReceipt: boolean }) => {
  // A transfer answers with no row and a failed upload leaves the row bare; either way the dialog
  // stays open for the user to pick the transaction and attach it.
  if (!transaction || attachmentsFailed) {
    return addWarningNotification(t('dialogs.attachInvoice.errors.createdNotAttached'));
  }
  trackAnalyticsEvent({ event: 'invoice_attached', properties: { method: 'create' } });
  notifyLinked({ transaction, text: t('dialogs.attachInvoice.created'), closeReceipt });
};

const confirmLink = () => {
  const transaction = pendingTransaction.value;
  pendingTransaction.value = null;
  if (transaction) link({ transaction });
};

const closeTransactionModal = () => {
  readback.invalidate();
  reviewedTransaction.value = null;
  createIntent.value = null;
};
</script>

<template>
  <ResponsiveDialog
    :open="open"
    :close-when="isExitPage"
    dialog-content-class="sm:max-w-xl"
    @update:open="setReceiptOpen"
  >
    <template #title>
      {{ candidatesCount ? $t('dialogs.attachInvoice.resultsTitle') : $t('dialogs.attachInvoice.title') }}
    </template>
    <template #description>{{ dialogDescription }}</template>

    <PlanRestricted
      v-if="isPaywalled"
      :feature="isAttachmentsGated ? FEATURES.attachments : FEATURES.invoice_matching"
      :hint="isAttachmentsGated ? undefined : $t('dialogs.attachInvoice.trial.spent')"
    />
    <template v-else>
      <div class="grid gap-4">
        <div
          v-if="progressText"
          class="text-muted-foreground flex min-h-45 flex-col items-center justify-center gap-3 text-center text-sm"
          aria-live="polite"
        >
          <LoaderCircleIcon class="text-primary-text size-8 animate-spin" />
          {{ progressText }}
        </div>

        <template v-else-if="!result">
          <InvoiceIntake
            v-model="transactionType"
            :file="file"
            :tries-left="triesLeft"
            :is-parsing-paused="isReceiptParsingPaused"
            @choose="(selected) => analyze({ selected })"
            @error="addErrorNotification"
          />
        </template>

        <InvoiceDetailsForm
          v-else-if="isEditing"
          :invoice="result.invoice"
          :loading="isRematching"
          @submit="(invoice: ExtractedInvoice) => searchAgain({ invoice })"
          @cancel="isEditing = false"
        />

        <template v-else>
          <InvoiceResultSummary
            :invoice="result.invoice"
            :file-name="file?.name"
            :invoice-total="invoiceTotal"
            :is-linking="isLinking"
            @edit="isEditing = true"
          />
          <InvoiceCandidateList
            v-if="result.candidates.length"
            v-model="selectedId"
            :candidates="result.candidates"
            :currency-code="result.invoice.currencyCode"
            :is-income="isIncomeInvoice"
            :is-linking="isLinking"
          />

          <div v-else class="flex flex-col items-center gap-2 py-4 text-center">
            <div class="bg-muted text-muted-foreground flex size-12 items-center justify-center rounded-lg">
              <SearchIcon class="size-5" />
            </div>
            <p class="font-bold">
              {{ $t('dialogs.attachInvoice.empty.title') }}
            </p>
            <p class="text-muted-foreground max-w-sm text-sm">
              {{
                $t('dialogs.attachInvoice.empty.description', {
                  total: invoiceTotal,
                })
              }}
            </p>
            <div class="mt-2 flex flex-wrap justify-center gap-2">
              <Button type="button" variant="soft-primary" :disabled="isLinking" @click="isPickerOpen = true">
                <SearchIcon class="size-4" />
                {{ $t('dialogs.attachInvoice.searchManually') }}
              </Button>
              <Button type="button" :disabled="isLinking" @click="startCreate">
                <PlusIcon class="size-4" />
                {{ $t('dialogs.attachInvoice.createTransaction') }}
              </Button>
            </div>
          </div>
        </template>
      </div>
    </template>

    <template v-if="result?.candidates.length && !isEditing && !progressText" #footer>
      <Button
        type="button"
        variant="ghost-primary"
        class="sm:mr-auto"
        :disabled="isLinking"
        @click="isPickerOpen = true"
      >
        <SearchIcon class="size-4" />
        {{ $t('dialogs.attachInvoice.searchManually') }}
      </Button>
      <Button type="button" variant="ghost-primary" :disabled="isLinking" @click="startCreate">
        <PlusIcon class="size-4" />
        {{ $t('dialogs.attachInvoice.createTransaction') }}
      </Button>
      <Button
        type="button"
        :disabled="!selectedCandidate || isLinking"
        :loading="isLinking"
        @click="pendingTransaction = selectedCandidate?.transaction ?? null"
      >
        {{ $t('dialogs.attachInvoice.link') }}
      </Button>
    </template>
  </ResponsiveDialog>

  <PickTransactionDialog
    v-model:open="isPickerOpen"
    :transaction-type="result?.invoice.transactionType ?? transactionType"
    @select="open && isPickerOpen && result && !busy && (pendingTransaction = $event)"
  />

  <InvoiceLinkConfirmation
    :transaction="pendingTransaction"
    :file-name="file?.name"
    @dismiss="pendingTransaction = null"
    @confirm="confirmLink"
  />

  <TransactionDetailsModal
    v-slot="{ requestClose, transaction, committed, finish, deleted }"
    :session="editSession"
    :transaction="reviewedTransaction ?? undefined"
    :creation="Boolean(createIntent)"
    :open="!!reviewedTransaction || !!createIntent"
    :mobile="isMobile"
    @update:open="(value: boolean) => !value && closeTransactionModal()"
  >
    <ManageTransactionDialogContent
      v-if="reviewedTransaction"
      ref="editSession"
      @request-close="requestClose"
      :transaction="transaction"
      @committed="committed"
      @deleted="deleted"
      @close-modal="finish"
    />
    <ManageTransactionDialogContent
      v-else-if="createIntent"
      :key="createIntent.key"
      ref="editSession"
      @request-close="requestClose"
      :prefill="createIntent.prefill"
      :initial-attachments="createIntent.attachments"
      v-on="{ created: createIntent.created, 'close-modal': createIntent.close }"
    />
  </TransactionDetailsModal>
</template>
