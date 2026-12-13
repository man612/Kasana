<script setup lang="ts">
import LayoutCollapse from '@/components/common/layout-collapse.vue';
import { Button } from '@/components/lib/ui/button';
import { Card } from '@/components/lib/ui/card';
import type { AutomationConditions } from '@bt/shared/types';
import { ArrowRightIcon, ChevronDownIcon } from '@lucide/vue';
import { computed } from 'vue';

import AutomationChipTrack from './automation-chip-track.vue';
import type { AutomationChip } from './automation-chips';
import type { AutomationActionDraft } from './condition-registry';
import PreviewPanel from './preview-panel.vue';

const props = defineProps<{
  chips: { when: AutomationChip[]; then: AutomationChip[]; match: AutomationConditions['match'] };
  conditions: AutomationConditions;
  actions: AutomationActionDraft[];
  conditionsValid: boolean;
  previewOpen: boolean;
  previewId: string;
}>();
const emit = defineEmits<{ 'toggle-preview': [] }>();

const hasSentence = computed(() => props.chips.when.length > 0 && props.chips.then.length > 0);
</script>

<template>
  <LayoutCollapse :open="hasSentence">
    <div class="border-border bg-card flex flex-wrap items-center gap-x-2.5 gap-y-1.5 rounded-lg border px-3 py-2.5">
      <h2 class="w-full text-sm font-semibold">{{ $t('automations.guide.summaryTitle') }}</h2>
      <span class="text-muted-foreground text-xs font-semibold tracking-wider uppercase">
        {{ $t('automations.chips.when') }}
      </span>
      <AutomationChipTrack :chips="chips.when" variant="when" density="comfortable" :match="chips.match" />
      <template v-if="chips.then.length">
        <ArrowRightIcon class="text-muted-foreground size-3.5 shrink-0" />
        <span class="text-primary-text text-xs font-semibold tracking-wider uppercase">
          {{ $t('automations.chips.then') }}
        </span>
        <AutomationChipTrack :chips="chips.then" variant="then" density="comfortable" />
      </template>
    </div>
  </LayoutCollapse>

  <Card class="p-2">
    <Button
      type="button"
      variant="ghost"
      class="min-h-11 w-full justify-between text-left whitespace-normal"
      :aria-expanded="previewOpen"
      :aria-controls="previewId"
      @click="emit('toggle-preview')"
    >
      {{ $t('automations.editor.steps.preview') }}
      <ChevronDownIcon
        class="size-4 shrink-0 motion-safe:transition-transform"
        :class="previewOpen && 'rotate-180'"
        aria-hidden="true"
      />
    </Button>
    <LayoutCollapse :id="previewId" :open="previewOpen">
      <div class="p-2">
        <PreviewPanel
          :conditions="conditions"
          :actions="actions"
          :action-chips="chips.then"
          :disabled="!conditionsValid"
        />
      </div>
    </LayoutCollapse>
  </Card>
</template>
