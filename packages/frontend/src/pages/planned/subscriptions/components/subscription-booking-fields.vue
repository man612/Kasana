<script setup lang="ts">
import type { SubscriptionPayPreview } from '@/api/subscriptions';
import AccountSelectField from '@/components/fields/account-select-field.vue';
import DateField from '@/components/fields/date-field.vue';
import InputField from '@/components/fields/input-field.vue';
import type { AccountModel } from '@bt/shared/types';

defineProps<{
  showAccountPicker: boolean;
  selectedAccount: AccountModel | null;
  accounts: AccountModel[];
  amountCurrency: string | null;
  estimate: Pick<
    SubscriptionPayPreview,
    'isCrossCurrency' | 'expectedAmount' | 'subscriptionCurrencyCode' | 'accountCurrencyCode'
  > | null;
  maxDate: Date;
  accountLabel: string | null;
}>();

const amount = defineModel<string>('amount', { required: true });
const paidDate = defineModel<Date>('paidDate', { required: true });
const emit = defineEmits<{ 'select-account': [account: AccountModel | null] }>();
</script>

<template>
  <AccountSelectField
    v-if="showAccountPicker"
    :model-value="selectedAccount"
    :accounts="accounts"
    :label="$t('dialogs.subscriptionMarkPaid.accountLabel')"
    :placeholder="$t('dialogs.subscriptionMarkPaid.accountPlaceholder')"
    @update:model-value="emit('select-account', $event)"
  />

  <InputField
    v-model="amount"
    type="number"
    step="0.01"
    min="0.01"
    only-positive
    :label="$t('dialogs.subscriptionMarkPaid.amountLabel')"
    :placeholder="$t('dialogs.subscriptionMarkPaid.amountPlaceholder')"
  >
    <template v-if="amountCurrency" #iconTrailing>
      <span>{{ amountCurrency }}</span>
    </template>
  </InputField>

  <p v-if="estimate?.isCrossCurrency && estimate.expectedAmount != null" class="text-muted-foreground text-xs">
    {{
      $t('dialogs.subscriptionMarkPaid.crossCurrencyEstimate', {
        sourceAmount: estimate.expectedAmount,
        sourceCurrency: estimate.subscriptionCurrencyCode,
        accountCurrency: estimate.accountCurrencyCode,
      })
    }}
  </p>

  <DateField
    v-model="paidDate"
    :label="$t('dialogs.subscriptionMarkPaid.dateLabel')"
    :calendar-options="{ maxDate: maxDate }"
  />

  <div v-if="accountLabel" class="bg-muted/40 rounded-md px-3 py-2 text-sm">
    <p class="text-muted-foreground text-xs">{{ $t('dialogs.subscriptionMarkPaid.accountLabel') }}</p>
    <p class="font-medium">{{ accountLabel }}</p>
  </div>
</template>
