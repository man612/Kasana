<script setup lang="ts">
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
import { Checkbox } from '@/components/lib/ui/checkbox';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { useAccountsStore } from '@/stores/accounts';
import type { TransactionModel, BulkTransferScanItem, BulkTransferScanMatch } from '@bt/shared/types';
import { storeToRefs } from 'pinia';
import { useLocalStorage } from '@vueuse/core';
import { computed, ref } from 'vue';

import SuggestionMatchRow from './suggestion-match-row.vue';
import TransferPairPreview from './transfer-pair-preview.vue';

const SKIP_DIALOG_SUPPRESSED_KEY = 'optimizations-skip-dialog-suppressed';

const props = defineProps<{
  selectedItem: BulkTransferScanItem | null;
  isLinking: boolean;
  actionsDisabled?: boolean;
  isSkipping: boolean;
}>();

const emit = defineEmits<{
  link: [{ expenseId: string; incomeId: string }];
  skip: [{ expenseId: string; incomeId: string }];
  'record-click': [value: TransactionModel, oppositeTx: TransactionModel | undefined];
}>();

const { accountsRecord } = storeToRefs(useAccountsStore());

// Link confirmation
const confirmDialogOpen = ref(false);
const selectedMatch = ref<BulkTransferScanMatch | null>(null);

function handleLinkClick(match: BulkTransferScanMatch) {
  selectedMatch.value = match;
  confirmDialogOpen.value = true;
}

function handleConfirmLink() {
  if (!props.selectedItem || !selectedMatch.value) return;
  emit('link', {
    expenseId: props.selectedItem.expense.id,
    incomeId: selectedMatch.value.transaction.id,
  });
  confirmDialogOpen.value = false;
  selectedMatch.value = null;
}

// Skip confirmation
const skipDialogOpen = ref(false);
const matchToSkip = ref<BulkTransferScanMatch | null>(null);
const skipDialogSuppressed = useLocalStorage(SKIP_DIALOG_SUPPRESSED_KEY, false);
const dontShowSkipAgain = ref(false);

function handleSkipClick(match: BulkTransferScanMatch) {
  if (skipDialogSuppressed.value) {
    executeSkip(match);
    return;
  }
  matchToSkip.value = match;
  dontShowSkipAgain.value = false;
  skipDialogOpen.value = true;
}

function executeSkip(match: BulkTransferScanMatch) {
  if (!props.selectedItem) return;
  emit('skip', {
    expenseId: props.selectedItem.expense.id,
    incomeId: match.transaction.id,
  });
}

function handleConfirmSkip() {
  if (!matchToSkip.value) return;
  if (dontShowSkipAgain.value) {
    skipDialogSuppressed.value = true;
  }
  executeSkip(matchToSkip.value);
  skipDialogOpen.value = false;
  matchToSkip.value = null;
}

function handleTransactionRecordClick([tx, oppositeTx]: [TransactionModel, TransactionModel | undefined]) {
  emit('record-click', tx, oppositeTx);
}

function handleMatchRecordClick(tx: TransactionModel, oppositeTx: TransactionModel | undefined) {
  emit('record-click', tx, oppositeTx);
}

// Transfer preview data for the link confirmation dialog
const previewExpenseAccount = computed(
  () => props.selectedItem && accountsRecord.value[props.selectedItem.expense.accountId],
);
const previewIncomeAccount = computed(
  () => selectedMatch.value && accountsRecord.value[selectedMatch.value.transaction.accountId],
);
</script>

<template>
  <div class="flex h-full w-full flex-col">
    <template v-if="selectedItem">
      <div class="xs:px-4 border-b px-2 py-3">
        <div class="text-muted-foreground mb-1 text-xs font-medium tracking-wider uppercase">
          {{ $t('optimizations.transferSuggestions.suggestionsFor') }}
        </div>
        <TransactionRecord
          :key="selectedItem.expense.id"
          class="max-w-100"
          :tx="selectedItem.expense as TransactionModel"
          @record-click="handleTransactionRecordClick"
        />
      </div>

      <ScrollArea class="min-h-0 flex-1">
        <div class="max-xs:px-2 grid gap-2 p-4">
          <SuggestionMatchRow
            v-for="match in selectedItem.matches"
            :key="match.transaction.id"
            :match="match"
            :is-linking="isLinking"
            :actions-disabled="actionsDisabled"
            :is-skipping="isSkipping"
            @link="handleLinkClick(match)"
            @skip="handleSkipClick(match)"
            @record-click="handleMatchRecordClick"
          />
        </div>
      </ScrollArea>
    </template>

    <template v-else>
      <div class="text-muted-foreground flex flex-1 items-center justify-center p-8 text-center text-sm">
        {{ $t('optimizations.transferSuggestions.selectExpense') }}
      </div>
    </template>
  </div>

  <!-- Link confirmation dialog -->
  <ResponsiveAlertDialog
    v-model:open="confirmDialogOpen"
    :confirm-label="$t('common.actions.link')"
    :confirm-disabled="isLinking || actionsDisabled"
    @confirm="handleConfirmLink"
  >
    <template #title>{{ $t('optimizations.transferSuggestions.confirmLink.title') }}</template>
    <template #description>
      <p class="text-muted-foreground text-sm">
        {{ $t('optimizations.transferSuggestions.confirmLink.description') }}
      </p>
      <TransferPairPreview
        v-if="selectedItem && selectedMatch"
        :expense="selectedItem.expense"
        :income="selectedMatch.transaction"
        :expense-account-name="previewExpenseAccount?.name"
        :income-account-name="previewIncomeAccount?.name"
      />
    </template>
  </ResponsiveAlertDialog>

  <!-- Skip confirmation dialog -->
  <ResponsiveAlertDialog
    v-model:open="skipDialogOpen"
    :confirm-label="$t('optimizations.transferSuggestions.skip.action')"
    confirm-variant="destructive"
    @confirm="handleConfirmSkip"
  >
    <template #title>{{ $t('optimizations.transferSuggestions.skip.title') }}</template>
    <template #description>
      <p class="text-muted-foreground text-sm">
        {{ $t('optimizations.transferSuggestions.skip.description') }}
      </p>
      <label class="mt-4 flex cursor-pointer items-center gap-2">
        <Checkbox v-model="dontShowSkipAgain" />
        <span class="text-sm">{{ $t('optimizations.transferSuggestions.skip.dontShowAgain') }}</span>
      </label>
    </template>
  </ResponsiveAlertDialog>
</template>
