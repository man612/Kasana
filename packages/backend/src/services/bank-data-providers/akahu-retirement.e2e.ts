import { BANK_PROVIDER_TYPE, TRANSACTION_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES, NotAllowedError } from '@js/errors';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import Transactions from '@models/transactions.model';
import * as helpers from '@tests/helpers';
import { HttpResponse, http } from 'msw';

import { bankProviderRegistry } from './registry';

describe('Akahu retirement', () => {
  it('removes Akahu from discovery in cloud and self-hosted mode', async () => {
    const listTypes = async () => {
      const { providers } = await helpers.bankDataProviders.getSupportedBankProviders({ raw: true });
      return providers.map((provider) => provider.type);
    };

    expect(await listTypes()).not.toContain(BANK_PROVIDER_TYPE.AKAHU);
    expect(await helpers.withSelfHost(listTypes)).not.toContain(BANK_PROVIDER_TYPE.AKAHU);
    expect(bankProviderRegistry.listTypes()).not.toContain(BANK_PROVIDER_TYPE.AKAHU);
    expect(() => bankProviderRegistry.get(BANK_PROVIDER_TYPE.AKAHU)).toThrow(NotAllowedError);
  });

  it('rejects direct connect in either hosting mode without outbound traffic or persisted connections', async () => {
    let outboundRequests = 0;
    global.mswMockServer.use(
      http.all('https://api.akahu.io/v1/*', () => {
        outboundRequests++;
        return new HttpResponse(null, { status: 500 });
      }),
    );

    const connect = () =>
      helpers.makeRequest({
        method: 'post',
        url: `/bank-data-providers/${BANK_PROVIDER_TYPE.AKAHU}/connect`,
        payload: { credentials: { userToken: 'synthetic-user-token', appToken: 'synthetic-app-token' } },
      });

    expect((await connect()).status).toBe(ERROR_CODES.NotAllowed);
    expect((await helpers.withSelfHost(connect)).status).toBe(ERROR_CODES.NotAllowed);
    expect(outboundRequests).toBe(0);
    expect(await BankDataProviderConnections.count({ where: { providerType: BANK_PROVIDER_TYPE.AKAHU } })).toBe(0);
  });

  it('retains manual account and transaction persistence without an Akahu connection', async () => {
    const { account } = await helpers.createAccountWithNewCurrency({ currency: 'NZD' });
    const [transaction] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: account.id,
        amount: 12.35,
        transactionType: TRANSACTION_TYPES.expense,
      }),
      raw: true,
    });

    const stored = await Transactions.findByPk(transaction.id);
    expect(stored).toBeDefined();
    expect(stored?.accountId).toBe(account.id);
    expect(stored?.amount.toNumber()).toBe(12.35);
    expect(stored?.transactionType).toBe(TRANSACTION_TYPES.expense);
    expect(await BankDataProviderConnections.count()).toBe(0);
  });
});
