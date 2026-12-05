import { DEPRECIATION_PRESET, VEHICLE_CLASS, type VehicleValuationProfile } from '../types/vehicles';

interface VehicleDepreciationCase {
  name: string;
  months: number;
  profile: VehicleValuationProfile;
  expected: number;
}

const baseProfile: VehicleValuationProfile = {
  vehicleClass: VEHICLE_CLASS.sedan,
  preset: DEPRECIATION_PRESET.average,
  customAnnualRatePct: null,
  salvageFloorPct: 10,
};

// Synthetic, independently specified expected values. Both test runners use
// local 1 Jan 2023 as anchor and sample the first day of each target month.
export const VEHICLE_PARITY_ANCHOR = 30_000;
export const vehicleDepreciationCases: VehicleDepreciationCase[] = [
  { name: 'anchor', months: 0, profile: baseProfile, expected: 30_000 },
  {
    name: 'first partial year (181/365 days)',
    months: 6,
    profile: baseProfile,
    expected: 30_000 * (1 - 0.2 * (181 / 365)),
  },
  { name: 'first anniversary', months: 12, profile: baseProfile, expected: 24_000 },
  {
    name: 'second partial year (182/366 days)',
    months: 18,
    profile: baseProfile,
    expected: 24_000 * (1 - 0.15 * (182 / 366)),
  },
  {
    name: 'slow preset',
    months: 12,
    profile: { ...baseProfile, preset: DEPRECIATION_PRESET.slow },
    expected: 25_800,
  },
  {
    name: 'fast preset',
    months: 12,
    profile: { ...baseProfile, preset: DEPRECIATION_PRESET.fast },
    expected: 22_200,
  },
  {
    name: 'custom compounding',
    months: 24,
    profile: { ...baseProfile, preset: DEPRECIATION_PRESET.custom, customAnnualRatePct: 10 },
    expected: 24_300,
  },
  {
    name: 'straight-line depreciation',
    months: 24,
    profile: { ...baseProfile, preset: DEPRECIATION_PRESET.straightLine, customAnnualRatePct: 20 },
    expected: 18_000,
  },
  {
    name: 'manual valuation',
    months: 24,
    profile: { ...baseProfile, preset: DEPRECIATION_PRESET.manual },
    expected: 30_000,
  },
  {
    name: 'salvage floor',
    months: 120,
    profile: { ...baseProfile, preset: DEPRECIATION_PRESET.straightLine, customAnnualRatePct: 20 },
    expected: 3_000,
  },
  {
    name: 'rate after the explicit sedan curve',
    months: 132,
    profile: { ...baseProfile, salvageFloorPct: 0 },
    expected: 30_000 * 0.8 * 0.85 * 0.88 * 0.9 * 0.92 * 0.93 * 0.94 * 0.95 * 0.95 * 0.96 * 0.96,
  },
];
