<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { formatUIAmount } from '@/js/helpers';
import { cn } from '@/lib/utils';
import type { CategoryModel, TransactionModel, TransactionSplitModel } from '@bt/shared/types';
import { CheckIcon } from '@lucide/vue';

const props = defineProps<{
  transaction: TransactionModel;
  categoriesMap: Record<string, CategoryModel>;
  /** Undefined is untouched; null explicitly selects the transaction's main category. */
  selectedSplitId: string | null | undefined;
}>();

const emit = defineEmits<{ select: [splitId: string | null] }>();
const KEY = 'dialogs.manageTransaction.markAsRefund';

const getMainCategoryInfo = (tx: TransactionModel) => {
  const category = props.categoriesMap[tx.categoryId];
  const splitsTotal = tx.splits?.reduce((sum, s) => sum + s.amount, 0) ?? 0;
  const mainAmount = tx.amount - splitsTotal;

  return {
    amount: mainAmount,
    name: category?.name ?? 'Unknown',
    color: category?.color ?? '#666',
  };
};

const getSplitCategoryInfo = (split: TransactionSplitModel) => {
  const category = props.categoriesMap[split.categoryId];
  return {
    name: category?.name ?? 'Unknown',
    color: category?.color ?? '#666',
  };
};
</script>

<template>
  <div class="space-y-2">
    <!-- Main category (remaining amount) -->
    <Button
      variant="outline"
      :class="
        cn(
          'h-auto w-full justify-between rounded-lg p-3 text-left',
          selectedSplitId === null && 'border-primary bg-primary/10',
        )
      "
      @click="emit('select', null)"
    >
      <div class="flex items-center gap-2">
        <div
          class="size-3 shrink-0 rounded-full"
          :style="{ backgroundColor: getMainCategoryInfo(transaction).color }"
        />
        <span class="text-sm font-medium">
          {{ getMainCategoryInfo(transaction).name }}
        </span>
        <span class="text-muted-foreground text-xs">
          {{ $t(`${KEY}.mainCategoryLabel`) }}
        </span>
      </div>
      <div class="flex items-center gap-2">
        <span class="text-sm tabular-nums">
          {{
            formatUIAmount(getMainCategoryInfo(transaction).amount, {
              currency: transaction.currencyCode,
            })
          }}
        </span>
        <CheckIcon v-if="selectedSplitId === null" class="text-primary-text size-4" />
      </div>
    </Button>

    <!-- Splits -->
    <Button
      v-for="split in transaction.splits"
      :key="split.id"
      variant="outline"
      :class="
        cn(
          'h-auto w-full justify-between rounded-lg p-3 text-left',
          selectedSplitId === split.id && 'border-primary bg-primary/10',
        )
      "
      @click="emit('select', split.id)"
    >
      <div class="flex items-center gap-2">
        <div class="size-3 shrink-0 rounded-full" :style="{ backgroundColor: getSplitCategoryInfo(split).color }" />
        <span class="text-sm font-medium">
          {{ getSplitCategoryInfo(split).name }}
        </span>
      </div>
      <div class="flex items-center gap-2">
        <span class="text-sm tabular-nums">
          {{ formatUIAmount(split.amount, { currency: transaction.currencyCode }) }}
        </span>
        <CheckIcon v-if="selectedSplitId === split.id" class="text-primary-text size-4" />
      </div>
    </Button>
  </div>
</template>
