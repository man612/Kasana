<script setup lang="ts">
import { estimateInvestmentImportCost, extractInvestmentTransactions } from '@/api/investment-transactions-import';
import { VUE_QUERY_CACHE_KEYS } from '@/common/const';
import AiUsageBadge from '@/components/common/ai-usage/ai-usage-badge.vue';
import { FileDropzone } from '@/components/common/dropzone';
import { Button } from '@/components/lib/ui/button';
import { Card, CardContent } from '@/components/lib/ui/card';
import { Tabs, TabsList, TabsTrigger } from '@/components/lib/ui/tabs';
import { NotificationType, useNotificationCenter } from '@/components/notification-center';
import { useAiAllowance } from '@/composable/use-ai-allowance';
import { extractApiErrorMessage, getApiErrorMessage } from '@/js/errors';
import type {
  InvestmentImportExtractionResult,
  InvestmentImportHolding,
  InvestmentImportWarning,
} from '@bt/shared/types/investments';
import {
  AI_FEATURE,
  MAX_CSV_ROWS,
  type StatementCostEstimate,
  type StatementCostEstimateFailure,
} from '@bt/shared/types';
import { useMutation, useQueryClient } from '@tanstack/vue-query';
import { FileSpreadsheetIcon, Loader2Icon, SparklesIcon } from '@lucide/vue';
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import { CsvParseLocalError, parseCsvLocally, type InvestmentImportParseCsvResult } from './parse-csv-local';
import PortfolioImportAiSource, { type PortfolioAiSourceMode } from './portfolio-import-ai-source.vue';

/** Decode the DataURL-stored base64 back to a UTF-8 string for client-side CSV parsing. */
function base64ToUtf8(b64: string): string {
  const binary = atob(b64);
  const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
  return new TextDecoder('utf-8').decode(bytes);
}

const props = defineProps<{ portfolioId: string }>();

const emit = defineEmits<{
  (e: 'extracted', payload: { holdings: InvestmentImportHolding[]; warnings: InvestmentImportWarning[] }): void;
  (
    e: 'csvParsed',
    payload: { fileBase64: string; fileName: string; parseResult: InvestmentImportParseCsvResult },
  ): void;
}>();

const { t } = useI18n();
const { addNotification } = useNotificationCenter();
const queryClient = useQueryClient();
const { isReached } = useAiAllowance();
const isAiReached = computed(() => isReached({ feature: AI_FEATURE.investmentTransactionsParsing }));

type ImportMode = 'ai' | 'csv';
const importMode = ref<ImportMode>('ai');

const inputMode = ref<PortfolioAiSourceMode>('file');

const uploadedFile = ref<File | null>(null);
const pastedText = ref('');
const fileBase64 = ref<string | null>(null);

const costEstimate = ref<StatementCostEstimate | null>(null);
const estimateError = ref<string | null>(null);

watch(uploadedFile, (file) => {
  pastedText.value = '';
  costEstimate.value = null;
  estimateError.value = null;
  if (!file) {
    fileBase64.value = null;
    return;
  }
  const reader = new FileReader();
  reader.onload = () => {
    const result = reader.result as string;
    fileBase64.value = result.split(',')[1] || result;
  };
  reader.readAsDataURL(file);
});

// Switching modes wipes any pending file/paste state so the user doesn't carry
// an AI-mode PDF into the CSV-only dropzone (and vice versa).
watch(importMode, () => {
  uploadedFile.value = null;
  pastedText.value = '';
  fileBase64.value = null;
  costEstimate.value = null;
  estimateError.value = null;
});

function encodePastedText() {
  fileBase64.value = btoa(unescape(encodeURIComponent(pastedText.value)));
  uploadedFile.value = null;
}

const isReadyToExtract = computed(() => {
  if (importMode.value === 'csv') return !!uploadedFile.value && !!fileBase64.value;
  if (inputMode.value === 'file') return !!uploadedFile.value && !!fileBase64.value;
  return pastedText.value.trim().length > 0;
});

const estimate = useMutation({
  mutationFn: () => {
    if (!fileBase64.value && inputMode.value === 'paste') encodePastedText();
    if (!fileBase64.value) throw new Error('No file selected');
    return estimateInvestmentImportCost({
      fileBase64: fileBase64.value,
    });
  },
  onSuccess: (result) => {
    if ('success' in result && (result as StatementCostEstimateFailure).success === false) {
      const failure = result as StatementCostEstimateFailure;
      estimateError.value =
        failure.error?.message || failure.suggestion || t('investmentsImport.notifications.estimateFailed');
      costEstimate.value = null;
    } else {
      costEstimate.value = result as StatementCostEstimate;
      estimateError.value = null;
    }
  },
  onError: (err: Error) => {
    estimateError.value = getApiErrorMessage({
      e: err,
      t,
      conflictKey: 'investmentsImport.notifications.estimateFailed',
      fallbackKey: 'investmentsImport.notifications.estimateFailed',
    });
    costEstimate.value = null;
  },
});

const extractAbort = ref<AbortController | null>(null);

function abortExtract() {
  extractAbort.value?.abort();
  extractAbort.value = null;
}

const extract = useMutation({
  mutationFn: () => {
    if (!fileBase64.value && inputMode.value === 'paste') encodePastedText();
    if (!fileBase64.value) throw new Error('No file selected');
    abortExtract();
    extractAbort.value = new AbortController();
    return extractInvestmentTransactions(
      {
        fileBase64: fileBase64.value,
        defaultPortfolioId: props.portfolioId,
      },
      { signal: extractAbort.value.signal },
    );
  },
  onSuccess: (result: InvestmentImportExtractionResult) => {
    const holdings = result.holdings.map((h) => ({ ...h, transactions: h.transactions.map((tx) => ({ ...tx })) }));
    extractAbort.value = null;
    emit('extracted', { holdings, warnings: result.warnings });
  },
  onError: (err: Error) => {
    if (err instanceof DOMException && err.name === 'AbortError') return;
    addNotification({
      text: extractApiErrorMessage(err) || t('investmentsImport.notifications.extractFailed'),
      type: NotificationType.error,
    });
  },
  onSettled: () => queryClient.invalidateQueries({ queryKey: VUE_QUERY_CACHE_KEYS.aiFeaturesStatus }),
});

const parseCsv = useMutation({
  mutationFn: async () => {
    if (!fileBase64.value) throw new Error('No file selected');
    const fileText = base64ToUtf8(fileBase64.value);
    return parseCsvLocally({ fileText });
  },
  onSuccess: (result: InvestmentImportParseCsvResult) => {
    emit('csvParsed', {
      fileBase64: fileBase64.value!,
      fileName: uploadedFile.value?.name ?? 'import.csv',
      parseResult: result,
    });
  },
  onError: (err: Error) => {
    addNotification({
      text:
        err instanceof CsvParseLocalError
          ? csvParseErrorMessage({ error: err })
          : getApiErrorMessage({
              e: err,
              t,
              conflictKey: 'investmentsImport.notifications.csvParseFailed',
              fallbackKey: 'investmentsImport.notifications.csvParseFailed',
            }),
      type: NotificationType.error,
    });
  },
});

function csvParseErrorMessage({ error }: { error: CsvParseLocalError }): string {
  switch (error.code) {
    case 'EMPTY':
      return t('investmentsImport.errors.csv.empty');
    case 'NO_HEADERS':
      return t('investmentsImport.errors.csv.noHeaders');
    case 'FORBIDDEN_HEADER':
      return t('investmentsImport.errors.csv.forbiddenHeader');
    case 'TOO_MANY_ROWS':
      return t('investmentsImport.errors.csv.tooManyRows', { max: MAX_CSV_ROWS });
    case 'PARSE_ERROR':
      return t('investmentsImport.errors.csv.parseError');
    default:
      error.code satisfies never;
      return t('investmentsImport.notifications.csvParseFailed');
  }
}

function onDropzoneError(message: string) {
  addNotification({ text: message, type: NotificationType.error });
}

const isAnyMutationPending = computed(
  () => estimate.isPending.value || extract.isPending.value || parseCsv.isPending.value,
);

onBeforeUnmount(() => abortExtract());
</script>

<template>
  <Card class="overflow-hidden p-0">
    <!-- Mode toggle: AI (LLM-powered, costs tokens) vs CSV (manual column mapping, free). -->
    <div class="border-border/60 border-b px-5 py-4">
      <Tabs v-model="importMode">
        <TabsList class="bg-muted/60 h-9 gap-1 rounded-full p-1">
          <TabsTrigger
            value="ai"
            :disabled="isAnyMutationPending"
            class="data-[state=active]:bg-primary data-[state=active]:text-primary-foreground inline-flex items-center gap-1.5 rounded-full px-4 text-xs font-medium data-[state=active]:shadow-sm"
          >
            <SparklesIcon class="size-3.5" />
            {{ $t('investmentsImport.upload.modeAi') }}
          </TabsTrigger>
          <TabsTrigger
            value="csv"
            :disabled="isAnyMutationPending"
            class="data-[state=active]:bg-primary data-[state=active]:text-primary-foreground inline-flex items-center gap-1.5 rounded-full px-4 text-xs font-medium data-[state=active]:shadow-sm"
          >
            <FileSpreadsheetIcon class="size-3.5" />
            {{ $t('investmentsImport.upload.modeCsv') }}
          </TabsTrigger>
        </TabsList>
      </Tabs>
      <p class="text-muted-foreground mt-2 text-xs">
        {{
          importMode === 'ai' ? $t('investmentsImport.upload.modeAiHint') : $t('investmentsImport.upload.modeCsvHint')
        }}
      </p>
    </div>

    <!-- AI mode: existing file/paste tabs + cost estimate -->
    <template v-if="importMode === 'ai'">
      <PortfolioImportAiSource
        v-model:input-mode="inputMode"
        v-model:uploaded-file="uploadedFile"
        v-model:pasted-text="pastedText"
        :is-extracting="extract.isPending.value"
        :cost-estimate="costEstimate"
        :estimate-error="estimateError"
        @dropzone-error="onDropzoneError"
      />

      <div
        class="border-border/60 bg-muted/20 flex flex-col gap-2 border-t px-5 py-3 sm:flex-row sm:items-center sm:justify-end"
      >
        <Button
          variant="ghost"
          size="sm"
          :disabled="!isReadyToExtract || estimate.isPending.value || extract.isPending.value"
          @click="estimate.mutate()"
        >
          <Loader2Icon v-if="estimate.isPending.value" class="size-4 animate-spin" />
          {{ $t('investmentsImport.upload.estimateButton') }}
        </Button>
        <div class="flex empty:hidden sm:mr-auto">
          <AiUsageBadge :feature="AI_FEATURE.investmentTransactionsParsing" />
        </div>
        <Button :disabled="!isReadyToExtract || extract.isPending.value || isAiReached" @click="extract.mutate()">
          <Loader2Icon v-if="extract.isPending.value" class="size-4 animate-spin" />
          <SparklesIcon v-else class="size-4" />
          {{
            extract.isPending.value
              ? $t('investmentsImport.upload.extracting')
              : $t('investmentsImport.upload.extractButton')
          }}
        </Button>
      </div>
    </template>

    <!-- CSV mode: dropzone only; on continue we parse + transition to mapping -->
    <template v-else>
      <CardContent class="space-y-4 p-5">
        <FileDropzone
          v-model="uploadedFile"
          accept=".csv,text/csv"
          :disabled="parseCsv.isPending.value"
          @error="onDropzoneError"
        >
          <template #hint>{{ $t('investmentsImport.upload.csvHintFormats') }}</template>
        </FileDropzone>
      </CardContent>

      <div
        class="border-border/60 bg-muted/20 flex flex-col gap-2 border-t px-5 py-3 sm:flex-row sm:items-center sm:justify-end"
      >
        <Button :disabled="!isReadyToExtract || parseCsv.isPending.value" @click="parseCsv.mutate()">
          <Loader2Icon v-if="parseCsv.isPending.value" class="size-4 animate-spin" />
          <FileSpreadsheetIcon v-else class="size-4" />
          {{
            parseCsv.isPending.value
              ? $t('investmentsImport.upload.parsingCsv')
              : $t('investmentsImport.upload.continueToMapping')
          }}
        </Button>
      </div>
    </template>
  </Card>
</template>
