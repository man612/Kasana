<script setup lang="ts">
import ResponsiveAlertDialog from '@/components/common/responsive-alert-dialog.vue';
import { useDateLocale } from '@/composable/use-date-locale';
import { formatUIAmount } from '@/js/helpers';
import type { TransactionModel } from '@bt/shared/types';

defineProps<{
  transaction: Pick<TransactionModel, 'amount' | 'currencyCode' | 'time'> | null;
  fileName?: string;
}>();
const emit = defineEmits<{ confirm: []; dismiss: [] }>();
const { format } = useDateLocale();
</script>

<template>
  <ResponsiveAlertDialog
    :open="!!transaction"
    :confirm-label="$t('dialogs.attachInvoice.link')"
    @update:open="(value: boolean) => !value && emit('dismiss')"
    @confirm="emit('confirm')"
  >
    <template #title>{{ $t('dialogs.attachInvoice.confirm.title') }}</template>
    <template #description>
      <i18n-t v-if="transaction" keypath="dialogs.attachInvoice.confirm.description" tag="span">
        <template #filename>
          <span class="text-foreground font-semibold break-all">{{ fileName }}</span>
        </template>
        <template #amount>
          <span class="text-foreground font-semibold">
            {{
              formatUIAmount(transaction.amount, {
                currency: transaction.currencyCode,
              })
            }}
          </span>
        </template>
        <template #date>
          <span class="text-foreground font-semibold">
            {{ format(new Date(transaction.time), 'd MMM yyyy') }}
          </span>
        </template>
      </i18n-t>
    </template>
  </ResponsiveAlertDialog>
</template>
