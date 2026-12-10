#!/usr/bin/env node
import { execFileSync } from 'node:child_process';
// Rebuild only from the four public, integrity-pinned npm distributions.
// Input: directory of exact public npm archives; output: an empty dev-only directory.
import { createHash } from 'node:crypto';
import { lstatSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';

// Canonicalize parent directory modes independently of the invoking shell.
process.umask(0o022);

const specs = [
  {
    name: 'jest-config',
    archive: 'jest-config-30.5.0.tgz',
    version: '30.5.0',
    priorGlob: '^13.0.6',
    license: 'MIT',
    sri: 'gYQl2FqYgiVpyuB7DutBIbJRWaq5VcHdzOXJJ51HNa8J5JrsZehIlzNFW0/9s5uvvcbzM5/LTUizYSbsFErv+w==',
  },
  {
    name: '@jest/reporters',
    archive: 'reporters-30.5.0.tgz',
    output: 'jest-reporters-30.5.0.tgz',
    version: '30.5.0',
    priorGlob: '^13.0.6',
    license: 'MIT',
    sri: 'FEAuusWm+PUOn9ydjaHhpOpyPmS6IbGE04HaKTuUI4zd8eqYZiXiNLoCsdCog/l2XnNj53E9pFy64UltcvfJKg==',
  },
  {
    name: 'jest-runtime',
    archive: 'jest-runtime-30.5.0.tgz',
    version: '30.5.0',
    priorGlob: '^13.0.6',
    license: 'MIT',
    sri: 'VTRz0sRIw2EISeHigx1O+CMuwoG4+RKJjF8dp8okzFaDNQEcv5Mw0h5QW8VJXgb2CRF4gZIjSEBb2jdzXPagFQ==',
  },
  {
    name: 'test-exclude',
    archive: 'test-exclude-7.0.2.tgz',
    version: '7.0.2',
    priorGlob: '^10.4.1',
    license: 'ISC',
    sri: 'u9E6A+ZDYdp7a4WnarkXPZOx8Ilz46+kby6p1yZ8zsGTz9gYa6FIS7lj2oezzNKmtdyyJNNmmXDppga5GB7kSw==',
  },
];

const hash = (data, algo, encoding) => createHash(algo).update(data).digest(encoding);
const gnu = (name, args, opts = {}) =>
  execFileSync(name, args, { env: { ...process.env, LC_ALL: 'C' }, maxBuffer: 8 * 1024 * 1024, ...opts });
const [inputArg, outputArg, ...extra] = process.argv.slice(2);
if (!inputArg || !outputArg || extra.length) throw new Error('Usage: rebuild.mjs PUBLIC_ARCHIVE_DIR EMPTY_OUTPUT_DIR');
const [input, output] = [resolve(inputArg), resolve(outputArg)];
if (input === output) throw new Error('Input and output must differ');
mkdirSync(output, { recursive: true });
if (!lstatSync(output).isDirectory() || readdirSync(output).length)
  throw new Error('Output must be an empty, real directory');

const reviewed = specs.map((spec) => {
  const source = join(input, spec.archive);
  const stat = lstatSync(source);
  if (!stat.isFile() || stat.size > 1024 * 1024) throw new Error('Invalid source archive: ' + spec.archive);
  const data = readFileSync(source);
  if (hash(data, 'sha512', 'base64') !== spec.sri) throw new Error('Public npm SRI mismatch: ' + spec.name);
  return { ...spec, data };
});
const built = [];
for (const spec of reviewed) {
  const stage = mkdtempSync(join(tmpdir(), 'lajur-public-dev-'));
  try {
    // All archives are exact public releases, not arbitrary user-provided tarballs.
    // Reject links/special members or unsafe paths before extraction anyway.
    const opts = { input: spec.data, encoding: 'utf8' };
    const names = gnu('tar', ['-tzf', '-'], opts).trim().split('\n');
    const members = gnu('tar', ['-tvzf', '-'], opts).trim().split('\n');
    if (
      names.length !== members.length ||
      new Set(names).size !== names.length ||
      names.some(
        (path) =>
          !/^package\/[A-Za-z0-9._/@ -]+\/?$/.test(path) ||
          path.split('/').some((piece) => piece === '..' || piece === '.'),
      ) ||
      members.some((line) => line[0] !== '-' && line[0] !== 'd')
    )
      throw new Error('Unapproved archive members: ' + spec.name);
    gnu('tar', ['--extract', '--gzip', '--file=-', '--no-same-owner', '--no-same-permissions', '-C', stage], {
      input: spec.data,
    });
    const pkgFile = join(stage, 'package', 'package.json');
    const manifest = JSON.parse(readFileSync(pkgFile, 'utf8'));
    if (
      manifest.name !== spec.name ||
      manifest.version !== spec.version ||
      manifest.license !== spec.license ||
      manifest.dependencies?.glob !== spec.priorGlob
    )
      throw new Error('Unexpected public package contract: ' + spec.name);
    if (!readdirSync(join(stage, 'package')).some((name) => /^LICENSE(?:\.txt)?$/.test(name)))
      throw new Error('Missing upstream license: ' + spec.name);
    manifest.dependencies.glob = '14.0.6'; // A reviewed parent-scoped adaptation, not a cross-major global override.
    writeFileSync(pkgFile, JSON.stringify(manifest, null, 2) + '\n');
    const tar = gnu('tar', [
      '--sort=name',
      '--format=ustar',
      '--mtime=@0',
      '--owner=0',
      '--group=0',
      '--numeric-owner',
      '--mode=u+rw,go+r,go-w',
      '-C',
      stage,
      '-cf',
      '-',
      'package',
    ]);
    const packed = gnu('gzip', ['-n', '-9'], { input: tar });
    built.push({ filename: spec.output ?? spec.archive, packed });
  } finally {
    rmSync(stage, { force: true, recursive: true });
  }
}
for (const { filename, packed } of built) {
  writeFileSync(join(output, filename), packed, { flag: 'wx' });
  console.log(hash(packed, 'sha256', 'hex') + '  ' + filename);
}
