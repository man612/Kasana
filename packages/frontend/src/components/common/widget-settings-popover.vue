<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/lib/ui/popover';
import { SettingsIcon } from '@lucide/vue';

// Undefined leaves the primitive uncontrolled (e.g. goals); exclusions controls it before opening its dialog.
defineProps({ open: { type: Boolean, default: undefined }, triggerTestId: String });
const emit = defineEmits<{ 'update:open': [value: boolean] }>();
</script>

<template>
  <Popover :open="open" @update:open="emit('update:open', $event)">
    <PopoverTrigger as-child>
      <Button size="icon-sm" variant="ghost" :aria-label="$t('common.actions.settings')" :data-testid="triggerTestId">
        <SettingsIcon class="text-muted-foreground size-4" />
      </Button>
    </PopoverTrigger>
    <PopoverContent dim-backdrop class="w-72 overflow-hidden p-0" align="end">
      <header class="border-b px-3 py-2 text-sm font-medium">{{ $t('common.actions.settings') }}</header>
      <slot />
    </PopoverContent>
  </Popover>
</template>
