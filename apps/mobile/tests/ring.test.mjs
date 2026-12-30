import assert from 'node:assert/strict';
import test from 'node:test';

import { sliceAt, share } from '../src/ring.ts';

test('Sentuh cincin dari atas searah jarum jam, tanpa memilih sudut kotak atau ruang tengah', () => {
  const quarters = [1, 1, 1, 1];
  for (const [x, y, index] of [
    [50, 5, 0],
    [95, 50, 1],
    [50, 95, 2],
    [5, 50, 3],
    [50, 50, -1],
    [0, 0, -1],
    [undefined, undefined, -1],
  ]) {
    assert.equal(sliceAt(quarters, x, y), index);
  }
  assert.equal(sliceAt([90, 10], 5, 50), 0);
  assert.equal(sliceAt([90, 10], 48, 5), 1);
  assert.equal(sliceAt([], 50, 5), -1);
  assert.equal(sliceAt([0, 1], 50, 5), 1);
});

test('Kategori kecil tetap berbeda dari nol dan satu kategori penuh', () => {
  assert.equal(share(0, 0), '0%');
  assert.equal(share(1, 1000), '<1%');
  assert.equal(share(999, 1000), '>99%');
  assert.equal(share(40, 40), '100%');
  assert.equal(share(2, 3), '67%');
});
