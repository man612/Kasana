<script setup lang="ts">
import type { InvestmentSettlementPreviewData } from './investment-transaction-preview';

defineProps<{
  isPreviewLoading: boolean;
  isMarketRateErrored: boolean;
  isMarketRateMissing: boolean;
  previewData: InvestmentSettlementPreviewData | null;
}>();
</script>

<template>
  <div class="bg-muted/40 grid min-h-14 items-center rounded-md px-3 py-2 text-xs" data-test="settlement-preview-box">
    <div v-if="isPreviewLoading" class="bg-muted h-4 w-40 animate-pulse rounded" data-test="preview-skeleton" />
    <p v-else-if="isMarketRateErrored" class="text-destructive-text">
      {{ $t('forms.investmentTransaction.settlement.previewFetchFailed') }}
    </p>
    <p v-else-if="isMarketRateMissing" class="text-destructive-text">
      {{ $t('forms.investmentTransaction.settlement.previewUnavailable') }}
    </p>
    <template v-else-if="previewData">
      <p v-if="previewData.rateOnly" class="font-medium" data-test="settlement-preview">
        <i18n-t keypath="forms.investmentTransaction.settlement.previewRate" tag="span">
          <template #rate>
            <span class="text-foreground font-mono">{{ previewData.rate }}</span>
          </template>
        </i18n-t>
      </p>
      <p v-else class="font-medium" data-test="settlement-preview">
        <i18n-t keypath="forms.investmentTransaction.settlement.previewFee" tag="span">
          <template #fee>
            <span :class="['font-mono', previewData.fee > 0 ? 'text-app-expense-color' : 'text-foreground']">
              {{ previewData.feeStr }}
            </span>
          </template>
          <template #currency>{{ previewData.currency }}</template>
          <template #rate>
            <span class="text-foreground font-mono">{{ previewData.rate }}</span>
          </template>
        </i18n-t>
      </p>
    </template>
    <p v-else class="text-muted-foreground/70">
      {{ $t('forms.investmentTransaction.settlement.previewPlaceholder') }}
    </p>
  </div>
</template>
