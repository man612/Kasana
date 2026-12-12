<script setup lang="ts">
import { MappingTable, type MappingTableColumn } from '@/components/lib/ui/mapping-table';
import { StatusIndicator } from '@/components/lib/ui/status-indicator';
import type { InvalidRow } from '@bt/shared/types';

defineProps<{
  rows: InvalidRow[];
  columns: MappingTableColumn[];
  expandedRows: ReadonlySet<number>;
}>();
const emit = defineEmits<{ toggle: [index: number] }>();

/**
 * Builds a compact one-line summary from a raw CSV row for the invalid-rows
 * table Data cell. Shows description, amount, and date if present; falls back
 * to the first few key→value pairs.
 */
const compactRowSummary = (rawData: InvalidRow['rawData']): string => {
  const PREFERRED_KEYS = ['description', 'desc', 'note', 'memo', 'amount', 'date', 'transaction_date'];
  const parts: string[] = [];

  for (const key of PREFERRED_KEYS) {
    const val = rawData[key];
    if (val != null && val !== '') {
      parts.push(val);
      if (parts.length >= 3) break;
    }
  }

  if (parts.length === 0) {
    // No preferred keys found — use first few available values
    for (const val of Object.values(rawData)) {
      if (val != null && val !== '') {
        parts.push(val);
        if (parts.length >= 3) break;
      }
    }
  }

  return parts.join(' · ') || '—';
};
</script>

<template>
  <section aria-labelledby="invalid-rows-heading">
    <h3 id="invalid-rows-heading" class="text-destructive-text mb-3 text-sm font-semibold">
      {{ $t('pages.importExport.csvImport.review.invalidRowsTitle') }}
    </h3>
    <MappingTable :columns="columns" :items="rows" :row-key="(row) => row.rowIndex">
      <template #cell:row="{ item }">
        <span class="text-muted-foreground font-mono text-xs">#{{ item.rowIndex }}</span>
      </template>

      <template #cell:problem="{ item }">
        <div class="flex flex-col gap-1">
          <div v-for="(err, idx) in item.errors" :key="idx" class="flex items-start gap-1.5">
            <StatusIndicator status="invalid" size="xs" class="mt-px shrink-0" />
            <span class="text-destructive-text text-xs leading-snug">{{ err }}</span>
          </div>
        </div>
      </template>

      <template #cell:data="{ item, index }">
        <div class="min-w-0 text-xs">
          <!-- Compact summary: description + amount side by side -->
          <p class="text-muted-foreground truncate">
            {{ compactRowSummary(item.rawData) }}
          </p>
          <!-- Expand toggle -->
          <button
            type="button"
            class="text-primary-text/80 hover:text-primary-text mt-1 text-xs underline-offset-2 hover:underline"
            @click="emit('toggle', index)"
          >
            {{
              expandedRows.has(index)
                ? $t('pages.importExport.csvImport.review.collapse')
                : $t('pages.importExport.csvImport.review.expand')
            }}
          </button>
          <!-- Full raw data (expanded) -->
          <pre
            v-if="expandedRows.has(index)"
            class="bg-muted/40 border-border mt-2 overflow-x-auto rounded border p-2 text-xs leading-relaxed break-all whitespace-pre-wrap"
            >{{ JSON.stringify(item.rawData, null, 2) }}</pre
          >
        </div>
      </template>

      <template #empty>
        {{ $t('pages.importExport.csvImport.review.noInvalidRows') }}
      </template>
    </MappingTable>
  </section>
</template>
