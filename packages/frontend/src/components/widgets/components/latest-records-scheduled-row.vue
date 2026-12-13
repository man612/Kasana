<script setup lang="ts">
import type { SubscriptionListItem } from '@/api/subscriptions';
import BrandLogo from '@/components/common/brand-logo.vue';
import { toEntityLogoDisplayProps } from '@/components/common/logo-selection';
import UiButton from '@/components/lib/ui/button/Button.vue';
import { useDateLocale } from '@/composable/use-date-locale';
import { useFormatCurrency } from '@/composable/formatters';
import type { EntityLogoPayload } from '@bt/shared/types';
import { parseISO } from 'date-fns';

defineProps<{
  sub: Pick<SubscriptionListItem, 'name' | 'currentPeriod' | 'expectedAmount' | 'expectedCurrencyCode'> &
    EntityLogoPayload;
}>();
const emit = defineEmits<{ pay: [] }>();
const { formatAmountByCurrencyCode, formatBaseCurrency } = useFormatCurrency();
const { format: formatDate } = useDateLocale();

function formatDueDate({ dueDate }: { dueDate: string }): string {
  return formatDate(parseISO(dueDate), 'd MMM');
}
</script>

<template>
  <div class="bg-muted/40 mb-1.5 flex items-center gap-2.5 rounded-md px-3 py-2">
    <BrandLogo v-bind="toEntityLogoDisplayProps(sub)" :name="sub.name" class="size-5 shrink-0" />
    <div class="min-w-0 flex-1">
      <p class="truncate text-sm leading-tight font-medium">
        {{ sub.name }}
      </p>
      <p class="text-muted-foreground overflow-hidden text-xs text-ellipsis whitespace-nowrap">
        <span v-if="sub.currentPeriod?.status === 'overdue'" class="text-app-expense-color font-medium">
          {{ $t('widgets.latestRecords.overdueBadge') }}
        </span>
        <span v-else class="text-warning-text font-medium">
          {{ $t('widgets.latestRecords.scheduledBadge') }}
        </span>
        <span v-if="sub.currentPeriod">
          &nbsp;&middot;&nbsp;{{ formatDueDate({ dueDate: sub.currentPeriod.dueDate }) }}
        </span>
      </p>
    </div>
    <div class="flex shrink-0 items-center gap-1.5">
      <span class="text-sm font-medium">
        <template v-if="sub.expectedCurrencyCode && sub.expectedAmount != null">
          {{ formatAmountByCurrencyCode(sub.expectedAmount, sub.expectedCurrencyCode) }}
        </template>
        <template v-else-if="sub.expectedAmount != null">
          {{ formatBaseCurrency(sub.expectedAmount) }}
        </template>
      </span>
      <UiButton size="sm" variant="outline" class="h-7 shrink-0 px-2 text-xs" @click="emit('pay')">
        {{ $t('widgets.latestRecords.payAction') }}
      </UiButton>
    </div>
  </div>
</template>
