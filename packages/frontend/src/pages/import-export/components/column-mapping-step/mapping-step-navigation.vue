<template>
  <!-- detectDuplicates transport failure (network / 5xx). -->
  <Callout v-if="importStore.detectError" variant="destructive" class="mt-4" role="alert">
    <p>{{ importStore.detectError }}</p>
  </Callout>

  <!-- Footer -->
  <div
    class="border-border mt-6 flex flex-col gap-3 border-t pt-4 @2xl/csv-wizard:flex-row @2xl/csv-wizard:items-center @2xl/csv-wizard:justify-between"
  >
    <p v-if="!importStore.isMapStepValid" class="text-muted-foreground text-xs" aria-live="polite">
      {{ missingHint }}
    </p>
    <div class="flex justify-between gap-3 @2xl/csv-wizard:ml-auto">
      <UiButton variant="ghost" :disabled="isAdvancing" @click="importStore.goBack()">
        {{ $t('pages.importExport.mapColumns.back') }}
      </UiButton>
      <UiButton :disabled="!importStore.isMapStepValid || isAdvancing" @click="handleNext">
        <template v-if="isAdvancing">
          <LoaderIcon class="mr-2 size-4 animate-spin" />
          {{ $t('pages.importExport.columnMapping.detecting') }}
        </template>
        <template v-else>
          {{ $t('pages.importExport.mapColumns.next') }}
          <ChevronRightIcon class="ml-1.5 size-4" />
        </template>
      </UiButton>
    </div>
  </div>
</template>

<script setup lang="ts">
import UiButton from '@/components/lib/ui/button/Button.vue';
import { Callout } from '@/components/lib/ui/callout';
import { useImportExportStore } from '@/stores/import-export';
import { ChevronRightIcon, LoaderIcon } from '@lucide/vue';
import { computed } from 'vue';

defineProps<{ missingHint: string }>();

const importStore = useImportExportStore();
const isAdvancing = computed(() => importStore.isDetectingDuplicates);

const handleNext = async () => {
  // When a per-value method is active a Resolve step handles reconciliation,
  // so just advance; otherwise run duplicate detection (which advances to Review).
  if (importStore.needsAccountResolution || importStore.needsCategoriesResolveStep) {
    importStore.goNext();
    return;
  }
  try {
    await importStore.detectDuplicates();
  } catch {
    // Error captured in importStore.detectError and rendered in the Callout above.
  }
};
</script>
