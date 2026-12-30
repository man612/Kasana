import assert from 'node:assert/strict';
import test from 'node:test';

import { calendarDays, amount, period, localTime, journalQuery, command, entryBalances } from '../src/ledger.ts';
test('Midnight in each Indonesian zone and the year boundary', () => {
  for (const [zone, hour] of Object.entries({ WIB: 17, WITA: 16, WIT: 15 })) {
    const edge = '2026-12-31T' + hour + ':00:00.000Z';
    assert.equal(localTime(edge, zone), '2027-01-01T00:00:00.000Z');
    assert.equal(period(edge, zone).from, edge);
    assert.equal(period(edge, zone, -1).to, new Date(Date.parse(edge) - 1).toISOString());
  }
});
test('Kalender Senin sampai Minggu, termasuk Februari kabisat', () => {
  const grid = calendarDays('2028-02-01T00:00:00.000Z').flat();
  assert.equal(grid[0], '');
  assert.equal(grid[1], '2028-02-01');
  assert.equal(grid.filter(Boolean).at(-1), '2028-02-29');
  assert.equal(calendarDays('2027-02-01').length, 4);
});
test('Nominal rupiah dan pencarian tanpa float', () => {
  assert.equal(amount('12500'), 12500);
  for (const input of ['1e3', '12.5', '-50', '1000000000000', '']) assert.throws(() => amount(input));
  const query = new URLSearchParams(journalQuery('12.500', ''));
  assert.equal(query.get('amountGte'), '12500');
  assert.equal(query.get('amountLte'), '12500');
  assert.equal(new URLSearchParams(journalQuery('makan', '')).get('noteSearch'), 'makan');
});
test('Journal recognizes displayed rupiah and preserves non-amount notes', () => {
  const expected = journalQuery('12500', 'A');
  for (const text of [' Rp12.500 ', 'rp 12500', 'Rp\u00a012.500', '−Rp12.500', '+Rp12.500']) {
    assert.equal(journalQuery(text, 'A'), expected);
  }
  for (const text of ['12.50', 'Rp12.500 makan', '0', '...', '1.000.000.000.000']) {
    assert.equal(new URLSearchParams(journalQuery(text, '')).get('noteSearch'), text);
  }
});
test('Both reviewed balances and the request UUID survive serialization', () => {
  const source = { id: 's', currentBalance: 50000 };
  const payload = {
    kind: 'transfer',
    source,
    value: 12500,
    note: 'Uang saku',
    payment: 'bankTransfer',
    destination: { id: 'd', currentBalance: 500 },
  };
  const p = JSON.parse(JSON.stringify(command(payload, 'id')));
  assert.deepEqual(p.body.review, { source: 50000, destination: 500 });
  assert.equal(p.body.payload.destinationAmount, p.body.payload.amount);
  assert.equal(p.key, 'id');
  assert.throws(() => command({ ...payload, destination: source }, 'id'));
});

test('Pratinjau dan tinjauan transfer memakai kedua saldo yang sama saat rekening ditukar', () => {
  const a = Object.freeze({ id: 'a', currentBalance: 50000 });
  const b = Object.freeze({ id: 'b', currentBalance: 20000 });
  for (const [source, destination] of [[a, b], [b, a]]) {
    const draft = { kind: 'transfer', source, destination, value: 12500, note: '' };
    const after = entryBalances(draft);
    const { review, payload } = command(draft, 'key').body;
    assert.equal(after.source, review.source - payload.amount);
    assert.equal(after.destination, review.destination + payload.destinationAmount);
    assert.equal(after.source + after.destination, 70000);
    assert.equal(after.valid, true);
  }
  const planned = { kind: 'income', source: a, value: 500, planned: true, categoryId: 'income', note: '' };
  assert.equal(entryBalances(planned).source, 50500);
  assert.equal(command(planned, 'key').body.accounts[0].balance, 50000);
});

test('Pembayaran melampaui pokok dan hasil di luar batas rupiah ditolak sebelum konfirmasi', () => {
  const source = { id: 'a', currentBalance: 50000 };
  const destination = { id: 'b', currentBalance: -10000, accountCategory: 'loan' };
  const draft = { kind: 'transfer', source, destination, value: 10000, note: '' };
  assert.equal(entryBalances(draft).destination, 0);
  for (const invalid of [
    { ...draft, value: 10001 },
    { ...draft, destination: { id: 'c', currentBalance: Number.MAX_SAFE_INTEGER } },
    { ...draft, source: { id: 'a', currentBalance: Number.MIN_SAFE_INTEGER } },
  ]) {
    const preview = entryBalances(invalid);
    assert.equal(preview.valid, false);
    assert.throws(() => command(invalid, 'key'), { message: preview.error });
  }
});
