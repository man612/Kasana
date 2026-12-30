import assert from 'node:assert/strict';
import test from 'node:test';

import { expression, collection, dress, styles, original, readLook, nextStop, roamingSpace } from '../src/oyen.ts';

test('Pilihan lama tetap berlaku, termasuk tenang dan sembunyikan', () => {
  assert.deepEqual(readLook('silver/calm'), { ...original, coat: 'silver', lively: false });
  assert.deepEqual(readLook('off/play'), { ...original, hidden: true });
  assert.deepEqual(readLook('mocha/play'), { ...original, coat: 'mocha' });
  assert.deepEqual(readLook(null), original);
});

test('Bagian Oyen disimpan terpisah dan kombinasi tetap sama setelah buka ulang', () => {
  const look = { ...original, left: 'jade', right: 'sky', pin: 'blossom', tail: 'silver', hidden: true };
  for (const [part, options] of Object.entries(styles)) {
    for (const option of Object.keys(options)) {
      const next = { ...look, [part]: option };
      assert.deepEqual(readLook(JSON.stringify(next)), next);
    }
  }
  assert.deepEqual(readLook('{"pin":"bad","tail":"__proto__","hidden":"true","left":"jade","x":3}'), {
    ...original,
    left: 'jade',
  });
  assert.deepEqual(readLook('{'), original);
});

test('Jalur kucing menyisakan ruang untuk ekor dan selalu berganti sisi', () => {
  assert.equal(roamingSpace(65, 72), 0);
  for (const width of [208, 248, 321, 480]) {
    const space = roamingSpace(width, 72);
    let stop = 1;
    for (let i = 0; i <= 100; i++) {
      const next = nextStop(stop, i / 100);
      assert.notEqual(next > 0.5, stop > 0.5);
      assert.ok(next * space >= 0 && next * space + 1.75 * 72 <= width);
      stop = next;
    }
  }
});

test('Gaya siap pakai menjaga preferensi dan bisa dibatalkan setelah migrasi', () => {
  const old = readLook('{"texture":"knit","right":"sky","pin":"bow","hidden":true,"lively":false}');
  assert.deepEqual(old, { ...original, texture: 'knit', right: 'sky', pin: 'bow', hidden: true, lively: false });
  for (const { parts } of collection) {
    const next = dress(old, parts);
    assert.equal(next.lively, false);
    assert.equal(next.hidden, true);
    assert.deepEqual(readLook(JSON.stringify(next)), next);
    assert.deepEqual(dress(next, old), old);
    assert.deepEqual(dress({ ...next, lively: true }, old), { ...old, lively: true });
  }
});

test('Privasi dan antrean mendahului rasa penasaran, fokus, tinjauan dan istirahat', () => {
  const state = { privateMode: false, attention: 'none', pending: false, review: false, empty: true, resting: false };
  assert.equal(expression(state), 'curious');
  assert.equal(expression({ ...state, resting: true }), 'asleep');
  assert.equal(expression({ ...state, empty: false }), 'idle');
  assert.equal(expression({ ...state, review: true }), 'checking');
  assert.equal(expression({ ...state, attention: 'field', review: true }), 'focused');
  assert.equal(expression({ ...state, pending: true, attention: 'field', review: true }), 'waiting');
  assert.equal(expression({ ...state, pending: true, attention: 'private' }), 'asleep');
  assert.equal(expression({ ...state, pending: true, privateMode: true }), 'asleep');
});
