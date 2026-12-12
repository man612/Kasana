<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { cn } from '@/lib/utils';
import { TRANSACTION_TYPES } from '@bt/shared/types';

import MarkAsRefundInfo from './mark-as-refund-info.vue';
import RefundShareMeter from './refund-share-meter.vue';

defineProps<{
  isMobileView: boolean;
  currentEntryType: TRANSACTION_TYPES;
  showExternalReplacementNotice: boolean;
  meter: { segments: number[]; tone: 'default' | 'error' | 'warning'; label: string } | null;
  canAdjust: boolean;
  tickHint: string | null;
}>();
const emit = defineEmits<{
  'request-close': [];
  'request-adjust': [];
}>();

const KEY = 'dialogs.manageTransaction.markAsRefund';
</script>

<template>
  <div class="px-4 pt-3 pb-3 md:px-6 md:pt-0">
    <div
      v-if="!isMobileView"
      :class="
        cn(
          '-mx-6 mb-4 h-3 rounded-t-lg',
          currentEntryType === TRANSACTION_TYPES.income ? 'bg-app-income-color' : 'bg-app-expense-color',
        )
      "
    />
    <div class="flex items-start justify-between gap-3">
      <div class="min-w-0">
        <p class="text-lg leading-none font-semibold tracking-tight">
          {{ $t(`${KEY}.linkRefund`) }}
        </p>
        <p class="text-muted-foreground mt-1.5 text-sm">
          {{ $t(`${KEY}.directionEmpty`) }}
          <MarkAsRefundInfo />
        </p>
      </div>
      <Button variant="ghost" class="-mt-1.5 -mr-2 shrink-0" @click="emit('request-close')">
        {{ $t('common.ui.close') }}
      </Button>
    </div>

    <p v-if="showExternalReplacementNotice" class="text-muted-foreground mt-2 text-sm">
      {{ $t(`${KEY}.externalLinkReplaceNotice`) }}
    </p>

    <div v-if="meter" class="border-border bg-card mt-3 rounded-xl border px-3.5 py-3">
      <RefundShareMeter v-bind="meter">
        <Button v-if="canAdjust" variant="link" size="sm" class="h-auto shrink-0 px-0" @click="emit('request-adjust')">
          {{ $t(`${KEY}.adjustAmountsLink`) }}
        </Button>
      </RefundShareMeter>
    </div>
    <p v-if="tickHint" role="status" class="text-warning-text mt-2 text-sm">{{ tickHint }}</p>
  </div>
</template>
