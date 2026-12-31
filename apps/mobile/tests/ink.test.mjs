import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import test from 'node:test';

test('Atlas Oyen dan jurnal tetap transparan, statis dan sesuai kisi tampilan', (t) => {
  const root = new URL('../assets/ink/', import.meta.url);
  const layout = {
    'categories.webp': [3, 1],
    'ledger.webp': [2, 1],
    'oyen.webp': [2, 1.5],
    'saku.webp': [1, 3],
  };
  let compressed = 0,
    pixels = 0;
  assert.deepEqual(readdirSync(root).sort(), Object.keys(layout));
  for (const [name, [grid, aspect]] of Object.entries(layout)) {
    const file = readFileSync(new URL(name, root));
    assert.equal(file.toString('ascii', 8, 16), 'WEBPVP8X', name);
    // VP8X stores both dimensions minus one. Alpha enabled, animation disabled.
    assert.equal(file[20] & 0x12, 0x10, name);
    const width = file.readUIntLE(24, 3) + 1;
    const height = file.readUIntLE(27, 3) + 1;
    assert.equal(width % grid, 0, name);
    assert.equal(height % grid, 0, name);
    assert.equal(width / height, aspect, name);
    compressed += file.length;
    pixels += width * height;
  }
  t.diagnostic(`${compressed} bytes WebP, ${pixels * 4} bytes for one RGBA copy per asset`);
});
