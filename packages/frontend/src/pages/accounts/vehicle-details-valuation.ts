import type { VehicleModel } from '@/api/vehicles';
import { DEPRECIATION_PRESET } from '@bt/shared/types';
import { addMonths, differenceInCalendarDays, parseISO } from 'date-fns';
import { type Ref, computed, ref } from 'vue';

import { buildDepreciationTimeline, getSalvageFloorValue } from './utils/depreciation-math';

const PROJECTION_HORIZON_MONTHS = 144;
const FIVE_YEAR_PROJECTION_MONTHS = 60;
const DAYS_PER_YEAR = 365;

type ValuationInputs = Pick<
  VehicleModel,
  | 'purchaseDate'
  | 'purchasePrice'
  | 'valueAnchor'
  | 'valueAnchorDate'
  | 'vehicleClass'
  | 'depreciationPreset'
  | 'customAnnualRatePct'
  | 'salvageFloorPct'
  | 'valuationSegments'
> & { account: Pick<NonNullable<VehicleModel['account']>, 'currentBalance' | 'refCurrentBalance'> | null };

/** Read projections of the existing route-owned valuation; all permissions and writes remain with the route. */
export function useVehicleDetailsValuation({
  vehicle,
  currencyCode,
  baseCurrencyCode,
}: {
  vehicle: Readonly<Ref<ValuationInputs | undefined>>;
  currencyCode: Readonly<Ref<string>>;
  baseCurrencyCode: Readonly<Ref<string>>;
}) {
  /**
   * Today's account→base FX rate, derived from the account's own current/ref balance pair.
   * Returns `null` when the rate can't be derived reliably (account missing, or current
   * balance has fully depreciated to zero) — callers gate ref-value display on that null
   * rather than silently rendering 1:1 across currencies. Historically-accurate ref values
   * would require per-date rates; today's rate is good enough for at-a-glance display.
   */
  const fxRatio = computed<number | null>(() => {
    const account = vehicle.value?.account;
    if (!account || account.currentBalance === 0) return null;
    return account.refCurrentBalance / account.currentBalance;
  });

  const showRefValue = computed(
    () => baseCurrencyCode.value !== '' && baseCurrencyCode.value !== currencyCode.value && fxRatio.value !== null,
  );

  const refCurrentBalance = computed(() => vehicle.value?.account?.refCurrentBalance ?? 0);
  const refPurchasePrice = computed(() => (vehicle.value?.purchasePrice ?? 0) * (fxRatio.value ?? 1));
  const refValueAnchor = computed(() =>
    vehicle.value?.valueAnchor != null ? vehicle.value.valueAnchor * (fxRatio.value ?? 1) : null,
  );

  const depreciationAmount = computed(() => {
    if (!vehicle.value?.account) return 0;
    return vehicle.value.purchasePrice - vehicle.value.account.currentBalance;
  });

  const refDepreciationAmount = computed(() => refPurchasePrice.value - refCurrentBalance.value);

  const depreciationPercent = computed(() => {
    if (!vehicle.value?.account || vehicle.value.purchasePrice === 0) return 0;
    return (depreciationAmount.value / vehicle.value.purchasePrice) * 100;
  });

  const depreciationDirection = computed<'up' | 'down'>(() => (depreciationAmount.value >= 0 ? 'down' : 'up'));

  const todayDate = ref(new Date());

  const purchaseDateAsDate = computed(() => (vehicle.value ? parseISO(vehicle.value.purchaseDate) : new Date()));

  const overrideAnchor = computed<{ value: number; date: Date } | null>(() => {
    if (!vehicle.value || vehicle.value.valueAnchor === null || vehicle.value.valueAnchorDate === null) {
      return null;
    }
    return { value: vehicle.value.valueAnchor, date: parseISO(vehicle.value.valueAnchorDate) };
  });

  const salvageFloorValue = computed(() =>
    vehicle.value
      ? getSalvageFloorValue({
          anchorValue: vehicle.value.valuationSegments?.at(-1)?.value ?? vehicle.value.purchasePrice,
          salvageFloorPct: vehicle.value.salvageFloorPct,
        })
      : 0,
  );

  const depreciationTimeline = computed(() => {
    if (!vehicle.value) return [];
    return buildDepreciationTimeline({
      purchase: { value: vehicle.value.purchasePrice, date: purchaseDateAsDate.value },
      override: overrideAnchor.value,
      vehicleClass: vehicle.value.vehicleClass,
      preset: vehicle.value.depreciationPreset,
      customAnnualRatePct: vehicle.value.customAnnualRatePct,
      salvageFloorPct: vehicle.value.salvageFloorPct,
      monthsHorizon: PROJECTION_HORIZON_MONTHS,
      valuationSegments: vehicle.value.valuationSegments,
    });
  });

  const ownedYears = computed(() => {
    if (!vehicle.value) return 0;
    const days = differenceInCalendarDays(todayDate.value, parseISO(vehicle.value.purchaseDate));
    return Math.max(0, days / DAYS_PER_YEAR);
  });

  const projectedFiveYearValue = computed(() => {
    const tl = depreciationTimeline.value;
    if (tl.length === 0) return 0;
    const targetMs = addMonths(todayDate.value, FIVE_YEAR_PROJECTION_MONTHS).getTime();
    const future = tl.find((p) => p.date.getTime() >= targetMs);
    return future ? future.value : tl[tl.length - 1]!.value;
  });

  const projectedFiveYearLossPct = computed(() => {
    if (!vehicle.value?.account || vehicle.value.account.currentBalance === 0) return 0;
    const current = vehicle.value.account.currentBalance;
    return ((current - projectedFiveYearValue.value) / current) * 100;
  });

  const refSalvageFloorValue = computed(() => salvageFloorValue.value * (fxRatio.value ?? 1));
  const refProjectedFiveYearValue = computed(() => projectedFiveYearValue.value * (fxRatio.value ?? 1));

  const refDepreciationTimeline = computed(() =>
    depreciationTimeline.value.map((p) => ({ ...p, value: p.value * (fxRatio.value ?? 1) })),
  );
  const refOverrideAnchor = computed<{ value: number; date: Date } | null>(() =>
    overrideAnchor.value
      ? { value: overrideAnchor.value.value * (fxRatio.value ?? 1), date: overrideAnchor.value.date }
      : null,
  );

  const summary = computed(() => {
    const manual = vehicle.value?.depreciationPreset === DEPRECIATION_PRESET.manual;
    const chartVisible = !manual || !!vehicle.value?.valuationSegments?.length;
    const reference = showRefValue.value;

    return {
      currencyCode: currencyCode.value,
      baseCurrencyCode: baseCurrencyCode.value,
      purchasePrice: vehicle.value?.purchasePrice ?? 0,
      depreciationAmount: depreciationAmount.value,
      depreciationDirection: depreciationDirection.value,
      depreciationPercent: depreciationPercent.value,
      ownedYears: ownedYears.value,
      reference: reference
        ? { purchasePrice: refPurchasePrice.value, depreciationAmount: refDepreciationAmount.value }
        : null,
      projection: manual
        ? null
        : {
            value: projectedFiveYearValue.value,
            lossPct: projectedFiveYearLossPct.value,
            referenceValue: reference ? refProjectedFiveYearValue.value : null,
          },
      chart: chartVisible
        ? {
            timeline: reference ? refDepreciationTimeline.value : depreciationTimeline.value,
            purchaseDate: purchaseDateAsDate.value,
            override: reference ? refOverrideAnchor.value : overrideAnchor.value,
            todayDate: todayDate.value,
            salvageFloor: reference ? refSalvageFloorValue.value : salvageFloorValue.value,
            currencyCode: reference ? baseCurrencyCode.value : currencyCode.value,
          }
        : null,
    };
  });

  return {
    showRefValue,
    refCurrentBalance,
    refValueAnchor,
    depreciationAmount,
    depreciationDirection,
    depreciationPercent,
    salvageFloorValue,
    refSalvageFloorValue,
    summary,
  };
}

export type VehicleDetailsSummaryModel = ReturnType<typeof useVehicleDetailsValuation>['summary']['value'];
