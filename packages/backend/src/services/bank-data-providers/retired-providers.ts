import { BANK_PROVIDER_TYPE } from '@bt/shared/types';

// Source retirement is unconditional: hosting mode and entitlements cannot
// reactivate these providers.
const retiredProviders = new Set<BANK_PROVIDER_TYPE>([
  BANK_PROVIDER_TYPE.AKAHU,
  BANK_PROVIDER_TYPE.ENABLE_BANKING,
  BANK_PROVIDER_TYPE.MONOBANK,
  BANK_PROVIDER_TYPE.SIMPLEFIN,
  BANK_PROVIDER_TYPE.WALUTOMAT,
]);

// Lunch Flow remains inactive; it is not a newly approved integration.
const inactiveProviders = new Set<BANK_PROVIDER_TYPE>([BANK_PROVIDER_TYPE.LUNCHFLOW]);

export const isProviderRetired = (providerType: BANK_PROVIDER_TYPE): boolean => retiredProviders.has(providerType) || inactiveProviders.has(providerType);
