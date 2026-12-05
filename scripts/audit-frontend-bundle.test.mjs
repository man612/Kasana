import assert from 'node:assert/strict';
import { test } from 'node:test';
import { gzipSync } from 'node:zlib';

import { summarizeBundle } from './audit-frontend-bundle.mjs';

const read = (name) => Buffer.from(name.repeat(10));
const chunk = (file, imports = [], extras = {}) => ({ file, imports, ...extras });

test('counts the static closure once, excludes lazy JS and CSS from initial transfer', () => {
  const manifest = {
    'index.html': chunk('entry.js', ['a', 'b'], { isEntry: true, dynamicImports: ['lazy'], css: ['style.css'] }),
    a: chunk('a.js', ['shared']),
    b: chunk('b.js', ['shared']),
    shared: chunk('shared.js'),
    alias: chunk('shared.js'),
    lazy: chunk('lazy.js', ['shared']),
    css: { file: 'style.css' },
  };
  const result = summarizeBundle(manifest, read);
  const initial = ['entry.js', 'a.js', 'shared.js', 'b.js'];
  assert.equal(result.chunkCount, 5);
  assert.equal(result.initial.count, 4);
  assert.deepEqual(
    result.initial.files.map((item) => item.file),
    initial,
  );
  assert.equal(
    result.initial.bytes,
    initial.reduce((sum, file) => sum + read(file).length, 0),
  );
  assert.equal(
    result.initial.gzipBytes,
    initial.reduce((sum, file) => sum + gzipSync(read(file)).length, 0),
  );
  assert.deepEqual(result.cycles, []);
});

test('reports a cycle in the initial graph and terminates', () => {
  const result = summarizeBundle(
    {
      'index.html': chunk('entry.js', ['icons'], { isEntry: true }),
      icons: chunk('icons.js', ['index.html']),
    },
    read,
  );
  assert.deepEqual(result.cycles, [['entry.js', 'icons.js', 'entry.js']]);
  assert.equal(result.initial.count, 2);
});

test('detects disconnected lazy cycles without counting them in initial bytes', () => {
  const result = summarizeBundle(
    {
      'index.html': chunk('entry.js', [], { isEntry: true, dynamicImports: ['a'] }),
      a: chunk('a.js', ['b']),
      b: chunk('b.js', ['a']),
    },
    read,
  );
  assert.equal(result.initial.count, 1);
  assert.deepEqual(result.cycles, [['a.js', 'b.js', 'a.js']]);
});

test('merges aliases and their imports without duplicate files', () => {
  const result = summarizeBundle(
    {
      'index.html': chunk('entry.js', ['a'], { isEntry: true }),
      a: chunk('a.js'),
      alias: chunk('a.js', ['b']),
      b: chunk('b.js'),
    },
    read,
  );
  assert.equal(result.initial.count, 3);
  assert.equal(result.chunkCount, 3);
});

test('rejects a missing entry or missing static import instead of undercounting', () => {
  assert.throws(() => summarizeBundle({}, read), /Missing entry/);
  assert.throws(
    () => summarizeBundle({ 'index.html': chunk('entry.js', ['missing'], { isEntry: true }) }, read),
    /Missing JS import/,
  );
});
