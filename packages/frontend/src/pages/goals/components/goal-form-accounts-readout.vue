<script setup lang="ts">
import AccountLogo from '@/components/common/account-logo.vue';
import FieldError from '@/components/fields/components/field-error.vue';
import { Button } from '@/components/lib/ui/button';
import { cn } from '@/lib/utils';
import type { AccountModel, GoalAccountShare } from '@bt/shared/types';
import { PencilIcon, PlusIcon } from '@lucide/vue';
import { computed } from 'vue';

import { formatGoalLinkLabel } from '../helpers';

type ReadoutShare = GoalAccountShare & { account: AccountModel | undefined };
const props = defineProps<{
  selectedShares: ReadoutShare[];
  countedBase: number | null;
  error?: string;
  pending: boolean;
  formatBaseCurrency: (amount: number) => string;
  formatAmountByCurrencyCode: (amount: number, currencyCode: string) => string;
}>();

const emit = defineEmits<{ manage: [] }>();

const missingAccountsCount = computed(() => props.selectedShares.filter((share) => !share.account).length);

const shareLabel = ({ share }: { share: ReadoutShare }) =>
  formatGoalLinkLabel({
    share,
    currencyCode: share.account?.currencyCode,
    formatAmount: ({ amount, currencyCode }) => props.formatAmountByCurrencyCode(amount, currencyCode),
  });
</script>

<template>
  <div class="grid gap-1.5">
    <span class="text-sm font-medium">{{ $t('goals.form.accountsLabel') }}</span>
    <div
      :class="cn('border-input bg-input-background grid gap-3 rounded-md border p-3', error && 'border-destructive')"
    >
      <div v-if="selectedShares.length" class="flex flex-wrap gap-1.5">
        <span
          v-for="share in selectedShares"
          :key="share.accountId"
          class="bg-muted inline-flex max-w-full items-center gap-1.5 rounded-full py-0.5 pr-2.5 pl-1 text-sm"
        >
          <AccountLogo v-if="share.account" :account="share.account" class="size-5 shrink-0 rounded-full" />
          <span v-if="share.account" class="truncate">{{ share.account.name }}</span>
          <span v-else class="text-warning-text truncate">{{ $t('goals.form.unavailableAccount') }}</span>
          <span class="text-muted-foreground tabular-nums">{{ shareLabel({ share }) }}</span>
        </span>
      </div>
      <p v-else class="text-muted-foreground text-sm">{{ $t('goals.form.noAccounts') }}</p>

      <div class="flex flex-wrap items-center justify-between gap-2">
        <i18n-t
          v-if="selectedShares.length"
          keypath="goals.form.countsNow"
          tag="span"
          class="text-muted-foreground text-sm"
        >
          <template #amount>
            <span class="text-foreground font-medium tabular-nums">
              {{ countedBase === null ? '—' : formatBaseCurrency(countedBase) }}
            </span>
          </template>
        </i18n-t>
        <span v-if="missingAccountsCount" class="text-warning-text text-sm">
          {{ $t('goals.form.accountsMissing', { count: missingAccountsCount }, missingAccountsCount) }}
        </span>
        <Button
          type="button"
          variant="outline"
          size="sm"
          class="ml-auto"
          aria-haspopup="dialog"
          :disabled="pending"
          @click="emit('manage')"
        >
          <PencilIcon v-if="selectedShares.length" class="size-4" />
          <PlusIcon v-else class="size-4" />
          {{ selectedShares.length ? $t('goals.form.manageAccounts') : $t('goals.form.addAccounts') }}
        </Button>
      </div>
    </div>
    <FieldError :error-message="error" />
    <p class="text-muted-foreground text-xs">{{ $t('goals.form.accountsHint') }}</p>
  </div>
</template>
