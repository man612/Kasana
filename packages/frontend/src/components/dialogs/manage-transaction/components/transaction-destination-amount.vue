<script setup lang="ts">
import CurrencyChip from '@/components/common/currency-chip.vue';
import HintIcon from '@/components/common/hint-icon.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import { ref } from 'vue';

defineProps<{
  amount: number | null | undefined;
  currencyCode?: string;
  disabled: boolean;
  errorMessage?: string;
}>();
const emit = defineEmits<{ 'update:amount': [amount: number | null]; blur: [] }>();
const fieldRef = ref<InstanceType<typeof FormattedAmountField> | null>(null);
defineExpose({ focus: () => fieldRef.value?.focus() });
</script>

<template>
  <div class="mb-1 flex items-center gap-1.5">
    <span class="text-muted-foreground text-xs">{{ $t('dialogs.manageTransaction.form.targetAmountLabel') }}</span>
    <HintIcon :content="$t('dialogs.manageTransaction.form.targetAmountHelp')" />
  </div>
  <FormattedAmountField
    ref="fieldRef"
    :model-value="amount"
    :currency-code="currencyCode"
    :disabled="disabled"
    animate-error
    :error-message="errorMessage"
    @update:model-value="emit('update:amount', $event)"
    @blur="emit('blur')"
  >
    <template #iconTrailing>
      <CurrencyChip v-if="currencyCode && currencyCode !== 'IDR'" :code="currencyCode" />
    </template>
  </FormattedAmountField>
</template>
