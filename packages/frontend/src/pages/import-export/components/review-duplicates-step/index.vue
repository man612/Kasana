<template>
  <div class="space-y-6">
    <!-- Detection loading skeleton -->
    <template v-if="store.isDetectingDuplicates">
      <div class="@container/stat-row grid gap-3">
        <div class="grid grid-cols-2 gap-3 @sm/stat-row:grid-cols-4">
          <div v-for="i in 4" :key="i" class="bg-muted/40 border-border h-16 animate-pulse rounded-lg border p-3" />
        </div>
      </div>
      <div class="bg-muted/40 border-border h-40 animate-pulse rounded-lg border" />
    </template>

    <!-- Detection error -->
    <Callout v-else-if="store.detectError" variant="destructive" role="alert">
      <p>{{ store.detectError }}</p>
    </Callout>

    <template v-else-if="store.hasCurrentReview">
      <!-- Summary stat cards — 4-up, container-query grid -->
      <div class="@container/stat-row">
        <div class="grid grid-cols-2 gap-3 @sm/stat-row:grid-cols-4">
          <StatCard
            :label="$t('pages.importExport.csvImport.review.totalRows')"
            :value="store.importSummary.totalRows"
            variant="neutral"
          />
          <StatCard
            :label="$t('pages.importExport.csvImport.review.validRows')"
            :value="store.importSummary.validRows"
            variant="success"
          />
          <StatCard
            :label="$t('pages.importExport.csvImport.review.invalidRows')"
            :value="store.importSummary.invalidRows"
            variant="destructive"
          />
          <StatCard
            :label="$t('pages.importExport.csvImport.review.duplicates')"
            :value="store.importSummary.duplicates"
            variant="warning"
          />
        </div>
      </div>

      <RecalculateBalanceToggle
        v-model="store.recalculateBalance"
        :settings-loading="store.recalculateBalanceSettingLoading"
        :settings-load-failed="store.recalculateBalanceSettingLoadFailed"
      />

      <!-- Invalid rows table -->
      <InvalidRowsReview
        v-if="store.invalidRows.length > 0"
        :rows="store.invalidRows"
        :columns="invalidRowsColumns"
        :expanded-rows="expandedRows"
        @toggle="toggleExpand"
      />

      <!-- Duplicates table -->
      <section v-if="store.duplicates.length > 0" aria-labelledby="duplicates-heading">
        <h3 id="duplicates-heading" class="text-warning-text mb-1 text-sm font-semibold">
          {{
            $t('pages.importExport.csvImport.review.duplicatesTitle', {
              count: store.duplicates.length,
            })
          }}
        </h3>
        <p class="text-muted-foreground mb-3 text-xs">
          {{ $t('pages.importExport.csvImport.review.duplicatesHint') }}
          <DocsLink path="/import/import-from-csv/#how-duplicates-are-detected" />
        </p>

        <DuplicatesTable
          :duplicates="store.duplicates"
          :unmarked-indices="store.unmarkedDuplicateIndices"
          @toggle="store.toggleDuplicateUnmark"
        />
      </section>

      <!-- Unpriceable rows callout -->
      <section v-if="store.unpriceableRows.length > 0" aria-labelledby="unpriceable-heading">
        <Callout variant="warning" role="alert">
          <div class="flex-1 space-y-3">
            <div>
              <p id="unpriceable-heading" class="font-medium">
                {{
                  $t('pages.importExport.csvImport.review.unpriceableTitle', {
                    count: store.unpriceableRows.length,
                  })
                }}
              </p>
              <p class="mt-1 text-xs opacity-80">
                {{ $t('pages.importExport.csvImport.review.unpriceableDescription') }}
              </p>
            </div>

            <!-- Compact currency list -->
            <div class="flex flex-wrap gap-1.5">
              <span
                v-for="row in store.unpriceableRows"
                :key="row.rowIndex"
                class="bg-warning/10 border-warning/20 text-warning-text rounded border px-2 py-0.5 font-mono text-xs"
              >
                #{{ row.rowIndex }} · {{ row.currencyCode }}
              </span>
            </div>

            <!-- Skip-or-abort choice inline with the callout -->
            <div class="flex flex-wrap gap-2">
              <UiButton variant="default" size="sm" :disabled="store.isExecuting" @click="handleSkipAndImport">
                {{ $t('pages.importExport.csvImport.review.skipAndImport') }}
              </UiButton>
              <UiButton variant="outline" size="sm" @click="store.goBack()">
                {{ $t('pages.importExport.csvImport.review.cancelImport') }}
              </UiButton>
            </div>
          </div>
        </Callout>
      </section>

      <!-- Import summary line -->
      <div
        v-if="store.unpriceableRows.length === 0"
        class="bg-muted/30 border-border rounded-lg border px-4 py-3"
        aria-live="polite"
      >
        <p class="text-sm">
          <span class="text-success-text font-semibold">{{ store.importSummary.willImport }}</span>
          {{ $t('pages.importExport.csvImport.review.willBeImported') }}

          <template v-if="store.importSummary.invalidRows > 0">
            · <span class="text-destructive-text font-semibold">{{ store.importSummary.invalidRows }}</span>
            {{ $t('pages.importExport.csvImport.review.invalidWillBeSkipped') }}
          </template>

          <template v-if="store.importSummary.duplicates > 0">
            · <span class="text-warning-text font-semibold">{{ store.importSummary.duplicates }}</span>
            {{ $t('pages.importExport.csvImport.review.duplicatesWillBeSkipped') }}
          </template>
        </p>
      </div>

      <!-- Import error callout (execute-import enqueue failure) -->
      <Callout v-if="store.executeError" variant="destructive" role="alert">
        <p>{{ store.executeError }}</p>
      </Callout>

      <!-- Footer actions — hidden when the unpriceable consent panel is active (it has its own buttons) -->
      <div v-if="store.unpriceableRows.length === 0" class="flex items-center justify-between gap-3 pt-2">
        <UiButton variant="ghost" @click="store.goBack()">
          <ChevronLeftIcon class="mr-1.5 size-4" />
          {{ $t('pages.importExport.csvImport.review.backToMapping') }}
        </UiButton>

        <UiButton :disabled="store.importSummary.willImport === 0 || store.isExecuting" @click="handleExecuteImport">
          <template v-if="store.isExecuting">
            <LoaderCircleIcon class="mr-1.5 size-4 animate-spin" />
            {{ $t('pages.importExport.csvImport.review.importing') }}
          </template>
          <template v-else>
            {{
              $t('pages.importExport.csvImport.review.importButton', {
                count: store.importSummary.willImport,
              })
            }}
            <ChevronRightIcon class="ml-1.5 size-4" />
          </template>
        </UiButton>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import DocsLink from '@/components/common/docs-link.vue';
import UiButton from '@/components/lib/ui/button/Button.vue';
import { Callout } from '@/components/lib/ui/callout';
import type { MappingTableColumn } from '@/components/lib/ui/mapping-table';
import { StatCard } from '@/components/lib/ui/stat-card';
import RecalculateBalanceToggle from '@/pages/import-export/components/recalculate-balance-toggle.vue';
import { useImportExportStore } from '@/stores/import-export';
import { ChevronLeftIcon, ChevronRightIcon, LoaderCircleIcon } from '@lucide/vue';
import { onMounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';

import DuplicatesTable from './duplicates-table.vue';
import InvalidRowsReview from './invalid-rows-review.vue';

const { t } = useI18n();

const store = useImportExportStore();

// A successful empty result is still a completed review. Only a missing
// current review needs detection on mount.
onMounted(async () => {
  if (!store.hasCurrentReview && !store.isDetectingDuplicates) {
    try {
      await store.detectDuplicates();
    } catch {
      // Error is stored in store.detectError and rendered via Callout.
    }
  }
});

// --- Expanded row state for invalid rows ---
const expandedRows = ref<Set<number>>(new Set());

const toggleExpand = (index: number) => {
  if (expandedRows.value.has(index)) {
    expandedRows.value.delete(index);
  } else {
    expandedRows.value.add(index);
  }
};

// --- Column definitions ---
const invalidRowsColumns: MappingTableColumn[] = [
  { key: 'row', label: t('pages.importExport.csvImport.review.rowNumber'), width: '48px' },
  { key: 'problem', label: t('pages.importExport.csvImport.review.errors'), width: 'minmax(0,1.4fr)' },
  { key: 'data', label: t('pages.importExport.csvImport.review.rawData'), width: 'minmax(0,2fr)' },
];

// --- Actions ---

// executeImport enqueues the async job and resolves once it's accepted (or sets
// store.executeError and returns on enqueue failure), so no try/catch is needed:
// any error surfaces via the executeError callout below.
const handleExecuteImport = async () => {
  if (!store.hasCurrentReview || store.currentStepKey !== 'review') return;
  await store.executeImport();
};

const handleSkipAndImport = async () => {
  if (!store.hasCurrentReview || store.currentStepKey !== 'review') return;
  const skipUnpriceableIndices = store.unpriceableRows.map((r) => r.rowIndex);
  await store.executeImport({ skipUnpriceableIndices });
};
</script>
