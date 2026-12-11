import { BANK_PROVIDER_TYPE, TRANSACTION_TYPES } from '@bt/shared/types';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES, NotAllowedError } from '@js/errors';
import BankDataProviderConnections from '@models/bank-data-provider-connections.model';
import Transactions from '@models/transactions.model';
import * as helpers from '@tests/helpers';
import { seedSyntheticBankConnection, withSyntheticBankOwner } from '@tests/helpers/synthetic-bank';
import { HttpResponse, http } from 'msw';

import { bankProviderRegistry } from './registry';

const unavailable = [
  BANK_PROVIDER_TYPE.AKAHU,
  BANK_PROVIDER_TYPE.ENABLE_BANKING,
  BANK_PROVIDER_TYPE.MONOBANK,
  BANK_PROVIDER_TYPE.SIMPLEFIN,
  BANK_PROVIDER_TYPE.WALUTOMAT,
  BANK_PROVIDER_TYPE.LUNCHFLOW,
];

describe('Retired and inactive bank integrations', () => {
  it('registers and advertises no provider in cloud or self-hosted mode', async () => {
    const listTypes = async () => {
      const { providers } = await helpers.bankDataProviders.getSupportedBankProviders({ raw: true });
      return providers.map((provider) => provider.type);
    };
    expect(await listTypes()).toEqual([]);
    expect(await helpers.withSelfHost(listTypes)).toEqual([]);
    expect(bankProviderRegistry.listTypes()).toEqual([]);
    for (const type of unavailable) {
      expect(() => bankProviderRegistry.get(type)).toThrow(NotAllowedError);
    }
  });

  it.each(unavailable)('rejects direct connect for %s without outbound requests or persistence', async (providerType) => {
    let outboundRequests = 0;
    global.mswMockServer.use(
      http.all(/https?:\/\/(?:[^/]+\.)?(?:akahu\.io|enablebanking\.com|monobank\.ua|simplefin\.org|walutomat\.pl|lunchflow\.app)(?:[/:]|$)/, () => {
        outboundRequests++;
        return new HttpResponse(null, { status: 500 });
      }),
    );

    const connect = () =>
      helpers.makeRequest({
        method: 'post',
        url: `/bank-data-providers/${providerType}/connect`,
        payload: { credentials: { apiToken: 'synthetic', userToken: 'synthetic', appToken: 'synthetic' } },
      });

    expect((await connect()).status).toBe(ERROR_CODES.NotAllowed);
    expect((await helpers.withSelfHost(connect)).status).toBe(ERROR_CODES.NotAllowed);
    expect(outboundRequests).toBe(0);
    expect(await BankDataProviderConnections.count()).toBe(0);
  });

  it.each(unavailable)('rejects mixed name and credential changes for %s before persistence', async (providerType) => {
    await withSyntheticBankOwner(async (owner) => {
      const connection = await seedSyntheticBankConnection({ userId: owner.id });
      await connection.update({ providerType });
      const before = connection.toJSON();

      const changeCredentials = () =>
        helpers.makeRequest({
          method: 'patch',
          url: `/bank-data-providers/connections/${connection.id}`,
          payload: { providerName: 'must not persist', credentials: { apiToken: 'synthetic' } },
        });

      expect((await changeCredentials()).statusCode).toBe(ERROR_CODES.NotAllowed);
      expect((await helpers.withSelfHost(changeCredentials)).statusCode).toBe(ERROR_CODES.NotAllowed);
      await connection.reload();
      expect(connection.toJSON()).toEqual(before);
    });
  });

  it('retains manual account and transaction persistence without any bank connection', async () => {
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
