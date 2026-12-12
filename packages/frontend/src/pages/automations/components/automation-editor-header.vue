<script setup lang="ts">
import LayoutCollapse from '@/components/common/layout-collapse.vue';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { ArrowLeftIcon, HistoryIcon } from '@lucide/vue';
import type { RouteLocationRaw } from 'vue-router';

import AutomationGuide from './automation-guide.vue';

defineProps<{
  isCreate: boolean;
  isDirty: boolean;
  showHistoryAction: boolean;
  backLabel: string;
  returnRoute: RouteLocationRaw;
  replaceBackNavigation: boolean;
}>();

const emit = defineEmits<{ 'apply-history': [] }>();
</script>

<template>
  <header
    class="border-border @container/editor-head grid shrink-0 grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-x-2 border-b px-3 py-2 md:px-6"
  >
    <DesktopOnlyTooltip :content="backLabel">
      <router-link :to="returnRoute" :replace="replaceBackNavigation" :aria-label="backLabel">
        <Button as="span" variant="ghost" size="icon" class="size-11">
          <ArrowLeftIcon class="size-4" aria-hidden="true" />
        </Button>
      </router-link>
    </DesktopOnlyTooltip>
    <div class="min-w-0">
      <h1 class="text-lg leading-tight font-bold tracking-tight md:text-2xl">
        {{ isCreate ? $t('automations.editor.titleNew') : $t('automations.editor.titleEdit') }}
      </h1>
    </div>

    <div class="ml-auto flex shrink-0 items-center gap-1">
      <DesktopOnlyTooltip
        v-if="showHistoryAction"
        :disabled="!isDirty"
        :content="$t('automations.applyToHistory.saveFirst')"
      >
        <span class="ml-auto inline-flex shrink-0">
          <Button
            variant="outline"
            size="sm"
            :disabled="isDirty"
            :aria-label="$t('automations.applyToHistory.trigger')"
            @click="emit('apply-history')"
          >
            <HistoryIcon class="size-4" />
            <span class="hidden @md/editor-head:inline">{{ $t('automations.applyToHistory.trigger') }}</span>
          </Button>
        </span>
      </DesktopOnlyTooltip>
      <AutomationGuide compact-trigger />
    </div>
    <div class="col-start-2 col-end-4">
      <p class="sr-only" role="status" aria-atomic="true">
        {{ isDirty ? $t('automations.editor.dirtyStatus') : '' }}
      </p>
      <LayoutCollapse :open="isDirty" aria-hidden="true">
        <p class="text-warning-text pb-1 text-xs wrap-anywhere">{{ $t('automations.editor.dirtyStatus') }}</p>
      </LayoutCollapse>
    </div>
  </header>
</template>
