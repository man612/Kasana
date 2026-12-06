import { BANK_PROVIDER_TYPE } from '@bt/shared/types';

// Source retirement is unconditional: hosting mode and entitlements cannot
// reactivate these providers.
const retiredProviders = new Set<BANK_PROVIDER_TYPE>([BANK_PROVIDER_TYPE.AKAHU]);

export const isProviderRetired = (providerType: BANK_PROVIDER_TYPE): boolean => retiredProviders.has(providerType);
