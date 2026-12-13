<script setup lang="ts">
import type { PlaceResult } from '@/common/utils/nominatim';
import { Button } from '@/components/lib/ui/button';
import { cn } from '@/lib/utils';

defineProps<{
  searchResults: readonly PlaceResult[];
  hasSearchFailed: boolean;
  highlightedIndex: number;
}>();

const emit = defineEmits<{ highlight: [index: number]; pick: [place: PlaceResult] }>();
</script>

<template>
  <div
    id="location-search-results"
    role="listbox"
    class="bg-popover text-popover-foreground mt-1 overflow-hidden rounded-md border shadow-md"
  >
    <p v-if="hasSearchFailed" class="text-muted-foreground px-3 py-2 text-xs">
      {{ $t('dialogs.manageTransaction.form.location.picker.searchFailed') }}
    </p>
    <p v-else-if="!searchResults.length" class="text-muted-foreground px-3 py-2 text-xs">
      {{ $t('dialogs.manageTransaction.form.location.picker.noResults') }}
    </p>
    <Button
      v-for="(place, index) in searchResults"
      :id="`location-search-option-${index}`"
      :key="`${place.latitude}-${place.longitude}-${index}`"
      type="button"
      role="option"
      :aria-selected="index === highlightedIndex"
      variant="ghost"
      :class="
        cn(
          'h-auto w-full flex-col items-start gap-0 rounded-none px-3 py-2 text-left',
          index === highlightedIndex && 'bg-accent',
        )
      "
      @mouseenter="emit('highlight', index)"
      @click="emit('pick', place)"
    >
      <span class="w-full truncate text-sm font-medium">{{ place.label }}</span>
      <span class="text-muted-foreground w-full truncate text-xs">{{ place.secondary }}</span>
    </Button>
  </div>
</template>
