<template>
  <div class="bg-card rounded-lg border p-4 sm:p-6">
    <div class="mb-4">
      <h2 class="text-lg font-semibold">{{ $t('pages.importExport.columnMapping.stepTitle') }}</h2>
      <p class="text-muted-foreground text-sm">
        {{ $t('pages.importExport.columnMapping.description') }}
        <DocsLink path="/import/import-from-csv/#map-columns" />
      </p>
    </div>

    <!-- File info -->
    <p class="text-muted-foreground mb-6 text-xs">
      {{ $t('pages.importExport.columnMapping.file') }}:
      <span class="text-foreground font-medium">{{ fileLabel }}</span>
      <span class="mx-1.5">·</span>
      {{ $t('pages.importExport.columnMapping.totalRows') }}: {{ importStore.totalRows }}
      <span class="mx-1.5">·</span>
      {{ $t('pages.importExport.columnMapping.delimiter') }}: "{{ importStore.detectedDelimiter }}"
    </p>

    <SimpleMappingTable :used-by-others="usedByOthers" />
    <AssignmentMappingTable
      :assignment-statuses="assignmentStatuses"
      :column-by-field="columnByField"
      :used-by-others="usedByOthers"
    />
    <MappingStepNavigation :missing-hint="missingHint" />
  </div>
</template>

<script setup lang="ts">
import DocsLink from '@/components/common/docs-link.vue';
import { useImportExportStore } from '@/stores/import-export';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import AssignmentMappingTable from './assignment-mapping-table.vue';
import MappingStepNavigation from './mapping-step-navigation.vue';
import SimpleMappingTable from './simple-mapping-table.vue';
import { useColumnMappingGuidance } from './use-column-mapping-guidance';
import { useMappingColumnClaims } from './use-mapping-column-claims';

const { t } = useI18n();
const importStore = useImportExportStore();
const { columnByField, usedByOthers } = useMappingColumnClaims(importStore);
const { assignmentStatuses, missingHint } = useColumnMappingGuidance(importStore);
/** Single file → its name; several files → a "N files" count (they were merged into one). */
const fileLabel = computed(() => {
  const files = importStore.uploadedFiles;
  if (files.length === 1) return files[0]!.name;
  return t('pages.importExport.csvImport.columnMapping.filesCount', { count: files.length }, files.length);
});
</script>
