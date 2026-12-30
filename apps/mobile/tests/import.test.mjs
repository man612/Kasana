import assert from 'node:assert/strict';
import test from 'node:test';

import { parseStatement } from '../src/ledger.ts';

test('Jam mutasi memakai zona pengguna, nilai tetap rupiah bulat', () => {
  const input = 'm-12;2025-01-01 00:01;-12500;Makan\r\nN13\t2025-01-01 07:59\t+120\tBonus';
  for (const [zone, hour] of [
    ['WIB', '17'],
    ['WITA', '16'],
    ['WIT', '15'],
  ]) {
    const [start, end] = parseStatement(input, zone);
    assert.deepEqual(start, {
      reference: 'M-12',
      time: '2024-12-31T' + hour + ':01:00.000Z',
      delta: -12500,
      note: 'Makan',
    });
    assert.equal(end.delta, 120);
  }
});
test('Tolak baris ambigu, duplikat dan tanggal yang tidak sah sebelum pengiriman', () => {
  const line = 'R1;2025-01-01 00:01;-12500;Makan';
  for (const input of [
    line.replace('12500', '12.500'),
    line.replace('12500', '0'),
    line.replace('01-01', '02-29'),
    line.replace('2025', '2999'),
    line + ';extra',
    line + '\n' + line.toLowerCase(),
    line + '\n'.repeat(2) + line,
  ]) {
    assert.throws(() => parseStatement(input, 'WIB'));
  }
});
