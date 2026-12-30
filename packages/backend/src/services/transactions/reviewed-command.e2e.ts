import { TRANSACTION_TRANSFER_NATURE, TRANSACTION_TYPES } from '@bt/shared/types';
import { createTransactionBodySchema } from '@controllers/transactions.controller/schemas';
import { expect, it, jest } from '@jest/globals';
import { ConflictError, NotFoundError } from '@js/errors';
import Accounts from '@models/accounts.model';
import { connection } from '@models/index';
import Payees from '@models/payees.model';
import { findTransactions } from '@models/transactions-query';
import { mergePayees } from '@services/payees/payees.service';
import * as helpers from '@tests/helpers';
import { randomUUID } from 'node:crypto';
import { setTimeout as delay } from 'node:timers/promises';
import { QueryTypes } from 'sequelize';

import { createKeyedTransfer, getTransferReceipt } from './create-keyed-transfer';
import { type BookCommand, readBookReceipt, runBookCommand, settleBookCommand } from './reviewed-command';

jest.retryTimes(0);
global.BASE_CURRENCY_CODE = 'IDR';

async function account() {
  const created = await helpers.createAccount({
    payload: helpers.buildAccountPayload({ initialBalance: 1000 }),
    raw: true,
  });
  const row = await Accounts.findByPk(created.id);
  if (!row) throw Error('Missing account');
  return row;
}

async function review(actor: number, ids: string[]) {
  const rows = await findTransactions({
    access: { creator: actor },
    planned: 'include',
    balanceAdjustments: 'include',
    completeness: 'all',
    where: { id: ids },
    paranoid: false,
  });
  return ids.map((id) => ({ id, version: rows.find((r) => r.id === id)!.reviewVersion }));
}

// Hold the selected row until two independent DB sessions have reached their lock
// requests. Do not substitute sequential stale calls or sleep-based ordering.
async function contend(
  id: string,
  left: () => Promise<unknown>,
  right: () => Promise<unknown>,
  resource: 'account' | 'payee' = 'account',
) {
  const db = Accounts.sequelize;
  if (!db) throw Error('Missing test connection');
  let release!: () => void;
  let ready!: () => void;
  const opened = new Promise<void>((resolve) => {
    ready = resolve;
  });
  const barrier = new Promise<void>((resolve) => {
    release = resolve;
  });
  const holder = db.transaction(async () => {
    if (resource === 'account') await Accounts.findByPk(id, { lock: true });
    else await Payees.findByPk(id, { lock: true });
    ready();
    await barrier;
  });
  await Promise.race([opened, holder]);
  const results = Promise.allSettled([left(), right()]);
  let waiting = 0;
  try {
    for (let n = 0; n < 150 && waiting < 2; n++) {
      const [state] = await db.query<{ total: number }>(
        "SELECT count(*)::integer AS total FROM pg_stat_activity WHERE datname=current_database() AND wait_event_type='Lock' AND query LIKE $pattern",
        {
          type: QueryTypes.SELECT,
          bind: { pattern: resource === 'account' ? '%Accounts%FOR UPDATE%' : '%Payees%FOR UPDATE%' },
        },
      );
      if (!state) throw Error('Missing database lock count');
      waiting = state.total;
      if (waiting < 2) await delay(20);
    }
  } finally {
    release();
    await holder;
  }
  const replies = await results;
  expect(waiting).toBeGreaterThanOrEqual(2);
  expect(replies.filter((r) => r.status === 'fulfilled')).toHaveLength(1);
  const failure = replies.find((r) => r.status === 'rejected');
  const Expected = resource === 'account' ? ConflictError : NotFoundError;
  expect(failure?.status === 'rejected' && failure.reason instanceof Expected).toBe(true);
  return replies[0].status === 'fulfilled' ? 0 : 1;
}

async function race(actor: number, left: BookCommand, right: BookCommand) {
  const [source] = left.accounts;
  if (!source) throw Error('Missing reviewed account');
  await contend(
    source.id,
    () => runBookCommand(actor, left),
    () => runBookCommand(actor, right),
  );
}

it('serializes two writers and prevents old trash from purging a new deletion', async () => {
  const a = await account();
  const [tx] = await helpers.createTransaction({
    payload: helpers.buildTransactionPayload({
      accountId: a.id,
      amount: 100,
      transactionType: TRANSACTION_TYPES.expense,
    }),
    raw: true,
  });
  const actor = a.userId;
  const reviewed = { accounts: [{ id: a.id, balance: 900 }], rows: await review(actor, [tx!.id]) };
  await race(
    actor,
    { ...reviewed, command: randomUUID(), operation: 'edit', payload: { note: 'a' } },
    { ...reviewed, command: randomUUID(), operation: 'edit', payload: { note: 'b' } },
  );
  const command = {
    ...reviewed,
    rows: await review(actor, [tx!.id]),
    operation: 'trash' as const,
    command: randomUUID(),
  };
  await runBookCommand(actor, command);
  const removed = { accounts: [{ id: a.id, balance: 1000 }], rows: await review(actor, [tx!.id]) };
  await runBookCommand(actor, { ...removed, operation: 'restore', command: randomUUID() });
  await runBookCommand(actor, { ...command, rows: await review(actor, [tx!.id]), command: randomUUID() });
  await expect(runBookCommand(actor, { ...removed, operation: 'purge', command: randomUUID() })).rejects.toBeInstanceOf(
    ConflictError,
  );
  const current = { ...removed, rows: await review(actor, [tx!.id]) };
  await race(
    actor,
    { ...current, command: randomUUID(), operation: 'restore' },
    { ...current, command: randomUUID(), operation: 'purge' },
  );
}, 30000);

it('recovers a committed adjustment by command and rejects payload reuse, rollback and another actor', async () => {
  const a = await account();
  const request: BookCommand = {
    command: randomUUID(),
    operation: 'adjust',
    payload: { targetBalance: 1500 },
    accounts: [{ id: a.id, balance: 1000 }],
    rows: [],
  };
  const actor = a.userId;
  const first = await runBookCommand(actor, request);
  expect(await readBookReceipt(actor, request.command)).toEqual(first);
  expect(await runBookCommand(actor, request)).toEqual(first);
  await expect(runBookCommand(actor, { ...request, payload: { targetBalance: 1600 } })).rejects.toBeInstanceOf(
    ConflictError,
  );
  await expect(readBookReceipt(actor + 1, request.command)).rejects.toBeInstanceOf(NotFoundError);
  const rollback = {
    ...request,
    command: randomUUID(),
    accounts: [{ id: a.id, balance: 1500 }],
    payload: { targetBalance: 1200 },
  };
  await expect(
    connection.sequelize.transaction(async () => {
      await runBookCommand(actor, rollback);
      throw Error('forced rollback');
    }),
  ).rejects.toThrow('forced rollback');
  await expect(readBookReceipt(actor, rollback.command)).rejects.toBeInstanceOf(NotFoundError);
  expect((await a.reload()).currentBalance.toNumber()).toBe(1500);
});

it('requires both transfer legs and both balances before adjusting either side', async () => {
  const a = await account();
  const b = await account();
  const [out, incoming] = await helpers.createTransaction({
    payload: {
      ...helpers.buildTransactionPayload({ accountId: a.id, amount: 100, transactionType: TRANSACTION_TYPES.expense }),
      destinationAccountId: b.id,
      destinationAmount: 100,
      transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
    },
    raw: true,
  });
  const rows = await review(a.userId, [out!.id, incoming!.id]);
  const edit: BookCommand = {
    operation: 'edit',
    payload: { amount: 150, note: 'Pair' },
    command: randomUUID(),
    accounts: [
      { id: a.id, balance: 900 },
      { id: b.id, balance: 1100 },
    ],
    rows,
  };
  await expect(runBookCommand(a.userId, { ...edit, rows: rows.slice(0, 1) })).rejects.toBeInstanceOf(ConflictError);
  await runBookCommand(a.userId, edit);
  expect((await a.reload()).currentBalance.toNumber()).toBe(850);
  expect((await b.reload()).currentBalance.toNumber()).toBe(1150);
});

it('seals an interrupted command without posting, even after a lost settlement reply', async () => {
  const a = await account();
  const request: BookCommand = {
    operation: 'adjust',
    command: randomUUID(),
    accounts: [{ id: a.id, balance: 1000 }],
    rows: [],
    payload: { targetBalance: 1200 },
  };
  const actor = a.userId;
  const closed = { command: request.command, source: a.id, operation: 'cancelled', ids: [] };
  await expect(settleBookCommand(actor, request.command, randomUUID())).rejects.toBeInstanceOf(NotFoundError);
  expect(await settleBookCommand(actor, request.command, a.id)).toEqual(closed);
  expect(await settleBookCommand(actor, request.command, a.id)).toEqual(closed);
  await expect(runBookCommand(actor, request)).rejects.toBeInstanceOf(ConflictError);
  await expect(readBookReceipt(actor, request.command)).rejects.toBeInstanceOf(NotFoundError);
  expect((await a.reload()).currentBalance.toNumber()).toBe(1000);
  const next = { ...request, command: randomUUID() };
  const saved = await runBookCommand(actor, next);
  expect(await settleBookCommand(actor, next.command, a.id)).toEqual(saved);
  await expect(settleBookCommand(actor, next.command, randomUUID())).rejects.toBeInstanceOf(NotFoundError);
  expect((await a.reload()).currentBalance.toNumber()).toBe(1200);
});

it('resolves competing settlement and delivery with one durable outcome', async () => {
  const a = await account();
  const actor = a.userId;
  const request: BookCommand = {
    command: randomUUID(),
    operation: 'adjust',
    payload: { targetBalance: 1750 },
    accounts: [{ id: a.id, balance: 1000 }],
    rows: [],
  };
  const [delivery, settlement] = await Promise.allSettled([
    runBookCommand(actor, request),
    settleBookCommand(actor, request.command, a.id),
  ]);
  const proof = await settleBookCommand(actor, request.command, a.id);
  expect(settlement).toEqual({ status: 'fulfilled', value: proof });
  if (proof.operation === 'cancelled') {
    expect(delivery.status === 'rejected' && delivery.reason instanceof ConflictError).toBe(true);
    expect((await a.reload()).currentBalance.toNumber()).toBe(1000);
  } else {
    expect(delivery).toEqual({ status: 'fulfilled', value: proof });
    expect(await readBookReceipt(actor, request.command)).toEqual(proof);
    expect((await a.reload()).currentBalance.toNumber()).toBe(1750);
  }
});

it('prevents a stale direct transfer and binds both reviewed balances to the original intent', async () => {
  const a = await account();
  const b = await account();
  const key = randomUUID();
  const actor = a.userId;
  const body = createTransactionBodySchema.parse({
    accountId: a.id,
    destinationAccountId: b.id,
    transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
    amount: 150,
    destinationAmount: 150,
    paymentType: 'cash',
    transactionType: TRANSACTION_TYPES.expense,
    note: 'Transfer',
  });
  const command = { actor, key, body, review: { source: 1000, destination: 1000 } };
  for (const review of [
    { source: 999, destination: 1000 },
    { source: 1000, destination: 1001 },
  ]) {
    await expect(createKeyedTransfer({ ...command, review })).rejects.toBeInstanceOf(ConflictError);
    await expect(getTransferReceipt({ actor, key })).rejects.toBeInstanceOf(NotFoundError);
    expect((await a.reload()).currentBalance.toNumber()).toBe(1000);
    expect((await b.reload()).currentBalance.toNumber()).toBe(1000);
  }
  const first = await createKeyedTransfer(command);
  expect(await createKeyedTransfer(command)).toEqual(first);
  await expect(createKeyedTransfer({ ...command, review: { source: 850, destination: 1150 } })).rejects.toBeInstanceOf(
    ConflictError,
  );
  expect((await getTransferReceipt({ actor, key })).legs).toHaveLength(2);
  expect((await a.reload()).currentBalance.toNumber()).toBe(850);
  expect((await b.reload()).currentBalance.toNumber()).toBe(1150);
});

it('commits exactly one of two opposing transfers reviewed against the same balances', async () => {
  const a = await account();
  const b = await account();
  const actor = a.userId;
  const order = (from: string, to: string) => ({
    actor,
    key: randomUUID(),
    review: { source: 1000, destination: 1000 },
    body: createTransactionBodySchema.parse({
      accountId: from,
      destinationAccountId: to,
      transferNature: TRANSACTION_TRANSFER_NATURE.common_transfer,
      amount: 150,
      destinationAmount: 150,
      paymentType: 'cash',
      transactionType: TRANSACTION_TYPES.expense,
      note: 'Transfer',
    }),
  });
  const forward = order(a.id, b.id);
  const reverse = order(b.id, a.id);
  const winner = await contend(
    a.id,
    () => createKeyedTransfer(forward),
    () => createKeyedTransfer(reverse),
  );
  const accepted = winner === 0 ? forward : reverse;
  const rejected = winner === 0 ? reverse : forward;
  const proof = await getTransferReceipt({ actor, key: accepted.key });
  expect(proof.legs).toHaveLength(2);
  await expect(getTransferReceipt({ actor, key: rejected.key })).rejects.toBeInstanceOf(NotFoundError);
  await createKeyedTransfer(accepted);
  expect(await getTransferReceipt({ actor, key: accepted.key })).toEqual(proof);
  expect((await a.reload()).currentBalance.toNumber()).toBe(winner === 0 ? 850 : 1150);
  expect((await b.reload()).currentBalance.toNumber()).toBe(winner === 0 ? 1150 : 850);
});

it('locks the opening balance against a simultaneous adjustment and rejects stale settings', async () => {
  const a = await account();
  const actor = a.userId;
  const before = {
    kind: a.accountCategory,
    payment: a.defaultPaymentType,
    credit: a.creditLimit.toNumber(),
    opening: 1000,
  };
  const base = { accounts: [{ id: a.id, balance: 1000 }], rows: [] };
  const configure: BookCommand = {
    ...base,
    command: randomUUID(),
    operation: 'configure',
    payload: { before, after: { ...before, opening: 1400 } },
  };
  const adjust: BookCommand = {
    ...base,
    command: randomUUID(),
    operation: 'adjust',
    payload: { targetBalance: 900 },
  };
  const winner = await contend(
    a.id,
    () => runBookCommand(actor, configure),
    () => runBookCommand(actor, adjust),
  );
  const accepted = winner === 0 ? configure : adjust;
  const rejected = winner === 0 ? adjust : configure;
  const proof = await readBookReceipt(actor, accepted.command);
  expect(await runBookCommand(actor, accepted)).toEqual(proof);
  await expect(readBookReceipt(actor, rejected.command)).rejects.toBeInstanceOf(NotFoundError);
  await a.reload();
  expect(a.initialBalance.toNumber()).toBe(winner === 0 ? 1400 : 1000);
  expect(a.currentBalance.toNumber()).toBe(winner === 0 ? 1400 : 900);
  const entries = await findTransactions({
    access: { creator: actor },
    planned: 'include',
    balanceAdjustments: 'include',
    completeness: 'all',
    where: { accountId: a.id },
  });
  expect(entries).toHaveLength(winner === 0 ? 0 : 1);
  const stale = {
    ...configure,
    command: randomUUID(),
    accounts: [{ id: a.id, balance: a.currentBalance.toNumber() }],
    payload: { ...configure.payload, before: { ...before, opening: 999 } },
  };
  await expect(runBookCommand(actor, stale)).rejects.toBeInstanceOf(ConflictError);
  await expect(readBookReceipt(actor, stale.command)).rejects.toBeInstanceOf(NotFoundError);
}, 30000);

it('serializes tag membership, rejects a stale batch atomically and preserves both amounts', async () => {
  const a = await account();
  const actor = a.userId;
  const tag = await helpers.createTag({ payload: helpers.buildTagPayload({ name: 'A1 scope' }), raw: true });
  const keys: string[] = [];
  for (const amount of [100, 200]) {
    const [tx] = await helpers.createTransaction({
      payload: helpers.buildTransactionPayload({ accountId: a.id, amount, transactionType: TRANSACTION_TYPES.expense }),
      raw: true,
    });
    if (!tx) throw Error('Expected saved expense');
    keys.push(tx.id);
  }
  const request: BookCommand = {
    command: randomUUID(),
    accounts: [{ id: a.id, balance: 700 }],
    operation: 'tags',
    rows: await review(actor, keys),
    payload: { tag: tag.id, name: tag.name, prior: [[], []], add: true },
  };
  await race(actor, request, { ...request, command: randomUUID() });
  const stale = {
    ...request,
    rows: await review(actor, keys),
    command: randomUUID(),
    payload: { ...request.payload, add: false, prior: [[tag.id], []] },
  };
  await expect(runBookCommand(actor, stale)).rejects.toBeInstanceOf(ConflictError);
  await expect(readBookReceipt(actor, stale.command)).rejects.toBeInstanceOf(NotFoundError);
  for (const id of keys) {
    const saved = await helpers.getTransactionById({ id, raw: true });
    expect(saved?.tags?.map((item) => item.id)).toContain(tag.id);
  }
  expect((await a.reload()).currentBalance.toNumber()).toBe(700);
}, 30000);

it('rejects expired restore and purge even before retention cleanup runs', async () => {
  const a = await account();
  const actor = a.userId;
  const [tx] = await helpers.createTransaction({
    payload: helpers.buildTransactionPayload({
      accountId: a.id,
      amount: 100,
      transactionType: TRANSACTION_TYPES.expense,
    }),
    raw: true,
  });
  if (!tx) throw Error('Expected saved expense');
  await runBookCommand(actor, {
    operation: 'trash',
    command: randomUUID(),
    accounts: [{ id: a.id, balance: 900 }],
    rows: await review(actor, [tx.id]),
  });
  await connection.sequelize.query(
    'UPDATE "Transactions" SET "deletedAt" = $past WHERE id = $id AND "deletedAt" IS NOT NULL',
    { bind: { id: tx.id, past: new Date(Date.UTC(2001, 0, 1)) } },
  );
  const rows = await review(actor, [tx.id]);
  for (const operation of ['restore', 'purge'] as const) {
    const command = randomUUID();
    await expect(
      runBookCommand(actor, { operation, command, accounts: [{ id: a.id, balance: 1000 }], rows }),
    ).rejects.toBeInstanceOf(ConflictError);
    await expect(readBookReceipt(actor, command)).rejects.toBeInstanceOf(NotFoundError);
  }
  expect(await review(actor, [tx.id])).toEqual(rows);
  expect((await a.reload()).currentBalance.toNumber()).toBe(1000);
});

it('locks both payment sources, rolls back both debits and cannot replay a second expense', async () => {
  const a = await account();
  const b = await account();
  const actor = a.userId;
  const payload = createTransactionBodySchema.parse({
    ...helpers.buildTransactionPayload({ accountId: a.id, amount: 70, transactionType: TRANSACTION_TYPES.expense }),
    paymentLegs: [{ accountId: b.id, amount: 30 }],
  });
  const request: BookCommand = {
    command: randomUUID(),
    operation: 'post',
    rows: [],
    payload,
    accounts: [
      { id: b.id, balance: 1000 },
      { id: a.id, balance: 1000 },
    ],
  };
  await expect(
    runBookCommand(actor, {
      ...request,
      accounts: [
        { id: a.id, balance: 1000 },
        { id: b.id, balance: 999 },
      ],
    }),
  ).rejects.toBeInstanceOf(ConflictError);
  await expect(
    connection.sequelize.transaction(async () => {
      await runBookCommand(actor, request);
      throw Error('rollback both payments');
    }),
  ).rejects.toThrow('rollback both payments');
  await expect(readBookReceipt(actor, request.command)).rejects.toBeInstanceOf(NotFoundError);
  expect((await a.reload()).currentBalance.toNumber()).toBe(1000);
  expect((await b.reload()).currentBalance.toNumber()).toBe(1000);
  const receipt = await runBookCommand(actor, request);
  expect(await runBookCommand(actor, request)).toEqual(receipt);
  expect((await a.reload()).currentBalance.toNumber()).toBe(930);
  expect((await b.reload()).currentBalance.toNumber()).toBe(970);
  await expect(
    runBookCommand(actor, {
      command: randomUUID(),
      operation: 'trash',
      rows: await review(actor, receipt.ids),
      accounts: [{ id: a.id, balance: 930 }],
    }),
  ).rejects.toBeInstanceOf(ConflictError);
  expect((await a.reload()).currentBalance.toNumber()).toBe(930);
  expect((await b.reload()).currentBalance.toNumber()).toBe(970);
}, 30000);

it('corrects both manual debits once and preserves the payment on stale or incomplete review', async () => {
  const a = await account();
  const b = await account();
  const actor = a.userId;
  const payload = createTransactionBodySchema.parse({
    ...helpers.buildTransactionPayload({ accountId: a.id, amount: 70, transactionType: TRANSACTION_TYPES.expense }),
    paymentLegs: [{ accountId: b.id, amount: 30 }],
  });
  const created = await runBookCommand(actor, {
    command: randomUUID(),
    operation: 'post',
    rows: [],
    payload,
    accounts: [
      { id: a.id, balance: 1000 },
      { id: b.id, balance: 1000 },
    ],
  });
  const [part] = await findTransactions({
    access: { creator: actor },
    planned: 'include',
    balanceAdjustments: 'include',
    completeness: 'all',
    where: { paymentParentId: created.ids[0]! },
  });
  const rows = await review(actor, [...created.ids, part!.id]);
  const edit: BookCommand = {
    command: randomUUID(),
    operation: 'edit',
    rows,
    payload: { amount: 60, secondAmount: 45, note: 'Correct both' },
    accounts: [
      { id: a.id, balance: 930 },
      { id: b.id, balance: 970 },
    ],
  };
  for (const invalid of [rows.slice(0, 1), [...rows].reverse(), [rows[0]!, { ...rows[1]!, version: randomUUID() }]]) {
    await expect(runBookCommand(actor, { ...edit, rows: invalid })).rejects.toBeInstanceOf(ConflictError);
  }
  await expect(
    connection.sequelize.transaction(async () => {
      await runBookCommand(actor, edit);
      throw Error('rollback correction');
    }),
  ).rejects.toThrow('rollback correction');
  await expect(readBookReceipt(actor, edit.command)).rejects.toBeInstanceOf(NotFoundError);
  expect((await a.reload()).currentBalance.toNumber()).toBe(930);
  expect((await b.reload()).currentBalance.toNumber()).toBe(970);
  const receipt = await runBookCommand(actor, edit);
  expect(receipt.ids).toEqual(rows.map((row) => row.id));
  expect(await runBookCommand(actor, edit)).toEqual(receipt);
  await expect(
    runBookCommand(actor, {
      ...edit,
      command: randomUUID(),
      accounts: [
        { id: a.id, balance: 940 },
        { id: b.id, balance: 955 },
      ],
    }),
  ).rejects.toBeInstanceOf(ConflictError);
  expect((await a.reload()).currentBalance.toNumber()).toBe(940);
  expect((await b.reload()).currentBalance.toNumber()).toBe(955);
}, 30000);

it('keeps a concurrent adjustment and ordinary debit from both accepting the same opening view', async () => {
  const a = await account();
  const actor = a.userId;
  const view = { accounts: [{ id: a.id, balance: 1000 }], rows: [] };
  const debit: BookCommand = {
    ...view,
    operation: 'post',
    command: randomUUID(),
    payload: createTransactionBodySchema.parse(
      helpers.buildTransactionPayload({
        accountId: a.id,
        amount: 125,
        transactionType: TRANSACTION_TYPES.expense,
      }),
    ),
  };
  const adjust: BookCommand = {
    ...view,
    operation: 'adjust',
    command: randomUUID(),
    payload: { targetBalance: 650 },
  };
  const winner = await contend(
    a.id,
    () => runBookCommand(actor, debit),
    () => runBookCommand(actor, adjust),
  );
  const accepted = winner === 0 ? debit : adjust;
  const rejected = winner === 0 ? adjust : debit;
  await expect(readBookReceipt(actor, rejected.command)).rejects.toBeInstanceOf(NotFoundError);
  expect(await runBookCommand(actor, accepted)).toEqual(await readBookReceipt(actor, accepted.command));
  const rows = await findTransactions({
    access: { creator: actor },
    planned: 'include',
    balanceAdjustments: 'include',
    completeness: 'all',
    where: { accountId: a.id },
  });
  expect(rows).toHaveLength(1);
  expect(rows[0]?.amount.toNumber()).toBe(winner === 0 ? 125 : 350);
  expect((await a.reload()).currentBalance.toNumber()).toBe(winner === 0 ? 875 : 650);
  expect(a.initialBalance.toNumber()).toBe(1000);
}, 30000);

it('allows exactly one target to receive a concurrently merged payee and its expense', async () => {
  const a = await account();
  const create = (name: string) => helpers.createPayee({ payload: helpers.buildPayeePayload({ name }), raw: true });
  const source = await create('Source Market');
  const first = await create('Target North');
  const second = await create('Target South');
  const [expense] = await helpers.createTransaction({
    payload: helpers.buildTransactionPayload({
      accountId: a.id,
      amount: 140,
      transactionType: TRANSACTION_TYPES.expense,
      payeeId: source.id,
    }),
    raw: true,
  });
  if (!expense) throw Error('Missing reviewed transaction');
  const move = (target: typeof source) =>
    mergePayees({
      userId: a.userId,
      sourceId: source.id,
      targetId: target.id,
      reviewed: [source, target].map((row) => ({
        id: row.id,
        name: row.name,
        mode: row.categorizationMode,
        category: null,
        aliases: [],
        tags: [],
      })),
    });
  const winner = await contend(
    source.id,
    () => move(first),
    () => move(second),
    'payee',
  );
  const accepted = winner === 0 ? first : second;
  const other = winner === 0 ? second : first;
  expect(await Payees.findByPk(source.id)).toBeNull();
  expect((await helpers.getTransactionById({ id: expense.id, raw: true }))?.payeeId).toBe(accepted.id);
  for (const target of [accepted, other]) {
    const saved = await helpers.getPayeeById({ id: target.id, raw: true });
    expect(saved.aliases?.some((alias) => alias.rawName === source.name) ?? false).toBe(target === accepted);
  }
  expect((await a.reload()).currentBalance.toNumber()).toBe(860);
}, 30000);
