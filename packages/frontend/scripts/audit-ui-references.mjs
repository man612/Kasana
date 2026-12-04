import { execFileSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { posix, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const frontend = 'packages/frontend/';
const uiRoot = `${frontend}src/components/lib/ui/`;
const codeFile = /\.(?:vue|[cm]?[jt]sx?|css|html)$/;
const testFile = /(?:^|\/)(?:tests|e2e|__tests__)\/|\.(?:test|spec)\.[cm]?[jt]sx?$/;

// Conservative literal-path scan, not a Vue parser or a runtime usage count.
// Include comments and non-import strings rather than incorrectly declaring
// a family unused. Dynamic registrations/globs need manual review.
export function referencedFamily(file, target) {
  const path = target.startsWith('@/')
    ? `${frontend}src/${target.slice(2)}`
    : target.startsWith('/src/')
      ? `${frontend}${target.slice(1)}`
      : target.startsWith('.')
        ? posix.normalize(posix.join(posix.dirname(file), target))
        : target;
  if (!path.startsWith(uiRoot)) return null;
  return path.slice(uiRoot.length).split(/[/?#]/)[0] || null;
}

export function inventory(files, read) {
  const tracked = [...new Set(files)].sort();
  const families = new Map();
  for (const file of tracked) {
    if (!file.startsWith(uiRoot) || !file.endsWith('.vue')) continue;
    const family = file.slice(uiRoot.length).split('/')[0];
    if (!families.has(family)) families.set(family, { files: 0, source: new Set(), other: new Set() });
    families.get(family).files++;
  }
  const dynamicReview = [];
  for (const file of tracked) {
    if (!file.startsWith(frontend) || !codeFile.test(file)) continue;
    const content = read(file);
    if (file.startsWith(`${frontend}src/`) && /import\.meta\.glob\s*\(|\b(?:app|vueApp)\.component\s*\(/.test(content)) {
      dynamicReview.push(file);
    }
    const ownFamily = file.startsWith(uiRoot) ? file.slice(uiRoot.length).split('/')[0] : null;
    for (const match of content.matchAll(/['"`]((?:@\/|\/src\/|\.\.?\/|packages\/frontend\/)[^\s'"`<>]+)['"`]/g)) {
      const family = referencedFamily(file, match[1]);
      const row = families.get(family);
      if (!row || family === ownFamily) continue;
      const bucket = file.startsWith(`${frontend}src/`) && !testFile.test(file) ? row.source : row.other;
      bucket.add(file);
    }
  }
  return {
    vueFiles: tracked.filter((file) => file.startsWith(`${frontend}src/`) && file.endsWith('.vue')).length,
    families: [...families].sort(([a], [b]) => a.localeCompare(b, 'en')).map(([family, row]) => ({
      family,
      vueFiles: row.files,
      sourcePaths: [...row.source].sort(),
      otherPaths: [...row.other].sort(),
    })),
    dynamicReview,
  };
}

function main() {
  const root = fileURLToPath(new URL('../../../', import.meta.url));
  const files = execFileSync('git', ['ls-files', '-z'], { cwd: root, encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 })
    .split('\0').filter(Boolean);
  const result = inventory(files, (file) => readFileSync(resolve(root, file), 'utf8'));
  if (process.argv.includes('--json')) {
    console.log(JSON.stringify(result, null, 2));
    return;
  }
  console.log(`Tracked frontend source Vue files: ${result.vueFiles}; primitive families: ${result.families.length}`);
  console.log('Family | Vue files | External source path mentions | Test/other path mentions');
  for (const row of result.families) {
    console.log(`${row.family} | ${row.vueFiles} | ${row.sourcePaths.length} | ${row.otherPaths.length}`);
    if (row.sourcePaths.length === 0 || ['combobox', 'hover-card', 'range-calendar'].includes(row.family)) {
      for (const file of [...row.sourcePaths, ...row.otherPaths]) console.log(`  ${file}`);
    }
  }
  console.log('Review dynamic glob/global registration candidates:');
  for (const file of result.dynamicReview) console.log(`  ${file}`);
  console.log('Zero path mentions is not proof of dead code. Review aliases, dynamic imports, generated consumers and tests before deletion.');
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) main();
