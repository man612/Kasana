import assert from 'node:assert/strict';
import test from 'node:test';

import { pocketPull, pocketSeam } from '../src/pocket-motion.ts';
import { dashboardRows, defaultWidgets, placement, readWidgets, widgets } from '../src/widgets.ts';

test('Susunan Dasbor mengembalikan urutan, lebar dan bagian yang disembunyikan', () => {
  const chosen = [placement('latest-records'), placement('budget', true), placement('planned-overview')];
  assert.deepEqual(readWidgets(JSON.stringify(chosen), false), chosen);
  assert.deepEqual(readWidgets(JSON.stringify(chosen), true), [chosen[0], chosen[2]]);
  assert.deepEqual(readWidgets(null, true), defaultWidgets(true));
  for (const data of ['[]', '[{', '[{"id":"invalid"}]'])
    assert.deepEqual(readWidgets(data, false), defaultWidgets(false));
  assert.deepEqual(
    readWidgets('[{"id":"cash-flow","width":1},{"id":"cash-flow"},{"id":"budget","amount":100}]', false),
    [placement('cash-flow'), placement('budget')],
  );
});

test('Pasangan widget ringkas tetap berdampingan tanpa mendahului bagian penuh', () => {
  const items = widgets.map((id) => placement(id));
  const rows = dashboardRows(items, true);
  assert.deepEqual(rows.flat(), items);
  assert.ok(rows.every((row) => row.length === 1 || (row.length === 2 && row.every((item) => item.width === 1))));
  assert.deepEqual(
    rows[2].map((item) => item.id),
    ['spending-categories', 'net-flow'],
  );
  assert.equal(dashboardRows(items, false).length, items.length);
});

test('Tarikan Oyen dinilai dari posisi akhir dan menggerakkan tepi saku bersama kaki', () => {
  assert.equal(pocketPull(0, -40), 1);
  assert.equal(pocketPull(10, -80), 1);
  assert.equal(pocketPull(10, -20), 0.5);
  assert.equal(pocketPull(-60, -60), 0);
  assert.equal(pocketPull(0, 3), 0);
  assert.equal(pocketPull(NaN, -41), 0);
  for (const lift of [0, 8.5, 17]) assert.ok(pocketSeam(320, 242, 34, lift).includes(`208 ${34 - lift} H276`));
});
test('Buku tanpa susunan di layar pendek mendahulukan aktivitas, pilihan tersimpan tetap berlaku', () => {
  const first = readWidgets(null, false, true);
  assert.deepEqual(
    first.map((v) => v.id),
    ['balance-trend', 'latest-records', 'cash-flow', 'net-flow', 'spending-categories'],
  );
  assert.deepEqual(readWidgets(JSON.stringify(first), false, false), first);
  const chosen = defaultWidgets(false);
  assert.deepEqual(readWidgets(JSON.stringify(chosen), false, true), chosen);
});
