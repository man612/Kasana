import type { SQLiteDatabase } from 'expo-sqlite';

// The offline test book never acquires a server identity. One journal entry per
// leg, both legs and the receipt in one commit. Balances derive from the journal.
import type { Account, Entry, Pending, MonthlyBalance, Summary } from './ledger';
type DB = Pick<SQLiteDatabase, 'execSync' | 'getAllSync' | 'getFirstSync' | 'runSync' | 'withTransactionSync'>;
export class LocalBook {
  private db: DB;
  constructor(db: DB) {
    this.db = db;
    db.execSync(`PRAGMA foreign_keys=ON;
 CREATE TABLE IF NOT EXISTS wallet(id TEXT PRIMARY KEY,name TEXT NOT NULL,opening INTEGER NOT NULL,kind TEXT NOT NULL);
 CREATE TABLE IF NOT EXISTS receipt(id TEXT PRIMARY KEY,intent TEXT NOT NULL);
 CREATE TABLE IF NOT EXISTS line(
 id TEXT PRIMARY KEY,command TEXT NOT NULL REFERENCES receipt(id),accountId TEXT NOT NULL REFERENCES wallet(id),
 time TEXT NOT NULL,amount INTEGER NOT NULL CHECK(amount>0),transactionType TEXT NOT NULL CHECK(transactionType IN ('income','expense')),
 transferNature TEXT NOT NULL,note TEXT NOT NULL,paymentType TEXT NOT NULL,categoryId TEXT,
 planned INTEGER NOT NULL CHECK(planned IN (0,1)),refundOf TEXT REFERENCES line(id));
 CREATE TABLE IF NOT EXISTS excluded(lineId TEXT PRIMARY KEY REFERENCES line(id));
 CREATE TABLE IF NOT EXISTS revision(lineId TEXT PRIMARY KEY REFERENCES line(id), version TEXT NOT NULL REFERENCES receipt(id));
 CREATE INDEX IF NOT EXISTS by_account ON line(accountId,planned);
 CREATE INDEX IF NOT EXISTS by_refund ON line(refundOf) WHERE refundOf IS NOT NULL;
 CREATE INDEX IF NOT EXISTS by_time ON line(planned,time);
 CREATE VIEW IF NOT EXISTS journal AS SELECT *,CASE transactionType WHEN 'income' THEN amount ELSE -amount END AS delta FROM line;`);
  }
  create(id: string, name: string, kind: string, opening: number) {
    if (!name.trim() || !Number.isSafeInteger(opening)) throw new Error('Periksa nama dan saldo awal.');
    this.db.runSync('INSERT INTO wallet VALUES (?,?,?,?)', id, name, opening, kind);
  }
  accounts() {
    return this.db
      .getAllSync<Account>(`SELECT w.id,w.name,w.kind accountCategory,w.opening+coalesce(sum(j.delta),0) currentBalance,
 'IDR' currencyCode,'active' status,'system' type,0 userId,0 excludeFromStats
 FROM wallet w LEFT JOIN journal j ON w.id=j.accountId AND j.planned=0 GROUP BY w.id ORDER BY w.rowid`);
  }
  post(p: Pending) {
    this.db.withTransactionSync(() => {
      const intent = JSON.stringify(p);
      const prior = this.db.getFirstSync<{ intent: string }>('SELECT intent FROM receipt WHERE id=?', p.key);
      if (prior) {
        if (prior.intent !== intent) throw new Error('Nomor transaksi sudah dipakai.');
        return;
      }

      const wallets = this.accounts();
      const validate = (id: string, balance: number, delta: number) => {
        if (!Number.isSafeInteger(balance + delta) || wallets.find((a) => a.id === id)?.currentBalance !== balance)
          throw new Error('Saldo berubah. Periksa jurnal.');
      };
      if ('change' in p) {
        const { rows, accounts, operation, payload } = p.body;
        const row = this.db.getFirstSync<Entry & { planned: number; refundOf: string | null }>(
          `SELECT *,coalesce((SELECT version FROM revision WHERE lineId=j.id),j.id) reviewVersion
           FROM journal j WHERE id=? AND accountId=? AND transferNature='not_transfer'`,
          rows[0].id,
          accounts[0].id,
        );
        const confirm = operation === 'confirm';
        if (
          !row ||
          row.reviewVersion !== rows[0].version ||
          Boolean(row.planned) !== confirm ||
          !Number.isSafeInteger(payload.amount) ||
          payload.amount <= 0 ||
          payload.amount > 999999999999 ||
          (confirm && (row.amount !== payload.amount || row.note !== payload.note))
        )
          throw new Error('Transaksi berubah. Periksa jurnal.');
        if (operation === 'visibility') {
          const prior = !!this.db.getFirstSync('SELECT 1 FROM excluded WHERE lineId=?', row.id);
          if (
            row.refundOf ||
            typeof payload.exclude !== 'boolean' ||
            prior === payload.exclude ||
            row.amount !== payload.amount ||
            row.note !== payload.note
          )
            throw new Error('Periksa transaksi asal di jurnal.');
          validate(row.accountId, accounts[0].balance, 0);
          this.db.runSync('INSERT INTO receipt VALUES(?,?)', p.key, intent);
          this.db.runSync(
            payload.exclude ? 'INSERT INTO excluded VALUES(?)' : 'DELETE FROM excluded WHERE lineId=?',
            row.id,
          );
          this.db.runSync(
            'INSERT INTO revision VALUES(?,?) ON CONFLICT(lineId) DO UPDATE SET version=excluded.version',
            row.id,
            p.key,
          );
          return;
        }
        if (row.refundOf || this.db.getFirstSync('SELECT 1 FROM line WHERE refundOf=?', row.id))
          throw new Error('Transaksi terkait pengembalian dana tidak bisa diubah.');
        const delta = (row.transactionType === 'income' ? 1 : -1) * (payload.amount - (confirm ? 0 : row.amount));
        validate(row.accountId, accounts[0].balance, delta);
        this.db.runSync('INSERT INTO receipt VALUES(?,?)', p.key, intent);
        const now = new Date().toISOString();
        this.db.runSync(
          'UPDATE line SET amount=?,note=?,time=?,planned=0 WHERE id=?',
          payload.amount,
          payload.note,
          confirm && row.time > now ? now : row.time,
          row.id,
        );
        this.db.runSync(
          'INSERT INTO revision VALUES(?,?) ON CONFLICT(lineId) DO UPDATE SET version=excluded.version',
          row.id,
          p.key,
        );
        return;
      }
      const t = p.body.payload;
      if (!Number.isSafeInteger(t.amount) || t.amount < 1 || t.amount > 999999999999)
        throw new Error('Nominal tidak valid.');
      const ref = 'refundForTxId' in t ? t.refundForTxId : null;
      const planned = Number('isPlanned' in t && t.isPlanned);
      if (ref) {
        const original = this.db.getFirstSync<{ remaining: number }>(
          `SELECT amount-coalesce((SELECT sum(amount) FROM line WHERE refundOf=?),0) remaining FROM line
 WHERE id=? AND accountId=? AND coalesce((SELECT version FROM revision WHERE lineId=line.id),line.id)=? AND transactionType='expense' AND planned=0 AND transferNature='not_transfer'`,
          ref,
          ref,
          t.accountId,
          p.body.rows?.[0]?.version ?? '',
        );
        if (!original || planned || t.transactionType !== 'income' || original.remaining < t.amount)
          throw new Error('Pengembalian melebihi sisa pengeluaran.');
      }
      this.db.runSync('INSERT INTO receipt VALUES(?,?)', p.key, intent);
      const insert = (id: string, account: string, kind: string) =>
        this.db.runSync(
          'INSERT INTO line VALUES(?,?,?,?,?,?,?,?,?,?,?,?)',
          id,
          p.key,
          account,
          t.time,
          t.amount,
          kind,
          t.transferNature,
          t.note,
          t.paymentType,
          'categoryId' in t ? t.categoryId : null,
          planned,
          ref ?? null,
        );
      if ('destinationAccountId' in t && p.body.review) {
        validate(t.accountId, p.body.review.source, -t.amount);
        validate(t.destinationAccountId, p.body.review.destination, t.amount);
        if (t.destinationAccountId === t.accountId || t.destinationAmount !== t.amount)
          throw new Error('Periksa rekening tujuan.');
        insert(p.key + '-to', t.destinationAccountId, 'income');
      } else {
        if (!p.body.accounts) throw new Error('Rekening tidak sesuai.');
        validate(t.accountId, p.body.accounts[0].balance, t.transactionType === 'income' ? t.amount : -t.amount);
      }
      insert(p.key, t.accountId, t.transactionType);
    });
  }
  entries(query: string, limit: number, offset: number) {
    const params = new URLSearchParams(query);
    const account = params.get('accountIds') ?? '',
      note = params.get('noteSearch') ?? '',
      amount = Number(params.get('amountGte'));
    const planned = params.get('isPlanned') === 'true';
    return this.db.getAllSync<Entry>(
      `SELECT *,coalesce((SELECT version FROM revision WHERE lineId=j.id),j.id) reviewVersion,
        EXISTS(SELECT 1 FROM excluded WHERE lineId=j.id) excludeFromStats,
        (j.refundOf IS NOT NULL OR EXISTS(SELECT 1 FROM line WHERE refundOf=j.id)) refundLinked
        FROM journal j WHERE planned=? AND (?='' OR accountId=?)
 AND (?=0 OR amount=?) AND instr(lower(note),lower(?))>0 ORDER BY time ${planned ? 'ASC' : 'DESC'},id DESC LIMIT ? OFFSET ?`,
      Number(planned),
      account,
      account,
      amount,
      amount,
      note,
      limit,
      offset,
    );
  }
  history(id: string, from: string, to: string, hours: number): MonthlyBalance {
    const start = this.db.getFirstSync<{ balance: number }>(
      `
      SELECT opening + coalesce((SELECT sum(delta) FROM journal WHERE accountId=? AND planned=0 AND time<?),0) balance
      FROM wallet WHERE id=?`,
      id,
      from,
      id,
    );
    if (!start) throw new Error('Rekening tidak tersedia.');
    const changes = this.db.getAllSync<{ day: string; delta: number }>(
      `
      SELECT date(time,?) day,sum(delta) delta FROM journal
      WHERE accountId=? AND planned=0 AND time BETWEEN ? AND ? GROUP BY day ORDER BY day`,
      '+' + hours + ' hours',
      id,
      from,
      to,
    );
    let balance = start.balance;
    const days = changes.map(({ day, delta }) => {
      balance += delta;
      if (!Number.isSafeInteger(balance)) throw new Error('Saldo di luar batas aman.');
      return { day, delta, balance };
    });
    return { opening: start.balance, days: days.reverse() };
  }
  projections() {
    return this.db.getAllSync<{ accountId: string; count: number; plannedDelta: number }>(
      'SELECT accountId,count(*) count,sum(delta) plannedDelta FROM journal WHERE planned=1 GROUP BY accountId',
    );
  }
  spending(from: string, to: string) {
    // Match category reports: refunds reduce the linked expense in its original period.
    return Object.fromEntries(
      this.db
        .getAllSync<{ categoryId: string; amount: number }>(
          `SELECT e.categoryId, sum(e.amount - coalesce((SELECT sum(r.amount) FROM line r WHERE r.refundOf=e.id),0)) amount
       FROM line e WHERE e.planned=0 AND e.transferNature='not_transfer' AND e.transactionType='expense'
       AND NOT EXISTS(SELECT 1 FROM excluded WHERE lineId=e.id) AND e.time BETWEEN ? AND ? GROUP BY e.categoryId`,
          from,
          to,
        )
        .map((r) => [r.categoryId, { amount: r.amount, name: 'Lainnya' }]),
    );
  }
  summary(from: string, to: string): Summary {
    const sums = this.db.getFirstSync<{ income: number; expense: number; count: number }>(
      `SELECT
 coalesce(sum(CASE WHEN delta>0 THEN amount END),0) income,coalesce(sum(CASE WHEN delta<0 THEN amount END),0) expense,
 count(*) count FROM journal j WHERE NOT EXISTS(SELECT 1 FROM excluded WHERE lineId=coalesce(j.refundOf,j.id)) AND planned=0 AND transferNature='not_transfer' AND time BETWEEN ? AND ?`,
      from,
      to,
    )!;
    return { ...sums, net: sums.income - sums.expense, transfers: 0 };
  }
}
