<script lang="ts" setup>
import { useDateLocale } from '@/composable/use-date-locale';
import { type Period } from '@/composable/use-period-navigation';
import { CUSTOM_BREAKPOINTS, useWindowBreakpoints } from '@/composable/window-breakpoints';
import { cn } from '@/lib/utils';
import { createReusableTemplate } from '@vueuse/core';
import { VisuallyHidden } from 'reka-ui';
import { computed, ref } from 'vue';
import { useI18n } from 'vue-i18n';

import { Drawer, DrawerContent, DrawerDescription, DrawerTitle, DrawerTrigger } from '../drawer';
import * as Dialog from '../dialog';
import Popover from '../popover/Popover.vue';
import PopoverContent from '../popover/PopoverContent.vue';
import PopoverTrigger from '../popover/PopoverTrigger.vue';
import DateSelectorContent from './date-selector-content.vue';
import { formatDateSelectorTrigger } from './format-date-selector-trigger';
import { type DateSelectorFilterMode, type DateSelectorPreset } from './types';

const [UseTemplate, SlotContent] = createReusableTemplate();

const props = withDefaults(
  defineProps<{
    modelValue: Period;
    presets?: DateSelectorPreset[];
    earliestDate?: Date;
    popoverClassName?: string;
    dialogOnDesktop?: boolean;
    allowedFilterModes?: DateSelectorFilterMode[];
  }>(),
  {
    presets: undefined,
    earliestDate: undefined,
    allowedFilterModes: undefined,
    dialogOnDesktop: false,
  },
);

const emit = defineEmits<{
  'update:modelValue': [value: Period];
}>();

const { t } = useI18n();
const { format } = useDateLocale();

const isOpen = ref(false);
const isMobile = useWindowBreakpoints(CUSTOM_BREAKPOINTS.uiMobile);

const triggerText = computed(() =>
  formatDateSelectorTrigger({
    period: props.modelValue,
    now: new Date(),
    formatFn: format,
    currentMonthLabel: () => t('common.dateSelector.currentMonth'),
    includeCurrentMonthDate: true,
    monthPattern: () => (props.dialogOnDesktop ? 'MMMM yyyy' : 'MMM yyyy'),
  }),
);

function applyAndClose(value: Period) {
  emit('update:modelValue', value);
  isOpen.value = false;
}

function handleCancel() {
  isOpen.value = false;
}
</script>

<template>
  <UseTemplate>
    <DateSelectorContent
      :period="modelValue"
      :presets="presets"
      :earliest-date="earliestDate"
      :allowed-filter-modes="allowedFilterModes"
      :hide-header="dialogOnDesktop && !isMobile"
      :hide-cancel="dialogOnDesktop && !isMobile"
      @apply="applyAndClose"
      @cancel="handleCancel"
      @preset-apply="applyAndClose"
    />
  </UseTemplate>

  <!-- Mobile: Drawer -->
  <template v-if="isMobile">
    <Drawer v-model:open="isOpen">
      <DrawerTrigger as-child>
        <slot name="trigger" :trigger-text="triggerText" />
      </DrawerTrigger>
      <DrawerContent class="px-4 pb-4">
        <VisuallyHidden>
          <DrawerTitle>{{ t('common.dateSelector.simpleTitle') }}</DrawerTitle>
          <DrawerDescription>{{ t('common.dateSelector.simpleHint') }}</DrawerDescription>
        </VisuallyHidden>
        <div class="min-h-0 flex-1 overflow-hidden pt-3">
          <SlotContent />
        </div>
      </DrawerContent>
    </Drawer>
  </template>

  <!-- Dashboard uses a modal with proper focus/overlay; other pages keep their anchored popovers. -->
  <template v-else-if="dialogOnDesktop">
    <Dialog.Dialog v-model:open="isOpen">
      <Dialog.DialogTrigger as-child>
        <slot name="trigger" :trigger-text="triggerText" />
      </Dialog.DialogTrigger>
      <Dialog.DialogContent
        blur-overlay
        intrinsic-height-motion
        class="grid max-h-[min(90dvh,800px)] w-[calc(100vw-1.5rem)] max-w-3xl grid-rows-[auto_minmax(0,1fr)] gap-2 overflow-hidden p-4"
      >
        <Dialog.DialogTitle class="pr-12 text-base font-semibold">
          {{ t('common.dateSelector.simpleTitle') }}
        </Dialog.DialogTitle>
        <Dialog.DialogDescription class="sr-only">
          {{ t('common.dateSelector.currentMonth') }}
        </Dialog.DialogDescription>
        <div class="min-h-0 overflow-hidden">
          <SlotContent />
        </div>
      </Dialog.DialogContent>
    </Dialog.Dialog>
  </template>
  <!-- Desktop: Popover -->
  <template v-else>
    <Popover v-model:open="isOpen">
      <PopoverTrigger as-child>
        <slot name="trigger" :trigger-text="triggerText" />
      </PopoverTrigger>
      <PopoverContent
        :class="cn(['w-auto max-w-[calc(100vw-1rem)] p-4 md:min-w-150', popoverClassName])"
        align="center"
        side="bottom"
        :side-offset="8"
      >
        <SlotContent />
      </PopoverContent>
    </Popover>
  </template>
</template>
