<script setup lang="ts">
import FormFieldHelp from '@/components/common/form-field-help.vue';
import FormattedAmountField from '@/components/fields/formatted-amount-field.vue';
import UiButton from '@/components/lib/ui/button/Button.vue';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { InfoIcon } from '@lucide/vue';

defineProps<{
  plannedPayment: number | null;
  minPayment: number | null;
  currencyCode: string;
  plannedPaymentError: string;
  minPaymentError: string;
  estimateLabel: string | null;
}>();

const emit = defineEmits<{
  'update:plannedPayment': [value: number | null];
  'update:minPayment': [value: number | null];
  blur: [field: 'plannedPayment' | 'minPayment'];
  applyEstimate: [];
}>();
</script>

<template>
  <div class="grid grid-cols-1 items-start gap-3 @sm/loan-form:grid-cols-2">
    <FormattedAmountField
      :model-value="plannedPayment"
      :currency-code="currencyCode"
      :label="$t('forms.loan.plannedPaymentLabel')"
      :placeholder="$t('forms.loan.plannedPaymentPlaceholder')"
      :error-message="plannedPaymentError"
      @update:model-value="emit('update:plannedPayment', $event)"
      @blur="emit('blur', 'plannedPayment')"
    >
      <template #label-right><FormFieldHelp topic="loanPlanned" /></template>
    </FormattedAmountField>
    <FormattedAmountField
      :model-value="minPayment"
      :currency-code="currencyCode"
      :label="$t('forms.loan.minPaymentLabel')"
      :placeholder="$t('forms.loan.minPaymentPlaceholder')"
      :error-message="minPaymentError"
      @update:model-value="emit('update:minPayment', $event)"
      @blur="emit('blur', 'minPayment')"
    >
      <template #label-right>
        <div class="flex items-center gap-1">
          <FormFieldHelp topic="loanMinimum" />
          <template v-if="estimateLabel">
            <DesktopOnlyTooltip :content="$t('forms.loan.minPaymentEstimateTooltip')" side="top">
              <UiButton
                type="button"
                variant="link"
                size="sm"
                class="text-muted-foreground inline-flex h-auto max-w-full items-center gap-1 p-0 text-xs font-normal whitespace-nowrap no-underline"
                :aria-label="$t('forms.loan.minPaymentApplyEstimateAriaLabel')"
                @click="emit('applyEstimate')"
              >
                <InfoIcon class="size-3 shrink-0" />
                <span class="truncate hover:underline">{{ estimateLabel }}</span>
              </UiButton>
            </DesktopOnlyTooltip>
          </template>
        </div>
      </template>
    </FormattedAmountField>
  </div>
</template>
