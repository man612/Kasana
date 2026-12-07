import { describe, expect, it } from '@jest/globals';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import * as helpers from '@tests/helpers';
import { HttpResponse, http } from 'msw';

describe('Enable Banking catalog retirement', () => {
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
          payload: helpers.enablebanking.mockCredentials(),
        });
        expect(response.statusCode).toBe(404);
      }
    };

    await checkRemovedRoutes();
    await helpers.withSelfHost(checkRemovedRoutes);
    expect(outboundRequests).toBe(0);
    expect(await BankDataProviderConnections.count()).toBe(0);
  });
});
