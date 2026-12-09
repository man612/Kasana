<script setup lang="ts">
import * as Dialog from '@/components/lib/ui/dialog';
import { ChevronRightIcon, PencilIcon } from '@lucide/vue';

// Keep the actual button inside DialogTrigger: Reka owns the trigger element and return focus.
defineProps<{
  label: string;
  iconOnly?: boolean;
  disabled?: boolean;
  required?: boolean;
  errorMessage?: string;
  fieldClass: string;
  fieldTestId?: string;
}>();
</script>

<template>
  <Dialog.DialogTrigger as-child>
    <button
      v-if="iconOnly"
      type="button"
      :disabled="disabled"
      :aria-label="label"
      :title="label"
      class="text-muted-foreground hover:text-foreground hover:bg-muted focus-visible:ring-ring flex size-8 items-center justify-center rounded-md transition-colors focus-visible:ring-2 disabled:opacity-50"
    >
      <PencilIcon class="size-3.5" />
    </button>
    <button
      v-else
      type="button"
      :disabled="disabled"
      :aria-label="label"
      :aria-invalid="Boolean(errorMessage)"
      :aria-required="required"
      :class="[fieldClass, errorMessage && 'border-destructive']"
      :data-testid="fieldTestId"
    >
      <slot />
      <ChevronRightIcon class="text-muted-foreground size-4 shrink-0" />
    </button>
  </Dialog.DialogTrigger>
</template>
