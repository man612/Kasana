const { getEncoding } = require('js-tiktoken');
const { execFileSync } = require('node:child_process');
const enc = getEncoding('o200k_base');
const sha = process.argv[2] || '9e80e9ddd';
const base = process.argv[3] || 'cb1e8c014';
function git(...args) {
  return execFileSync('git', args, { encoding: 'utf8', maxBuffer: 20e6 });
}
function count(t) {
  return enc.encode(t, [], []).length;
}
const paths = [
  'AGENTS.md',
  'apps/android/AGENTS.md',
  'docs/lab/native/preview/LANJUT.md',
  'docs/lab/native/preview/MOTION23.md',
  'docs/design-system/README.md',
];
const repo = git('ls-tree', '-r', '--name-only', sha, 'apps/android/app/src/lab/kotlin')
  .trim()
  .split('\n')
  .filter((k) => k.endsWith('.kt'));
function files(list, summary = false) {
  return list.reduce((n, k) => {
    let v = count(git('show', sha + ':' + k));
    if (summary) console.log(k, v);
    return n + v;
  }, 0);
}
console.log('mandatory', files(paths, true));
console.log('diff', count(git('diff', '--no-color', '--no-ext-diff', base, sha, '--', 'apps/android')));
console.log('files changed', files(git('diff', '--name-only', base, sha, '--', 'apps/android').trim().split('\n')));
console.log('ui', repo.length, files(repo));
