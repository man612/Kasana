<script setup lang="ts">
import InputField from '@/components/fields/input-field.vue';
import { type PillTabItem, PillTabs } from '@/components/lib/ui/pill-tabs';

defineProps<{
  showLotPicker?: boolean;
  quantityInLots?: boolean;
  quantityUnit: string;
  quantityUnits: PillTabItem[];
  hasInvalidLots?: boolean;
  pending: boolean;
  quantityError: string;
}>();

// The native number InputField can emit number or null; forward it as-is, as the form did.
const quantity = defineModel<string>('quantity', { required: true, type: null });
const emit = defineEmits<{
  'change-unit': [unit: string];
  'blur-quantity': [];
}>();
</script>

<template>
  <PillTabs
    full-width
    v-if="showLotPicker"
    :model-value="quantityUnit"
    :items="quantityUnits"
    :aria-label="$t('forms.investmentTransaction.quantityLabel')"
    @update:model-value="emit('change-unit', $event)"
  />
  <InputField
    v-model="quantity"
    :label="
      $t(
        quantityInLots
          ? 'forms.investmentTransaction.quantityLots'
          : showLotPicker
            ? 'forms.investmentTransaction.quantityShares'
            : 'forms.investmentTransaction.quantityLabel',
      )
    "
    type="number"
    step="any"
    :placeholder="$t('forms.investmentTransaction.quantityPlaceholder')"
    :disabled="pending"
    :error-message="hasInvalidLots ? $t('forms.investmentTransaction.invalidLots') : quantityError"
    @blur="emit('blur-quantity')"
  />

  <p v-if="showLotPicker" class="text-muted-foreground -mt-3 text-xs">
    {{ $t('forms.investmentTransaction.beiLotHelp') }}
  </p>
</template>
