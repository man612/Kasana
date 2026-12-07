import { BANK_PROVIDER_TYPE } from '@bt/shared/types';
import { t } from '@i18n/index';
import { NotAllowedError } from '@js/errors';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import { withTransaction } from '@root/services/common/with-transaction';

import { isProviderAvailableForUser } from '../provider-availability';
import { bankProviderRegistry } from '../registry';

export const connectProvider = withTransaction(
  async ({
    providerType,
    userId,
    credentials,
    providerName,
  }: {
    providerType: BANK_PROVIDER_TYPE;
    userId: number;
    credentials: Record<string, unknown>;
    providerName?: string;
  }): Promise<{ connectionId: string; authUrl?: string; message: string }> => {
    if (!(await isProviderAvailableForUser({ userId, providerType }))) {
      throw new NotAllowedError({ message: t({ key: 'bankDataProviders.providerNotAvailable' }) });
    }

    const provider = bankProviderRegistry.get(providerType);

    // Create connection (stores encrypted credentials)
    const connectionId = await provider.connect(userId, credentials);

    // Update provider name if provided
    if (providerName) {
      await BankDataProviderConnections.update({ providerName: providerName }, { where: { id: connectionId } });
    }

    return {
      connectionId,
      message: 'Provider connected successfully',
    };
  },
);
