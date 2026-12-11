<script setup lang="ts">
import PrecisionNumber from '@/components/common/precision-number.vue';
import SecurityLogo from '@/components/common/security-logo.vue';
import { Button } from '@/components/lib/ui/button';
import { DesktopOnlyTooltip } from '@/components/lib/ui/tooltip';
import { getGainColorClass } from '@/composable/gain-color';
import { revealInScrollViewport } from '@/composable/reveal-in-scroll-viewport';
import type { useDateLocale } from '@/composable/use-date-locale';
import { ASSET_CLASS, type HoldingModel } from '@bt/shared/types/investments';
import { ChevronRightIcon, ClockAlertIcon } from '@lucide/vue';

import HoldingDeleteButton from './holding-delete-button.vue';
import HoldingTransactionsSection from './holding-transactions-section.vue';
import { getAverageCost, getPrice, getTotalCost, isPriceStale } from './utils/holding-display';

const props = defineProps<{
  holding: HoldingModel;
  portfolioId: string;
  expanded: boolean;
  visited: boolean;
  panelId: string;
  deleteConfirmOpen: boolean;
  formatCurrency: (amount: number, currencyCode: string) => string;
  formatDate: ReturnType<typeof useDateLocale>['format'];
}>();
const emit = defineEmits<{ 'toggle-panel': []; 'request-delete': []; 'add-transaction': [] }>();

// Crypto trades in much smaller units than typical stock fractional shares, so
// it needs more visible precision before falling back to a hover-reveal.
const QUANTITY_DECIMALS = { crypto: 4, default: 2 } as const;
const decimalsForAssetClass = (assetClass: ASSET_CLASS | undefined) =>
  assetClass === ASSET_CLASS.crypto ? QUANTITY_DECIMALS.crypto : QUANTITY_DECIMALS.default;

const getUnrealizedGain = (holding: HoldingModel) => {
  return {
    value: Number(holding.unrealizedGainValue || 0),
    percent: Number(holding.unrealizedGainPercent || 0),
  };
};

const getRealizedGain = (holding: HoldingModel) => {
  return {
    value: Number(holding.realizedGainValue || 0),
    percent: Number(holding.realizedGainPercent || 0),
  };
};

// Money columns render display-currency values when present; Price and AC/Share stay native.
const formatMoneyCell = ({
  holding,
  native,
  display,
}: {
  holding: HoldingModel;
  native: number;
  display: string | undefined;
}) =>
  holding.displayCurrencyCode && display !== undefined
    ? props.formatCurrency(Number(display), holding.displayCurrencyCode)
    : props.formatCurrency(native, holding.currencyCode);

const cellStyles = 'py-0.5';
// Chevron + Symbol cells pin to the left during horizontal scroll. They need
// an opaque bg (scrolled columns would show through), so the row's transparent
// bg-muted/30 hover is pre-blended with the card bg via color-mix.
const stickyBodyCellStyles =
  'sticky z-1 bg-card transition-colors group-hover:bg-[color-mix(in_oklab,var(--muted)_30%,var(--card))]';
const revealHoldingPanel = (panel: Element) => {
  const viewport = panel.closest<HTMLElement>('.lajur-detail-scroll-viewport');
  if (viewport) revealInScrollViewport({ target: panel, viewport });
};
</script>

<template>
  <tr class="hover:bg-muted/30 group text-sm transition-colors">
    <td :class="[cellStyles, stickyBodyCellStyles, 'left-0 py-1 pr-1 font-semibold @3xl:pr-3']">
      <div class="flex items-center gap-2">
        <Button
          variant="ghost"
          size="icon"
          class="size-8 shrink-0"
          :aria-label="holding.security?.symbol ?? $t('portfolioDetail.holdings.title')"
          :aria-expanded="expanded"
          :aria-controls="expanded ? panelId : undefined"
          @click="emit('toggle-panel')"
        >
          <ChevronRightIcon class="size-4 motion-safe:transition-transform" :class="expanded && 'rotate-90'" />
        </Button>
        <SecurityLogo v-if="holding.security" :security="holding.security" />
        <span class="min-w-0">
          <span class="block">{{ holding.security?.symbol }}</span>
          <span class="text-muted-foreground block max-w-28 truncate text-xs font-normal @3xl:hidden">
            {{ holding.security?.name }}
          </span>
        </span>
      </div>
    </td>
    <td :class="[cellStyles, 'text-muted-foreground hidden max-w-50 truncate px-3 @3xl:table-cell']">
      {{ holding.security?.name }}
    </td>
    <td :class="[cellStyles, 'hidden px-3 text-right tabular-nums @3xl:table-cell']">
      <PrecisionNumber :value="holding.quantity" :max-decimals="decimalsForAssetClass(holding.security?.assetClass)" />
    </td>
    <td :class="[cellStyles, 'hidden px-3 text-right tabular-nums @3xl:table-cell']">
      {{ holding.priceDate ? formatCurrency(getPrice(holding), holding.currencyCode) : '—' }}
      <DesktopOnlyTooltip
        v-if="isPriceStale({ holding: holding })"
        content-class-name="max-w-60"
        :content="$t('portfolioDetail.holdingsTable.stalePrice')"
      >
        <div class="text-warning-text flex items-center justify-end gap-1 text-xs">
          <ClockAlertIcon class="size-3" />
          {{ formatDate(holding.priceDate!, 'd MMM yyyy') }}
        </div>
      </DesktopOnlyTooltip>
      <span v-else-if="holding.priceDate" class="text-muted-foreground block text-xs">
        {{ formatDate(holding.priceDate, 'd MMM yyyy') }}
      </span>
      <span v-else class="text-muted-foreground block text-xs">
        {{ $t('portfolioDetail.holdingsTable.noMarketPrice') }}
      </span>
    </td>
    <td :class="[cellStyles, 'text-muted-foreground hidden px-3 text-right tabular-nums @3xl:table-cell']">
      {{ formatCurrency(getAverageCost(holding), holding.currencyCode) }}
    </td>
    <td :class="[cellStyles, 'hidden px-3 text-right tabular-nums @3xl:table-cell']">
      {{
        formatMoneyCell({
          holding: holding,
          native: getTotalCost(holding),
          display: holding.displayCostBasis,
        })
      }}
    </td>
    <td :class="[cellStyles, 'px-1 text-right text-xs font-medium tabular-nums @3xl:px-3 @3xl:text-sm']">
      <span class="text-muted-foreground block text-[0.625rem] @3xl:hidden">
        {{ $t('portfolioDetail.holdingsTable.headers.marketValue') }}
      </span>
      {{
        holding.priceDate
          ? formatMoneyCell({
              holding: holding,
              native: Number(holding.marketValue || 0),
              display: holding.displayMarketValue,
            })
          : '—'
      }}
    </td>
    <td :class="[cellStyles, 'hidden px-3 text-right @3xl:table-cell']">
      <div
        v-if="holding.priceDate"
        :class="getGainColorClass({ gainValue: getUnrealizedGain(holding).value })"
        class="tabular-nums"
      >
        <div class="font-semibold">
          {{
            formatMoneyCell({
              holding: holding,
              native: getUnrealizedGain(holding).value,
              display: holding.displayUnrealizedGainValue,
            })
          }}
        </div>
        <div class="text-xs">{{ getUnrealizedGain(holding).percent.toFixed(2) }}%</div>
      </div>
      <span v-else class="text-muted-foreground">—</span>
    </td>
    <td :class="[cellStyles, 'hidden px-3 text-right @3xl:table-cell']">
      <div :class="getGainColorClass({ gainValue: getRealizedGain(holding).value })" class="tabular-nums">
        <div class="font-semibold">
          {{
            formatMoneyCell({
              holding: holding,
              native: getRealizedGain(holding).value,
              display: holding.displayRealizedGainValue,
            })
          }}
        </div>
        <div class="text-xs">{{ getRealizedGain(holding).percent.toFixed(2) }}%</div>
      </div>
    </td>
    <td :class="[cellStyles, 'py-1 pr-2 text-right']">
      <HoldingDeleteButton
        :label="$t('portfolioDetail.holdingsTable.deleteHolding.ariaLabel')"
        :dialog-open="deleteConfirmOpen"
        @activate="emit('request-delete')"
      />
    </td>
  </tr>
  <!-- Expanded transactions section -->
  <tr v-if="visited" class="bg-muted/20">
    <td colspan="10" class="p-0">
      <Transition name="lajur-flow-row" appear @after-enter="revealHoldingPanel">
        <div v-if="expanded" :id="panelId" class="lajur-flow-row">
          <div>
            <dl class="grid grid-cols-2 gap-2 px-3 py-2 text-xs @3xl:hidden">
              <div>
                <dt class="text-muted-foreground">
                  {{ $t('portfolioDetail.holdingsTable.headers.shares') }}
                </dt>
                <dd>
                  <PrecisionNumber
                    :value="holding.quantity"
                    :max-decimals="decimalsForAssetClass(holding.security?.assetClass)"
                  />
                </dd>
              </div>
              <div>
                <dt class="text-muted-foreground">
                  {{ $t('portfolioDetail.holdingsTable.headers.price') }}
                </dt>
                <dd>
                  {{ holding.priceDate ? formatCurrency(getPrice(holding), holding.currencyCode) : '—' }}
                </dd>
              </div>
              <div>
                <dt class="text-muted-foreground">
                  {{ $t('portfolioDetail.holdingsTable.headers.totalCost') }}
                </dt>
                <dd>
                  {{
                    formatMoneyCell({
                      holding: holding,
                      native: getTotalCost(holding),
                      display: holding.displayCostBasis,
                    })
                  }}
                </dd>
              </div>
              <div>
                <dt class="text-muted-foreground">
                  {{ $t('portfolioDetail.holdingsTable.headers.unrealizedGain') }}
                </dt>
                <dd>
                  {{
                    holding.priceDate
                      ? formatMoneyCell({
                          holding: holding,
                          native: getUnrealizedGain(holding).value,
                          display: holding.displayUnrealizedGainValue,
                        })
                      : '—'
                  }}
                </dd>
              </div>
            </dl>
            <HoldingTransactionsSection
              :portfolio-id="portfolioId"
              :security-id="holding.securityId"
              @add-transaction="emit('add-transaction')"
            />
          </div>
        </div>
      </Transition>
    </td>
  </tr>
</template>
