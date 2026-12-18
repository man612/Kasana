// Copied into the isolated backend runner only. Real HTTP handlers and
// PostgreSQL, synthetic users and the repository's mocked auth provider.
import { RESOURCE_TYPES, SHARE_PERMISSIONS, TRANSACTION_TRANSFER_NATURE } from '@bt/shared/types';
import { Money } from '@common/types/money';
import { beforeAll, describe, expect, it } from '@jest/globals';
import Accounts from '@models/accounts.model';
import Transactions from '@models/transactions.model';
import contract from '@tests/fixtures/lajur-transfer.json';
import * as h from '@tests/helpers';
import { randomUUID } from 'crypto';

function sendTransfer(payload: object, key: string) {
  return h.makeRequest({
    method: 'post',
    url: '/transactions',
    headers: { 'Idempotency-Key': key },
    payload,
    raw: false,
  });
}

function lookup(key: string) {
  return h.makeRequest({
    method: 'get',
    url: '/transactions/transfer-receipt',
    headers: { 'Idempotency-Key': key },
    raw: false,
  });
}

async function state(id: string) {
  const account = await Accounts.findByPk(id);
  if (!account) throw new Error('Synthetic account missing');
  const rows = await Transactions.findAll({ where: { accountId: id }, paranoid: false });
  return {
    cents: account.currentBalance.toCents(),
    amounts: rows.map((r) => r.amount.toCents()).sort((a, b) => a - b),
  };
}

const empty = { cents: 0, amounts: [] };

describe('Lajur lab first book', () => {
  // This suite runs alone. Select the same currency as the offline ledger
  // before the shared beforeEach creates its first user and account.
  beforeAll(() => {
    global.BASE_CURRENCY_CODE = 'IDR';
  });

  it('starts empty and retains exactly one first expense after an anonymous denial', async () => {
    const account = await h.createAccount({ raw: true });
    const payload = h.buildTransactionPayload({ accountId: account.id, amount: 12500 });
    expect(await state(account.id)).toEqual(empty);
    const denied = await h.withoutSession(() => h.createTransaction({ payload, raw: false }));
    expect(denied.statusCode).toBe(401);
    expect(await state(account.id)).toEqual(empty);
    const [row] = await h.createTransaction({ payload, raw: true });
    expect(row.currencyCode).toBe('IDR');
    expect(row.amount).toBe(12500);
    expect(await state(account.id)).toEqual({ cents: -1250000, amounts: [1250000] });
    expect(Money.fromDecimal('1.005').toCents()).toBe(101);
  });

  it('rejects an unshared account, prevents read-only writes and revokes reads', async () => {
    const account = await h.createAccount({ raw: true });
    const other = await h.provisionSecondUserWithBaseCurrency();
    const reader = await h.findAppUserByEmail({ email: other.email });
    const payload = h.buildTransactionPayload({ accountId: account.id, amount: 12500 });
    const attempt = () => h.asUser({ cookies: other.cookies, fn: () => h.createTransaction({ payload, raw: false }) });
    // Account detail explicitly returns null on no access. Check both the
    // payload and the collection, including after an accepted share is revoked.
    const verifyAccess = async (allowed: boolean) => {
      await h.asUser({
        cookies: other.cookies,
        fn: async () => {
          const detail = await h.getAccount({ id: account.id, raw: true });
          if (allowed) expect(detail.id).toBe(account.id);
          else expect(detail).toBeNull();
          const list = await h.getAccounts();
          if (allowed) {
            const visible = list.find((row) => row.id === account.id) as unknown as {
              userId: number;
              share: { isOwner: boolean };
            };
            expect(visible.userId).not.toBe(reader.id);
            expect(visible.share.isOwner).toBe(false);
          }
          expect(list.some((item) => item.id === account.id)).toBe(allowed);
        },
      });
    };
    await verifyAccess(false);
    expect([403, 404]).toContain((await attempt()).statusCode);
    expect(await state(account.id)).toEqual(empty);
    const resource = { resourceType: RESOURCE_TYPES.account, resourceId: account.id };
    const invite = await h.createShareInvitation({
      ...resource,
      inviteeEmail: other.email,
      permission: SHARE_PERMISSIONS.read,
      raw: true,
    });
    await h.asUser({ cookies: other.cookies, fn: () => h.acceptShareInvitation({ token: invite.token, raw: true }) });
    await verifyAccess(true);
    expect([403, 404]).toContain((await attempt()).statusCode);
    expect(await state(account.id)).toEqual(empty);
    await h.revokeShareMember({ ...resource, memberUserId: reader.id, raw: true });
    await verifyAccess(false);
    expect([403, 404]).toContain((await attempt()).statusCode);
    expect(await state(account.id)).toEqual(empty);
  });

  it('rejects a foreign transfer destination without a partial leg and balances an owned pair', async () => {
    const a = await h.createAccount({ raw: true });
    const b = await h.createAccount({ raw: true });
    const other = await h.provisionSecondUserWithBaseCurrency();
    const foreign = await h.asUser({ cookies: other.cookies, fn: () => h.createAccount({ raw: true }) });
    const payload = h.buildTransactionPayload({
      accountId: a.id,
      amount: 12500,
      destinationAccountId: foreign.id,
      destinationAmount: 12500,
      transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
    });
    const denied = await h.createTransaction({ payload, raw: false });
    expect([400, 403, 404, 422]).toContain(denied.statusCode);
    for (const account of [a, b, foreign]) expect(await state(account.id)).toEqual(empty);
    await h.createTransaction({ payload: { ...payload, destinationAccountId: b.id }, raw: true });
    expect(await state(a.id)).toEqual({ cents: -1250000, amounts: [1250000] });
    expect(await state(b.id)).toEqual({ cents: 1250000, amounts: [1250000] });
    expect(await state(foreign.id)).toEqual(empty);
  });

  it('rolls both balances and both rows back when the second insertion fails', async () => {
    const a = await h.createAccount({ raw: true });
    const b = await h.createAccount({ raw: true });
    const payload = h.buildTransactionPayload({
      accountId: a.id,
      amount: 12500,
      destinationAccountId: b.id,
      destinationAmount: 12500,
      transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
    });
    const key = randomUUID();
    const observed: unknown[] = [];
    Transactions.addHook('afterCreate', 'lab-opposite-failure', (row) => {
      const id = row.get('accountId');
      observed.push(id);
      if (id === b.id) throw new Error('Synthetic failure after destination insert');
    });
    try {
      expect((await h.createTransaction({ payload, raw: false })).statusCode).toBeGreaterThanOrEqual(400);
      expect(observed).toEqual([a.id, b.id]);
      expect(await state(a.id)).toEqual(empty);
      expect(await state(b.id)).toEqual(empty);
      observed.length = 0;
      const response = await sendTransfer(payload, key);
      expect(response.statusCode).toBeGreaterThanOrEqual(400);
    } finally {
      Transactions.removeHook('afterCreate', 'lab-opposite-failure');
    }
    expect(observed).toEqual([a.id, b.id]);
    expect(await state(a.id)).toEqual(empty);
    expect(await state(b.id)).toEqual(empty);
    expect((await lookup(key)).statusCode).toBe(404);
    // Hold the second insert open. A GET must neither expose an uncommitted
    // receipt nor turn its absence into a durable negative result.
    let release!: () => void;
    let signal!: () => void;
    const held = new Promise<void>((resolve) => {
      release = resolve;
    });
    const inserted = new Promise<void>((resolve) => {
      signal = resolve;
    });
    const timer = setTimeout(release, 8000);
    Transactions.addHook('afterCreate', 'lab-hold-credit', async (row) => {
      if (row.get('accountId') === b.id) {
        signal();
        await held;
      }
    });
    const first = sendTransfer(payload, key);
    try {
      await Promise.race([
        inserted,
        first.then(() => {
          throw new Error('Did not reach held credit');
        }),
      ]);
      expect((await lookup(key)).statusCode).toBe(404);
      expect(await state(a.id)).toEqual(empty);
      expect(await state(b.id)).toEqual(empty);
    } finally {
      clearTimeout(timer);
      release();
      Transactions.removeHook('afterCreate', 'lab-hold-credit');
    }
    expect((await first).statusCode).toBe(200);
    expect((await sendTransfer(payload, key)).statusCode).toBe(200);
    expect((await lookup(key)).statusCode).toBe(200);
    expect(await state(a.id)).toEqual({ cents: -1250000, amounts: [1250000] });
    expect(await state(b.id)).toEqual({ cents: 1250000, amounts: [1250000] });

    // Different keys, reversed account lock order in the requests.
    const reverse = { ...payload, accountId: b.id, destinationAccountId: a.id };
    const reverseKey = randomUUID();
    const forwardKey = randomUUID();
    const replies = await Promise.all([
      sendTransfer(reverse, reverseKey),
      sendTransfer(payload, forwardKey),
      sendTransfer(reverse, reverseKey),
    ]);
    expect(replies.map((r) => r.statusCode)).toEqual([200, 200, 200]);
    expect(replies[0].body.response).toEqual(replies[2].body.response);
    expect((await lookup(reverseKey)).body.response.legs[0].account).toBe(b.id);
    expect((await lookup(forwardKey)).body.response.legs[0].account).toBe(a.id);
    expect(await state(a.id)).toEqual({ cents: -1250000, amounts: [1250000, 1250000, 1250000] });
    expect(await state(b.id)).toEqual({ cents: 1250000, amounts: [1250000, 1250000, 1250000] });

    // Two clients disagree on the amount while racing for one key.
    // Either may win. The rejected intent must leave no leg or balance delta.
    const collision = randomUUID();
    const changed = { ...payload, amount: 3500, destinationAmount: 3500 };
    const attempts = await Promise.all([sendTransfer(payload, collision), sendTransfer(changed, collision)]);
    expect(attempts.map((r) => r.statusCode).sort()).toEqual([200, 409]);
    const winner = attempts[0].statusCode === 200 ? 12500 : 3500;
    const proof = await lookup(collision);
    expect(proof.statusCode).toBe(200);
    expect(proof.body.response.legs.map((leg: { signedRupiah: number }) => leg.signedRupiah)).toEqual([
      -winner,
      winner,
    ]);
    const amounts = [winner * 100, 1250000, 1250000, 1250000];
    expect(await state(a.id)).toEqual({ cents: -1250000 - winner * 100, amounts });
    expect(await state(b.id)).toEqual({ cents: 1250000 + winner * 100, amounts });
  });

  it('contrasts legacy duplicates with atomic actor-scoped concurrent retries and lost replies', async () => {
    const a = await h.createAccount({ raw: true });
    const b = await h.createAccount({ raw: true });
    const payload = h.buildTransactionPayload({
      accountId: a.id,
      destinationAccountId: b.id,
      amount: 12500,
      destinationAmount: 12500,
      transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
    });
    const ids = async (accountId: string) =>
      (await Transactions.findAll({ where: { accountId }, paranoid: false })).map((r) => r.transferId).sort();
    // Simulate a client dropping the result after commit, not a TCP fault.
    // This is a negative witness: do NOT use blind retries in the lab client.
    await h.createTransaction({ payload, raw: false });
    expect(await state(a.id)).toEqual({ cents: -1250000, amounts: [1250000] });
    expect(await state(b.id)).toEqual({ cents: 1250000, amounts: [1250000] });
    const original = await ids(a.id);
    expect(original).toHaveLength(1);
    expect(await ids(b.id)).toEqual(original);
    await h.createTransaction({ payload, raw: false });
    expect(await state(a.id)).toEqual({ cents: -2500000, amounts: [1250000, 1250000] });
    expect(await state(b.id)).toEqual({ cents: 2500000, amounts: [1250000, 1250000] });
    const pairs = await ids(a.id);
    expect(pairs).toContain(original[0]);
    expect(new Set(pairs).size).toBe(2);
    expect(pairs.every(Boolean)).toBe(true);
    expect(await ids(b.id)).toEqual(pairs);

    const source = await h.createAccount({ raw: true });
    const target = await h.createAccount({ raw: true });
    const single = { ...payload, accountId: source.id, destinationAccountId: target.id };
    const key = randomUUID();
    const send = () => sendTransfer(single, key);
    expect((await h.withoutSession(send)).statusCode).toBe(401);
    expect((await h.withoutSession(() => lookup(key))).statusCode).toBe(401);
    expect([400, 422]).toContain((await lookup('bad-key')).statusCode);
    expect((await lookup(key)).statusCode).toBe(404);
    expect([400, 422]).toContain((await sendTransfer(single, 'bad-key')).statusCode);
    expect([400, 422]).toContain((await sendTransfer({ ...single, destinationAmount: 1 }, key)).statusCode);
    expect(await state(source.id)).toEqual(empty);
    expect(await state(target.id)).toEqual(empty);

    // Minimal owner projection also consumed by the Android contract test.
    // Only normalize the actor and UUIDs. Preserve balances, currency,
    // owner flags and status exactly as served by GET /accounts.
    const owner = (await Accounts.findByPk(source.id, { rejectOnEmpty: true })).userId;
    const projection = async () => {
      const reply = await h.makeRequest({ method: 'get', url: '/accounts', raw: false });
      expect(reply.statusCode).toBe(200);
      type Item = {
        id: string;
        userId: number;
        currencyCode: string;
        currentBalance: number;
        status: string;
        share?: { isOwner: boolean };
      };
      const accounts = reply.body.response as Item[];
      return [source.id, target.id].flatMap((id, index) =>
        accounts.filter((row) => row.id === id).map((row) => {
          expect(row.userId).toBe(owner);
          return {
            id: contract.response.legs[index].account,
            userId: Number(contract.response.actor),
            currencyCode: row.currencyCode,
            currentBalance: row.currentBalance,
            status: row.status,
            share: { isOwner: row.share?.isOwner },
          };
        }),
      );
    };
    const beforeTransfer = contract.response.legs.map((leg) => ({
      id: leg.account,
      userId: 7,
      currencyCode: 'IDR',
      currentBalance: 0,
      status: 'active',
      share: { isOwner: true },
    }));
    expect(await projection()).toStrictEqual(beforeTransfer);
    const [left, right] = await Promise.all([send(), send()]);
    expect(left.statusCode).toBe(200);
    expect(right.statusCode).toBe(200);
    expect(left.body.response).toHaveLength(2);
    expect(right.body.response).toEqual(left.body.response);
    const [debit, credit] = left.body.response;
    const evidence = {
      actor: String(debit.userId),
      command: key,
      legs: [
        { row: debit.id, account: source.id, signedRupiah: -12500, pair: debit.transferId },
        { row: credit.id, account: target.id, signedRupiah: 12500, pair: debit.transferId },
      ],
    };
    expect(await projection()).toStrictEqual(beforeTransfer.map((row, i) => ({
      ...row,
      currentBalance: contract.response.legs[i].signedRupiah,
    })));
    const verified = await lookup(key);
    expect(verified.statusCode).toBe(200);
    expect(verified.body.response).toEqual(evidence);
    expect((verified as unknown as { headers: Record<string, string> }).headers['cache-control']).toContain('no-store');
    // Compare the full HTTP body with the Android host input. Substitute only
    // per-run IDs, preserving the exact JSON types, signs and envelope.
    const wire = verified as unknown as { text: string; headers: Record<string, string> };
    expect(wire.headers['content-type']).toMatch(/^application\/json\b/i);
    const [outgoing, incoming] = contract.response.legs;
    let normalized = wire.text;
    for (const [actual, stable] of [
      [String(debit.userId), contract.response.actor],
      [key, contract.response.command],
      [debit.id, outgoing.row],
      [credit.id, incoming.row],
      [source.id, outgoing.account],
      [target.id, incoming.account],
      [debit.transferId, outgoing.pair],
    ]) {
      normalized = normalized.replaceAll(JSON.stringify(actual), JSON.stringify(stable));
    }
    expect(normalized).toBe(JSON.stringify(contract));
    // Even an authorized receipt read cannot change a balance or add a posting.
    expect(await state(source.id)).toEqual({ cents: -1250000, amounts: [1250000] });
    expect(await state(target.id)).toEqual({ cents: 1250000, amounts: [1250000] });
    expect((await lookup(key.toUpperCase())).body.response).toEqual(evidence);
    const replay = await sendTransfer(Object.fromEntries(Object.entries(single).reverse()), key);
    expect(replay.statusCode).toBe(200);
    expect(replay.body.response).toEqual(left.body.response);
    expect((await sendTransfer({ ...single, amount: 100, destinationAmount: 100 }, key)).statusCode).toBe(409);
    expect((await sendTransfer({ ...single, destinationAccountId: b.id }, key)).statusCode).toBe(409);
    expect(await state(source.id)).toEqual({ cents: -1250000, amounts: [1250000] });
    expect(await state(target.id)).toEqual({ cents: 1250000, amounts: [1250000] });
    expect(await ids(source.id)).toHaveLength(1);
    expect(await ids(source.id)).toEqual(await ids(target.id));

    const other = await h.provisionSecondUserWithBaseCurrency();
    await h.asUser({
      cookies: other.cookies,
      fn: async () => {
        expect((await send()).statusCode).toBe(404);
        expect((await lookup(key)).statusCode).toBe(404);
        const x = await h.createAccount({ raw: true });
        const y = await h.createAccount({ raw: true });
        const own = h.buildTransactionPayload({
          accountId: x.id,
          categoryId: undefined,
          destinationAccountId: y.id,
          amount: 12500,
          destinationAmount: 12500,
          transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
        });
        const ownResult = await sendTransfer(own, key);
        expect(ownResult.statusCode).toBe(200);
        const theirReceipt = (await lookup(key)).body.response;
        expect(theirReceipt.actor).not.toEqual(evidence.actor);
        expect(theirReceipt.legs.map((leg: { account: string }) => leg.account)).toEqual([x.id, y.id]);
        expect(await ids(x.id)).not.toEqual(await ids(source.id));
        expect(await state(x.id)).toEqual({ cents: -1250000, amounts: [1250000] });
        expect(await state(y.id)).toEqual({ cents: 1250000, amounts: [1250000] });
      },
    });
    expect((await send()).body.response).toEqual(left.body.response);
    expect((await lookup(key)).body.response).toEqual(evidence);
    // A deliberate second intent with identical amounts remains independent.
    expect((await sendTransfer(single, randomUUID())).statusCode).toBe(200);
    expect(new Set(await ids(source.id)).size).toBe(2);
    expect(await state(source.id)).toEqual({ cents: -2500000, amounts: [1250000, 1250000] });
    expect(await state(target.id)).toEqual({ cents: 2500000, amounts: [1250000, 1250000] });
    // Simulate a lost grant after commit in this isolated DB only. Conceal
    // the receipt like a missing key and preserve both postings on replay.
    const replacement = await h.findAppUserByEmail({ email: other.email });
    await Accounts.update({ userId: replacement.id }, { where: { id: target.id } });
    try {
      expect(await projection()).toStrictEqual([{ ...beforeTransfer[0], currentBalance: -25000 }]);
      const hidden = await lookup(key);
      expect(hidden.statusCode).toBe(404);
      expect(hidden.body.response).not.toEqual(evidence);
      expect((await send()).statusCode).toBe(404);
      expect(await ids(source.id)).toHaveLength(2);
      expect(await ids(target.id)).toHaveLength(2);
    } finally {
      await Accounts.update({ userId: debit.userId }, { where: { id: target.id } });
    }
    expect((await lookup(key)).body.response).toEqual(evidence);
    expect(await projection()).toStrictEqual(beforeTransfer.map((row, i) => ({
      ...row,
      currentBalance: contract.response.legs[i].signedRupiah * 2,
    })));
    // Hold the actual HTTP handler after request validation, immediately
    // before its ordered owner query. A second transaction changes ownership
    // while it waits. Exercise new reservations, replay and receipt reads.
    // Never use a wall-clock sleep as proof the handler reached the barrier.
    const pendingKey = randomUUID();
    const pendingBody = { ...single, amount: 3200, destinationAmount: 3200 };
    const sourceBefore = await state(source.id);
    const targetBefore = await state(target.id);
    for (const [name, attempt] of [
      ['lookup', () => lookup(key)],
      ['replay', send],
      ['reserve', () => sendTransfer(pendingBody, pendingKey)],
    ] as const) {
      let unblock!: () => void;
      let reached!: () => void;
      const barrier = new Promise<void>((resolve) => {
        unblock = resolve;
      });
      const entered = new Promise<void>((resolve) => {
        reached = resolve;
      });
      let timedOut = false;
      const timer = setTimeout(() => {
        timedOut = true;
        unblock();
      }, 8000);
      const hook = 'lab-await-owner-' + name;
      Accounts.addHook('beforeFind', hook, async (options) => {
        const filter = options.where as { id?: unknown; userId?: number; currencyCode?: string };
        if (!options.lock || filter?.userId !== debit.userId || filter.currencyCode !== 'IDR') return;
        if (!Array.isArray(filter.id) || !filter.id.includes(source.id) || !filter.id.includes(target.id)) return;
        reached();
        await barrier;
      });
      const held = attempt();
      try {
        await Promise.race([
          entered,
          held.then(() => {
            throw new Error('Owner query was not reached: ' + name);
          }),
        ]);
        await Accounts.update({ userId: replacement.id }, { where: { id: target.id } });
        unblock();
        const denied = await held;
        expect(timedOut).toBe(false);
        expect(denied.statusCode).toBe(404);
        expect(denied.body.response).not.toHaveProperty('legs');
        expect(await state(source.id)).toEqual(sourceBefore);
        expect(await state(target.id)).toEqual(targetBefore);
      } finally {
        unblock();
        clearTimeout(timer);
        Accounts.removeHook('beforeFind', hook);
        await Promise.allSettled([held]);
        await Accounts.update({ userId: debit.userId }, { where: { id: target.id } });
      }
      expect((await lookup(key)).body.response).toEqual(evidence);
      expect((await lookup(pendingKey)).statusCode).toBe(404);
    }
    // A failed reservation must leave no command. A fresh explicit intent
    // with a different amount under that unused key must not see a conflict.
    const burstFrom = await h.createAccount({ raw: true });
    const burstTo = await h.createAccount({ raw: true });
    const freshBody = {
      ...pendingBody,
      accountId: burstFrom.id,
      destinationAccountId: burstTo.id,
      amount: 4200,
      destinationAmount: 4200,
    };
    const parallel = await Promise.all(Array.from({ length: 6 }, () => sendTransfer(freshBody, pendingKey)));
    for (const result of parallel) {
      expect(result.statusCode).toBe(200);
      expect(result.body.response).toEqual(parallel[0].body.response);
    }
    const reads = await Promise.all(Array.from({ length: 4 }, () => lookup(pendingKey)));
    for (const read of reads) {
      expect(read.statusCode).toBe(200);
      expect(read.body.response.legs.map((leg: { signedRupiah: number }) => leg.signedRupiah)).toEqual([-4200, 4200]);
      expect(read.body.response).toEqual(reads[0].body.response);
    }
    expect(await state(burstFrom.id)).toEqual({ cents: -420000, amounts: [420000] });
    expect(await state(burstTo.id)).toEqual({ cents: 420000, amounts: [420000] });
    // This is a test-only capture for the disconnected Android host. Emit
    // selected synthetic values only. Never serialize a request, user, cookie,
    // arbitrary header, provider or error response. Keep the random IDs so a
    // consumer cannot silently substitute the fixed normalized fixture.
    const traceFrom = await h.createAccount({ raw: true });
    const traceTo = await h.createAccount({ raw: true });
    const traceKey = randomUUID();
    const traceBody = {
      ...single,
      accountId: traceFrom.id,
      destinationAccountId: traceTo.id,
      amount: 31700,
      destinationAmount: 31700,
    };
    const snapshot = async (balances: number[]) => {
      const get = await h.makeRequest({ method: 'get', url: '/accounts', raw: false });
      expect(get.statusCode).toBe(200);
      expect(get.body.status).toBe('success');
      const rows = get.body.response as {
        id: string; userId: number; status: string; currencyCode: string;
        currentBalance: number; share: { isOwner: boolean };
      }[];
      const selected = [traceFrom.id, traceTo.id].flatMap((id) =>
        rows.filter((r) => r.id === id).map((r) => ({
          id: r.id, userId: r.userId, status: r.status, currencyCode: r.currencyCode,
          currentBalance: r.currentBalance, share: { isOwner: r.share.isOwner },
        })),
      );
      expect(selected).toStrictEqual(balances.map((balance, i) => ({
        id: [traceFrom.id, traceTo.id][i], userId: owner, status: 'active', currencyCode: 'IDR',
        currentBalance: balance, share: { isOwner: true },
      })));
      return { status: get.body.status, response: selected };
    };
    const start = await snapshot([0, 0]);
    const missing = (await lookup(traceKey)).statusCode;
    const expired = (await h.withoutSession(() => lookup(traceKey))).statusCode;
    expect([missing, expired]).toEqual([404, 401]);
    const booked = await sendTransfer(traceBody, traceKey);
    expect(booked.statusCode).toBe(200);
    const after = await snapshot([-31700, 31700]);
    const readBack = await lookup(traceKey);
    expect(readBack.statusCode).toBe(200);
    const [out, into] = booked.body.response;
    const body = {
      status: 'success',
      response: {
        actor: String(owner), command: traceKey,
        legs: [
          { row: out.id, account: traceFrom.id, signedRupiah: -31700, pair: out.transferId },
          { row: into.id, account: traceTo.id, signedRupiah: 31700, pair: out.transferId },
        ],
      },
    };
    expect(readBack.body).toStrictEqual(body);
    const received = readBack as unknown as { text: string; headers: Record<string, string> };
    expect(received.text).toBe(JSON.stringify(body));
    const contentType = received.headers['content-type'];
    const cacheControl = received.headers['cache-control'];
    expect(contentType).toMatch(/^application\/json(?:; charset=utf-8)?$/i);
    expect(cacheControl).toBe('private, no-store');
    const proof = { code: readBack.statusCode, contentType, cacheControl, body: received.text };
    await Accounts.update({ userId: replacement.id }, { where: { id: traceTo.id } });
    let removed;
    try {
      const limited = await snapshot([-31700]);
      const concealed = await lookup(traceKey);
      expect(concealed.statusCode).toBe(404);
      expect(concealed.body.response).not.toHaveProperty('legs');
      removed = { limited, code: concealed.statusCode };
    } finally {
      await Accounts.update({ userId: owner }, { where: { id: traceTo.id } });
    }
    const restored = await snapshot([-31700, 31700]);
    expect((await lookup(traceKey)).body).toStrictEqual(body);
    const conflict = (await sendTransfer({ ...traceBody, amount: 1, destinationAmount: 1 }, traceKey)).statusCode;
    expect(conflict).toBe(409);
    expect(await state(traceFrom.id)).toEqual({ cents: -3170000, amounts: [3170000] });
    expect(await state(traceTo.id)).toEqual({ cents: 3170000, amounts: [3170000] });
    const observation = { start, missing, expired, after, proof, removed, restored, conflict };
    process.stdout.write('LAJUR_SYNTHETIC_V1 ' + JSON.stringify(observation) + '\n');

    // Corrupt a separate legacy pair in this fixture only. The two
    // originally signed rows are unmodified and still have matching hashes.
    const extra = await Transactions.findOne({ where: { accountId: a.id }, rejectOnEmpty: true });
    const oldPair = extra.transferId;
    try {
      await Transactions.update({ transferId: debit.transferId }, { where: { id: extra.id } });
      expect((await lookup(key)).statusCode).toBe(409);
      expect((await send()).statusCode).toBe(409);
    } finally {
      await Transactions.update({ transferId: oldPair }, { where: { id: extra.id } });
    }
    expect((await lookup(key)).body.response).toEqual(evidence);
    // A planned leg cannot substantiate a posted transfer, even with a valid pair ID.
    await Transactions.update({ isPlanned: true }, { where: { id: debit.id } });
    expect((await lookup(key)).statusCode).toBe(409);
    expect((await send()).statusCode).toBe(409);
    await Transactions.update({ isPlanned: false }, { where: { id: debit.id } });
    // Simulate evidence changing under the original key. Never re-post.
    await Transactions.update({ note: 'Edited' }, { where: { id: left.body.response[0].id } });
    expect((await lookup(key)).statusCode).toBe(409);
    expect((await send()).statusCode).toBe(409);
    expect(await ids(source.id)).toHaveLength(2);
    expect(await ids(target.id)).toHaveLength(2);
  });

  it('preserves both independent expenses submitted concurrently on one IDR account', async () => {
    const account = await h.createAccount({ raw: true });
    const send = (amount: number) =>
      h.createTransaction({ payload: h.buildTransactionPayload({ accountId: account.id, amount }), raw: true });
    const [[left], [right]] = await Promise.all([send(12500), send(37500)]);
    expect(left.id).not.toEqual(right.id);
    expect(await state(account.id)).toEqual({ cents: -5000000, amounts: [1250000, 3750000] });
  });

  it('removes transaction visibility on revocation and rejects a missing session', async () => {
    const account = await h.createAccount({ raw: true });
    const other = await h.provisionSecondUserWithBaseCurrency();
    const reader = await h.findAppUserByEmail({ email: other.email });
    const payload = h.buildTransactionPayload({ accountId: account.id, amount: 12500 });
    const [row] = await h.createTransaction({ payload, raw: true });
    const resource = { resourceType: RESOURCE_TYPES.account, resourceId: account.id };
    const invite = await h.createShareInvitation({
      ...resource,
      inviteeEmail: other.email,
      permission: SHARE_PERMISSIONS.read,
      raw: true,
    });
    const read = () => h.getTransactionById({ id: row.id, raw: false });
    const visible = await h.asUser({
      cookies: other.cookies,
      fn: async () => {
        await h.acceptShareInvitation({ token: invite.token, raw: true });
        return read();
      },
    });
    expect(visible.statusCode).toBe(200);
    expect(visible.body.response?.id).toBe(row.id);
    expect(visible.body.response?.canEdit).toBe(false);
    await h.revokeShareMember({ ...resource, memberUserId: reader.id, raw: true });
    const denied = await h.asUser({ cookies: other.cookies, fn: read });
    expect(denied.statusCode).toBe(200);
    expect(denied.body.response).toBeNull();
    const absent = await h.withoutSession(read);
    expect(absent.statusCode).toBe(401);
    expect(absent.body.response).toEqual({ code: 'UNAUTHENTICATED', message: 'Unauthorized' });
    expect(await state(account.id)).toEqual({ cents: -1250000, amounts: [1250000] });
  });
});
