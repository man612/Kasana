import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { test } from 'node:test';

import { command, journalQuery } from '../src/ledger.ts';
import { LocalBook } from '../src/local-book.ts';
function open(path) {
  const db = new DatabaseSync(path);
  const book = new LocalBook({
    execSync: (sql) => db.exec(sql),
    runSync: (sql, ...args) => db.prepare(sql).run(...args),
    getFirstSync: (sql, ...args) => db.prepare(sql).get(...args),
    getAllSync: (sql, ...args) => db.prepare(sql).all(...args),
    withTransactionSync: (run) => {
      db.exec('BEGIN');
      try {
        run();
        db.exec('COMMIT');
      } catch (e) {
        db.exec('ROLLBACK');
        throw e;
      }
    },
  });
  return { book, close: () => db.close() };
}
test('Buku uji SQLite tetap konsisten setelah ditutup, dibuka dan dikirimi perintah yang sama', (t) => {
  const folder = mkdtempSync(join(tmpdir(), 'lajur-expo-'));
  t.after(() => rmSync(folder, { recursive: true, force: true }));
  const path = join(folder, 'ledger.db');
  const first = open(path);
  const b = first.book;
  b.create('A', 'Utama', 'cash', 500000);
  b.create('B', 'Cadangan', 'saving', 1000);
  const draft = {
    kind: 'expense',
    value: 12500,
    note: 'Makan',
    categoryId: 'food',
    payment: 'qris',
    source: b.accounts()[0],
    time: '2026-12-30T02:00:00.000Z',
  };
  const post = command(draft, 'one');
  b.post(post);
  b.post(post);
  assert.throws(() => b.post(command({ ...draft, value: 1 }, 'one')));
  assert.throws(() => b.post(command(draft, 'stale')));
  const transfer = command(
    { ...draft, kind: 'transfer', value: 20000, source: b.accounts()[0], destination: b.accounts()[1] },
    'pair',
  );
  b.post(transfer);
  first.close();
  const second = open(path);
  try {
    const restored = second.book;
    restored.post(transfer);
    assert.deepEqual(
      restored.accounts().map((a) => a.currentBalance),
      [467500, 21000],
    );
    const results = restored.entries(journalQuery('12.500', 'A'), 10, 0);
    assert.equal(results.length, 1);
    const refund = { ...draft, kind: 'income', source: restored.accounts()[0], refund: results[0] };
    restored.post(command(refund, 'refund'));
    assert.throws(() => restored.post(command({ ...refund, source: restored.accounts()[0] }, 'over')));
    restored.post(command({ ...draft, source: restored.accounts()[0], planned: true }, 'plan'));
    assert.equal(restored.projections()[0].plannedDelta, -12500);
    assert.equal(restored.summary('2026-12-01', '2027-01-01').net, 0);
    assert.equal(restored.accounts()[0].currentBalance, 480000);
  } finally {
    second.close();
  }
});
