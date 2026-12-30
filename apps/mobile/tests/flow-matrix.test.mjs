import assert from 'node:assert/strict';
import test from 'node:test';

import { flowBands, flowPaths } from '../src/flow-matrix.ts';

test('Satu skala untuk surplus dan defisit, termasuk selisih satu rupiah', () => {
  assert.deepEqual(flowBands([-1, 0, 250, 251, 999, -1000]), [-1, 0, 1, 2, 4, -4]);
  assert.deepEqual(flowBands([-8000, 16000, -14000, 20500, -14500, 12500]), [-2, 4, -3, 4, -3, 3]);
});

test('Enam bulan kosong tidak menghasilkan titik aktif. Surplus di atas dan defisit di bawah garis nol', () => {
  const counts = (net) => flowPaths(net).map((p) => p.split('M').length - 1);
  assert.deepEqual(counts(Array(6).fill(0)), [48, 6, 0]);
  assert.deepEqual(counts([0, 0, 0, -1, 0, 1]), [40, 6, 8]);
  assert.match(flowPaths([1])[2], / 6a/);
  assert.match(flowPaths([-1])[2], / 86a/);
});
