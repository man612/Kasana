<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/lib/ui/popover';
import { PlusIcon } from '@lucide/vue';

import type { useFieldReveal } from '../composables/use-field-reveal';

defineProps<{
  chips: ReturnType<typeof useFieldReveal>['chips']['value'];
  visibleExtraFields: number;
  isFormFieldsDisabled: boolean;
}>();
const isAddDetailOpen = defineModel<boolean>('open', { required: true });
const emit = defineEmits<{
  select: [select: () => void];
  'close-auto-focus': [event: Event];
}>();
</script>

<template>
  <Popover v-if="chips.length" v-model:open="isAddDetailOpen" modal>
    <PopoverTrigger as-child>
      <Button type="button" variant="outline" size="sm" class="bg-muted/30 mt-1 min-h-11 w-full justify-start gap-2">
        <PlusIcon class="text-muted-foreground size-4" aria-hidden="true" />
        <span>{{ $t('dialogs.manageTransaction.form.addFieldsLabel') }}</span>
        <span v-if="visibleExtraFields" class="text-muted-foreground ml-auto text-xs tabular-nums">
          {{ $t('dialogs.manageTransaction.form.activeExtraFields', visibleExtraFields) }}
        </span>
      </Button>
    </PopoverTrigger>
    <PopoverContent
      dim-backdrop
      align="start"
      class="max-h-[min(55dvh,24rem)] w-max max-w-[calc(100vw-2rem)] overflow-y-auto p-1"
      :aria-label="$t('dialogs.manageTransaction.form.addFieldsLabel')"
      @close-auto-focus="emit('close-auto-focus', $event)"
    >
      <Button
        v-for="chip in chips"
        :key="chip.key"
        type="button"
        variant="ghost"
        size="sm"
        class="min-h-11 w-full justify-start gap-2 text-left whitespace-normal"
        :disabled="isFormFieldsDisabled"
        @click="emit('select', chip.onClick)"
      >
        <component :is="chip.icon" class="text-muted-foreground size-4 shrink-0" aria-hidden="true" />
        <span class="min-w-0 break-words">{{ $t(chip.labelKey) }}</span>
      </Button>
    </PopoverContent>
  </Popover>
</template>
