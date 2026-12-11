import { BANK_PROVIDER_TYPE } from '@bt/shared/types';

import { isProviderRetired } from './retired-providers';

// No hosting-mode or previous-connection exception for retired/inactive providers.
export const isProviderAvailableForUser = async ({
  providerType,
}: {
  userId: number;
  providerType: BANK_PROVIDER_TYPE;
}): Promise<boolean> => !isProviderRetired(providerType);
