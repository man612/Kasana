import assert from 'node:assert/strict';
import test from 'node:test';

import { calendarDays, amount, period, localTime, journalQuery, command } from '../src/ledger.ts';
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
