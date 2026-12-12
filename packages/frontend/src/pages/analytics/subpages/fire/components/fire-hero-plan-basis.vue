<template>
  <div
    class="text-muted-foreground border-border flex flex-col border-t text-sm @2xl/hero:shrink-0 @2xl/hero:items-end @2xl/hero:gap-1 @2xl/hero:border-0 @2xl/hero:text-right"
  >
    <div :class="LEDGER_ROW_CLASS">
      <i18n-t keypath="analytics.fire.hero.basedOn.spending" tag="span">
        <template #amount>
          <Button variant="link" :class="LINK_CLASS" @click="emit('focusField', 'spending')">
            {{
              inputs.spending === null ? '—' : $t('analytics.fire.perYear', { amount: formatAmount(inputs.spending) })
            }}
          </Button>
        </template>
      </i18n-t>
      <span v-if="inputs.spendingIsAuto" :class="BADGE_CLASS">{{ $t('analytics.fire.auto') }}</span>
    </div>
    <div :class="LEDGER_ROW_CLASS">
      <i18n-t keypath="analytics.fire.hero.basedOn.saving" tag="span">
        <template #amount>
          <Button variant="link" :class="LINK_CLASS" @click="emit('focusField', 'contribution')">
            {{ $t('analytics.fire.perMonth', { amount: formatAmount(inputs.contribution) }) }}
          </Button>
        </template>
      </i18n-t>
      <span v-if="inputs.contributionIsAuto" :class="BADGE_CLASS">{{ $t('analytics.fire.auto') }}</span>
    </div>
    <i18n-t keypath="analytics.fire.hero.basedOn.counting" tag="div" :class="LEDGER_ROW_CLASS">
      <template #buckets>
        <span class="inline-flex items-center gap-1.5 align-middle">
          <DesktopOnlyTooltip v-for="source in TOGGLE_SOURCES" :key="source.key" :content="$t(source.labelKey)">
            <Button
              variant="outline"
              size="icon-sm"
              :class="cn(CHIP_CLASS, sources[source.key] ? CHIP_ON_CLASS : 'text-muted-foreground opacity-40')"
              :aria-label="$t(source.labelKey)"
              :aria-pressed="sources[source.key]"
              @click="emit('toggleSource', source.key)"
            >
              <component :is="source.icon" class="size-3.5" />
            </Button>
          </DesktopOnlyTooltip>
          <span aria-hidden="true" class="bg-border mx-0.5 h-4 w-px" />
          <DesktopOnlyTooltip
            v-for="source in FIXED_SOURCES"
            :key="source.labelKey"
            :content="`${$t(source.labelKey)} · ${$t('analytics.fire.hero.alwaysCounted')}`"
          >
            <span
              role="img"
              :aria-label="$t(source.labelKey)"
              :class="cn(CHIP_CLASS, CHIP_ON_CLASS, 'inline-flex cursor-default items-center justify-center border')"
            >
              <component :is="source.icon" class="size-3.5" />
            </span>
          </DesktopOnlyTooltip>
        </span>
      </template>
    </i18n-t>
  </div>
</template>

<script setup lang="ts">
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import type { FireInputs } from '@/composable/fire/build-fire-plan';
import type { ResolvedFireSettings } from '@/composable/fire/resolve-fire-settings';
import { cn } from '@/lib/utils';
import { CarIcon, ChartLineIcon, HandshakeIcon, LandmarkIcon, WalletIcon } from '@lucide/vue';

import type { FireToggleSource } from './fire-assumptions-counts.vue';

defineProps<{
  inputs: Pick<FireInputs, 'spending' | 'spendingIsAuto' | 'contribution' | 'contributionIsAuto'>;
  sources: Pick<ResolvedFireSettings, FireToggleSource>;
  formatAmount: (amount: number) => string;
}>();
const emit = defineEmits<{
  focusField: [field: 'spending' | 'contribution'];
  toggleSource: [key: FireToggleSource];
}>();

const LINK_CLASS = 'h-auto p-0 align-baseline font-semibold underline decoration-dotted underline-offset-3';
const LEDGER_ROW_CLASS =
  'border-border flex items-center justify-between gap-3 border-b py-2 @2xl/hero:block @2xl/hero:border-0 @2xl/hero:py-0';
const BADGE_CLASS = 'border-border @2xl/hero:ml-1.5 rounded-full border px-1.5 py-px text-[11px]';
const CHIP_CLASS = 'size-6.5 rounded-full';
const CHIP_ON_CLASS = 'border-primary/40 bg-primary/10 text-primary-text';
const TOGGLE_SOURCES = [
  { key: 'includeVentures', icon: HandshakeIcon, labelKey: 'analytics.fire.assumptions.countsVentures' },
  { key: 'includeVehicles', icon: CarIcon, labelKey: 'analytics.fire.assumptions.countsVehicles' },
  { key: 'includeLoans', icon: LandmarkIcon, labelKey: 'analytics.fire.assumptions.countsLoans' },
] as const;

const FIXED_SOURCES = [
  { icon: WalletIcon, labelKey: 'analytics.fire.assumptions.countsCash' },
  { icon: ChartLineIcon, labelKey: 'analytics.fire.assumptions.countsPortfolios' },
] as const;
</script>
