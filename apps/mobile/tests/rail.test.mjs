import assert from 'node:assert/strict';
import test from 'node:test';

import { rail, scrub, swipe } from '../src/rail.ts';

test('Kapsul Kotlin mempertahankan empat target dan posisi saat diseret', () => {
  for (const width of [218, 267, 309, 388]) {
    const { cell, extra } = rail(width);
    assert.ok(cell >= 48);
    for (const p of [0, 0.25, 1, 1.4, 2, 2.8, 3]) {
      const centre = p * cell + (cell + extra) / 2;
      assert.ok(Math.abs(scrub(width, centre) - p) < 1e-6);
    }
    assert.equal(scrub(width, -9), 0);
    assert.equal(scrub(width, width + 9), 3);
  }
});
test('Geser halaman menghormati area sistem dan daftar vertikal', () => {
  assert.equal(swipe(411, 62, -160, 0, 0), 0);
  assert.equal(swipe(411, 398, 155, 0, 3), 3);
  assert.equal(swipe(411, 216, -160, 100, 1), 1);
  assert.equal(swipe(411, 216, -160, 20, 1), 2);
  assert.equal(swipe(411, 216, 159, 20, 1), 0);
  assert.equal(swipe(411, 216, -159, 20, 3), 3);
});
