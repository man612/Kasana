<script setup lang="ts">
import AiUsageBadge from '@/components/common/ai-usage/ai-usage-badge.vue';
import { FileDropzone } from '@/components/common/dropzone';
import { Callout } from '@/components/lib/ui/callout';
import {
  AI_FEATURE,
  ATTACHMENT_MAX_FILE_BYTES,
  ATTACHMENT_MIME_TYPES,
  FEATURES,
  FEATURE_TRIAL_LIMITS,
  type TRANSACTION_TYPES,
} from '@bt/shared/types';

import InvoiceDirectionToggle from './invoice-direction-toggle.vue';

defineProps<{
  file: File | null;
  triesLeft: number | null;
  isParsingPaused: boolean;
}>();

const direction = defineModel<TRANSACTION_TYPES>({ required: true });
const emit = defineEmits<{
  choose: [file: File | null];
  error: [message: string];
}>();

const TRIAL_LIMIT = FEATURE_TRIAL_LIMITS[FEATURES.invoice_matching];
const ACCEPT_ATTRIBUTE = ATTACHMENT_MIME_TYPES.join(',');
</script>

<template>
  <InvoiceDirectionToggle v-model="direction" />
  <div class="flex justify-end empty:hidden">
    <AiUsageBadge :feature="AI_FEATURE.receiptParsing" />
  </div>
  <FileDropzone
    :model-value="file"
    :accept="ACCEPT_ATTRIBUTE"
    :max-size="ATTACHMENT_MAX_FILE_BYTES"
    height="min-h-[180px]"
    :disabled="isParsingPaused"
    @update:model-value="(selected: File | null) => emit('choose', selected)"
    @error="emit('error', $event)"
  >
    <template v-if="isParsingPaused" #hint>{{ $t('dialogs.attachInvoice.aiPausedHint') }}</template>
  </FileDropzone>
  <Callout v-if="triesLeft !== null">
    {{ $t('dialogs.attachInvoice.trial.left', { count: triesLeft, limit: TRIAL_LIMIT }, triesLeft) }}
  </Callout>
  <p class="text-muted-foreground text-xs">
    {{ $t('dialogs.attachInvoice.privacyNote') }}
  </p>
</template>
