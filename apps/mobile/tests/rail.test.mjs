import assert from 'node:assert/strict';
import test from 'node:test';

import { rail, scrub, slot, swipe, swipePreview } from '../src/rail.ts';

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

test('Pratinjau mengikuti jari, keputusan pindah hanya saat lepas melewati 100 dp', () => {
  assert.equal(swipePreview(400, 200, -12, 0, 1), 0);
  assert.equal(swipePreview(400, 200, -50, 0, 1), -18);
  assert.equal(swipePreview(400, 200, -350, 0, 1), -80);
  assert.equal(swipePreview(400, 200, 350, 0, 1), 80);
  assert.equal(swipePreview(400, 200, 350, 0, 0), 0);
  assert.equal(swipePreview(400, 376, -110, 0, 1), 0);
  assert.equal(swipe(400, 376, -110, 0, 1), 2);
  assert.equal(swipePreview(400, 200, -180, 100, 1), 0);
  assert.equal(swipe(400, 200, -180, 100, 1), 2);
  assert.equal(swipe(400, 200, -100, 0, 1), 1);
  assert.equal(swipe(400, 200, 100.1, 0, 1), 0);
  for (const bad of [NaN, Infinity, -Infinity]) {
    for (let i = 0; i < 4; i++) {
      const args = [400, 200, -130, 0, 1];
      args[i] = bad;
      assert.equal(swipePreview(...args), 0);
      assert.equal(swipe(...args), 1);
    }
  }
});

test('Lebar rel tetap utuh selama pegas melampaui tepi dan label tidak terpotong', () => {
  for (const width of [192, 218, 267, 273, 309, 388]) {
    for (let step = -5; step <= 65; step++) {
      const slots = [0, 1, 2, 3].map((i) => slot(width, step / 20, i, 52, width < 273));
      assert.ok(Math.abs(slots.reduce((n, s) => n + s.size, 0) - width) < 1e-6);
      assert.ok(slots.every((s) => s.size >= 48 && (!s.alpha || s.size >= (width < 273 ? 64 : 93))));
      assert.ok(slots.filter((s) => s.alpha > 0).length <= 1);
    }
  }
  assert.equal(slot(218, 1, 1, 62, true).alpha, 1);
  assert.equal(slot(218, 1, 1, 63, true).open, 0);
  assert.equal(slot(309, 1, 1, 0, false).alpha, 0);
  assert.equal(slot(309, 1.5, 1, 52, false).alpha, 0);
  assert.ok(slot(309, 1.5, 1, 52, false).open > 0);
});
