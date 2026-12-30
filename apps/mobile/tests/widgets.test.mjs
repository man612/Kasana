import assert from 'node:assert/strict';
import test from 'node:test';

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
