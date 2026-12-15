<script lang="ts" setup>
import { CHART_TOOLTIP_SIZING_CLASS, CHART_TOOLTIP_SURFACE_CLASS } from '@/components/common/charts/chart-tooltip';
import ContextualHelp from '@/components/common/contextual-help.vue';
import * as Popover from '@/components/lib/ui/popover';
import * as Tooltip from '@/components/lib/ui/tooltip';
import { cn } from '@/lib/utils';
import { createReusableTemplate } from '@vueuse/core';
import { usePrimaryTouch } from '@/composable/use-primary-touch';
import { computed, ref, watch } from 'vue';

defineOptions({ inheritAttrs: false });

const [UseTemplate, SlotContent] = createReusableTemplate();
// Detect touch-primary devices (coarse pointer = finger/stylus)
const isTouch = usePrimaryTouch();

const props = withDefaults(
  defineProps<{
    content?: string;
    contentClassName?: string;
    delayDuration?: number;
    disabled?: boolean;
    /** `chart` swaps the popover surface for the shared chart-tooltip one, for data readouts. */
    variant?: 'default' | 'chart';
    /** Explanatory question-mark triggers open on click; decorative hover tooltips remain hover-only. */
    interaction?: 'hover' | 'click';
  }>(),
  { delayDuration: 850, variant: 'default' },
);

const contentClass = computed(() =>
  cn(props.variant === 'chart' && [CHART_TOOLTIP_SURFACE_CLASS, CHART_TOOLTIP_SIZING_CLASS], props.contentClassName),
);

// `disabled` closes the tooltip instead of unmounting it, so a focused trigger keeps focus.
const open = ref(false);
watch(
  () => props.disabled,
  (disabled) => {
    if (disabled) open.value = false;
  },
);
</script>

<template>
  <UseTemplate>
    <slot name="content">
      {{ content }}
    </slot>
  </UseTemplate>

  <ContextualHelp
    v-if="interaction === 'click'"
    :disabled="disabled"
    :compact="!$slots.content && (content?.length ?? 0) <= 140"
  >
    <template #trigger><slot /></template>
    <SlotContent />
  </ContextualHelp>

  <!-- Touch devices: Popover (tap to open) -->
  <template v-else-if="isTouch">
    <Popover.Popover :open="open" @update:open="(value) => (open = value && !disabled)">
      <Popover.PopoverTrigger as-child :class="$attrs.class">
        <slot />
      </Popover.PopoverTrigger>

      <Popover.PopoverContent :class="cn('w-max max-w-62.5 p-2 text-sm', contentClass)">
        <SlotContent />
      </Popover.PopoverContent>
    </Popover.Popover>
  </template>

  <!-- Non-touch devices: Tooltip (hover to show) -->
  <template v-else>
    <Tooltip.TooltipProvider :delay-duration="delayDuration">
      <Tooltip.Tooltip v-model:open="open" :disabled="disabled">
        <Tooltip.TooltipTrigger as-child :class="$attrs.class">
          <slot />
        </Tooltip.TooltipTrigger>

        <Tooltip.TooltipContent :class="contentClass">
          <SlotContent />
        </Tooltip.TooltipContent>
      </Tooltip.Tooltip>
    </Tooltip.TooltipProvider>
  </template>
</template>
