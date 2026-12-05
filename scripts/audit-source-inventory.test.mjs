import { execFileSync } from 'node:child_process';
import { mkdtempSync, mkdirSync, writeFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { isSourceCandidate, parseGitTree, readInventory, summarizeInventory } from './audit-source-inventory.mjs';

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
