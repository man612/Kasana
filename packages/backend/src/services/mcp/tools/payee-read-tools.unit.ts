import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import { getPayee, listPayees } from '@services/payees';
import type { PayeeStatsRow } from '@services/payees/payee-stats';
import { captureTools, makeExtra, parseToolResult } from '@tests/helpers/mcp-tools';

jest.mock('@services/payees', () => ({ getPayee: jest.fn(), listPayees: jest.fn() }));
jest.mock('@services/currencies/base-currency-lock', () => ({ isBaseCurrencyChangeLocked: jest.fn() }));

import { getPayeeTool } from './get-payee';
import { getPayeesTool } from './get-payees';

const extra = makeExtra({ scopes: ['finance:read'], readOnly: true });
const payee = {
  id: '11111111-1111-4111-8111-111111111111',
  name: 'Merchant',
  userId: 42,
  normalizedName: 'merchant',
  defaultCategoryId: null,
  aliases: [
    {
      id: '22222222-2222-4222-8222-222222222222',
      payeeId: '11111111-1111-4111-8111-111111111111',
      rawName: 'MERCHANT',
      normalizedName: 'merchant',
      createdAt: new Date('2026-01-01T00:00:00.000Z'),
    },
  ],
};
const stats: PayeeStatsRow = {
  payeeId: payee.id,
  transactionCount: 2,
  netFlowRefCents: -12345,
  firstSeenAt: new Date('2026-01-01T00:00:00.000Z'),
  lastSeenAt: new Date('2026-01-02T03:04:05.000Z'),
  topCategoryId: '33333333-3333-4333-8333-333333333333',
};
const expectedStats = {
  transactionCount: 2,
  netFlowRef: -123.45,
  firstSeenAt: '2026-01-01T00:00:00.000Z',
  lastSeenAt: '2026-01-02T03:04:05.000Z',
  topCategoryId: stats.topCategoryId,
};

beforeEach(() => {
  jest.resetAllMocks();
});

describe('payee read tool projections', () => {
  it('keeps list stats flat, ordered and zero/null for an unused payee', async () => {
    const tool = captureTools({ register: getPayeesTool })[0]!;
    const unused = { ...payee, id: '44444444-4444-4444-8444-444444444444', name: 'Unused' };
    jest.mocked(listPayees).mockResolvedValue([
      { payee, stats },
      { payee: unused, stats: null },
    ] as never);

    expect(parseToolResult({ result: await tool.handler({ q: 'merchant' }, extra) })).toStrictEqual([
      { id: payee.id, name: payee.name, defaultCategoryId: null, ...expectedStats },
      {
        id: unused.id,
        name: unused.name,
        defaultCategoryId: null,
        transactionCount: 0,
        netFlowRef: 0,
        firstSeenAt: null,
        lastSeenAt: null,
        topCategoryId: null,
      },
    ]);
    expect(listPayees).toHaveBeenCalledWith({ userId: 42, q: 'merchant' });
  });

  it('keeps detail stats nested with their identity, or null for an unused payee', async () => {
    const tool = captureTools({ register: getPayeeTool })[0]!;
    jest
      .mocked(getPayee)
      .mockResolvedValueOnce({ payee, stats } as never)
      .mockResolvedValueOnce({ payee, stats: null } as never);
    const expected = {
      id: payee.id,
      name: payee.name,
      defaultCategoryId: null,
      aliases: [{ id: payee.aliases[0]!.id, rawName: 'MERCHANT', normalizedName: 'merchant' }],
    };

    expect(parseToolResult({ result: await tool.handler({ id: payee.id }, extra) })).toStrictEqual({
      ...expected,
      stats: { payeeId: payee.id, ...expectedStats },
    });
    expect(parseToolResult({ result: await tool.handler({ id: payee.id }, extra) })).toStrictEqual({
      ...expected,
      stats: null,
    });
    expect(getPayee).toHaveBeenCalledWith({ userId: 42, id: payee.id });
  });
});
