import { readFileSync } from 'node:fs';
import { isAbsolute, relative, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { gzipSync } from 'node:zlib';

/**
 * Read the static dependency graph emitted by Vite's --manifest build.
 * Dynamic imports are intentionally excluded from the initial JS closure.
 * Sizes are raw minified file bytes and independent gzip estimates, not
 * observed browser network transfer or execution time.
 */
export function summarizeBundle(manifest, readAsset, entry = 'index.html') {
  if (!manifest[entry]?.isEntry) throw new Error('Missing entry: ' + entry);
  const chunks = new Map();
  for (const [key, item] of Object.entries(manifest)) {
    if (!/\.m?js$/.test(item.file)) continue;
    const imports = (item.imports ?? []).map((name) => {
      const dependency = manifest[name];
      if (!dependency || !/\.m?js$/.test(dependency.file)) throw new Error('Missing JS import: ' + key + ' -> ' + name);
      return dependency.file;
    });
    const previous = chunks.get(item.file);
    if (previous) {
      previous.imports = [...new Set([...previous.imports, ...imports])];
      continue;
    }
    const bytes = readAsset(item.file);
    chunks.set(item.file, { file: item.file, bytes: bytes.length, gzipBytes: gzipSync(bytes).length, imports });
  }
  const entryFile = manifest[entry].file;
  if (!chunks.has(entryFile)) throw new Error('Entry is not a JavaScript chunk: ' + entry);
  const visited = new Set();
  const stack = [];
  const active = new Set();
  const cycles = [];
  function walk(file, seen) {
    if (active.has(file)) {
      cycles.push([...stack.slice(stack.indexOf(file)), file]);
      return;
    }
    if (seen.has(file)) return;
    const chunk = chunks.get(file);
    if (!chunk) throw new Error('Missing chunk: ' + file);
    seen.add(file);
    active.add(file);
    stack.push(file);
    for (const dependency of chunk.imports) walk(dependency, seen);
    stack.pop();
    active.delete(file);
  }
  walk(entryFile, visited);
  const initial = [...visited].map((file) => chunks.get(file));
  // Also check disconnected lazy chunks, not only the entry graph.
  for (const file of chunks.keys()) walk(file, visited);
  const sum = (items, property) => items.reduce((total, item) => total + item[property], 0);
  const sorted = [...chunks.values()].sort((a, b) => b.bytes - a.bytes || a.file.localeCompare(b.file));
  return {
    entry: entryFile,
    chunkCount: chunks.size,
    totalBytes: sum(sorted, 'bytes'),
    totalGzipBytes: sum(sorted, 'gzipBytes'),
    initial: {
      count: initial.length,
      bytes: sum(initial, 'bytes'),
      gzipBytes: sum(initial, 'gzipBytes'),
      files: initial.map(({ file, bytes, gzipBytes }) => ({ file, bytes, gzipBytes })),
    },
    cycles,
    largest: sorted.slice(0, 10).map(({ file, bytes, gzipBytes }) => ({ file, bytes, gzipBytes })),
  };
}

export function auditBundle(directory, entry = 'index.html') {
  const root = resolve(directory);
  const manifest = JSON.parse(readFileSync(resolve(root, '.vite/manifest.json'), 'utf8'));
  return summarizeBundle(
    manifest,
    (file) => {
      const asset = resolve(root, file);
      const rel = relative(root, asset);
      if (rel === '..' || rel.startsWith('../') || rel.startsWith('..\\') || isAbsolute(rel)) {
        throw new Error('Asset outside build directory: ' + file);
      }
      return readFileSync(asset);
    },
    entry,
  );
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  if (!process.argv[2]) throw new Error('Usage: node scripts/audit-frontend-bundle.mjs <dist-dir> [entry]');
  console.log(JSON.stringify(auditBundle(process.argv[2], process.argv[3]), null, 2));
}
