<script setup lang="ts">
import ResponsiveDialog from '@/components/common/responsive-dialog.vue';
import DateField from '@/components/fields/date-field.vue';
import InputField from '@/components/fields/input-field.vue';
import Button from '@/components/lib/ui/button/Button.vue';
import { useI18n } from 'vue-i18n';

const props = defineProps<{
  variant: 'transfer' | 'refund';
  resetDisabled: boolean;
  hasDraftChanges: boolean;
}>();

const open = defineModel<boolean>('open', { required: true });
const start = defineModel<Date | undefined>('start', { required: true });
const end = defineModel<Date | undefined>('end', { required: true });
const minimum = defineModel<string | number | null>('minimum', { required: true });
const maximum = defineModel<string | number | null>('maximum', { required: true });

const emit = defineEmits<{ reset: []; apply: [] }>();
const { t } = useI18n();
const label = (key: string) => t(`dialogs.manageTransaction.${props.variant}RecordsList.${key}`);
</script>

<template>
  <ResponsiveDialog v-model:open="open" dialog-content-class="max-w-[350px]">
    <template #trigger><slot name="trigger" /></template>
    <template #title>{{ label('filtersDialogTitle') }}</template>

    <div class="grid gap-4">
      <DateField v-model="start" :calendar-options="{ maxDate: end }" :label="label('fromDateLabel')" />
      <DateField v-model="end" :calendar-options="{ minDate: start }" :label="label('toDateLabel')" />

      <div class="flex gap-2">
        <InputField v-model="minimum" :label="label('amountFromLabel')" :placeholder="label('amountFromPlaceholder')" />
        <InputField v-model="maximum" :label="label('amountToLabel')" :placeholder="label('amountToPlaceholder')" />
      </div>

      <div class="flex gap-2">
        <Button variant="secondary" :disabled="resetDisabled" class="w-full shrink" @click="emit('reset')">
          {{ label('resetButton') }}
        </Button>
        <template v-if="hasDraftChanges">
          <Button variant="default" class="w-full shrink" @click="emit('apply')">
            {{ label('applyButton') }}
          </Button>
        </template>
      </div>
    </div>
  </ResponsiveDialog>
</template>
