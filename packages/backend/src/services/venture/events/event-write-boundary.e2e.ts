import { TRANSACTION_TYPES } from '@bt/shared/types';
import { VENTURE_CASH_FLOW_MODE, VENTURE_EVENT_TYPE } from '@bt/shared/types/venture';
import { describe, expect, it } from '@jest/globals';
import { ERROR_CODES } from '@js/errors';
import * as helpers from '@tests/helpers';

describe('venture event write boundary', () => {
  it('rolls back a conflicting initial event and allows a clean retry on the same deal', async () => {
    const account = await helpers.createAccount({ raw: true });
    const terms = { currencyCode: global.BASE_CURRENCY.code, principal: '5000', entryFeePct: '0' };
    const owner = await helpers.createVentureDeal({ payload: terms, raw: true });
    const target = await helpers.createVentureDeal({ payload: { ...terms, name: 'Retry fixture' }, raw: true });
    const tx = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({
        accountId: account.id,
        amount: 5000,
        transactionType: TRANSACTION_TYPES.expense,
      }),
      raw: true,
    });
    const payload = {
      type: VENTURE_EVENT_TYPE.initial_investment,
      eventDate: '2026-03-24',
      cashFlowMode: VENTURE_CASH_FLOW_MODE.linked,
      transactionIds: [tx[0].id],
    };
    const linked = await helpers.createVentureEvent({ dealId: owner.id, payload });
    expect(linked.statusCode).toBe(200);
    const conflict = await helpers.createVentureEvent({ dealId: target.id, payload });
    expect(conflict.statusCode).toBe(ERROR_CODES.ValidationError);
    expect(await helpers.listVentureEvents({ dealId: target.id, raw: true })).toEqual([]);
    const ownerEvents = await helpers.listVentureEvents({ dealId: owner.id, raw: true });
    expect(ownerEvents).toHaveLength(1);
    expect(ownerEvents[0]).toMatchObject({
      id: helpers.extractResponse(linked).id,
      lpNetAmount: '5000.0000000000',
      links: [{ transactionId: tx[0].id }],
    });

    const retry = await helpers.createVentureEvent({
      dealId: target.id,
      payload: { ...payload, cashFlowMode: VENTURE_CASH_FLOW_MODE.out_of_wallet, transactionIds: [] },
    });
    expect(retry.statusCode).toBe(200);
    const created = helpers.extractResponse(retry);
    expect(created).toMatchObject({
      grossAmount: '5000.0000000000',
      lpNetAmount: '5000.0000000000',
      gpCarryAmount: null,
      principalReturnedThisEvent: null,
      navAfter: null,
      links: [],
    });
    expect(await helpers.listVentureEvents({ dealId: target.id, raw: true })).toHaveLength(1);
  });

  it('preserves NAV-only null cash fields and rejects a date move before initial investment without changing the event', async () => {
    const deal = await helpers.createVentureDeal({
      payload: { currencyCode: global.BASE_CURRENCY.code, principal: '5000', entryFeePct: '0' },
      raw: true,
    });
    const initial = await helpers.createVentureEvent({
      dealId: deal.id,
      payload: {
        type: VENTURE_EVENT_TYPE.initial_investment,
        eventDate: '2026-03-24',
        cashFlowMode: VENTURE_CASH_FLOW_MODE.out_of_wallet,
      },
    });
    expect(initial.statusCode).toBe(200);
    const nav = await helpers.createVentureEvent({
      dealId: deal.id,
      payload: {
        type: VENTURE_EVENT_TYPE.nav_update,
        eventDate: '2026-04-01',
        cashFlowMode: VENTURE_CASH_FLOW_MODE.none,
        navAfter: '1234.0000000001',
        notes: 'Original synthetic NAV',
      },
    });
    expect(nav.statusCode).toBe(200);
    const eventId = helpers.extractResponse(nav).id;
    const before = await helpers.getVentureEvent({ eventId, raw: true });
    expect(before).toMatchObject({
      navAfter: '1234.0000000001',
      grossAmount: null,
      refAmount: null,
      lpNetAmount: null,
    });

    const invalid = await helpers.updateVentureEvent({
      eventId,
      payload: { eventDate: '2026-03-23', navAfter: '0', notes: null },
    });
    expect(invalid.statusCode).toBe(ERROR_CODES.ValidationError);
    expect(await helpers.getVentureEvent({ eventId, raw: true })).toEqual(before);

    const updated = await helpers.updateVentureEvent({
      eventId,
      payload: { eventDate: '2026-04-02', navAfter: '0', notes: null },
    });
    expect(updated.statusCode).toBe(200);
    expect(await helpers.getVentureEvent({ eventId, raw: true })).toMatchObject({
      eventDate: '2026-04-02',
      navAfter: '0.0000000000',
      notes: null,
      grossAmount: null,
      gpCarryAmount: null,
      lpNetAmount: null,
      refAmount: null,
      principalReturnedThisEvent: null,
      gpCarryOverridden: false,
      lpNetAmountOverridden: false,
      links: [],
    });
  });
});
