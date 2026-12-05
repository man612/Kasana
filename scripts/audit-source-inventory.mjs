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

export function readInventory(ref = 'HEAD', cwd = process.cwd()) {
  const git = (args) => execFileSync('git', args, { cwd, encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 });
  const commit = git(['rev-parse', '--verify', '--end-of-options', `${ref}^{commit}`]).trim();
  const tree = git(['ls-tree', '--full-tree', '-r', '-l', '-z', commit, '--', ...packages.map((name) => `packages/${name}`)]);
  return summarizeInventory(parseGitTree(tree), commit);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  if (process.argv.length > 3) throw new Error('Usage: node scripts/audit-source-inventory.mjs [commit-or-ref]');
  console.log(JSON.stringify(readInventory(process.argv[2]), null, 2));
}
