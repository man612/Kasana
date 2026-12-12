<script lang="ts">
export type PortfolioAiSourceMode = 'file' | 'paste';
</script>

<script setup lang="ts">
import AiEstimatedCost from '@/components/common/ai-estimated-cost.vue';
import { FileDropzone } from '@/components/common/dropzone';
import TextareaField from '@/components/fields/textarea-field.vue';
import { CardContent } from '@/components/lib/ui/card';
import { Tabs, TabsList, TabsTrigger } from '@/components/lib/ui/tabs';
import type { StatementCostEstimate } from '@bt/shared/types';
import { ClipboardIcon, FileTextIcon } from '@lucide/vue';

defineProps<{
  isExtracting: boolean;
  costEstimate: StatementCostEstimate | null;
  estimateError: string | null;
}>();
const emit = defineEmits<{ 'dropzone-error': [message: string] }>();
const inputMode = defineModel<PortfolioAiSourceMode>('inputMode', { required: true });
const uploadedFile = defineModel<File | null>('uploadedFile', { required: true });
const pastedText = defineModel<string>('pastedText', { required: true });
</script>

<template>
  <div class="border-border/60 border-b px-5 py-4">
    <Tabs v-model="inputMode">
      <TabsList class="bg-muted/60 h-9 gap-1 rounded-full p-1">
        <TabsTrigger
          value="file"
          :disabled="isExtracting"
          class="data-[state=active]:bg-primary data-[state=active]:text-primary-foreground inline-flex items-center gap-1.5 rounded-full px-4 text-xs font-medium data-[state=active]:shadow-sm"
        >
          <FileTextIcon class="size-3.5" />
          {{ $t('investmentsImport.upload.fileTab') }}
        </TabsTrigger>
        <TabsTrigger
          value="paste"
          :disabled="isExtracting"
          class="data-[state=active]:bg-primary data-[state=active]:text-primary-foreground inline-flex items-center gap-1.5 rounded-full px-4 text-xs font-medium data-[state=active]:shadow-sm"
        >
          <ClipboardIcon class="size-3.5" />
          {{ $t('investmentsImport.upload.pasteTab') }}
        </TabsTrigger>
      </TabsList>
    </Tabs>
  </div>

  <CardContent class="space-y-4 p-5">
    <FileDropzone
      v-if="inputMode === 'file'"
      v-model="uploadedFile"
      accept=".csv,.txt,.pdf,text/csv,text/plain,application/pdf"
      :disabled="isExtracting"
      @error="emit('dropzone-error', $event)"
    >
      <template #hint>{{ $t('investmentsImport.upload.fileHintFormats') }}</template>
    </FileDropzone>

    <div v-else>
      <TextareaField
        v-model="pastedText"
        :placeholder="$t('investmentsImport.upload.pastePlaceholder')"
        :rows="10"
        :disabled="isExtracting"
        class="font-mono text-sm"
      />
    </div>

    <!-- Cost estimate readout -->
    <div v-if="costEstimate" class="border-border/60 bg-muted/30 grid gap-2 rounded-lg border p-4 text-sm">
      <div class="flex items-center justify-between">
        <span class="text-muted-foreground">{{ $t('investmentsImport.upload.estimatedCost') }}</span>
        <span class="text-base font-semibold tabular-nums">
          <AiEstimatedCost :estimate="costEstimate" />
        </span>
      </div>
      <div class="flex items-center justify-between">
        <span class="text-muted-foreground">{{ $t('investmentsImport.upload.model') }}</span>
        <span class="font-mono text-xs">{{ costEstimate.modelName }}</span>
      </div>
    </div>
    <div v-if="estimateError" class="text-destructive-text text-sm">{{ estimateError }}</div>
  </CardContent>
</template>
