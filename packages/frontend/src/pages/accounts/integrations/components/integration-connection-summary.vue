<script setup lang="ts">
import { Card } from '@/components/lib/ui/card';
import { cn } from '@/lib/utils';
import { TriangleAlertIcon } from '@lucide/vue';

defineProps<{
  accountCount: number;
  leadTotalLabel: string | null;
  summarySubtitle: string;
  autoSyncStatLabel: string;
  lastSyncLabel: string;
  failedSyncCount: number;
  consent: {
    isExpired: boolean;
    isExpiringSoon: boolean;
    daysRemaining: number | null;
    statusClass: string;
    statusLabel: string;
    validUntilLabel: string;
  } | null;
}>();
</script>

<template>
  <Card class="@container/summary mt-4">
    <div class="flex flex-col @2xl/summary:flex-row @2xl/summary:items-center">
      <div class="border-border/60 shrink-0 border-b p-4 @2xl/summary:border-b-0 @2xl/summary:p-5 @2xl/summary:pr-8">
        <div class="text-muted-foreground text-[11px] font-semibold tracking-[0.14em] uppercase">
          {{
            leadTotalLabel === null
              ? $t('pages.integrations.details.summary.accounts')
              : $t('pages.integrations.details.summary.totalBalance')
          }}
        </div>
        <div class="mt-1 text-2xl font-semibold tracking-tight tabular-nums">
          {{ leadTotalLabel ?? accountCount }}
        </div>
        <div class="text-muted-foreground mt-1 text-xs">{{ summarySubtitle }}</div>
      </div>

      <div
        :class="
          cn(
            'grid grid-cols-2',
            '@max-2xl/summary:[&>div]:border-border/60 @max-2xl/summary:[&>div]:p-4 @max-2xl/summary:[&>div:nth-child(n+3)]:border-t @max-2xl/summary:[&>div:nth-child(odd):last-child]:col-span-2 @max-2xl/summary:[&>div:nth-child(odd):not(:last-child)]:border-r',
            '@2xl/summary:border-border/60 @2xl/summary:flex-1 @2xl/summary:gap-x-6 @2xl/summary:border-l @2xl/summary:p-5',
            consent ? '@2xl/summary:grid-cols-4' : '@2xl/summary:grid-cols-3',
          )
        "
      >
        <div>
          <div class="text-muted-foreground text-[11px] font-semibold tracking-[0.14em] uppercase">
            {{ $t('pages.integrations.details.summary.accounts') }}
          </div>
          <div class="mt-1 text-base font-semibold tabular-nums">{{ accountCount }}</div>
        </div>
        <div>
          <div class="text-muted-foreground text-[11px] font-semibold tracking-[0.14em] uppercase">
            {{ $t('pages.integrations.details.connectionDetails.autoSync') }}
          </div>
          <div class="mt-1 text-base font-semibold tabular-nums">{{ autoSyncStatLabel }}</div>
        </div>
        <div>
          <div class="text-muted-foreground text-[11px] font-semibold tracking-[0.14em] uppercase">
            {{ $t('pages.integrations.details.summary.lastSync') }}
          </div>
          <div class="mt-1 text-base font-semibold tabular-nums">{{ lastSyncLabel }}</div>
          <div v-if="failedSyncCount" class="text-destructive-text mt-0.5 text-xs">
            {{ $t('pages.integrations.details.summary.accountsFailed', failedSyncCount) }}
          </div>
        </div>
        <div v-if="consent">
          <div class="text-muted-foreground text-[11px] font-semibold tracking-[0.14em] uppercase">
            {{ $t('pages.integrations.details.summary.consent') }}
          </div>
          <div class="mt-1 text-base font-semibold tabular-nums" :class="consent.statusClass">
            {{ consent.statusLabel }}
          </div>
        </div>
      </div>
    </div>
  </Card>

  <div
    v-if="consent && (consent.isExpired || consent.isExpiringSoon)"
    :class="
      cn(
        'mt-3 flex flex-wrap items-center gap-x-3 gap-y-2 rounded-lg border px-3 py-2.5 text-sm',
        consent.isExpired
          ? 'border-destructive/25 bg-destructive/5 text-destructive-text'
          : 'border-warning/25 bg-warning/10 text-warning-text',
      )
    "
  >
    <TriangleAlertIcon class="size-4 shrink-0" />
    <p class="min-w-40 flex-1 tabular-nums">
      {{
        consent.isExpired
          ? $t('pages.integrations.details.consentStrip.expired')
          : $t(
              'pages.integrations.details.consentStrip.expiring',
              {
                days: consent.daysRemaining ?? 0,
                date: consent.validUntilLabel,
              },
              consent.daysRemaining ?? 0,
            )
      }}
    </p>
  </div>
</template>
