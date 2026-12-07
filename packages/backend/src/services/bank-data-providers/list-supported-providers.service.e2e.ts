import { BANK_PROVIDER_TYPE } from '@bt/shared/types';
import { t } from '@i18n/index';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import * as helpers from '@tests/helpers';
import { seedSyntheticBankConnection, withSyntheticBankOwner } from '@tests/helpers/synthetic-bank';

const listProviders = () => helpers.bankDataProviders.getSupportedBankProviders({ raw: true });

describe('Bank Data Providers controller after owner retirement', () => {
  it('returns an empty authenticated catalog in both hosting modes', async () => {
    expect(await listProviders()).toEqual({ providers: [] });
    expect(await helpers.withSelfHost(listProviders)).toEqual({ providers: [] });
  });

  it.each(Object.values(BANK_PROVIDER_TYPE))('does not reactivate %s for an existing connection', async (providerType) => {
    await withSyntheticBankOwner(async (owner) => {
      const connection = await seedSyntheticBankConnection({ userId: owner.id });
      await connection.update({ providerType });
      const before = connection.toJSON();
      expect(await listProviders()).toEqual({ providers: [] });
      expect(await helpers.withSelfHost(listProviders)).toEqual({ providers: [] });

      const connect = () =>
        helpers.bankDataProviders.connectProvider({
          providerType,
          credentials: { apiToken: 'synthetic' },
        });
      for (const response of [await connect(), await helpers.withSelfHost(connect)]) {
        expect(response.statusCode).toBe(ERROR_CODES.NotAllowed);
        expect(JSON.stringify(response.body)).toContain(t({ key: 'bankDataProviders.providerNotAvailable' }));
      }
      await connection.reload();
      expect(connection.toJSON()).toEqual(before);
      const { connections } = await helpers.bankDataProviders.listUserConnections({ raw: true });
      expect(connections.map((item) => item.id)).toEqual([connection.id]);
    });
  });
});
