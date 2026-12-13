<script setup lang="ts">
import { type ExistingPrice, type PreviewRow } from './composables/use-price-comparison';
import DataPreviewTable from './data-preview-table.vue';
import SecurityPriceUploadFileSummary from './security-price-upload-file-summary.vue';

defineProps<{
  fileName: string;
  recordCount: number;
  data: PreviewRow[];
  existingPrices: ExistingPrice[];
  isLoadingExistingPrices: boolean;
}>();

const emit = defineEmits<{ changeFile: [] }>();
</script>

<template>
  <SecurityPriceUploadFileSummary :file-name="fileName" :record-count="recordCount" @change-file="emit('changeFile')" />

  <div v-if="isLoadingExistingPrices" class="text-muted-foreground mb-4 text-center text-sm">
    {{ $t('settings.admin.priceUpload.preview.loadingExisting') }}
  </div>

  <DataPreviewTable :data="data" :existing-prices="existingPrices" />
</template>
