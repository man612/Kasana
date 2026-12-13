<template>
  <div class="flex items-center justify-between py-3 first:pt-0 last:pb-0">
    <div class="flex items-center gap-3">
      <div class="flex size-8 items-center justify-center rounded-full" :class="dp.iconContainerClass">
        <component :is="dp.icon" class="size-4" />
      </div>
      <div>
        <p class="flex items-center gap-2 text-sm font-medium">
          {{ dp.label }}
          <span
            v-if="transfer.isAdjustment"
            class="bg-muted text-muted-foreground rounded-full px-2 py-0.5 text-xs font-medium tracking-wide uppercase"
          >
            {{ $t('portfolioDetail.cashBalances.cashTransactions.adjustmentBadge') }}
          </span>
          <span
            v-if="!transfer.affectsCash"
            class="bg-muted text-muted-foreground rounded-full px-2 py-0.5 text-xs font-medium tracking-wide uppercase"
          >
            {{ $t('portfolioDetail.cashBalances.cashTransactions.noCashBadge') }}
          </span>
        </p>
        <p class="text-muted-foreground text-xs">
          {{ formatDate(transfer.date) }}
          <span v-if="transfer.description"> &middot; {{ transfer.description }}</span>
        </p>
      </div>
    </div>

    <div class="flex items-center gap-3">
      <div v-if="dp.type === 'exchange' && transfer.toCurrencyCode && transfer.toAmount" class="text-right">
        <p class="text-app-expense-color text-sm font-semibold">
          -{{ formatAmountByCurrencyCode(Number(transfer.amount), transfer.currencyCode) }}
        </p>
        <p class="text-app-income-color text-sm font-semibold">
          +{{ formatAmountByCurrencyCode(Number(transfer.toAmount), transfer.toCurrencyCode) }}
        </p>
      </div>
      <div v-else class="text-right">
        <p class="text-sm font-semibold" :class="dp.amountClass">
          {{ dp.amountPrefix }}{{ formatAmountByCurrencyCode(Number(transfer.amount), transfer.currencyCode) }}
        </p>
      </div>

      <template v-if="!isMobile">
        <DesktopOnlyTooltip :content="$t('portfolioDetail.cashBalances.cashTransactions.edit')">
          <UiButton
            variant="ghost"
            size="icon-sm"
            :aria-label="$t('portfolioDetail.cashBalances.cashTransactions.edit')"
            @click="emit('edit', transfer)"
          >
            <PencilIcon class="size-3.5" />
          </UiButton>
        </DesktopOnlyTooltip>

        <DesktopOnlyTooltip :content="$t('portfolioDetail.actions.delete')">
          <UiButton
            variant="ghost-destructive"
            size="icon-sm"
            :disabled="deletePending"
            :aria-label="$t('portfolioDetail.actions.delete')"
            @click="emit('delete', transfer)"
          >
            <Trash2Icon class="size-3.5" />
          </UiButton>
        </DesktopOnlyTooltip>
      </template>

      <DropdownMenu v-else>
        <DropdownMenuTrigger as-child>
          <UiButton
            variant="ghost"
            size="icon-sm"
            :aria-label="$t('portfolioDetail.cashBalances.cashTransactions.rowActions')"
          >
            <EllipsisVerticalIcon class="size-4" />
          </UiButton>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end">
          <DropdownMenuItem @click="emit('edit', transfer)">
            <PencilIcon class="mr-2 size-4" />
            {{ $t('portfolioDetail.cashBalances.cashTransactions.edit') }}
          </DropdownMenuItem>
          <DropdownMenuItem :disabled="deletePending" @click="emit('delete', transfer)">
            <Trash2Icon class="text-destructive-text mr-2 size-4" />
            {{ $t('portfolioDetail.actions.delete') }}
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
    </div>
  </div>
</template>

<script setup lang="ts">
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/common/dropdown-menu';
import UiButton from '@/components/lib/ui/button/Button.vue';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import type { PortfolioTransferModel } from '@bt/shared/types/investments';
import { ArrowDownIcon, ArrowUpIcon, EllipsisVerticalIcon, PencilIcon, RefreshCwIcon, Trash2Icon } from '@lucide/vue';
import { format } from 'date-fns';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

const props = defineProps<{
  transfer: PortfolioTransferModel;
  portfolioId: string;
  isMobile: boolean;
  deletePending: boolean;
  formatAmountByCurrencyCode: (amount: number, code: string) => string;
}>();

const emit = defineEmits<{
  edit: [transfer: PortfolioTransferModel];
  delete: [transfer: PortfolioTransferModel];
}>();
const { t } = useI18n();

const dp = computed(() => getTransferDisplayProps(props.transfer));

const formatDate = (date: string) => format(new Date(date), 'MMM d, yyyy');

function isCurrencyExchange(transfer: PortfolioTransferModel): boolean {
  return !!transfer.toCurrencyCode && !!transfer.toAmount;
}

function getTransferDisplayProps(transfer: PortfolioTransferModel) {
  if (isCurrencyExchange(transfer)) {
    return {
      type: 'exchange' as const,
      label: t('portfolioDetail.cashBalances.cashTransactions.exchange'),
      icon: RefreshCwIcon,
      iconContainerClass: 'bg-app-transfer-color/10 text-app-transfer-color',
      amountClass: 'text-app-transfer-color',
      amountPrefix: '',
    };
  }

  let type: string;

  if (!transfer.fromAccountId && !transfer.fromPortfolioId && transfer.toPortfolioId) {
    type = 'deposit';
  } else if (!transfer.toAccountId && !transfer.toPortfolioId && transfer.fromPortfolioId) {
    type = 'withdrawal';
  } else if (transfer.fromAccountId) {
    type = 'transfer-in';
  } else if (transfer.toAccountId) {
    type = 'transfer-out';
  } else if (transfer.toPortfolioId === props.portfolioId) {
    type = 'transfer-in';
  } else {
    type = 'transfer-out';
  }

  const isOutgoing = type === 'withdrawal' || type === 'transfer-out';

  const labels: Record<string, string> = {
    deposit: t('portfolioDetail.cashBalances.cashTransactions.deposit'),
    withdrawal: t('portfolioDetail.cashBalances.cashTransactions.withdrawal'),
    'transfer-in': t('portfolioDetail.cashBalances.cashTransactions.transferIn'),
    'transfer-out': t('portfolioDetail.cashBalances.cashTransactions.transferOut'),
  };

  return {
    type: type as 'deposit' | 'withdrawal' | 'transfer-in' | 'transfer-out',
    label: labels[type] || type,
    icon: isOutgoing ? ArrowUpIcon : ArrowDownIcon,
    iconContainerClass: isOutgoing
      ? 'bg-app-expense-color/10 text-destructive-text'
      : 'bg-app-income-color/10 text-app-income-color',
    amountClass: isOutgoing ? 'text-app-expense-color' : 'text-app-income-color',
    amountPrefix: isOutgoing ? '-' : '+',
  };
}
</script>
