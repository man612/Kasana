import { BANK_PROVIDER_TYPE } from '@bt/shared/types';
import { recordId } from '@common/lib/zod/custom-types';
import { findOrThrowNotFound } from '@common/utils/find-or-throw-not-found';
import { createController } from '@controllers/helpers/controller-factory';
import { t } from '@i18n/index';
import { NotAllowedError } from '@js/errors';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import { bankProviderRegistry } from '@services/bank-data-providers';
import { updateConnectionName } from '@services/bank-data-providers/connection/update-connection-name';
import { isProviderRetired } from '@services/bank-data-providers/retired-providers';
import { z } from 'zod';

export default createController(
  z.object({
    params: z.object({
      connectionId: recordId(),
    }),
    body: z
      .object({
        providerName: z.string().min(1).max(255).optional(),
        credentials: z.record(z.string(), z.unknown()).optional(),
      })
      .refine((data) => data.providerName !== undefined || data.credentials !== undefined, {
        message: 'At least one of providerName or credentials must be provided',
      }),
  }),
  async ({ user, params, body }) => {
    const connection = await findOrThrowNotFound({
      query: BankDataProviderConnections.findOne({
        where: {
          id: params.connectionId,
          userId: user.id,
        },
      }),
      message: t({ key: 'errors.connectionNotFound' }),
    });

    // Reject credentials for retired integrations before even a local name edit.
    // A name-only edit remains a user-owned metadata operation.
    if (body.credentials !== undefined && isProviderRetired(connection.providerType)) {
      throw new NotAllowedError({ message: t({ key: 'bankDataProviders.providerNotAvailable' }) });
    }

    if (body.providerName !== undefined) {
      await updateConnectionName({
        connectionId: connection.id,
        userId: user.id,
        providerName: body.providerName,
      });
      await connection.reload();
    }

    // If credentials are provided, validate and update via the provider
    if (body.credentials) {
      const provider = bankProviderRegistry.get(connection.providerType as BANK_PROVIDER_TYPE);
      await provider.refreshCredentials(connection.id, body.credentials);
      await connection.reload();
    }

    return {
      data: {
        connection: {
          id: connection.id,
          providerName: connection.providerName,
          providerType: connection.providerType,
          isActive: connection.isActive,
          lastSyncAt: connection.lastSyncAt,
          createdAt: connection.createdAt,
          updatedAt: connection.updatedAt,
        },
      },
    };
  },
);
