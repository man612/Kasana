<template>
  <div>
    <!-- Loading -->
    <div v-if="isLoading" class="space-y-3">
      <div v-for="i in SKELETON_ROWS" :key="i" class="flex items-center justify-between py-2">
        <div class="space-y-1.5">
          <div class="bg-muted h-4 w-24 animate-pulse rounded" />
          <div class="bg-muted h-3 w-16 animate-pulse rounded" />
        </div>
        <div class="bg-muted h-4 w-20 animate-pulse rounded" />
      </div>
    </div>

    <!-- Empty state -->
    <div v-else-if="!transfersQuery.items.value.length" class="flex flex-col items-center gap-2 py-8 text-center">
      <div class="bg-muted text-muted-foreground flex size-10 items-center justify-center rounded-full">
        <ArrowRightLeftIcon class="size-5" />
      </div>
      <p class="text-sm font-medium">{{ $t('portfolioDetail.cashBalances.cashTransactions.emptyState') }}</p>
      <p class="text-muted-foreground max-w-xs text-xs">
        {{ $t('portfolioDetail.cashBalances.cashTransactions.emptyStateDescription') }}
      </p>
    </div>

    <!-- Transfers list -->
    <div v-else class="divide-y">
      <PortfolioCashTransactionRow
        v-for="transfer in transfersQuery.items.value"
        :key="transfer.id"
        :transfer="transfer"
        :portfolio-id="portfolioId"
        :is-mobile="isMobile"
        :delete-pending="deleteMutation.isPending.value"
        :format-amount-by-currency-code="formatAmountByCurrencyCode"
        @edit="openEditDialog"
        @delete="openDeleteDialog"
      />
    </div>
    <div v-if="transfersQuery.hasNextPage.value" ref="sentinelRef" class="flex justify-center p-3">
      <Loader2Icon v-if="transfersQuery.isFetchingNextPage.value" class="text-muted-foreground size-4 animate-spin" />
    </div>
    <EditCashTransactionDialog v-model:open="isEditDialogOpen" :portfolio-id="portfolioId" :transfer="transferToEdit" />

    <!-- Delete confirmation dialog -->
    <ResponsiveAlertDialog
      v-model:open="isDeleteDialogOpen"
      :cancel-label="$t('forms.directCashTransaction.cancelButton')"
      :confirm-label="$t('portfolioDetail.actions.delete')"
      confirm-variant="destructive"
      @confirm="confirmDelete"
    >
      <template #title>
        {{ $t('portfolioDetail.cashBalances.cashTransactions.deleteConfirm') }}
      </template>
      <template v-if="transferToDelete?.transactionId" #description>
        {{ $t('portfolioDetail.cashBalances.cashTransactions.linkedTransactionNote') }}
      </template>

      <RadioGroup v-if="transferToDelete?.transactionId" v-model="linkedTxAction" class="gap-3">
        <div class="flex items-center gap-2">
          <RadioGroupItem id="keep" value="keep" />
          <Label for="keep" class="cursor-pointer text-sm font-normal">
            {{ $t('portfolioDetail.cashBalances.cashTransactions.keepLinkedTransaction') }}
          </Label>
        </div>
        <div class="flex items-center gap-2">
          <RadioGroupItem id="delete" value="delete" />
          <Label for="delete" class="cursor-pointer text-sm font-normal">
            {{ $t('portfolioDetail.cashBalances.cashTransactions.deleteLinkedTransaction') }}
          </Label>
        </div>
      </RadioGroup>
    </ResponsiveAlertDialog>
  </div>
</template>

<script setup lang="ts">
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import { Label } from '@/components/lib/ui/label';
import { RadioGroup, RadioGroupItem } from '@/components/lib/ui/radio-group';
import { useDeletePortfolioTransfer, usePortfolioTransfers } from '@/composable/data-queries/portfolio-transfers';
import { useFormatCurrency } from '@/composable/formatters';
import { CUSTOM_BREAKPOINTS, useWindowBreakpoints } from '@/composable/window-breakpoints';
import EditCashTransactionDialog from '@/pages/portfolios/components/edit-cash-transaction-dialog.vue';
import type { PortfolioModel } from '@bt/shared/types';
import type { PortfolioTransferModel } from '@bt/shared/types/investments';
import { useIntersectionObserver } from '@vueuse/core';
import { ArrowRightLeftIcon, Loader2Icon } from '@lucide/vue';
import { computed, ref, toRef } from 'vue';

import PortfolioCashTransactionRow from './portfolio-cash-transaction-row.vue';

const SKELETON_ROWS = 3;

const props = defineProps<{ portfolioId: string; portfolio: PortfolioModel }>();
const portfolioId = toRef(props, 'portfolioId');

const { formatAmountByCurrencyCode } = useFormatCurrency();
// Row actions collapse into a dropdown on phones, matching the Cash Balances header.
const isMobile = useWindowBreakpoints(CUSTOM_BREAKPOINTS.uiMobile);

const transfersQuery = usePortfolioTransfers(portfolioId);
const isLoading = computed(() => !transfersQuery.isFetched.value);
const deleteMutation = useDeletePortfolioTransfer();

const sentinelRef = ref<HTMLElement | null>(null);
useIntersectionObserver(sentinelRef, ([entry]) => {
  if (entry?.isIntersecting && transfersQuery.hasNextPage.value && !transfersQuery.isFetchingNextPage.value) {
    transfersQuery.fetchNextPage();
  }
});

const isEditDialogOpen = ref(false);
const transferToEdit = ref<PortfolioTransferModel | null>(null);

const openEditDialog = (transfer: PortfolioTransferModel) => {
  transferToEdit.value = transfer;
  isEditDialogOpen.value = true;
};

const linkedTxAction = ref<'keep' | 'delete'>('keep');
const isDeleteDialogOpen = ref(false);
const transferToDelete = ref<PortfolioTransferModel | null>(null);

const openDeleteDialog = (transfer: PortfolioTransferModel) => {
  transferToDelete.value = transfer;
  linkedTxAction.value = 'keep';
  isDeleteDialogOpen.value = true;
};

const confirmDelete = () => {
  if (transferToDelete.value) {
    handleDelete(transferToDelete.value);
  }
};

const handleDelete = async (transfer: PortfolioTransferModel) => {
  await deleteMutation.mutateAsync({
    portfolioId: props.portfolioId,
    transferId: transfer.id,
    deleteLinkedTransaction: transfer.transactionId ? linkedTxAction.value === 'delete' : undefined,
  });
  isDeleteDialogOpen.value = false;
};
</script>
