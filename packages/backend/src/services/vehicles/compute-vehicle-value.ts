import { DEPRECIATION_PRESET, VEHICLE_CLASS, resolveVehicleAnnualRate } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { addYears, differenceInCalendarDays } from 'date-fns';

interface ComputeVehicleValueParams {
  anchorValue: Money;
  anchorDate: Date;
  asOf: Date;
  vehicleClass: VEHICLE_CLASS;
  preset: DEPRECIATION_PRESET;
  customAnnualRatePct?: number | null;
  salvageFloorPct: number;
}

/**
 * Pure depreciation math. No DB, no Date.now() — caller provides `asOf`.
 *
 * Walks year-by-year from `anchorDate`, applying compound depreciation. The
 * partial final year prorates the annual rate by elapsed days. The result is
 * floored at `purchaseValue * salvageFloorPct / 100`.
 *
 * If `asOf` is before `anchorDate`, returns the anchor value unchanged (the
 * caller asked about a date before the vehicle existed for accounting purposes).
 */
export function computeVehicleValue({
  anchorValue,
  anchorDate,
  asOf,
  vehicleClass,
  preset,
  customAnnualRatePct,
  salvageFloorPct,
}: ComputeVehicleValueParams): Money {
  const daysElapsed = differenceInCalendarDays(asOf, anchorDate);
  if (daysElapsed <= 0 || preset === DEPRECIATION_PRESET.manual) {
    return anchorValue;
  }

  const floor = anchorValue.multiply(salvageFloorPct / 100);

  const straightLine = preset === DEPRECIATION_PRESET.straightLine;
  const annualFraction = (customAnnualRatePct ?? 0) / 100;
  if (straightLine && annualFraction === 0) return anchorValue;

  let value = anchorValue;
  let cursor = anchorDate;
  let yearIndex = 0;

  while (true) {
    const nextAnniversary = addYears(cursor, 1);
    if (asOf >= nextAnniversary) {
      const rate = resolveVehicleAnnualRate({ vehicleClass, preset, customAnnualRatePct, yearIndex });
      value = straightLine
        ? anchorValue.multiply(Math.max(0, 1 - annualFraction * (yearIndex + 1)))
        : value.multiply(1 - rate);
      if (value.lessThan(floor)) {
        return floor;
      }
      cursor = nextAnniversary;
      yearIndex += 1;
      continue;
    }

    // Partial final year: prorate the annual rate by elapsed days.
    const daysInYear = differenceInCalendarDays(nextAnniversary, cursor);
    const partialDays = differenceInCalendarDays(asOf, cursor);
    if (partialDays > 0 && daysInYear > 0) {
      const rate = resolveVehicleAnnualRate({ vehicleClass, preset, customAnnualRatePct, yearIndex });
      const proratedRate = rate * (partialDays / daysInYear);
      value = straightLine
        ? anchorValue.multiply(Math.max(0, 1 - annualFraction * (yearIndex + partialDays / daysInYear)))
        : value.multiply(1 - proratedRate);
      if (value.lessThan(floor)) {
        return floor;
      }
    }
    return value;
  }
}
