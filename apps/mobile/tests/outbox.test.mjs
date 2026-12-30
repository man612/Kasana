import assert from 'node:assert/strict';
import test from 'node:test';

import { command } from '../src/ledger.ts';
import { Outbox, project } from '../src/outbox.ts';

function setup() {
  const map = new Map();
  const store = {
    read: async (k) => map.get(k) ?? null,
    write: async (k, v) => (v === null ? map.delete(k) : map.set(k, v)),
  };
  const accounts = [
    { id: 's', currentBalance: 500000 },
    { id: 'd', currentBalance: 1000 },
  ];
  const make = (key, kind, value, [source, destination] = accounts) =>
    command(
      {
        source,
        destination,
        kind,
        value,
        categoryId: 'food',
        time: '2026-01-01T06:00:00.000Z',
        note: 'Nasi',
        payment: 'qris',
      },
      key,
    );
  return { store, accounts, make };
}
test('Lost reply after commit, restart and two queued transfers preserve one debit per key', async () => {
  const { store, accounts, make } = setup();
  const out = new Outbox(store, 'user1');
  const p = make('a', 'expense', 12500);
  await out.append(p);
  const actual = structuredClone(accounts);
  const receipts = new Set();
  async function server(request) {
    if (receipts.has(request.key)) return;
    const after = project(actual, [request]);
    actual.splice(0, 2, ...after);
    receipts.add(request.key);
    if (request.key === 'a') throw Error('lost reply');
  }
  await assert.rejects(
    out.drain(server, () => {}),
    /lost reply/,
  );
  const reopened = new Outbox(store, 'user1');
  assert.deepEqual(await new Outbox(store, 'user2').read(), []);
  const projected = () => reopened.read().then((q) => project(actual, q));
  assert.equal((await projected())[0].currentBalance, 487500);
  await reopened.append(make('b', 'transfer', 20000, await projected()));
  await reopened.append(make('c', 'transfer', 5000, await projected()));
  assert.deepEqual(
    (await projected()).map((a) => a.currentBalance),
    [462500, 26000],
  );
  await assert.rejects(reopened.append(make('stale', 'income', 1000)), /berubah/);
  assert.equal((await reopened.append(p)).length, 3);
  await assert.rejects(reopened.append(make('a', 'income', 12500)), /digunakan/);
  await reopened.drain(server, () => {});
  assert.deepEqual(await reopened.read(), []);
  assert.deepEqual(
    actual.map((a) => a.currentBalance),
    [462500, 26000],
  );
  assert.equal(receipts.size, 3);
});
test('Stop at conflict, protect active writer and release only the resolved head', async () => {
  const { store, make, accounts } = setup();
  const q = new Outbox(store, 'u');
  const first = await q.append(make('one', 'expense', 250));
  await q.append(make('two', 'income', 100, project(accounts, first)));
  const sends = [];
  await assert.rejects(
    q.exclusive(() =>
      q.drain(
        async (p) => {
          await assert.rejects(
            q.exclusive(() => q.append(p)),
            /berjalan/,
          );
          sends.push(p.key);
          throw Error('409');
        },
        () => {},
      ),
    ),
    /409/,
  );
  assert.deepEqual(sends, ['one']);
  assert.equal((await q.read()).length, 2);
  await q.drain(
    async (p) => assert.equal(p.key, 'one'),
    () => {},
    true,
  );
  assert.equal((await q.read())[0].key, 'two');
});
test('Interrupted storage writes never cause a missing head or send an uncommitted entry', async () => {
  const { store, make } = setup();
  const bad = new Outbox(
    {
      ...store,
      write: async (k, v) => {
        if (k === 'u') throw Error('I/O');
        await store.write(k, v);
      },
    },
    'u',
  );
  const q = new Outbox(store, 'u');
  const p = make('one', 'expense', 10000);
  await assert.rejects(bad.append(p), /I\/O/);
  assert.deepEqual(await q.read(), []);
  await q.append(p);
  await assert.rejects(
    bad.drain(
      async () => {},
      () => {},
    ),
    /I\/O/,
  );
  assert.equal((await q.read())[0].key, p.key);
});
test('Cancellation intent survives a network failure and takes precedence over posting', async () => {
  const { store, make } = setup();
  const q = new Outbox(store, 'u');
  await q.append(make('a', 'expense', 500));
  await q.requestCancellation('a');
  await assert.rejects(
    q.drain(
      async (_, cancel) => {
        assert.ok(cancel);
        throw Error('timeout');
      },
      () => {},
    ),
    /timeout/,
  );
  const reopened = new Outbox(store, 'u');
  await reopened.drain(
    async (p, cancel) => {
      assert.equal(p.key, 'a');
      assert.ok(cancel);
    },
    () => {},
  );
  assert.equal(await reopened.cancellation(), null);
  assert.deepEqual(await reopened.read(), []);
});
test('A remounted session cannot replace the index while a receipt is in flight', async () => {
  const { store, make } = setup();
  const old = new Outbox(store, 'u');
  const fresh = new Outbox(store, 'u');
  const other = new Outbox(store, 'v');
  await old.append(make('one', 'expense', 250));
  await old.exclusive(() =>
    old.drain(
      async () => {
        await assert.rejects(
          fresh.exclusive(() => fresh.append(make('two', 'income', 300))),
          /berjalan/,
        );
        await other.exclusive(() => other.append(make('other', 'income', 100)));
      },
      () => {},
    ),
  );
  assert.deepEqual(await fresh.read(), []);
  await fresh.exclusive(() => fresh.append(make('two', 'income', 300)));
  assert.equal((await fresh.read())[0].key, 'two');
  assert.equal((await other.read())[0].key, 'other');
});

test('Sinyal berhasil menunggu seluruh antrean tersimpan dan tidak muncul saat batal', async () => {
  const { store, make, accounts } = setup();
  const box = new Outbox(store, 'test');
  const first = make('first', 'expense', 500);
  await box.append(first);
  await box.append(make('second', 'expense', 1000, project(accounts, [first])));
  const events = [];
  const publish = (rows, posted) => events.push([rows.length, posted]);
  await assert.rejects(
    box.drain(async (item) => {
      if (item.key === 'second') throw Error('putus');
    }, publish),
    /putus/,
  );
  assert.deepEqual(events, [[1, false]]);
  const write = store.write;
  store.write = async (key, value) => {
    if (key === 'test' && value === '[]') throw Error('indeks gagal');
    return write(key, value);
  };
  await assert.rejects(box.drain(async () => {}, publish), /indeks gagal/);
  assert.deepEqual(events, [[1, false]]);
  store.write = write;
  await box.drain(async () => {}, publish);
  assert.deepEqual(events, [[1, false], [0, true]]);
  await box.append(make('third', 'expense', 2000));
  await box.requestCancellation('third');
  await box.drain(async () => {}, publish);
  assert.deepEqual(events.at(-1), [0, false]);
});
