import { SPIKE_DEFAULTS } from '@/composable/charts/use-spike-detection';

type Config = Record<string, unknown> | undefined;

type EnabledByDefaultFlag =
  | 'fitToLatestData'
  | 'includeVehiclesInTotal'
  | 'includeVenturesInTotal'
  | 'includeLoansInTotal';

// A missing or null persisted value historically enabled these flags. Read
// only the named key so the chart can keep each reactive dependency separate.
export function readBalanceTrendFlag(config: Config, key: EnabledByDefaultFlag): boolean {
  return (config?.[key] as boolean | undefined) ?? true;
}

export function readBalanceTrendSpikeSettings(config: Config) {
  return {
    enabled: (config?.spikesEnabled as boolean | undefined) ?? SPIKE_DEFAULTS.enabled,
    percentThreshold: (config?.spikePercentThreshold as number | undefined) ?? SPIKE_DEFAULTS.percentThreshold,
    absoluteThreshold: (config?.spikeAbsoluteThreshold as number | undefined) ?? SPIKE_DEFAULTS.absoluteThreshold,
    maxSpikes: (config?.spikeMaxCount as number | undefined) ?? SPIKE_DEFAULTS.maxSpikes,
  };
}
