import { execFileSync } from 'node:child_process';
import { pathToFileURL } from 'node:url';

const packages = ['backend', 'frontend', 'shared'];
const sourceExtension = /\.(vue|[cm]?[jt]sx?|css)$/;
const excludedDirectory = /\/(?:locales|translations|i18n|migrations|fixtures|__fixtures__|test-fixtures|__tests__|tests|test|testing|mocks|__mocks__)\//;
const testSuffix = /\.(?:spec|test|unit|e2e)\.[^.]+$/;

export function parseGitTree(output) {
  return output.split('\0').filter(Boolean).flatMap((entry) => {
    const tab = entry.indexOf('\t');
    const metadata = entry.slice(0, tab).trim().split(/\s+/);
    const [, type, sha, size] = metadata;
    if (tab < 0 || metadata.length !== 4) throw new Error('Unexpected git ls-tree record');
    if (type !== 'blob') return [];
    if (!/^\d+$/.test(size)) throw new Error('Missing blob size');
    return [{ path: entry.slice(tab + 1), sha, size: Number(size) }];
  });
}

export function isSourceCandidate(path) {
  return /^packages\/(backend|frontend|shared)\/src\//.test(path) &&
    sourceExtension.test(path) && !excludedDirectory.test(path) && !testSuffix.test(path);
}

export function summarizeInventory(files, commit) {
  const source = files.filter(({ path }) => isSourceCandidate(path));
  const exact = new Map();
  for (const file of source) {
    if (file.size <= 100) continue;
    if (!exact.has(file.sha)) exact.set(file.sha, []);
    exact.get(file.sha).push(file);
  }
  const bySize = (a, b) => b.size - a.size || a.path.localeCompare(b.path, 'en');
  const sumBytes = (items) => items.reduce((sum, { size }) => sum + size, 0);
  const byPackage = Object.fromEntries(packages.map((name) => {
    const prefix = `packages/${name}/`;
    const tracked = files.filter(({ path }) => path.startsWith(prefix));
    const candidates = source.filter(({ path }) => path.startsWith(prefix));
    return [name, {
      files: tracked.length,
      bytes: sumBytes(tracked),
      sourceCandidates: candidates.length,
      sourceBytes: sumBytes(candidates),
      vueCandidates: candidates.filter(({ path }) => path.endsWith('.vue')).length,
      largest: [...candidates].sort(bySize).slice(0, 10),
    }];
  }));
  return {
    commit,
    trackedPackageFiles: files.length,
    trackedPackageBytes: sumBytes(files),
    sourceCandidates: source.length,
    packages: byPackage,
    exactSourceBlobGroupsOver100Bytes: [...exact.values()]
      .filter((group) => group.length > 1)
      .map((group) => [...group].sort(bySize))
      .sort((a, b) => bySize(a[0], b[0])),
  };
}

function git(args, cwd) {
  return execFileSync('git', args, { cwd, encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 });
}

function readTree(ref, cwd) {
  const commit = git(['rev-parse', '--verify', '--end-of-options', `${ref}^{commit}`], cwd).trim();
  const tree = git(
    ['ls-tree', '--full-tree', '-r', '-l', '-z', commit, '--', ...packages.map((name) => `packages/${name}`)],
    cwd,
  );
  return { commit, files: parseGitTree(tree) };
}

export function readInventory(ref = 'HEAD', cwd = process.cwd()) {
  const { commit, files } = readTree(ref, cwd);
  return summarizeInventory(files, commit);
}

function readLineDeltas(base, head, cwd) {
  const output = git(
    [
      'diff',
      '--numstat',
      '-z',
      '--no-renames',
      '--no-relative',
      '--no-ext-diff',
      '--no-textconv',
      base,
      head,
      '--',
      ...packages.map((name) => `:(top)packages/${name}/src`),
    ],
    cwd,
  );
  return new Map(
    output
      .split('\0')
      .filter(Boolean)
      .map((record) => {
        // Only the first two tabs are separators: a Git path can itself include tabs or newlines.
        const match = /^(\d+|-)\t(\d+|-)\t([\s\S]+)$/.exec(record);
        if (!match) throw new Error('Unexpected git diff --numstat record');
        const [, added, removed, path] = match;
        return [path, added === '-' || removed === '-' ? null : Number(added) - Number(removed)];
      }),
  );
}

function uniquePathsByBlob(source) {
  const byBlob = new Map();
  for (const { path, sha } of source.values()) {
    byBlob.set(sha, byBlob.has(sha) ? null : path);
  }
  return byBlob;
}

export function compareInventory(baseRef, headRef, cwd = process.cwd()) {
  const base = readTree(baseRef, cwd);
  const head = readTree(headRef, cwd);
  const sourcePaths = ({ files }) =>
    new Map(files.filter(({ path }) => isSourceCandidate(path)).map((file) => [file.path, file]));
  const before = sourcePaths(base);
  const after = sourcePaths(head);
  const lineDeltas = readLineDeltas(base.commit, head.commit, cwd);

  // Credit only unambiguous moves of identical blobs within the source scope.
  // Copies and edited moves are not inferred from similarity or names.
  const oldByBlob = uniquePathsByBlob(before);
  const newByBlob = uniquePathsByBlob(after);
  const movedFrom = new Map();
  for (const [sha, oldPath] of oldByBlob) {
    const newPath = newByBlob.get(sha);
    if (oldPath && newPath && !after.has(oldPath) && !before.has(newPath)) movedFrom.set(newPath, oldPath);
  }
  const movedAway = new Set(movedFrom.values());
  const paths = [...new Set([...before.keys(), ...after.keys()])].sort();
  const changes = paths.flatMap((path) => {
    if (movedAway.has(path)) return [];
    const previousPath = movedFrom.get(path);
    const oldFile = before.get(previousPath ?? path);
    const newFile = after.get(path);
    if (!previousPath && oldFile?.sha === newFile?.sha) return [];

    const beforeBytes = oldFile?.size ?? 0;
    const afterBytes = newFile?.size ?? 0;
    return [
      {
        path,
        ...(previousPath ? { previousPath } : {}),
        status: previousPath ? 'renamed' : oldFile && newFile ? 'modified' : newFile ? 'added' : 'removed',
        beforeBytes,
        afterBytes,
        byteDelta: afterBytes - beforeBytes,
        physicalLineDelta: previousPath ? (lineDeltas.get(path) === null ? null : 0) : (lineDeltas.get(path) ?? null),
      },
    ];
  });
  return { base: base.commit, head: head.commit, changes };
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const [ref, base, head, ...extra] = process.argv.slice(2);
  const comparing = ref === '--compare';
  if (extra.length || (comparing ? !base || !head : base !== undefined)) {
    throw new Error('Usage: node scripts/audit-source-inventory.mjs [commit-or-ref] | --compare <base> <head>');
  }
  console.log(JSON.stringify(comparing ? compareInventory(base, head) : readInventory(ref), null, 2));
}
