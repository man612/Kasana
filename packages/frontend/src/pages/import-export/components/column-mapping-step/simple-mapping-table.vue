<template>
  <h3 class="mb-2 text-sm font-semibold">{{ $t('pages.importExport.mapColumns.columnsTitle') }}</h3>
  <MappingTable
    :columns="simpleColumns"
    :items="simpleRows"
    :row-key="(row) => row.id"
    :is-row-expanded="(row) => row.id === 'date' && !!row.value"
    :get-row-class="(row) => (row.status === 'needs-attention' ? 'bg-warning/10' : '')"
    class="mb-6"
  >
    <template #cell:status="{ item }">
      <StatusIndicator :status="item.status" size="sm" />
    </template>

    <template #cell:field="{ item }">
      <span class="font-medium">{{ item.label }}</span>
      <span v-if="item.required" class="text-destructive-text" aria-hidden="true">&nbsp;*</span>
      <span v-else class="text-muted-foreground ml-1 text-xs">
        {{ $t('pages.importExport.mapColumns.optionalSuffix') }}
      </span>
    </template>

    <template #cell:column="{ item }">
      <CellColumnSelect
        :model-value="item.value"
        :headers="importStore.csvHeaders"
        :used-by-others="usedByOthers(item.id)"
        :required="item.required"
        clearable
        :placeholder="
          item.required
            ? $t('pages.importExport.mapColumns.choosePlaceholder')
            : $t('pages.importExport.common.noneOptional')
        "
        @update:model-value="item.onChange"
      />
    </template>

    <template #cell:example="{ item }">
      <span class="text-muted-foreground truncate">{{ exampleData(item.value) }}</span>
    </template>

    <!-- Forced date-format confirmation, always visible under a mapped Date row -->
    <template #expansion="{ item }">
      <DateFormatExpansion v-if="item.id === 'date'" />
    </template>
  </MappingTable>
</template>

<script setup lang="ts">
import { MappingTable, type MappingTableColumn } from '@/components/lib/ui/mapping-table';
import { StatusIndicator } from '@/components/lib/ui/status-indicator';
import { useImportExportStore } from '@/stores/import-export';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import CellColumnSelect from './cell-column-select.vue';
import DateFormatExpansion from './date-format-expansion.vue';
import { type MapRowStatus, deriveMapRowStatus } from './map-row-status';
import type { SimpleColumnField } from './use-mapping-column-claims';

defineProps<{
  usedByOthers: (field: SimpleColumnField) => string[];
}>();

const { t } = useI18n();
const importStore = useImportExportStore();
const m = computed(() => importStore.columnMapping);
const MAX_EXAMPLE_VALUES = 2;

/** First couple of non-empty sample cells for a column, joined for the example cell. */
const exampleData = (column: string | null): string => {
  if (!column) return '—';
  const samples: string[] = [];
  for (const row of importStore.csvPreview) {
    const value = row[column];
    if (value !== undefined && value !== '') samples.push(value);
    if (samples.length >= MAX_EXAMPLE_VALUES) break;
  }
  return samples.length > 0 ? samples.join(' · ') : '—';
};

const simpleColumns: MappingTableColumn[] = [
  { key: 'status', label: '', width: '36px', hideLabelInCard: true, cardHeader: true },
  { key: 'field', label: t('pages.importExport.mapColumns.fieldHeader'), width: '160px', cardHeader: true },
  { key: 'column', label: t('pages.importExport.mapColumns.csvColumnHeader'), width: 'minmax(0,1fr)' },
  { key: 'example', label: t('pages.importExport.mapColumns.exampleHeader'), width: 'minmax(0,1fr)' },
];

interface SimpleRow {
  id: SimpleColumnField;
  label: string;
  required: boolean;
  value: string | null;
  status: MapRowStatus;
  onChange: (value: string | null) => void;
}

const simpleRows = computed<SimpleRow[]>(() => [
  {
    id: 'date',
    label: t('pages.importExport.mapColumns.fields.date'),
    required: true,
    // The Date row counts as filled only once the day/month order is confirmed
    // too, so the row stays flagged until the expansion's pick is made.
    value: m.value.date,
    status: deriveMapRowStatus({
      hasValue: !!m.value.date && !!m.value.dateFieldOrder,
      required: true,
      match: importStore.columnMatch?.date ?? null,
    }),
    onChange: (value) => {
      // A different column's cells may follow a different day/month order —
      // the user must confirm the format again.
      if (value !== importStore.columnMapping.date) {
        importStore.columnMapping.dateFieldOrder = null;
      }
      importStore.columnMapping.date = value;
    },
  },
  {
    id: 'amount',
    label: t('pages.importExport.mapColumns.fields.amount'),
    required: true,
    value: m.value.amount,
    status: deriveMapRowStatus({
      hasValue: !!m.value.amount,
      required: true,
      match: importStore.columnMatch?.amount ?? null,
    }),
    onChange: (value) => {
      importStore.columnMapping.amount = value;
    },
  },
  {
    id: 'description',
    label: t('pages.importExport.mapColumns.fields.description'),
    required: false,
    value: m.value.description,
    status: deriveMapRowStatus({
      hasValue: !!m.value.description,
      required: false,
      match: importStore.columnMatch?.description ?? null,
    }),
    onChange: (value) => {
      importStore.columnMapping.description = value;
    },
  },
  {
    id: 'payee',
    label: t('pages.importExport.mapColumns.fields.payee'),
    required: false,
    value: m.value.payee,
    status: deriveMapRowStatus({
      hasValue: !!m.value.payee,
      required: false,
      match: importStore.columnMatch?.payee ?? null,
    }),
    onChange: (value) => {
      importStore.columnMapping.payee = value;
    },
  },
]);
</script>
