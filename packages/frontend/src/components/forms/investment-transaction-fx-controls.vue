<script setup lang="ts">
import type { SettlementMode } from '@/common/utils/settlement-preview';
import InputField from '@/components/fields/input-field.vue';
import { type PillTabItem, PillTabs } from '@/components/lib/ui/pill-tabs';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

/** Mode-specific entry, not a rates, validation, or transaction owner. */
defineProps<{ pending: boolean; rateError: string }>();
const mode = defineModel<SettlementMode>('mode', { required: true });
const fees = defineModel<string>('fees', { required: true });
const rate = defineModel<string>('rate', { required: true });
const emit = defineEmits<{ 'touch-rate': [] }>();
const { t } = useI18n();

const settlementModeItems = computed<PillTabItem[]>(() => [
  { value: 'fee', label: t('forms.investmentTransaction.settlement.modeFee') },
  { value: 'auto', label: t('forms.investmentTransaction.settlement.modeAuto') },
  { value: 'rate', label: t('forms.investmentTransaction.settlement.modeRate') },
]);
</script>

<template>
  <PillTabs v-model="mode" :items="settlementModeItems" :disabled="pending" />

  <div class="grid grid-cols-1 items-start gap-4 @md:grid-cols-2">
    <div v-if="mode === 'fee'">
      <InputField
        v-model="fees"
        :label="$t('forms.investmentTransaction.settlement.feeLabel')"
        type="number"
        step="any"
        :placeholder="$t('forms.investmentTransaction.settlement.feePlaceholder')"
        :disabled="pending"
      />
      <p class="text-muted-foreground mt-1.5 text-xs">
        {{ $t('forms.investmentTransaction.settlement.crossCurrencyFeeHint') }}
      </p>
    </div>

    <div v-else-if="mode === 'rate'">
      <InputField
        v-model="rate"
        :label="$t('forms.investmentTransaction.settlement.rateLabel')"
        type="number"
        step="any"
        :placeholder="$t('forms.investmentTransaction.settlement.ratePlaceholder')"
        :disabled="pending"
        :error-message="rateError"
        @blur="emit('touch-rate')"
      />
      <p class="text-muted-foreground mt-1.5 text-xs">
        {{ $t('forms.investmentTransaction.settlement.rateHint') }}
      </p>
    </div>

    <p v-else class="text-muted-foreground text-xs">
      {{ $t('forms.investmentTransaction.settlement.autoHint') }}
    </p>

    <slot name="preview" />
  </div>
</template>
