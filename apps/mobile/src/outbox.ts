// Native stores one immutable reviewed request per SecureStore item. Commit the
// ordered index last on append, first on acknowledgement. Never mint a retry ID.
import type { Account, Pending } from './ledger';

export type Store = {
  read: (key: string) => Promise<string | null>;
  write: (key: string, value: string | null) => Promise<void>;
};
export const queueLimit = 24;

export function impacts(p: Pending) {
  if ('change' in p) return [];
  const t = p.body.payload;
  if ('destinationAccountId' in t && p.body.review)
    return [
      { id: t.accountId, before: p.body.review.source, delta: -t.amount },
      { id: t.destinationAccountId, before: p.body.review.destination, delta: t.amount },
    ];
  if (!p.body.accounts || !('isPlanned' in t)) throw Error('Detail transaksi tidak lengkap.');
  return [
    {
      id: t.accountId,
      before: p.body.accounts[0].balance,
      delta: t.isPlanned ? 0 : t.transactionType === 'income' ? t.amount : -t.amount,
    },
  ];
}
export function project(accounts: Account[], queue: Pending[]) {
  const balances = new Map<string, number>();
  for (const p of queue)
    for (const { id, before, delta } of impacts(p)) {
      if (!Number.isSafeInteger(before + delta)) throw Error('Saldo di luar batas.');
      // If the server wrote before a timeout, a refetch may already include the
      // amount. Project from the exact balance the user reviewed, never add twice.
      balances.set(id, before + delta);
    }
  return accounts.map((a) => ({ ...a, currentBalance: balances.get(a.id) ?? a.currentBalance }));
}
export class Outbox {
  private store: Store;
  private scope: string;
  // An old session can still be awaiting a receipt when its screen remounts.
  // Coordinate writers by backing store and user/server scope across instances.
  private static writers = new WeakMap<Store, Set<string>>();
  constructor(store: Store, scope: string) {
    this.store = store;
    this.scope = scope;
  }
  private path(key: string) {
    return this.scope + '.item.' + key;
  }
  async read(): Promise<Pending[]> {
    const keys: string[] = JSON.parse((await this.store.read(this.scope)) ?? '[]');
    if (!Array.isArray(keys) || keys.length > queueLimit || new Set(keys).size !== keys.length)
      throw Error('Antrean tidak valid.');
    return Promise.all(
      keys.map(async (key) => {
        const raw = await this.store.read(this.path(key));
        if (!raw) throw Error('Data antrean belum dapat dibaca.');
        const p: Pending = JSON.parse(raw);
        if (p.key !== key || (!p.transfer && p.body.command !== key)) throw Error('Nomor transaksi tidak sesuai.');
        return p;
      }),
    );
  }
  async exclusive<T>(run: () => Promise<T>): Promise<T> {
    const active = Outbox.writers.get(this.store) ?? new Set<string>();
    if (active.has(this.scope)) throw Error('Sinkronisasi masih berjalan.');
    active.add(this.scope);
    Outbox.writers.set(this.store, active);
    try {
      return await run();
    } finally {
      active.delete(this.scope);
    }
  }
  async append(p: Pending) {
    const rows = await this.read();
    const prior = rows.find((item) => item.key === p.key);
    if (prior) {
      if (JSON.stringify(prior) !== JSON.stringify(p)) throw Error('Nomor transaksi sudah digunakan.');
      return rows;
    }
    if (rows.length >= queueLimit) throw Error('Sinkronkan antrean sebelum menambah transaksi.');
    if (rows.length && ('change' in p || rows.some((item) => 'change' in item)))
      throw Error('Selesaikan koreksi terlebih dahulu.');
    const latest = new Map(rows.flatMap(impacts).map((i) => [i.id, i.before + i.delta]));
    for (const { id, before, delta } of impacts(p)) {
      if (!Number.isSafeInteger(before + delta) || (latest.has(id) && latest.get(id) !== before))
        throw Error('Saldo proyeksi berubah. Periksa lagi.');
    }
    await this.store.write(this.path(p.key), JSON.stringify(p));
    rows.push(p);
    await this.store.write(this.scope, JSON.stringify(rows.map((r) => r.key)));
    return rows;
  }
  async requestCancellation(key: string) {
    if ((await this.read())[0]?.key !== key) throw Error('Antrean berubah. Periksa lagi.');
    await this.store.write(this.scope + '.cancel', key);
  }
  async cancellation() {
    return this.store.read(this.scope + '.cancel');
  }
  // A timeout or failed receipt must leave the head in place, including on restart.
  async drain(
    deliver: (item: Pending, cancel: boolean) => Promise<void>,
    publish: (rows: Pending[], posted: boolean) => void,
    one = false,
  ) {
    let rows = await this.read();
    while (rows.length) {
      const item = rows[0];
      const cancelling = (await this.cancellation()) === item.key;
      await deliver(item, cancelling);
      rows = rows.slice(1);
      await this.store.write(this.scope, JSON.stringify(rows.map((r) => r.key)));
      // Signal success only after the last receipt and its durable index update.
      publish(rows, !cancelling && rows.length === 0);
      await this.store.write(this.path(item.key), null).catch(() => undefined);
      if (cancelling) await this.store.write(this.scope + '.cancel', null).catch(() => undefined);
      if (one || cancelling) break;
    }
  }
}
