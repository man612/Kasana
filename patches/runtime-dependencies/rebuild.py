"""Local source-only candidate from public npm distributions. No package scripts or network."""
import argparse, base64, gzip, hashlib, io, json, pathlib, re, tarfile
from pathlib import PurePosixPath as Posix

if not __debug__:
    raise SystemExit("Run without optimization: upstream archive checks are mandatory.")

INPUTS = {
  'sequelize-typescript': ('2.1.6','32e4824966b6230877bcd1f6c69f896a1e2bd9d7','Vc2N++3en346RsbGjL3h7tgAl2Y7V+2liYTAOZ8XL0KTw3ahFHsyAUzOwct51n+g70I1TOUDgs06Oh6+XGcFkQ=='),
  'exceljs': ('4.4.0','ac96f9a61e9799c7776bd940f05c4a51d7200209','XctvKaEMaj1Ii9oDOqbW/6e1gXknSY4g/aLCDicOXqBE4M0nRWkUu0PTp++UPNzoFY12BNHMfs/VadKIS6llvg=='),
}
def once(data, a, b):
    assert data.count(a)==1, 'Expected one exact upstream seam'
    return data.replace(a,b,1)

def read_members(src, name):
    raw=(src/(name+'.tgz')).read_bytes()
    v,h,sri=INPUTS[name]
    assert base64.b64encode(hashlib.sha512(raw).digest()).decode()==sri, 'upstream SRI mismatch'
    material={}
    with tarfile.open(fileobj=io.BytesIO(raw),mode='r:gz') as tf:
        n=0
        for m in tf:
            p=Posix(m.name); n+=1
            assert n<=2000 and p.parts[0]=='package' and '..' not in p.parts
            if m.isdir(): continue
            assert m.isfile() and m.size<=8_000_000 and len(p.parts)>1
            path=str(Posix(*p.parts[1:]))
            assert path not in material
            material[path]=tf.extractfile(m).read()
    info=json.loads(material['package.json'])
    assert (info['name'], info['version'], info['license'])==(name,v,'MIT')
    return material,info,h

def selected(name, path):
    if path in ('LICENSE','package.json','README.md'): return True
    if name == 'sequelize-typescript':
        return path.startswith('dist/') and not path.endswith('.map') and not path.startswith('dist/browser/')
    return path.startswith('lib/') or path in ('excel.js','index.d.ts')

def build(name, src, out, native_reader):
    original,m,githead=read_members(src,name)
    files={p:v for p,v in original.items() if selected(name,p)}
    # This is a build of the fixed release, not an upstream prerelease.
    if name == 'sequelize-typescript':
        m['version']=INPUTS[name][0]+'+lajur.public.1'
    else:
        m['version']=INPUTS[name][0]+'-lajur.public.'+('6' if native_reader else '2')
    m['engines']={'node':'>=24'}
    m.pop('browser',None); m.pop('scripts',None); m.pop('devDependencies',None); m.pop('husky',None); m.pop('gitHead',None)
    if name=='sequelize-typescript':
        service='dist/sequelize/sequelize/sequelize-service.js'
        before=files[service]
        a=once(before.decode(), 'const glob = require("glob");','const { hasMagic, globSync } = require("glob");\n// Preserve v7 brace detection and native Windows path separators.\nconst modelGlobOptions = { magicalBraces: true, windowsPathsNoEscape: process.platform === "win32" };')
        a=once(a, '!glob.hasMagic(dir)', '!hasMagic(dir, modelGlobOptions)')
        a=once(a, 'const _models = glob\n                .sync(dir)', 'const _models = globSync(dir, modelGlobOptions)\n                .sort((left, right) => left.localeCompare(right, "en"))')
        a=re.sub(r'\n//# sourceMappingURL=sequelize-service\.js\.map\s*$', '\n', a)
        files[service]=a.encode()
        m['dependencies']['glob']='14.0.6'
        changes='Modern glob API at getModels string lookup only; preserve array behavior, ordering, and module export matching.\n'
    else:
        writer='lib/stream/xlsx/workbook-writer.js'
        a=once(files[writer].decode(), "const Archiver = require('archiver');", "const {ZipArchive} = require('archiver');")
        a=once(a,"this.zip = Archiver('zip', this.zipOptions);", "this.zip = new ZipArchive(this.zipOptions);")
        a=once(a, "const fs = require('fs');", "const fs = require('fs');\nconst {PassThrough} = require('node:stream');\nconst {once} = require('node:events');")
        a=once(a, "this.zip = new ZipArchive(this.zipOptions);", """this.zip = new ZipArchive(this.zipOptions);
    const append = this.zip.append.bind(this.zip);
    // XLSX package metadata and ZIP-entry timestamps are independent.
    this.zip.append = (source, entry) => append(source, {date: new Date(Date.UTC(1980, 0, 1)), ...entry});""")
        a=once(a, "this.zip.append(stream, {name: path});", """// Archiver 8 accepts native Node streams, not ExcelJS's legacy StreamBuf.
    const archiveInput = new PassThrough();
    stream.once('error', error => archiveInput.destroy(error));
    stream.pipe(archiveInput);
    this.zip.append(archiveInput, {name: path});""")
        a=once(a, "    this.zip.pipe(this.stream);", """    this._worksheetBridges = new WeakMap();
    this._activeWorksheetBridges = new Set();
    this._outputFailure = new AbortController();
    this.stream.once('error', error => this._outputFailure.abort(error));
    this.stream.once('close', () => {
      if (!this.stream.writableFinished) this._outputFailure.abort(this.stream.errored || new Error('XLSX output closed early'));
    });
    this.zip.pipe(this.stream);""")
        a=once(a, "    stream.pipe(archiveInput);", "    this._worksheetBridges.set(stream, archiveInput);\n    this._activeWorksheetBridges.add(archiveInput);\n    archiveInput.once('close', () => this._activeWorksheetBridges.delete(archiveInput));\n    stream.pipe(archiveInput);")
        a=once(a, "  _commitWorksheets() {", """  async waitForWorksheetDrain(worksheet, signal) {
    const bridge = this._worksheetBridges.get(worksheet.stream);
    if (!bridge) throw new TypeError('Worksheet is not owned by this workbook');
    const outputFailure = this._outputFailure.signal;
    const activeSignal = signal ? AbortSignal.any([signal, outputFailure]) : outputFailure;
    activeSignal.throwIfAborted();
    if (bridge.errored) throw bridge.errored;
    if (bridge.writableNeedDrain) await once(bridge, 'drain', {signal: activeSignal});
  }

  abortWriting(reason = new Error('XLSX writing aborted')) {
    this._outputFailure.abort(reason);
    this.zip.abort();
    for (const bridge of this._activeWorksheetBridges) bridge.destroy();
    this.stream.destroy();
  }

  _commitWorksheets() {""")
        types='index.d.ts'
        files[types]=once(files[types].decode(), '\t\tclass WorkbookWriter extends Workbook {', '\t\tclass WorkbookWriter extends Workbook {\n\t\t\twaitForWorksheetDrain(worksheet: Worksheet, signal?: AbortSignal): Promise<void>;\n\t\t\tabortWriting(reason?: unknown): void;').encode()
        files[writer]=a.encode()
        m['dependencies'].update(archiver='8.0.0',unzipper='0.12.5',uuid='11.1.1')
        if native_reader:
            reader='lib/stream/xlsx/workbook-reader.js'
            a=once(files[reader].decode(), 'for await (const entry of iterateStream(zip))', 'for await (const entry of zip)')
            files[reader]=a.encode()
        changes='Modern Archiver ZIP class, native awaitable worksheet stream bridge and explicit writer-owned abort cleanup, deterministic default ZIP metadata, and pinned Unzipper/UUID. '+('Consume the parser through native async iteration.\n' if native_reader else 'Upstream parser iteration unchanged.\n')
    files['package.json']=(json.dumps(m,indent=2,ensure_ascii=False)+'\n').encode()
    files['LAJUR-MODIFICATIONS.txt']=(f'Node backend-only compatibility build; not an official upstream release.\n'
        f'Upstream: {name}@{INPUTS[name][0]}, npm gitHead {githead}. Original MIT notice preserved.\n'
        f'Upstream npm tarball SHA-512 SRI: sha512-{INPUTS[name][2]}\n{changes}'
        'Excluded browser/dist copies where not used by the Node entry point, source maps and maintainer/build inputs.\n').encode()
    dst=out/f'{name}-{m["version"]}.tgz'
    with dst.open('xb') as f, gzip.GzipFile(filename='',fileobj=f,mode='wb',mtime=0) as gz, tarfile.open(fileobj=gz, mode='w|', format=tarfile.USTAR_FORMAT) as tar:
        for p,b in sorted(files.items()):
            i=tarfile.TarInfo('package/'+p); i.mtime=0; i.size=len(b); i.mode=0o644
            tar.addfile(i, io.BytesIO(b))
    print(dst.name,len(files),hashlib.sha256(dst.read_bytes()).hexdigest(),'sha512-'+base64.b64encode(hashlib.sha512(dst.read_bytes()).digest()).decode(),hashlib.sha256(files['LICENSE']).hexdigest())
if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument('input',type=pathlib.Path)
    p.add_argument('output',type=pathlib.Path)
    p.add_argument('--native-reader',action='store_true')
    a=p.parse_args()
    for n in INPUTS: build(n,a.input,a.output,a.native_reader)
