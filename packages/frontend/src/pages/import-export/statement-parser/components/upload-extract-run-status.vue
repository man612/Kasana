<template>
  <div class="space-y-3">
    <div class="flex items-center gap-3">
      <div class="bg-muted h-2 flex-1 overflow-hidden rounded-full">
        <div
          class="bg-primary h-full rounded-full transition-all duration-300 ease-out"
          :style="{ width: `${extractionProgress}%` }"
        />
      </div>
      <span class="text-muted-foreground w-10 text-right text-sm font-medium"> {{ extractionProgress }}% </span>
    </div>
    <p class="text-muted-foreground text-center text-xs">
      <template v-if="extractingPosition">
        {{
          $t('pages.statementParser.uploadExtract.progressFile', {
            name: extractingPosition.name,
            current: extractingPosition.current,
            total: extractingPosition.total,
          })
        }}
      </template>
      <template v-else>{{ $t('pages.statementParser.uploadExtract.progressMessage') }}</template>
    </p>
  </div>
</template>

<script setup lang="ts">
import type { ExtractingDisplayPosition } from './upload-extract-run-status-model';

defineProps<{
  extractionProgress: number;
  extractingPosition: ExtractingDisplayPosition | null;
}>();
</script>
