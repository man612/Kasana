import { constants, closeSync, fstatSync, lstatSync, openSync, readSync, realpathSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import vm from 'node:vm';
import { gzipSync } from 'node:zlib';

// Offline evidence for a finished, immutable Vite dist, served at origin root.
// Deliberately limited to the flat /assets/ layout used by B005. No network,
// manifest, browser execution, or evaluation of the emitted JavaScript.
// Usage: node --experimental-vm-modules self-hosting/tests/startup-static-closure.mjs packages/frontend/dist
// A rejected graph emits no totals and exits nonzero; this is not a CI gate.
const limits = { html: 1024 * 1024, asset: 8 * 1024 * 1024, total: 32 * 1024 * 1024, files: 256, edges: 8192 };
const jsName = /^[A-Za-z0-9_-][A-Za-z0-9_.-]*\.m?js$/;
const cssName = /^[A-Za-z0-9_-][A-Za-z0-9_.-]*\.css$/;
const decode = (bytes) => new TextDecoder('utf-8', { fatal: true }).decode(bytes);

function assetName(target, kind, fromModule = false) {
  // Do not normalize percent escapes, traversal, URL queries/fragments, bare
  // imports, or alternate origins. Unsupported input must not look complete.
  const prefix = fromModule ? /^(?:\.\/|\/assets\/)/ : /^(?:\.\/|\/)?assets\//;
  if (typeof target !== 'string' || !prefix.test(target)) throw new Error('Unsupported asset reference');
  const name = target.replace(prefix, '');
  if (!(kind === 'js' ? jsName : cssName).test(name)) throw new Error('Unsupported asset filename or type');
  return name;
}

// This is intentionally a restricted generated-HTML reader, not a general
// browser HTML parser. Unknown tags/ambiguous constructs are rejected. Raw
// text and comments are skipped so their contents cannot create fake roots.
function declaredAssets(html) {
  if (html.includes('\0')) throw new Error('Unsupported HTML null character');
  const js = new Set();
  const css = new Set();
  const unknown = { classicScripts: 0, inlineStyles: 0, otherLinkDeclarations: 0 };
  const allowed = new Set([
    'html',
    'head',
    'body',
    'meta',
    'link',
    'script',
    'style',
    'title',
    'noscript',
    'div',
    'span',
    'strong',
    'img',
    'button',
  ]);
  const voidTags = new Set(['meta', 'link', 'img']);
  const raw = new Set(['script', 'style', 'title', 'noscript']);
  const stack = [];
  let pos = 0;
  while (pos < html.length) {
    const start = html.indexOf('<', pos);
    if (start === -1) break;
    pos = start;
    if (html.startsWith('<!--', pos)) {
      const end = html.indexOf('-->', pos + 4);
      if (end < 0 || html.slice(pos + 4, end).includes('--')) throw new Error('Unsupported HTML comment');
      pos = end + 3;
      continue;
    }
    const doctype = /^<!doctype[\t\n\f\r ]+html[\t\n\f\r ]*>/i.exec(html.slice(pos));
    if (doctype) {
      pos += doctype[0].length;
      continue;
    }
    const closing = /^<\/([a-z][a-z0-9-]*)[\t\n\f\r ]*>/i.exec(html.slice(pos));
    if (closing) {
      if (stack.pop() !== closing[1].toLowerCase()) throw new Error('Unsupported HTML nesting');
      pos += closing[0].length;
      continue;
    }
    const opening = /^<([a-z][a-z0-9-]*)(?=[\t\n\f\r />])/i.exec(html.slice(pos));
    if (!opening) throw new Error('Unsupported HTML markup');
    const tag = opening[1].toLowerCase();
    if (!allowed.has(tag)) throw new Error('Unsupported HTML element (including base, template and foreign content)');
    pos += opening[0].length;
    const attrs = new Map();
    let selfClosing = false;
    while (true) {
      const end = /^[\t\n\f\r ]*(\/?)>/.exec(html.slice(pos));
      if (end) {
        pos += end[0].length;
        selfClosing = !!end[1];
        break;
      }
      const attr =
        /^[\t\n\f\r ]+([a-z_:][a-z0-9_.:-]*)(?:[\t\n\f\r ]*=[\t\n\f\r ]*(?:"([^"]*)"|'([^']*)'|([^\s"'`=<>]+)))?/i.exec(
          html.slice(pos),
        );
      if (!attr) throw new Error('Unsupported HTML attribute');
      const key = attr[1].toLowerCase();
      if (attrs.has(key)) throw new Error('Duplicate HTML attribute');
      attrs.set(key, attr[2] ?? attr[3] ?? attr[4] ?? '');
      pos += attr[0].length;
    }
    if (selfClosing && !voidTags.has(tag)) throw new Error('Unsupported self-closing HTML element');
    if (tag === 'script') {
      const type = (attrs.get('type') ?? '').replace(/^[\t\n\f\r ]+|[\t\n\f\r ]+$/g, '').toLowerCase();
      if (type === 'module') {
        if (attrs.has('nomodule')) throw new Error('Unsupported module script attributes');
        js.add(assetName(attrs.get('src'), 'js'));
      } else if (!type || type === 'text/javascript' || type === 'application/javascript') {
        unknown.classicScripts++;
      } else {
        // In particular an import map can change the static graph.
        throw new Error('Unsupported script type');
      }
    } else if (tag === 'link') {
      const relation = attrs.get('rel') ?? '';
      if (relation.includes('&')) throw new Error('Unsupported encoded link relation');
      const rel = relation.toLowerCase().split(/[\t\n\f\r ]+/);
      if (rel.includes('modulepreload')) {
        if (rel.includes('stylesheet') || (attrs.has('as') && attrs.get('as') !== 'script')) {
          throw new Error('Unsupported modulepreload declaration');
        }
        js.add(assetName(attrs.get('href'), 'js'));
      } else if (rel.includes('stylesheet')) {
        css.add(assetName(attrs.get('href'), 'css'));
      } else {
        unknown.otherLinkDeclarations++;
      }
    } else if (tag === 'style') {
      unknown.inlineStyles++;
    }
    if (raw.has(tag)) {
      const end = new RegExp(`</${tag}(?=[\\t\\n\\f\\r />])`, 'ig');
      end.lastIndex = pos;
      const match = end.exec(html);
      if (!match) throw new Error('Unclosed HTML raw-text element');
      const close = /^[\t\n\f\r ]*>/.exec(html.slice(end.lastIndex));
      if (!close) throw new Error('Unsupported raw-text closing tag');
      // Reject script tokenizer escape states rather than approximating them.
      if (tag === 'script' && html.slice(pos, match.index).includes('<!--')) throw new Error('Unsupported script text');
      pos = end.lastIndex + close[0].length;
    } else if (!voidTags.has(tag)) {
      stack.push(tag);
    }
  }
  if (stack.length) throw new Error('Unclosed HTML element');
  if (!js.size) throw new Error('No HTML-declared module assets');
  return { js, css, unknown };
}

function readBounded(file, limit) {
  // Require a regular non-symlink file; O_NONBLOCK prevents a FIFO open from
  // hanging, O_NOFOLLOW protects the final component. Caller supplies a stable
  // dist directory, not a concurrently modified or untrusted filesystem mount.
  if (constants.O_NOFOLLOW === undefined || constants.O_NONBLOCK === undefined) {
    throw new Error('Platform lacks required safe-open flags');
  }
  if (!lstatSync(file).isFile()) throw new Error('Expected regular build file');
  const fd = openSync(file, constants.O_RDONLY | constants.O_NOFOLLOW | constants.O_NONBLOCK);
  try {
    const stat = fstatSync(fd);
    if (!stat.isFile() || stat.nlink !== 1 || stat.size > limit)
      throw new Error('Unsupported build file or byte limit exceeded');
    const bytes = Buffer.alloc(stat.size + 1);
    let offset = 0;
    while (offset < bytes.length) {
      const count = readSync(fd, bytes, offset, bytes.length - offset, null);
      if (!count) break;
      offset += count;
    }
    if (offset !== stat.size) throw new Error('Build file changed while reading');
    return bytes.subarray(0, offset);
  } finally {
    closeSync(fd);
  }
}

function summarize(files) {
  const sorted = [...files].sort((a, b) => (a.asset < b.asset ? -1 : a.asset > b.asset ? 1 : 0));
  return {
    count: sorted.length,
    bytes: sorted.reduce((n, x) => n + x.bytes, 0),
    gzipBytes: sorted.reduce((n, x) => n + x.gzipBytes, 0),
    files: sorted,
  };
}

export async function auditStartupStaticClosure(directory) {
  if (!vm.SourceTextModule) throw new Error('Run Node with --experimental-vm-modules');
  const root = realpathSync(directory);
  const assetsDir = join(root, 'assets');
  if (!lstatSync(assetsDir).isDirectory() || realpathSync(assetsDir) !== assetsDir) {
    throw new Error('Expected local non-symlink assets directory');
  }
  const { js, css, unknown } = declaredAssets(decode(readBounded(join(root, 'index.html'), limits.html)));
  const modules = new Map();
  const metrics = new Map();
  let total = 0;
  let edges = 0;
  function measure(name) {
    if (metrics.size >= limits.files) throw new Error('Asset count limit exceeded');
    const bytes = readBounded(join(assetsDir, name), Math.min(limits.asset, limits.total - total));
    total += bytes.length;
    metrics.set(name, { asset: '/assets/' + name, bytes: bytes.length, gzipBytes: gzipSync(bytes).length });
    return bytes;
  }
  function loadModule(name) {
    if (modules.has(name)) return modules.get(name);
    const mod = new vm.SourceTextModule(decode(measure(name)), { identifier: name });
    if (mod.moduleRequests?.some((request) => request.phase && request.phase !== 'evaluation')) {
      throw new Error('Unsupported import phase');
    }
    modules.set(name, mod);
    return mod;
  }
  // V8 parses and links genuine ES modules. No evaluate(), dynamic importer,
  // VM code execution, or network. Linking also rejects missing exports and
  // handles cycles. Attribute/source-phase imports are outside this contract.
  for (const name of [...js].sort()) {
    const mod = loadModule(name);
    if (mod.status === 'unlinked') {
      await mod.link((specifier, _referencingModule, extra) => {
        if (++edges > limits.edges) throw new Error('Static edge limit exceeded');
        if (Object.keys(extra?.attributes ?? extra?.assert ?? {}).length) {
          throw new Error('Unsupported import attributes');
        }
        return loadModule(assetName(specifier, 'js', true));
      });
    }
  }
  for (const name of [...css].sort()) measure(name);
  return {
    measurement: 'offline-static-esm-closure-v1',
    declaredJs: summarize([...js].map((name) => metrics.get(name))),
    staticReachableJs: summarize([...modules.keys()].map((name) => metrics.get(name))),
    declaredCss: summarize([...css].map((name) => metrics.get(name))),
    unknownDependencies: { ...unknown, cssImportsAndUrls: 'not inspected', otherHtmlAssets: 'not inspected' },
    dynamicRuntimeTransfers: 'not measured or executed; dynamic imports excluded from static traversal',
    sizeBasis: 'raw file bytes and sum of independent gzipSync estimates; not browser transfer or startup time',
  };
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  if (process.argv.length !== 3)
    throw new Error('Usage: node --experimental-vm-modules self-hosting/tests/startup-static-closure.mjs <dist-dir>');
  try {
    console.log(JSON.stringify(await auditStartupStaticClosure(process.argv[2]), null, 2));
  } catch (error) {
    console.error('Static closure unavailable: ' + error.message);
    process.exitCode = 1;
  }
}
