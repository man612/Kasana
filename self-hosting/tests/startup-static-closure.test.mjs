import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, rmSync, symlinkSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { gzipSync } from 'node:zlib';

import { auditStartupStaticClosure } from './startup-static-closure.mjs';

const entry = '<script type="module" src="/assets/main.js"></script>';
function fixture(t, html, files = {}) {
  const root = mkdtempSync(join(tmpdir(), 'static-closure-'));
  t.after(() => rmSync(root, { recursive: true, force: true }));
  mkdirSync(join(root, 'assets'));
  writeFileSync(join(root, 'index.html'), html);
  for (const [name, content] of Object.entries(files)) writeFileSync(join(root, 'assets', name), content);
  return root;
}

function expected(files, names) {
  const rows = [...names].sort().map((name) => {
    const bytes = Buffer.from(files[name]);
    return { asset: '/assets/' + name, bytes: bytes.length, gzipBytes: gzipSync(bytes).length };
  });
  return {
    count: rows.length,
    bytes: rows.reduce((sum, row) => sum + row.bytes, 0),
    gzipBytes: rows.reduce((sum, row) => sum + row.gzipBytes, 0),
    files: rows,
  };
}

test('deterministic static closure: nested imports, re-export, cycle, dedup, CSS and no execution', async (t) => {
  const files = {
    'main.js': 'import "./a.js"; import "/assets/a.js"; import("./missing-lazy.js"); throw Error("never run");',
    'a.js': 'export { value } from "./b.mjs";',
    'b.mjs': 'import "./a.js"; export const value = 1; // import "./fake.js"',
    'pre.js': 'import "./b.mjs"; const fake = "import ./missing.js";',
    'main.css': 'body{color:red} /* declared CSS only */',
    'lazy.js': 'throw Error("unreachable");',
  };
  const html = `<!doctype html><html><head>
    <!-- <script type="module" src="/assets/fake.js"></script> -->
    <style>/* <link rel="stylesheet" href="/assets/fake.css"> */</style>
    <script src="/config.js"></script>${entry}
    <link crossorigin rel="modulepreload" href="/assets/pre.js">
    <link href="assets/pre.js" rel="modulepreload">
    <link rel="modulepreload" href="/assets/main.js">
    <link rel="stylesheet" href="/assets/main.css">
    <link href="assets/main.css" rel="stylesheet">
    </head><body><noscript><strong>JavaScript required</strong></noscript><div id="app"></div></body></html>`;
  const root = fixture(t, html, files);
  const report = await auditStartupStaticClosure(root);
  assert.deepEqual(report.declaredJs, expected(files, ['main.js', 'pre.js']));
  assert.deepEqual(report.staticReachableJs, expected(files, ['main.js', 'a.js', 'b.mjs', 'pre.js']));
  assert.deepEqual(report.declaredCss, expected(files, ['main.css']));
  assert.equal(report.unknownDependencies.classicScripts, 1);
  assert.equal(report.unknownDependencies.inlineStyles, 1);
  assert.match(report.dynamicRuntimeTransfers, /not measured or executed/);
  assert.deepEqual(await auditStartupStaticClosure(root), report);
  const cli = fileURLToPath(new URL('./startup-static-closure.mjs', import.meta.url));
  const args = ['--experimental-vm-modules', cli, root];
  const first = spawnSync(process.execPath, args, { encoding: 'utf8' });
  const second = spawnSync(process.execPath, args, { encoding: 'utf8' });
  assert.equal(first.status, 0, first.stderr);
  assert.equal(second.status, 0, second.stderr);
  assert.equal(first.stdout, second.stdout);
  assert.deepEqual(JSON.parse(first.stdout), report);
  t.diagnostic(
    JSON.stringify({
      declaredJs: report.declaredJs,
      staticReachableJs: report.staticReachableJs,
      declaredCss: report.declaredCss,
    }),
  );
});

test('reject unsupported roots and static dependency paths without fetching or traversal', async (t) => {
  const cases = [
    ['external root', '<script type="module" src="https://example.invalid/assets/main.js"></script>', ''],
    ['external import', entry, 'import "https://example.invalid/assets/x.js";'],
    ['protocol relative', entry, 'import "//example.invalid/assets/x.js";'],
    ['parent traversal', entry, 'import "../outside.js";'],
    ['encoded traversal', entry, 'import "./%2e%2e/x.js";'],
    ['bare specifier', entry, 'import "package-name";'],
    ['query', entry, 'import "./x.js?one";'],
    ['fragment', entry, 'import "./x.js#one";'],
    ['other type', entry, 'import "./x.css";'],
    ['attribute', entry, 'import "./x.js" with { type: "json" };'],
    ['import map', '<script type="importmap">{}</script>' + entry, ''],
    ['base', '<base href="/other/">' + entry, ''],
    ['inline module', '<script type="module">import "./main.js"</script>' + entry, ''],
    ['encoded rel', entry + '<link rel="modulepre&#108;oad" href="/assets/x.js">', ''],
    ['external CSS', entry + '<link rel="stylesheet" href="//example.invalid/x.css">', ''],
    ['missing dependency', entry, 'import "./missing.js";'],
    ['missing export', entry, 'import { absent } from "./x.js";'],
    ['malformed raw-text end', entry + '<style></style unexpected><link rel="stylesheet" href="/assets/x.css">', ''],
    ['no module roots', '<script src="/config.js"></script>', ''],
    ['syntax error', entry, 'import {'],
  ];
  for (const [label, html, source] of cases) {
    const root = fixture(t, html, { 'main.js': source, 'x.js': 'export {};' });
    await assert.rejects(auditStartupStaticClosure(root), undefined, label);
  }
});

test('reject symlinks and enforce per-file, graph and CLI failure boundaries', async (t) => {
  const symlinkRoot = fixture(t, entry, { 'main.js': 'import "./linked.js";' });
  writeFileSync(join(symlinkRoot, 'outside.js'), 'export {};');
  symlinkSync(join(symlinkRoot, 'outside.js'), join(symlinkRoot, 'assets', 'linked.js'));
  await assert.rejects(auditStartupStaticClosure(symlinkRoot), /regular build file/);
  const dirRoot = fixture(t, entry);
  rmSync(join(dirRoot, 'assets'), { recursive: true });
  mkdirSync(join(dirRoot, 'outside'));
  symlinkSync(join(dirRoot, 'outside'), join(dirRoot, 'assets'));
  await assert.rejects(auditStartupStaticClosure(dirRoot), /non-symlink assets directory/);
  const big = fixture(t, entry, { 'main.js': Buffer.alloc(8 * 1024 * 1024 + 1) });
  await assert.rejects(auditStartupStaticClosure(big), /byte limit/);
  const many = Object.fromEntries(Array.from({ length: 256 }, (_, i) => [`chunk-${i}.js`, 'export {};']));
  many['main.js'] = Object.keys(many)
    .map((name) => `import "./${name}";`)
    .join('\n');
  await assert.rejects(auditStartupStaticClosure(fixture(t, entry, many)), /Asset count limit/);
  const cli = fileURLToPath(new URL('./startup-static-closure.mjs', import.meta.url));
  const failure = spawnSync(process.execPath, ['--experimental-vm-modules', cli, symlinkRoot], { encoding: 'utf8' });
  assert.equal(failure.status, 1);
  assert.equal(failure.stdout, '');
  assert.match(failure.stderr, /Static closure unavailable/);
});
