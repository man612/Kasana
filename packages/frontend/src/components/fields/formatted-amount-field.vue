<template>
  <FieldLabel :label="label" :only-template="embedded || !!$slots['label-right'] || !!$slots['field-right']">
    <template v-if="$slots['label-right']" #label-right>
      <slot name="label-right" />
    </template>
    <div :class="$slots['field-right'] ? 'flex min-w-0 items-center gap-2' : 'contents'">
      <div class="relative min-w-0 flex-1" :class="centered && 'nx-centered-amount'">
        <span
          v-if="currencyCode === 'IDR' && !embedded"
          aria-hidden="true"
          :class="[disabled ? 'text-muted-foreground' : 'text-foreground', centered && 'nx-centered-currency']"
          class="pointer-events-none absolute inset-y-0 left-3 z-1 flex items-center text-sm font-semibold motion-safe:transition-colors motion-safe:duration-180"
        >
          Rp
        </span>
        <input
          ref="inputRef"
          :aria-label="$slots['field-right'] ? label : undefined"
          v-bind="$attrs"
          type="text"
          inputmode="decimal"
          :value="displayValue"
          :style="centered ? { width: `min(100%, ${Math.max(2, displayValue.length + 0.5)}ch)` } : undefined"
          :placeholder="placeholder ?? '0'"
          :disabled="disabled"
          :autofocus="autofocus"
          autocomplete="off"
          spellcheck="false"
          :class="
            cn(
              'border-input bg-input-background ring-offset-background placeholder:text-muted-foreground focus-visible:ring-ring disabled:bg-muted/55 disabled:text-muted-foreground flex h-11 w-full rounded-md border px-3 py-2 text-base tabular-nums focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:outline-hidden disabled:cursor-not-allowed motion-safe:transition-colors motion-safe:duration-180 md:h-9 md:text-sm',
              errorMessage && 'border-destructive',
              embedded &&
                'h-full border-0 bg-transparent px-2 focus-visible:ring-0 focus-visible:ring-offset-0 md:h-full',
              currencyCode === 'IDR' && !embedded && 'pl-10',
              $slots.iconTrailing && currencyCode !== 'IDR' && 'pr-14',
              ($attrs.class as string) ?? '',
            )
          "
          @input="onInput"
          @blur="emit('blur')"
        />
        <div
          v-if="$slots.iconTrailing && currencyCode !== 'IDR'"
          class="pointer-events-none absolute inset-y-0 right-2 flex items-center"
        >
          <slot name="iconTrailing" />
        </div>
      </div>
      <slot name="field-right" />
    </div>
    <FieldError :animated="animateError" :error-message="errorMessage" />
  </FieldLabel>
</template>

<script setup lang="ts">
import FieldError from '@/components/fields/components/field-error.vue';
import FieldLabel from '@/components/fields/components/field-label.vue';
import {cn} from '@/lib/utils';
import {useAmountInput,type AmountInputProps,type AmountInputEvents} from './use-amount-input';
const props=defineProps<AmountInputProps>();
const emit=defineEmits<AmountInputEvents>();
const {inputRef,displayValue,onInput,focus,select}=useAmountInput(props,emit);
defineExpose({focus,select});
</script>
