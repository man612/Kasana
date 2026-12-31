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

import { flowFocus, matrixBacking } from '../src/flow-matrix.ts';
test('Fokus hanya muncul saat bulan terakhir mempunyai selisih', () => {
  assert.equal(flowFocus([]), undefined);
  assert.equal(flowFocus([420, 0]), undefined);
  assert.deepEqual(flowFocus([1, 2, 3, 4, 5, -20]), { x: 115.5, y: 86 });
  assert.deepEqual(flowFocus([100, 50]), { x: 31.5, y: 26 });
  assert.equal(matrixBacking(6).split('M').length - 1, 45);
});
