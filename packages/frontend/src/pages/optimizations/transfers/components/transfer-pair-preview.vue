<script setup lang="ts">
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
import { formatUIAmount } from '@/js/helpers';
import type { TransactionModel } from '@bt/shared/types';
import { ArrowDownIcon, ArrowRightIcon } from '@lucide/vue';
import { format } from 'date-fns';

defineProps<{
  expense: TransactionModel;
  income: TransactionModel;
  expenseAccountName?: string;
  incomeAccountName?: string;
}>();
</script>

<template>
  <div class="mt-3 grid gap-2">
    <!-- Expense -->
    <div class="bg-muted/50 rounded-md border p-1">
      <TransactionRecord :key="`confirm-expense-${expense.id}`" :tx="expense" :as-button="false" />
    </div>

    <!-- Plus sign -->
    <div class="text-muted-foreground text-center text-sm font-medium">+</div>

    <!-- Income -->
    <div class="bg-muted/50 rounded-md border p-1">
      <TransactionRecord :key="`confirm-income-${income.id}`" :tx="income" :as-button="false" />
    </div>

    <!-- Arrow down -->
    <div class="flex justify-center">
      <ArrowDownIcon class="text-muted-foreground size-5" />
    </div>

    <!-- Preview: resulting transfer -->
    <div class="bg-muted/50 rounded-md border px-3 py-2">
      <div class="flex items-center gap-2 text-sm">
        <span class="text-app-transfer-color font-medium">
          {{ expenseAccountName }}
        </span>
        <ArrowRightIcon class="text-muted-foreground size-3.5 shrink-0" />
        <span class="text-app-transfer-color font-medium">
          {{ incomeAccountName }}
        </span>
      </div>
      <div class="mt-1 flex items-center gap-3 text-sm">
        <span class="text-app-expense-color">
          {{
            formatUIAmount(-Math.abs(expense.amount), {
              currency: expense.currencyCode,
            })
          }}
        </span>
        <ArrowRightIcon class="text-muted-foreground size-3 shrink-0" />
        <span class="text-app-income-color">
          {{
            formatUIAmount(Math.abs(income.amount), {
              currency: income.currencyCode,
            })
          }}
        </span>
        <span class="text-muted-foreground ml-auto text-xs">
          {{ format(new Date(expense.time), 'd MMM y') }}
        </span>
      </div>
    </div>
  </div>
</template>
