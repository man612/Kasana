<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { SparklesIcon } from '@lucide/vue';
import { useI18n } from 'vue-i18n';

defineProps<{
  appliedPeriod?: { from: string; to: string };
  needsRefresh: boolean;
  pageLoadFailed: boolean;
  totalCount: number;
  showCompactRescan: boolean;
}>();

const emit = defineEmits<{
  'retry-page': [];
  'rescan-with-ai': [];
}>();

const { locale } = useI18n();
const formatScanDate = (date: string) =>
  new Date(date).toLocaleDateString(locale.value, {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  });
</script>

<template>
  <p v-if="appliedPeriod" class="text-muted-foreground border-b px-4 py-2 text-xs">
    {{
      $t('optimizations.transferSuggestions.appliedPeriod', {
        from: formatScanDate(appliedPeriod.from),
        to: formatScanDate(appliedPeriod.to),
      })
    }}
  </p>

  <p v-if="needsRefresh" class="text-warning-text border-b px-4 py-2 text-xs" role="status">
    {{ $t('optimizations.transferSuggestions.resultsNeedRefresh') }}
  </p>

  <div v-if="pageLoadFailed" class="flex shrink-0 flex-wrap items-center justify-between gap-2 border-b px-4 py-2">
    <p class="text-warning-text text-xs" role="status">
      {{ $t('optimizations.transferSuggestions.notifications.loadError') }}
    </p>
    <Button variant="outline" size="sm" class="min-h-11" @click="emit('retry-page')">
      {{ $t('common.actions.retry') }}
    </Button>
  </div>

  <div
    v-if="totalCount > 0"
    class="text-muted-foreground flex shrink-0 items-center justify-between gap-2 border-b px-4 py-2 text-sm"
  >
    <span>
      <span class="text-foreground font-semibold">{{ totalCount }}</span>
      {{ $t('optimizations.transferSuggestions.potentialTransfersFound') }}
    </span>
    <DesktopOnlyTooltip
      v-if="showCompactRescan"
      :content="$t('optimizations.transferSuggestions.aiReview.rescanHintTooltip')"
      content-class-name="max-w-xs"
    >
      <Button variant="ghost-primary" size="sm" class="-my-1 h-7 gap-1.5" @click="emit('rescan-with-ai')">
        <SparklesIcon class="size-3.5" />
        {{ $t('optimizations.transferSuggestions.aiReview.rescanHint') }}
      </Button>
    </DesktopOnlyTooltip>
  </div>
</template>
