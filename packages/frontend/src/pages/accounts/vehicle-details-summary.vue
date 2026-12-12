<template>
  <section class="bg-card divide-border/60 divide-y rounded-xl border">
    <dl
      class="divide-border/60 grid divide-y px-4 @lg/vehicle:auto-cols-fr @lg/vehicle:grid-flow-col @lg/vehicle:divide-x @lg/vehicle:divide-y-0 @lg/vehicle:px-0"
    >
      <div class="vehicle-summary-row">
        <dt>
          {{ $t('pages.vehicleDetails.purchasePrice') }}
          <span>{{ purchaseDateLabel }}</span>
        </dt>
        <dd>
          <VehicleAmount
            data-testid="vehicle-kpi-money"
            :formatted="formatAmountByCurrencyCode(model.purchasePrice, model.currencyCode)"
          />
          <div v-if="model.reference" class="text-muted-foreground text-xs font-normal">
            ≈
            <VehicleAmount
              :formatted="formatAmountByCurrencyCode(model.reference.purchasePrice, model.baseCurrencyCode)"
            />
          </div>
        </dd>
      </div>

      <div class="vehicle-summary-row">
        <dt>
          {{ $t('pages.vehicleDetails.totalDepreciation') }}
          <span>{{ $t('pages.vehicleDetails.depreciationCadence', { years: model.ownedYears.toFixed(1) }) }}</span>
        </dt>
        <dd>
          <VehicleAmount
            data-testid="vehicle-kpi-money"
            :formatted="formatAmountByCurrencyCode(Math.abs(model.depreciationAmount), model.currencyCode)"
            :class="model.depreciationDirection === 'down' ? 'text-app-expense-color' : 'text-app-income-color'"
          />
          <span
            data-testid="vehicle-kpi-percentage"
            class="text-muted-foreground block text-xs font-normal wrap-normal [word-break:normal] whitespace-nowrap"
          >
            {{ Math.abs(model.depreciationPercent).toFixed(1) }}%
          </span>
          <div v-if="model.reference" class="text-muted-foreground text-xs font-normal">
            ≈
            <VehicleAmount
              :formatted="
                formatAmountByCurrencyCode(Math.abs(model.reference.depreciationAmount), model.baseCurrencyCode)
              "
            />
          </div>
        </dd>
      </div>

      <div v-if="model.projection" class="vehicle-summary-row">
        <dt>
          {{ $t('pages.vehicleDetails.projectedFiveYear') }}
          <span>{{ $t('pages.vehicleDetails.projectedExplain', { pct: model.projection.lossPct.toFixed(1) }) }}</span>
        </dt>
        <dd>
          <VehicleAmount
            data-testid="vehicle-kpi-money"
            :formatted="formatAmountByCurrencyCode(model.projection.value, model.currencyCode)"
          />
          <div v-if="model.projection.referenceValue !== null" class="text-muted-foreground text-xs font-normal">
            ≈
            <VehicleAmount
              :formatted="formatAmountByCurrencyCode(model.projection.referenceValue, model.baseCurrencyCode)"
            />
          </div>
        </dd>
      </div>
    </dl>

    <section v-if="model.chart" data-no-nav-swipe class="@container/chart-card min-w-0 p-4 @md/vehicle:p-6">
      <h2 class="text-base font-semibold tracking-tight">{{ $t('pages.vehicleDetails.chart.title') }}</h2>
      <p class="text-muted-foreground mt-1 mb-4 text-sm">{{ $t('pages.vehicleDetails.chart.subtitle') }}</p>
      <DepreciationChart
        :timeline="model.chart.timeline"
        :purchase-date="model.chart.purchaseDate"
        :override="model.chart.override"
        :today-date="model.chart.todayDate"
        :salvage-floor="model.chart.salvageFloor"
        :currency-code="model.chart.currencyCode"
      />
    </section>
  </section>
</template>

<script setup lang="ts">
import DepreciationChart from './components/vehicle-details/depreciation-chart.vue';
import VehicleAmount from './components/vehicle-details/vehicle-amount.vue';
import type { VehicleDetailsSummaryModel } from './vehicle-details-valuation';

defineProps<{
  model: VehicleDetailsSummaryModel;
  purchaseDateLabel: string;
  formatAmountByCurrencyCode: (amount: number, currencyCode: string) => string;
}>();
</script>

<style scoped>
@reference "../../styles/global.css";

.vehicle-summary-row {
  @apply grid min-w-0 grid-cols-[minmax(0,1fr)_minmax(0,1.35fr)] items-start gap-2 py-3 wrap-anywhere @lg/vehicle:grid-cols-1 @lg/vehicle:gap-1 @lg/vehicle:p-4;
}

.vehicle-summary-row dt {
  @apply min-w-0 text-sm font-medium;
}

.vehicle-summary-row dt span {
  @apply text-muted-foreground mt-0.5 block text-xs font-normal;
}

.vehicle-summary-row dd {
  @apply min-w-0 text-right text-base font-semibold tabular-nums @lg/vehicle:text-left;
}
</style>
