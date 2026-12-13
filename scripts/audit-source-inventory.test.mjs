import assert from 'node:assert/strict';
import { execFileSync, spawnSync } from 'node:child_process';
import { mkdtempSync, mkdirSync, writeFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  compareInventory,
  isSourceCandidate,
  parseGitTree,
  readInventory,
  summarizeInventory,
} from './audit-source-inventory.mjs';

const file = (path, sha = 'a', size = 120) => ({ path, sha, size });

test('parses NUL-delimited tree records, including whitespace in paths', () => {
  assert.deepEqual(parseGitTree('100644 blob abc     120\tpackages/frontend/src/a b\t.vue\0' +
    '160000 commit def       -\tpackages/shared/submodule\0'), [file('packages/frontend/src/a b\t.vue', 'abc')]);
  assert.throws(() => parseGitTree('invalid\0'), /Unexpected/);
  assert.throws(() => parseGitTree('100644 blob abc -\tx\0'), /Missing blob size/);
});

test('selects source paths and excludes named test, translation and migration paths', () => {
  for (const path of ['packages/frontend/src/a.vue', 'packages/backend/src/service.ts', 'packages/shared/src/a.mjs', 'packages/frontend/src/global.css']) {
    assert.equal(isSourceCandidate(path), true, path);
  }
  for (const path of ['packages/frontend/src/a.spec.ts', 'packages/backend/src/a.unit.ts', 'packages/backend/src/tests/helpers.ts', 'packages/shared/src/test-fixtures/a.ts', 'packages/backend/src/migrations/a.ts', 'packages/frontend/src/i18n/a.ts', 'packages/frontend/scripts/a.ts', 'packages/frontend/src/logo.svg', 'docs/a.ts']) {
    assert.equal(isSourceCandidate(path), false, path);
  }
});

test('groups only equal blob hashes above 100 bytes and reports tracked totals', () => {
  const files = [file('packages/frontend/src/a.vue'), file('packages/frontend/src/b.vue'), file('packages/backend/src/a.ts', 'b'), file('packages/shared/src/a.ts', 'c', 100), file('packages/shared/src/b.ts', 'c', 100), file('packages/frontend/src/a.test.ts')];
  const result = summarizeInventory(files, 'commit');
  assert.equal(result.trackedPackageFiles, 6);
  assert.equal(result.trackedPackageBytes, 680);
  assert.equal(result.sourceCandidates, 5);
  assert.equal(result.packages.frontend.vueCandidates, 2);
  assert.deepEqual(result.exactSourceBlobGroupsOver100Bytes, [[files[0], files[1]]]);
});

test('reads the committed tree, not untracked files or working-tree changes', () => {
  const cwd = mkdtempSync(join(tmpdir(), 'lajur-source-inventory-'));
  try {
    const git = (...args) => execFileSync('git', args, { cwd, stdio: 'ignore' });
    git('init', '-q');
    const tracked = join(cwd, 'packages/frontend/src/one.vue');
    mkdirSync(dirname(tracked), { recursive: true });
    writeFileSync(tracked, 'x'.repeat(150));
    git('add', '.');
    git('-c', 'user.name=Test', '-c', 'user.email=test@example.invalid', 'commit', '-qm', 'fixture');
    writeFileSync(tracked, 'changed');
    writeFileSync(join(dirname(tracked), 'untracked.vue'), 'x'.repeat(150));
    const result = readInventory('HEAD', dirname(tracked));
    assert.equal(result.trackedPackageFiles, 1);
    assert.equal(result.trackedPackageBytes, 150);
    assert.equal(result.sourceCandidates, 1);
    assert.equal(result.exactSourceBlobGroupsOver100Bytes.length, 0);
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});

const inventoryScript = fileURLToPath(new URL('./audit-source-inventory.mjs', import.meta.url));

function withHistory(run) {
  const cwd = mkdtempSync(join(tmpdir(), 'lajur-source-compare-'));
  try {
    const git = (...args) => execFileSync('git', args, { cwd, encoding: 'utf8' }).trim();
    const write = (path, content) => {
      const absolute = join(cwd, path);
      mkdirSync(dirname(absolute), { recursive: true });
      writeFileSync(absolute, content);
    };
    const commit = (message) => {
      git('add', '-A');
      git('-c', 'user.name=Test', '-c', 'user.email=test@example.invalid', 'commit', '-qm', message);
      return git('rev-parse', 'HEAD');
    };
    git('init', '-q');
    run({ cwd, write, commit, remove: (path) => rmSync(join(cwd, path)) });
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
}

test('reports signed production deltas at explicit committed endpoints and ignores workspace changes', () => {
  withHistory(({ cwd, write, commit, remove }) => {
    const changed = 'packages/backend/src/net\t\nflow.ts';
    const removed = 'packages/backend/src/removed.ts';
    const binary = 'packages/frontend/src/binary.css';
    const added = 'packages/frontend/src/added.vue';
    const testFile = 'packages/backend/src/import.unit.ts';
    const migration = 'packages/backend/src/migrations/change.ts';
    const docs = 'docs/notes.ts';
    write(changed, 'a\n');
    write(removed, 'a\nb');
    write(binary, Buffer.from([0, 3]));
    write(testFile, 'original test');
    write(migration, 'original migration');
    write(docs, 'original docs');
    const base = commit('base');
    write(changed, 'a\nβ');
    write(binary, Buffer.from([0, 4, 5]));
    write(added, 'first\nsecond\n');
    remove(removed);
    write(testFile, 'new test');
    write(migration, 'new migration');
    write(docs, 'new docs');
    const head = commit('head');
    write(added, 'working tree only');
    write('packages/shared/src/untracked.ts', 'never a comparison input');

    const actual = compareInventory('HEAD^', 'HEAD', join(cwd, 'packages/backend/src'));
    assert.deepEqual(actual, {
      base,
      head,
      changes: [
        { path: changed, status: 'modified', beforeBytes: 2, afterBytes: 4, byteDelta: 2, physicalLineDelta: 1 },
        { path: removed, status: 'removed', beforeBytes: 3, afterBytes: 0, byteDelta: -3, physicalLineDelta: -2 },
        { path: added, status: 'added', beforeBytes: 0, afterBytes: 13, byteDelta: 13, physicalLineDelta: 2 },
        { path: binary, status: 'modified', beforeBytes: 2, afterBytes: 3, byteDelta: 1, physicalLineDelta: null },
      ],
    });
    assert.deepEqual(compareInventory(head, head, cwd), { base: head, head, changes: [] });
    const cli = (...args) =>
      JSON.parse(execFileSync(process.execPath, [inventoryScript, ...args], { cwd, encoding: 'utf8' }));
    assert.deepEqual(cli('--compare', base, 'HEAD'), actual);
    assert.deepEqual(cli('HEAD'), readInventory('HEAD', cwd));
  });
});

test('recognizes only unique exact-blob moves without calling copies or edited files renames', () => {
  withHistory(({ cwd, write, commit, remove }) => {
    const from = 'packages/frontend/src/from.ts';
    const moved = 'packages/shared/src/moved.ts';
    const copy = 'packages/frontend/src/copy.ts';
    const staying = 'packages/backend/src/staying.ts';
    const twins = 'packages/frontend/src/twins.ts';
    const ambiguous = 'packages/frontend/src/ambiguous.ts';
    const editedBefore = 'packages/backend/src/edited-before.ts';
    const editedAfter = 'packages/backend/src/edited-after.ts';
    write(from, 'move once');
    write(staying, 'same content');
    write(twins, 'same content');
    write(editedBefore, 'will change');
    const base = commit('base');
    remove(from);
    remove(twins);
    remove(editedBefore);
    write(moved, 'move once');
    write(copy, 'same content');
    write(ambiguous, 'same content');
    write(editedAfter, 'changed');
    const head = commit('head');

    const { changes } = compareInventory(base, head, cwd);
    assert.deepEqual(
      changes.find(({ path }) => path === moved),
      {
        path: moved,
        previousPath: from,
        status: 'renamed',
        beforeBytes: 9,
        afterBytes: 9,
        byteDelta: 0,
        physicalLineDelta: 0,
      },
    );
    assert.deepEqual(
      Object.fromEntries(changes.filter(({ path }) => path !== moved).map(({ path, status }) => [path, status])),
      {
        [editedAfter]: 'added',
        [editedBefore]: 'removed',
        [ambiguous]: 'added',
        [copy]: 'added',
        [twins]: 'removed',
      },
    );
  });
});

test('rejects incomplete comparisons and unknown Git refs instead of returning a zero delta', () => {
  withHistory(({ cwd, write, commit }) => {
    write('packages/shared/src/a.ts', 'export {};');
    commit('base');
    const run = (...args) => spawnSync(process.execPath, [inventoryScript, ...args], { cwd, encoding: 'utf8' });
    const missingHead = run('--compare', 'HEAD');
    assert.notEqual(missingHead.status, 0);
    assert.match(missingHead.stderr, /Usage:/);
    const invalidRef = run('--compare', 'no-such-ref', 'HEAD');
    assert.notEqual(invalidRef.status, 0);
    assert.equal(invalidRef.stdout, '');
  });
});
