<template>
  <div class="flex items-center justify-between gap-3 px-5 pt-5 sm:px-6 sm:pt-6">
    <RouterLink
      :to="{ name: ROUTES_NAMES.settingsPayees }"
      class="text-muted-foreground hover:text-foreground inline-flex items-center gap-1 text-sm font-medium transition-colors"
    >
      <ChevronLeftIcon class="size-4" />
      {{ $t('payees.title') }}
    </RouterLink>
    <PayeeActionsDropdown
      :disabled="!payee"
      @rename="emit('rename')"
      @merge="emit('merge')"
      @delete="emit('delete')"
      @delete-and-ignore="emit('delete-and-ignore')"
    />
  </div>

  <div class="mt-3 flex items-center gap-3 px-5 sm:px-6">
    <div class="group relative shrink-0">
      <BrandLogo v-bind="toEntityLogoDisplayProps(payee ?? {})" :name="payee?.name ?? ''" class="size-11 text-lg" />
      <DesktopOnlyTooltip :content="$t('payees.logo.change')">
        <Button
          variant="ghost"
          size="icon"
          class="bg-background/80 hover:bg-background absolute inset-0 size-full rounded-lg opacity-0 backdrop-blur-sm transition-opacity group-hover:opacity-100"
          :aria-label="$t('payees.logo.change')"
          :disabled="!payee"
          @click="emit('update-logo')"
        >
          <PencilIcon class="size-4" />
        </Button>
      </DesktopOnlyTooltip>
    </div>
    <h2 class="min-w-0 flex-1 truncate text-xl font-semibold tracking-tight sm:text-2xl">
      {{ payee?.name ?? '…' }}
    </h2>
  </div>

  <div
    v-if="payee?.stats"
    class="divide-border border-border bg-muted/30 mx-5 mt-5 flex flex-col divide-y overflow-hidden rounded-lg border sm:mx-6 @[650px]/detail:grid @[650px]/detail:grid-cols-3 @[650px]/detail:divide-x @[650px]/detail:divide-y-0"
  >
    <button
      type="button"
      :disabled="payee.stats.transactionCount === 0"
      class="enabled:hover:bg-muted/40 focus-visible:ring-ring flex flex-row items-center justify-between gap-3 px-4 py-3 text-left transition-colors focus-visible:ring-2 focus-visible:outline-none enabled:cursor-pointer disabled:cursor-default @[650px]/detail:flex-col @[650px]/detail:items-start @[650px]/detail:gap-1.5"
      @click="emit('view-transactions', $event)"
    >
      <span class="text-muted-foreground text-[11px] font-semibold tracking-[0.07em] uppercase">
        {{ $t('payees.columns.transactionCount') }}
      </span>
      <span class="text-lg font-semibold tabular-nums @[650px]/detail:text-2xl">
        {{ payee.stats.transactionCount }}
      </span>
    </button>

    <div
      class="flex flex-row items-center justify-between gap-3 px-4 py-3 @[650px]/detail:flex-col @[650px]/detail:items-start @[650px]/detail:gap-1.5"
    >
      <span class="text-muted-foreground text-[11px] font-semibold tracking-[0.07em] uppercase">
        {{ $t('payees.columns.netFlow') }}
      </span>
      <span
        class="text-lg font-semibold tabular-nums @[650px]/detail:text-2xl"
        :class="netFlowToneClass(payee.stats.netFlowRef)"
      >
        {{ formatNetFlow(payee.stats.netFlowRef) }}
      </span>
    </div>

    <div
      class="flex flex-row items-center justify-between gap-3 px-4 py-3 @[650px]/detail:flex-col @[650px]/detail:items-start @[650px]/detail:gap-1.5"
    >
      <span
        class="text-muted-foreground flex shrink-0 items-center gap-1.5 text-[11px] font-semibold tracking-[0.07em] uppercase"
      >
        {{ $t('payees.columns.topCategory') }}
        <HintIcon :content="$t('payees.detail.topCategoryHint')" />
      </span>
      <span class="flex min-w-0 items-center gap-2 text-base font-semibold @[650px]/detail:text-lg">
        <CategoryCircle
          v-if="payee.stats.topCategoryId"
          :category-id="payee.stats.topCategoryId"
          class="size-5 shrink-0"
        />
        <span class="truncate">{{ topCategoryName || '–' }}</span>
      </span>
    </div>
  </div>
</template>

<script setup lang="ts">
import BrandLogo from '@/components/common/brand-logo.vue';
import CategoryCircle from '@/components/common/category-circle.vue';
import HintIcon from '@/components/common/hint-icon.vue';
import { toEntityLogoDisplayProps } from '@/components/common/logo-selection';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { ROUTES_NAMES } from '@/routes/constants';
import type { EntityLogoFields, PayeeModel, PayeeStats } from '@bt/shared/types';
import { ChevronLeftIcon, PencilIcon } from '@lucide/vue';

import PayeeActionsDropdown from './payee-actions-dropdown.vue';

const props = defineProps<{
  payee: (Pick<PayeeModel, 'name'> & EntityLogoFields & { stats?: PayeeStats | null }) | null | undefined;
  locale: string;
  baseCurrencyCode?: string;
  topCategoryName: string;
}>();

const emit = defineEmits<{
  rename: [];
  merge: [];
  delete: [];
  'delete-and-ignore': [];
  'update-logo': [];
  'view-transactions': [event: MouseEvent];
}>();

const NET_FLOW_FALLBACK_CURRENCY = 'USD';
const formatNetFlow = (val: number) =>
  new Intl.NumberFormat(props.locale, {
    style: 'currency',
    currency: props.baseCurrencyCode ?? NET_FLOW_FALLBACK_CURRENCY,
    signDisplay: 'always',
    maximumFractionDigits: 0,
  }).format(val);

const netFlowToneClass = (val: number) => {
  if (val > 0) return 'text-app-income-color';
  if (val < 0) return 'text-app-expense-color';
  return '';
};
</script>
