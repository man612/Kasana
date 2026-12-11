import { BANK_PROVIDER_TYPE } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import * as helpers from '@tests/helpers';
import { seedSyntheticBankConnection, withSyntheticBankOwner } from '@tests/helpers/synthetic-bank';
import { HttpResponse, http } from 'msw';

describe('Enable Banking catalog and renewal retirement', () => {
  it('rejects direct bank and country lookup in both hosting modes without outbound requests', async () => {
    let outboundRequests = 0;
    global.mswMockServer.use(
      http.all('https://api.enablebanking.com/*', () => {
        outboundRequests++;
        return new HttpResponse(null, { status: 500 });
      }),
    );

    const checkRemovedRoutes = async () => {
      for (const url of ['/enablebanking/countries', '/enablebanking/banks?country=FI']) {
        const response = await helpers.makeRequest({
          method: 'post',
          url: `/bank-data-providers${url}`,
          payload: { appId: 'retired-test-app', privateKey: 'synthetic-not-a-key' },
        });
        expect(response.statusCode).toBe(404);
      }
    };

    await checkRemovedRoutes();
    await helpers.withSelfHost(checkRemovedRoutes);
    expect(outboundRequests).toBe(0);
    expect(await BankDataProviderConnections.count()).toBe(0);
  });

  it('rejects the removed renewal endpoint without any outbound request or persisted mutation', async () => {
    await withSyntheticBankOwner(async (owner) => {
      const connection = await seedSyntheticBankConnection({ userId: owner.id });
      await connection.update({ providerType: BANK_PROVIDER_TYPE.ENABLE_BANKING });
      const before = connection.toJSON();
      let outboundRequests = 0;
      global.mswMockServer.use(
        http.all('https://api.enablebanking.com/*', () => {
          outboundRequests++;
          return new HttpResponse(null, { status: 500 });
        }),
      );

      const renew = () =>
        helpers.makeRequest({
          method: 'post',
          url: `/bank-data-providers/connections/${connection.id}/reauthorize`,
        });
      expect((await renew()).statusCode).toBe(404);
      expect((await helpers.withSelfHost(renew)).statusCode).toBe(404);
      expect(outboundRequests).toBe(0);
      await connection.reload();
      expect(connection.toJSON()).toEqual(before);
    });
  });
});
