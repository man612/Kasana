import { describe, expect, it } from '@jest/globals';
import * as helpers from '@tests/helpers';

describe('Retired product archive routes', () => {
  it('does not expose archive or polling routes in either hosting mode and preserves the ledger', async () => {
    const account = await helpers.createAccount({ raw: true });
    const [row] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({ accountId: account.id, amount: 123.45 }),
      raw: true,
    });
    const before = await helpers.getAccount({ id: account.id, raw: true });
    const rows = await helpers.getTransactions({ accountIds: [account.id], raw: true });
    const denied = async () => {
      for (const [method, url] of [
        ['post', '/user/backup'],
        ['post', '/user/backup/restore'],
        ['get', '/user/backup/restore/status'],
        ['get', '/user/backup/restore/status/synthetic'],
      ] as const) {
        expect((await helpers.makeRequest({ method, url })).statusCode).toBe(404);
      }
    };
    await denied();
    await helpers.withSelfHost(denied);
    expect(await helpers.getAccount({ id: account.id, raw: true })).toEqual(before);
    expect(await helpers.getTransactions({ accountIds: [account.id], raw: true })).toEqual(rows);
    expect(rows.some((transaction) => transaction.id === row.id)).toBe(true);
  });
});
