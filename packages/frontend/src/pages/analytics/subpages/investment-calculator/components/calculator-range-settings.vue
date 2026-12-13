<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/lib/ui/popover';
import { SlidersHorizontalIcon } from '@lucide/vue';

withDefaults(
  defineProps<{
    minimum: number;
    maximum: number;
    step: 'any' | '1';
    maxFloor?: 0 | 1;
  }>(),
  { maxFloor: 0 },
);

const emit = defineEmits<{
  minimumChange: [event: Event];
  maximumChange: [event: Event];
}>();

const compactInputClass =
  'h-7 w-24 rounded-md border border-input bg-transparent px-1.5 text-right text-sm outline-none transition-colors focus:ring-1 focus:ring-ring [appearance:textfield] [&::-webkit-inner-spin-button]:appearance-none [&::-webkit-outer-spin-button]:appearance-none';
</script>

<template>
  <Popover>
    <PopoverTrigger as-child>
      <Button variant="ghost" size="icon-sm">
        <SlidersHorizontalIcon class="text-muted-foreground size-3.5" />
      </Button>
    </PopoverTrigger>
    <PopoverContent class="w-44 space-y-2">
      <div class="flex items-center justify-between gap-2">
        <label class="text-muted-foreground text-xs font-medium">{{
          $t('analytics.investmentCalculator.rangeMin')
        }}</label>
        <input
          type="number"
          :step="step"
          min="0"
          :value="minimum"
          :class="compactInputClass"
          @change="emit('minimumChange', $event)"
        />
      </div>
      <div class="flex items-center justify-between gap-2">
        <label class="text-muted-foreground text-xs font-medium">{{
          $t('analytics.investmentCalculator.rangeMax')
        }}</label>
        <input
          type="number"
          :step="step"
          :min="maxFloor"
          :value="maximum"
          :class="compactInputClass"
          @change="emit('maximumChange', $event)"
        />
      </div>
    </PopoverContent>
  </Popover>
</template>
