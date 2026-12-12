<script setup lang="ts">
import BrandLogo from '@/components/common/brand-logo.vue';
import type { toEntityLogoDisplayProps } from '@/components/common/logo-selection';
import { Button } from '@/components/lib/ui/button';
import { toLocalCurrencyNumber } from '@/js/helpers';
import { AlertCircleIcon } from '@lucide/vue';

defineProps<{
  logo: ReturnType<typeof toEntityLogoDisplayProps>;
  name: string;
  overdue: boolean;
  expectedAmount: number | null;
  expectedCurrencyCode: string | null;
}>();
const emit = defineEmits<{ 'mark-paid': [] }>();
</script>

<template>
  <div class="flex min-w-0 items-center gap-3">
    <BrandLogo v-bind="logo" :name="name" class="size-7 shrink-0" />

    <div class="flex min-w-0 flex-1 flex-col gap-0.5">
      <span class="truncate text-sm leading-tight font-medium">{{ name }}</span>
      <div class="flex items-center gap-1.5">
        <span
          v-if="overdue"
          class="bg-destructive/10 text-destructive-text inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-xs leading-none font-medium"
        >
          <AlertCircleIcon class="size-3" />
          {{ $t('records.upcomingSection.overdueBadge') }}
        </span>
        <span
          v-else
          class="text-muted-foreground bg-muted inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-xs leading-none font-medium"
        >
          {{ $t('records.upcomingSection.scheduledBadge') }}
        </span>
        <span v-if="expectedAmount != null" class="text-muted-foreground text-xs">
          {{ expectedCurrencyCode }}
          {{ toLocalCurrencyNumber(expectedAmount, { currency: expectedCurrencyCode ?? undefined }) }}
        </span>
      </div>
    </div>

    <Button variant="outline" size="sm" class="shrink-0" @click="emit('mark-paid')">
      {{ $t('records.upcomingSection.payAction') }}
    </Button>
  </div>
</template>
