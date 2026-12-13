<script setup lang="ts">
import SlidingPanels from '@/components/common/sliding-panels.vue';
import { Button } from '@/components/lib/ui/button';
import { Separator } from '@/components/lib/ui/separator';
import { Switch } from '@/components/lib/ui/switch';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import IncludePlannedMenuItem from '@/components/widgets/components/include-planned-menu-item.vue';
import { ArrowLeftIcon, CheckIcon, ChevronRightIcon, PlusIcon } from '@lucide/vue';
import { useI18n } from 'vue-i18n';

import { CATEGORY_SORT_LABELS, CATEGORY_SORT_OPTIONS, type CategorySort } from './sort-category-rows';

defineProps<{ canAddCategory: boolean; isCustomizing: boolean; showTrend: boolean; sortBy: CategorySort }>();
const view = defineModel<'main' | 'sort'>('view', { required: true });
const emit = defineEmits<{
  'add-category': [];
  'select-sort': [value: CategorySort];
  'set-show-trend': [value: boolean];
}>();
const { t } = useI18n();
</script>

<template>
  <SlidingPanels :model-value="view" :panels="['main', 'sort']">
    <template #main>
      <header class="border-b px-3 py-2 text-sm font-medium">{{ t('common.actions.settings') }}</header>
      <template v-if="canAddCategory">
        <div class="flex flex-col p-2">
          <button
            type="button"
            data-testid="cst-settings-add-category"
            class="hover:bg-accent flex w-full items-center gap-2 rounded-md px-2 py-2 text-left text-sm font-medium transition-colors"
            @click="emit('add-category')"
          >
            <PlusIcon class="text-muted-foreground size-4" />
            {{ t('dashboard.widgets.categoryTracker.addCategory') }}
          </button>
        </div>
        <Separator />
      </template>
      <div class="flex flex-col p-2">
        <button
          v-if="!isCustomizing"
          type="button"
          data-testid="cst-settings-sort"
          class="hover:bg-accent flex items-center justify-between gap-2 rounded-md px-2 py-2 text-left transition-colors"
          @click="view = 'sort'"
        >
          <span class="flex flex-col">
            <span class="text-sm font-medium">{{ t('dashboard.widgets.categoryTracker.sort.title') }}</span>
            <span class="text-muted-foreground text-xs">{{ t(CATEGORY_SORT_LABELS[sortBy]) }}</span>
          </span>
          <ChevronRightIcon class="text-muted-foreground size-4" />
        </button>
        <div class="flex items-center justify-between gap-2 rounded-md px-2 py-2">
          <span class="text-sm font-medium">{{ t('dashboard.widgets.categoryTracker.showTrend') }}</span>
          <Switch
            class="shrink-0"
            :model-value="showTrend"
            :aria-label="t('dashboard.widgets.categoryTracker.showTrend')"
            data-testid="cst-show-trend-switch"
            @update:model-value="(value: boolean) => emit('set-show-trend', value)"
          />
        </div>
        <IncludePlannedMenuItem test-id-prefix="cst" />
      </div>
    </template>

    <template #sort>
      <header class="flex items-center gap-2 border-b px-2 py-2">
        <DesktopOnlyTooltip :content="t('common.actions.back')">
          <Button
            size="icon-sm"
            variant="ghost"
            type="button"
            :aria-label="t('common.actions.back')"
            @click="view = 'main'"
          >
            <ArrowLeftIcon class="size-4" />
          </Button>
        </DesktopOnlyTooltip>
        <span class="text-sm font-medium">{{ t('dashboard.widgets.categoryTracker.sort.title') }}</span>
      </header>
      <div class="flex flex-col p-2">
        <button
          v-for="option in CATEGORY_SORT_OPTIONS"
          :key="option"
          type="button"
          :data-testid="`cst-sort-${option}`"
          class="hover:bg-accent flex items-center justify-between gap-2 rounded-md px-2 py-2 text-left transition-colors"
          @click="emit('select-sort', option)"
        >
          <span class="text-sm">{{ t(CATEGORY_SORT_LABELS[option]) }}</span>
          <CheckIcon v-if="sortBy === option" class="text-primary-text size-4" />
        </button>
      </div>
    </template>
  </SlidingPanels>
</template>
