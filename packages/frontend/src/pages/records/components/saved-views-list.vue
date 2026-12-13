<template>
  <ScrollArea class="max-h-72" viewport-class="max-h-72">
    <p v-if="views.length === 0" class="text-muted-foreground px-2 py-3 text-center text-sm">
      {{ $t('transactions.savedViews.empty') }}
    </p>
    <div v-for="(view, index) in views" :key="view.id" class="flex items-center gap-1">
      <Button
        variant="ghost"
        size="sm"
        :class="
          cn('h-auto min-w-0 flex-1 justify-start gap-2 px-2 py-1.5 font-normal', view.id === activeId && 'bg-accent')
        "
        @click="emit('apply', view)"
      >
        <CheckIcon :class="cn('size-4 shrink-0', view.id === activeId ? 'opacity-100' : 'opacity-0')" />
        <span class="flex min-w-0 flex-1 flex-col text-left">
          <span class="truncate">{{ view.name }}</span>
          <span class="text-muted-foreground truncate text-xs">{{ summaries[index] }}</span>
        </span>
        <span v-if="counts[index]?.isLoading" class="bg-muted h-4 w-7 shrink-0 animate-pulse rounded-full" />
        <span
          v-else-if="counts[index]?.data"
          class="bg-muted text-muted-foreground shrink-0 rounded-full px-2 text-xs tabular-nums"
        >
          {{ counts[index]?.data?.count }}
        </span>
      </Button>

      <DesktopOnlyTooltip :content="$t('transactions.savedViews.actions')">
        <span class="inline-flex">
          <Popover>
            <PopoverTrigger as-child>
              <Button variant="ghost" size="icon-sm" :aria-label="$t('transactions.savedViews.actions')">
                <EllipsisIcon class="size-4" />
              </Button>
            </PopoverTrigger>
            <PopoverContent align="end" class="flex w-44 flex-col p-1">
              <Button variant="ghost" size="sm" class="justify-start font-normal" @click="emit('rename', view)">
                <PencilIcon class="size-4" />
                {{ $t('transactions.savedViews.rename') }}
              </Button>
              <Button
                variant="ghost"
                size="sm"
                class="justify-start font-normal"
                :disabled="index === 0 || isPatching"
                @click="emit('move', { index, offset: -1 })"
              >
                <ArrowUpIcon class="size-4" />
                {{ $t('transactions.savedViews.moveUp') }}
              </Button>
              <Button
                variant="ghost"
                size="sm"
                class="justify-start font-normal"
                :disabled="index === views.length - 1 || isPatching"
                @click="emit('move', { index, offset: 1 })"
              >
                <ArrowDownIcon class="size-4" />
                {{ $t('transactions.savedViews.moveDown') }}
              </Button>
              <Button
                variant="ghost-destructive"
                size="sm"
                class="justify-start font-normal"
                @click="emit('delete', view)"
              >
                <Trash2Icon class="size-4" />
                {{ $t('common.actions.delete') }}
              </Button>
            </PopoverContent>
          </Popover>
        </span>
      </DesktopOnlyTooltip>
    </div>
  </ScrollArea>
</template>

<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/lib/ui/popover';
import { ScrollArea } from '@/components/lib/ui/scroll-area';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import type { FiltersStruct } from '@/components/records-filters/const';
import { FILTER_REGISTRY, type FilterKey } from '@/components/records-filters/filter-registry';
import { cn } from '@/lib/utils';
import type { SavedTransactionView } from '@bt/shared/types';
import { ArrowDownIcon, ArrowUpIcon, CheckIcon, EllipsisIcon, PencilIcon, Trash2Icon } from '@lucide/vue';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

const props = defineProps<{
  views: SavedTransactionView[];
  resolvedViews: { filters: FiltersStruct }[];
  counts: { isLoading: boolean; data?: { count: number } }[];
  activeId?: string;
  isPatching: boolean;
}>();

const emit = defineEmits<{
  apply: [view: SavedTransactionView];
  rename: [view: SavedTransactionView];
  move: [action: { index: number; offset: -1 | 1 }];
  delete: [view: SavedTransactionView];
}>();

const { t } = useI18n();

const presetLabels = computed(() => ({
  thisMonth: t('transactions.filters.dateRange.presets.thisMonth'),
  last3Months: t('transactions.filters.dateRange.presets.last3Months'),
  last6Months: t('transactions.filters.dateRange.presets.last6Months'),
  last12Months: t('transactions.filters.dateRange.presets.last12Months'),
}));

const summaries = computed(() =>
  props.views.map((view, index) => {
    // A preset range is named on its own, so it is not counted as a filter.
    const filtersCount = (Object.keys(FILTER_REGISTRY) as FilterKey[]).filter(
      (key) =>
        !(key === 'date' && view.datePreset) && FILTER_REGISTRY[key].isActive(props.resolvedViews[index]!.filters),
    ).length;

    return [
      view.datePreset && presetLabels.value[view.datePreset],
      filtersCount > 0 && t('transactions.savedViews.filtersCount', filtersCount),
    ]
      .filter(Boolean)
      .join(' · ');
  }),
);
</script>
