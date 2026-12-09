<template>
  <div class="space-y-6">
    <div v-if="!progress">
      <p class="text-muted-foreground text-sm">
        {{ $t('pages.importExport.budgetBakersWalletImport.execute.starting') }}
      </p>
    </div>

    <div v-else class="space-y-4">
      <div>
        <div class="mb-1 flex items-baseline justify-between text-sm">
          <span class="font-medium">{{ statusLabel }}</span>
          <span class="text-muted-foreground">
            {{
              $t('pages.importExport.budgetBakersWalletImport.execute.progressCount', {
                processed: progress.processedCount,
                total: progress.totalCount || '?',
              })
            }}
          </span>
        </div>
        <div class="bg-muted h-2 w-full overflow-hidden rounded-full">
          <div class="bg-primary h-full transition-[width] duration-300" :style="{ width: progressPercent + '%' }" />
        </div>
      </div>

      <Callout v-if="failureMessage !== null" variant="destructive" role="alert">
        {{ $t('pages.importExport.budgetBakersWalletImport.execute.failed') }}
        <p v-if="failureMessage" class="mt-1 text-xs opacity-80">{{ failureMessage }}</p>
        <p class="mt-2 text-xs opacity-80">
          {{ $t('pages.importExport.budgetBakersWalletImport.execute.partialImportNote') }}
        </p>
      </Callout>

      <!-- Watchdog gave up tracking the job (expired / lost contact): the poll
           loop sets `executeError` without flipping `progress.status` to failed,
           so surface it here too or the bar stalls with no explanation. -->
      <Callout v-if="executeError" variant="destructive" role="alert">
        <p>{{ executeError }}</p>
      </Callout>
    </div>
  </div>
</template>

<script setup lang="ts">
import { Callout } from '@/components/lib/ui/callout';
import { importProgressPercent } from '@/pages/import-export/utils/import-progress-percent';
import { importJobFailureMessage } from '@/pages/import-export/utils/import-error-message';
import { useImportBudgetBakersWalletStore } from '@/stores/import-budget-bakers-wallet';
import type { BudgetBakersWalletImportJobStatus } from '@bt/shared/types';
import { storeToRefs } from 'pinia';
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

const STATUS_LABEL_KEYS: Record<BudgetBakersWalletImportJobStatus, string> = {
  queued: 'pages.importExport.budgetBakersWalletImport.execute.statusQueued',
  running: 'pages.importExport.budgetBakersWalletImport.execute.statusRunning',
  completed: 'pages.importExport.budgetBakersWalletImport.execute.statusCompleted',
  failed: 'pages.importExport.budgetBakersWalletImport.execute.statusFailed',
};

const { t } = useI18n();
const store = useImportBudgetBakersWalletStore();
const { progress, executeError } = storeToRefs(store);

const progressPercent = computed(() => importProgressPercent(progress.value));

const statusLabel = computed(() => (progress.value ? t(STATUS_LABEL_KEYS[progress.value.status]) : ''));

/** null when the job hasn't failed; the translated failure detail when it has, empty for an unknown cause. */
const failureMessage = computed<string | null>(() => {
  if (progress.value?.status !== 'failed') return null;
  return importJobFailureMessage({ failure: progress.value.failure, t }) ?? '';
});
</script>
