<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Card } from '@/components/lib/ui/card';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import type { FiltersStruct } from '@/components/records-filters/const';
import FiltersDialog from '@/components/records-filters/filters-dialog.vue';
import FiltersPanel from '@/components/records-filters/index.vue';
import { Minimize2Icon } from '@lucide/vue';

import FiltersToolbar from './filters-toolbar.vue';

defineProps<{
  isMobileMode: boolean;
  isTouchPointer: boolean;
  isResetButtonDisabled: boolean;
  isAnyFiltersApplied: boolean;
}>();

const filters = defineModel<FiltersStruct>('filters', { required: true });
const isFiltersDialogOpen = defineModel<boolean>('filtersDialogOpen', { required: true });
const emit = defineEmits<{ exit: []; resetFilters: [] }>();
</script>

<template>
  <!-- Desktop focus mode keeps the inline filter row from the regular
       table view; the exit button slots in alongside the other actions
       so the layout matches what's familiar. -->
  <Card v-if="!isMobileMode" class="shrink-0">
    <FiltersToolbar
      v-model:filters="filters"
      :is-reset-button-disabled="isResetButtonDisabled"
      @reset-filters="emit('resetFilters')"
    >
      <template #actions>
        <slot name="table-settings" />
        <DesktopOnlyTooltip :content="$t('transactions.table.fullscreen.exit')">
          <Button
            variant="secondary"
            :size="isTouchPointer ? 'icon' : 'sm'"
            :aria-label="$t('transactions.table.fullscreen.exit')"
            @click="emit('exit')"
          >
            <template v-if="isTouchPointer">
              <Minimize2Icon class="size-4" />
            </template>
            <template v-else>
              <!-- Hint that the focus mode is Esc-dismissable; styled
                   like a physical key cap to read as a keyboard shortcut. -->
              <kbd
                class="bg-muted text-muted-foreground border-border inline-flex h-5 items-center rounded border px-1.5 font-mono text-xs"
              >
                Esc
              </kbd>
              {{ $t('common.ui.close') }}
            </template>
          </Button>
        </DesktopOnlyTooltip>
      </template>
    </FiltersToolbar>
  </Card>

  <div v-else class="flex shrink-0 items-center justify-between gap-2">
    <Button variant="ghost" size="sm" @click="emit('exit')">
      <Minimize2Icon class="size-4" />
      {{ $t('transactions.table.fullscreen.exit') }}
    </Button>

    <div class="flex items-center gap-2">
      <slot name="table-settings" />
      <FiltersDialog v-model:open="isFiltersDialogOpen" :is-any-filters-applied="isAnyFiltersApplied">
        <FiltersPanel
          v-model:filters="filters"
          :is-reset-button-disabled="isResetButtonDisabled"
          :is-filters-out-of-sync="false"
          @reset-filters="emit('resetFilters')"
        />
      </FiltersDialog>
    </div>
  </div>
</template>
