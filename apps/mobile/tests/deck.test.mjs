import assert from 'node:assert/strict';
import test from 'node:test';

import { deckPeek, deckSwipeIndex, pocketSlots, pocketPose, pocketRatio } from '../src/deck.ts';

test('Tarikan kartu panjang mengikuti jarak, sentilan pendek mengikuti momentum', () => {
  assert.equal(deckSwipeIndex(0, 3, -64, 1500), 1);
  assert.equal(deckSwipeIndex(0, 3, 64, -1500), 2);
  assert.equal(deckSwipeIndex(2, 3, -65, 0), 0);
  assert.equal(deckSwipeIndex(1, 3, -20, -950), 2);
  assert.equal(deckSwipeIndex(1, 3, -30, 950), 0);
  assert.equal(deckSwipeIndex(1, 3, 63.9, 949), null);
  assert.equal(deckSwipeIndex(1, 3, 19.9, -3000), null);
});

test('Kartu tunggal, indeks lama dan data gestur rusak tidak memindahkan pilihan', () => {
  for (const args of [
    [0, 1, 100, 0],
    [-1, 2, -90, 0],
    [2, 2, 80, 0],
    [0, 2, NaN, 950],
    [1, 2, 80, Infinity],
  ]) {
    assert.equal(deckSwipeIndex(...args), null);
  }
});

test('Setiap kartu mengintip dengan sasaran sentuh utuh, termasuk saat teks diperbesar', () => {
  assert.equal(deckPeek(317, 1), 61);
  assert.equal(deckPeek(520, 1), 82);
  assert.equal(deckPeek(280, 1), 86);
  assert.equal(deckPeek(350, 2), 116);
});

test('Dompet Dasbor hanya menggambar kartu nyata dan menaruh pilihan di depan', () => {
  assert.deepEqual(pocketSlots(0, 0), []);
  assert.deepEqual(pocketSlots(0, 1), [{ side: 0, index: 0 }]);
  for (const count of [2, 3, 7, 22]) {
    for (let i = 0; i < count; i++) {
      const cards = pocketSlots(i, count);
      assert.equal(cards.length, Math.min(3, count));
      assert.equal(new Set(cards.map((c) => c.index)).size, cards.length);
      assert.deepEqual(cards.at(-1), { side: 0, index: i });
      assert.ok(cards.every((card) => card.index >= 0 && card.index < count));
    }
  }
});

test('Semua sudut bebas dari batas atas, kiri dan kanan saat diangkat, bergeser dan memantul', () => {
  for (const width of [280, 288, 320, 353, 392, 460]) {
    for (let i = -11; i <= 11; i++)
      for (const lift of [0, 0.5, 1])
        for (const drag of [-119, -64, 0, 64, 119]) {
          const { x, y, angle, scale } = pocketPose(width, i / 10, lift, drag);
          const a = (angle * Math.PI) / 180;
          const w = (width * pocketRatio) / 2,
            h = w / 1.586;
          for (const dx of [-w, w])
            for (const dy of [-h, h]) {
              const left = width / 2 + x + (dx * Math.cos(a) - dy * Math.sin(a)) * scale;
              const top = h + y + (dx * Math.sin(a) + dy * Math.cos(a)) * scale;
              assert.ok(left >= 7.99 && left <= width - 7.99 && top >= 8.99);
            }
        }
  }
});

test('Kartu depan terangkat tegak dan tetangganya turun tanpa menyalip', () => {
  for (const width of [280, 288, 353, 460]) {
    const pose = (side, lift) => pocketPose(width, side, lift, 0, true, false);
    assert.ok(pose(0, 1).y < pose(0, 0).y);
    assert.equal(pose(0, 1).angle, 0);
    assert.equal(pose(0, 1).x, 0);
    assert.ok(pose(1, 1).y > pose(1, 0).y);
    assert.ok(pose(0, 1).scale > pose(1, 1).scale);
  }
});
