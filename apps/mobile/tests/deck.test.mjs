import assert from 'node:assert/strict';
import test from 'node:test';

import { deckPeek, deckSwipeIndex } from '../src/deck.ts';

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
  for (const args of [[0, 1, 100, 0], [-1, 2, -90, 0], [2, 2, 80, 0], [0, 2, NaN, 950], [1, 2, 80, Infinity]]) {
    assert.equal(deckSwipeIndex(...args), null);
  }
});

test('Setiap kartu mengintip dengan sasaran sentuh utuh, termasuk saat teks diperbesar', () => {
  assert.equal(deckPeek(317, 1), 61);
  assert.equal(deckPeek(520, 1), 82);
  assert.equal(deckPeek(280, 1), 86);
  assert.equal(deckPeek(350, 2), 116);
});
