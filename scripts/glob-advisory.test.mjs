import assert from 'node:assert/strict';
import { once } from 'node:events';
import { mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import os from 'node:os';
import path from 'node:path';
import { PassThrough } from 'node:stream';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const require = createRequire(import.meta.url);
const requireBackend = createRequire(new URL('../packages/backend/package.json', import.meta.url));
const root = fileURLToPath(new URL('../', import.meta.url));
const lock = JSON.parse(readFileSync(path.join(root, 'package-lock.json'), 'utf8'));
const globEntries = Object.entries(lock.packages).filter(
  ([key]) => key === 'node_modules/glob' || key.endsWith('/node_modules/glob'),
);

function installedGlob(key, entry) {
  const directory = path.join(root, key);
  const metadata = JSON.parse(readFileSync(path.join(directory, 'package.json'), 'utf8'));
  assert.equal(metadata.version, entry.version, key + ' differs from the committed lockfile');
  return require.resolve(directory);
}

test('installed modern glob copies exclude the dummy file under ordinary and literal-brace roots', async () => {
  const modern = globEntries.filter(([, entry]) => Number(entry.version.split('.')[0]) >= 9);
  assert.ok(modern.length > 0, 'expected at least one modern glob copy');
  const temp = mkdtempSync(path.join(os.tmpdir(), 'lajur-glob-advisory-'));
  try {
    for (const name of ['plain', 'literal{7,8}']) {
      const cwd = path.join(temp, name);
      mkdirSync(cwd);
      writeFileSync(path.join(cwd, 'keep.txt'), 'synthetic');
      writeFileSync(path.join(cwd, 'skip.log'), 'synthetic');
      for (const [key, entry] of modern) {
        const { glob } = require(installedGlob(key, entry));
        const options = { cwd, root: cwd, platform: 'posix' };
        assert.deepEqual((await glob('*', options)).sort(), ['keep.txt', 'skip.log'], key);
        for (const ignore of [['skip.log'], ['/skip.log']]) {
          assert.deepEqual(await glob('*', { ...options, ignore }), ['keep.txt'], key + ' ' + name);
        }
      }
    }
  } finally {
    rmSync(temp, { recursive: true, force: true });
  }
});

test('explicit model registration and in-memory XLSX roundtrip do not invoke installed legacy glob entrypoints', async () => {
  // This test file runs in an isolated Node test process. Instrument only
  // the installed legacy CommonJS glob exports before loading their consumers.
  // Restore the cache in finally; do not alter files or production modules.
  const calls = [];
  const originals = [];
  const wrap = (fn, label, method) =>
    new Proxy(fn, {
      apply(target, receiver, args) {
        calls.push(label + ':' + method);
        return Reflect.apply(target, receiver, args);
      },
      construct(target, args, newTarget) {
        calls.push(label + ':' + method);
        return Reflect.construct(target, args, newTarget);
      },
    });
  try {
    for (const [key, entry] of globEntries.filter(([, value]) => Number(value.version.split('.')[0]) < 9)) {
      const resolved = installedGlob(key, entry);
      const original = require(resolved);
      assert.equal(typeof original, 'function', key + ' unexpected legacy API');
      const cached = require.cache[resolved];
      assert.ok(cached);
      originals.push([cached, original]);
      const callable = wrap(original, key, 'call');
      cached.exports = new Proxy(callable, {
        get(target, prop, receiver) {
          const value = Reflect.get(target, prop, receiver);
          return typeof value === 'function' && ['glob', 'sync', 'hasMagic', 'Glob', 'GlobSync'].includes(prop)
            ? wrap(value, key, String(prop))
            : value;
        },
      });
      // Positive control: prove that the instrumentation observes a real
      // invocation of the same cached export the consumers will receive.
      require(resolved).hasMagic('*.txt');
      assert.equal(calls.at(-1), key + ':hasMagic');
    }
    calls.length = 0;

    const { Model, Sequelize, Table } = requireBackend('sequelize-typescript');
    class Fixture extends Model {}
    Table({ tableName: 'glob_advisory_fixture' })(Fixture);
    const sequelize = new Sequelize({
      dialect: 'postgres',
      database: 'synthetic',
      username: 'synthetic',
      password: 'synthetic',
      models: [Fixture],
      logging: false,
    });
    try {
      assert.equal(sequelize.model('Fixture'), Fixture);
      assert.deepEqual(calls, [], 'explicit model registration used legacy glob');
    } finally {
      await sequelize.close();
    }

    const ExcelJS = requireBackend('exceljs');
    const chunks = [];
    const stream = new PassThrough();
    stream.on('data', (chunk) => chunks.push(chunk));
    const ended = once(stream, 'end');
    const writer = new ExcelJS.stream.xlsx.WorkbookWriter({ stream, useStyles: true });
    const sheet = writer.addWorksheet('Synthetic');
    sheet.addRow(['amount']).commit();
    sheet.addRow([12500.5]).commit();
    sheet.commit();
    await writer.commit();
    await ended;
    const reader = new ExcelJS.Workbook();
    await reader.xlsx.load(Buffer.concat(chunks));
    assert.equal(reader.getWorksheet('Synthetic').getCell('A2').value, 12500.5);
    assert.deepEqual(calls, [], 'in-memory XLSX roundtrip used legacy glob');
  } finally {
    for (const [cached, original] of originals) cached.exports = original;
  }
});
