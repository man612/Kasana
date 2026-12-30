import assert from 'node:assert/strict';
import test from 'node:test';

import { dockFocus, fanCard } from '../src/kinetik.ts';

test('Lensa mengikuti jari dengan pelemahan simetris dan ukuran ringkas', () => {
  const center = dockFocus(1, 1, false);
  const left = dockFocus(1, 0, false);
  const right = dockFocus(1, 2, false);
  assert.equal(left.scale, right.scale);
  assert.ok(left.push < 0 && right.push === -left.push);
  assert.ok(center.scale > left.scale && center.lift < left.lift);
  assert.ok(center.scale > dockFocus(1, 1, true).scale);
  assert.ok(Math.abs(dockFocus(0, 3, false).push) < 5);
});

test('Kartu belakang membuka mengikuti tarikan dan kembali ke posisi awal', () => {
  const rest = fanCard(0, 2, 3).transform;
  const open = fanCard(112, 2, 3).transform;
  assert.equal(rest[1].rotate, '0deg');
  assert.ok(rest[2].scale < open[2].scale);
  assert.equal(open[1].rotate, '-3.5deg');
  assert.equal(fanCard(-112, 2, 3).transform[1].rotate, '3.5deg');
  assert.deepEqual(fanCard(135, 2, 3).transform, open);
});
