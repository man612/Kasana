<script setup lang="ts">
import TransactionRecord from '@/components/transactions-list/transaction-record.vue';
import { formatUIAmount } from '@/js/helpers';
import { cn } from '@/lib/utils';
import {
  type ExtractedInvoice,
  type InvoiceMatchCandidate,
  type InvoiceMerchantSignal,
  type RecordId,
} from '@bt/shared/types';
import { PaperclipIcon } from '@lucide/vue';
import { useI18n } from 'vue-i18n';

const props = defineProps<{
  candidates: InvoiceMatchCandidate[];
  currencyCode: ExtractedInvoice['currencyCode'];
  isIncome: boolean;
  isLinking: boolean;
}>();

const selectedId = defineModel<RecordId | null>({ required: true });
const { t } = useI18n();
const HIGH_SCORE = 80;
const MEDIUM_SCORE = 50;
const NEAR_DATE_DAYS = 3;
const scoreClass = ({ score }: { score: number }) => {
  if (score >= HIGH_SCORE) return 'text-success-text';
  if (score >= MEDIUM_SCORE) return 'text-warning-text';
  return 'text-muted-foreground';
};

type SignalTone = 'good' | 'warn' | 'neutral';

const SIGNAL_TONE_CLASSES: Record<SignalTone, string> = {
  good: 'bg-success/10 text-success-text',
  warn: 'bg-muted text-warning-text',
  neutral: 'bg-muted text-muted-foreground',
};

// Spelled out so the unused-key sweep can see them.
const merchantLabels: Record<InvoiceMerchantSignal, string> = {
  match: 'dialogs.attachInvoice.signals.merchant.match',
  partial: 'dialogs.attachInvoice.signals.merchant.partial',
  none: 'dialogs.attachInvoice.signals.merchant.none',
  unknown: 'dialogs.attachInvoice.signals.merchant.unknown',
};

const customerLabels: Record<InvoiceMerchantSignal, string> = {
  match: 'dialogs.attachInvoice.signals.customer.match',
  partial: 'dialogs.attachInvoice.signals.customer.partial',
  none: 'dialogs.attachInvoice.signals.customer.none',
  unknown: 'dialogs.attachInvoice.signals.customer.unknown',
};

const signalChips = ({ candidate }: { candidate: InvoiceMatchCandidate }): { label: string; tone: SignalTone }[] => {
  const { signals } = candidate;
  const days = Math.abs(signals.daysFromInvoice);

  const amountLabels = {
    exact: t('dialogs.attachInvoice.signals.amountExact'),
    // `amountDiff` is only set for a close match.
    close:
      signals.amountDiff === null
        ? t('dialogs.attachInvoice.signals.amountUnknown')
        : t('dialogs.attachInvoice.signals.amountClose', {
            diff: formatUIAmount(signals.amountDiff, {
              currency: props.currencyCode,
            }),
          }),
    converted: t('dialogs.attachInvoice.signals.amountConverted'),
    unknown: t('dialogs.attachInvoice.signals.amountUnknown'),
  };

  let dateLabel = t('dialogs.attachInvoice.signals.sameDay');
  if (signals.daysFromInvoice > 0) dateLabel = t('dialogs.attachInvoice.signals.daysAfter', { count: days }, days);
  if (signals.daysFromInvoice < 0) dateLabel = t('dialogs.attachInvoice.signals.daysBefore', { count: days }, days);

  const merchantTones: Record<typeof signals.merchant, SignalTone> = {
    match: 'good',
    partial: 'warn',
    none: 'neutral',
    unknown: 'neutral',
  };

  return [
    {
      label: amountLabels[signals.amount],
      tone: signals.amount === 'exact' ? 'good' : 'warn',
    },
    { label: dateLabel, tone: days <= NEAR_DATE_DAYS ? 'good' : 'neutral' },
    {
      label: t((props.isIncome ? customerLabels : merchantLabels)[signals.merchant]),
      tone: merchantTones[signals.merchant],
    },
  ];
};
</script>

<template>
  <div role="radiogroup" :aria-label="$t('dialogs.attachInvoice.resultsTitle')" class="grid gap-2">
    <div
      v-for="(candidate, index) in candidates"
      :key="candidate.transaction.id"
      role="radio"
      :aria-checked="candidate.transaction.id === selectedId"
      tabindex="0"
      :class="
        cn(
          'focus-visible:ring-ring ring-offset-background grid gap-2 rounded-lg border p-2 transition-colors focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:outline-hidden',
          candidate.transaction.id === selectedId ? 'border-primary bg-primary/10' : 'hover:bg-muted/50 cursor-pointer',
          isLinking && 'pointer-events-none opacity-60',
        )
      "
      @click="selectedId = candidate.transaction.id"
      @keydown.enter.prevent="selectedId = candidate.transaction.id"
      @keydown.space.prevent="selectedId = candidate.transaction.id"
    >
      <TransactionRecord :tx="candidate.transaction" class="pointer-events-none" />

      <div class="flex flex-wrap items-center gap-1.5 px-2 text-xs font-medium">
        <span
          v-for="chip in signalChips({ candidate })"
          :key="chip.label"
          :class="cn('rounded-md px-1.5 py-0.5', SIGNAL_TONE_CLASSES[chip.tone])"
        >
          {{ chip.label }}
        </span>
        <span v-if="candidate.transaction.hasAttachments" class="text-muted-foreground inline-flex items-center gap-1">
          <PaperclipIcon class="size-3" />
          {{ $t('dialogs.attachInvoice.alreadyHasFile') }}
        </span>
        <span :class="cn('ml-auto font-bold tabular-nums', scoreClass({ score: candidate.score }))">
          {{
            index === 0 && candidate.score >= HIGH_SCORE
              ? $t('dialogs.attachInvoice.bestMatch', {
                  score: candidate.score,
                })
              : `${candidate.score}%`
          }}
        </span>
      </div>
    </div>
  </div>
</template>
