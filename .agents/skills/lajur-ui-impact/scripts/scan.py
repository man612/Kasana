"""Offline Kotlin PSI scan. No project source, Git index or build writes."""
from pathlib import Path
import os, hashlib, json, gzip, subprocess, tempfile, re, tarfile, io


ROOT=Path(__file__).resolve().parents[4]
LAB='apps/android/app/src/lab/kotlin/id/lajur/lab/'
SHARED='apps/android/shared/src/commonMain/kotlin/id/lajur/mobile/'
DOC='docs/design-system/components.md'
PARSER='scripts/design-system/LedgerCalls.java'
VERSIONS='apps/android/gradle/libs.versions.toml'
def git(*args):
    return subprocess.check_output(['git','-C',str(ROOT),*args])
def source(mode):
    names=[LAB,SHARED,DOC,PARSER,VERSIONS]
    rev=git('rev-parse','HEAD').decode().strip()
    if mode=='head':
        with tarfile.open(fileobj=io.BytesIO(git('archive',rev,*names))) as tar:
            data={t.name:tar.extractfile(t).read() for t in tar if t.isfile() and
                  (t.name in names or t.name.endswith('.kt'))}
    else:
        data={k:(ROOT/k).read_bytes() for k in names[2:]}
        for d in names[:2]:
            for f in (ROOT/d).rglob('*.kt'):
                data[f.relative_to(ROOT).as_posix()]=f.read_bytes()
    if not any(k.startswith(LAB) for k in data):raise SystemExit('Sumber Android Lab tidak ditemukan.')
    return rev,data
def compiler(toml):
    v=re.search(r'^kotlin = "([^"]+)"',toml,re.M)[1]
    homes=[Path(os.environ.get('GRADLE_USER_HOME',Path.home()/'.gradle')),ROOT.parent/'.lajur-android/gradle']
    for home in homes:
        lib=home/'caches/modules-2/files-2.1'
        jars=[]
        for name,version in [('kotlin-compiler-embeddable',v),('kotlin-stdlib',v),('kotlinx-coroutines-core-jvm','1.8.0')]:
            group='org.jetbrains.kotlinx' if name.startswith('kotlinx') else 'org.jetbrains.kotlin'
            found=next((lib/group/name/version).glob('*/'+name+'-'+version+'.jar'),None)
            if not found:break
            jars.append(str(found))
        if len(jars)==3:return os.pathsep.join(jars)
    raise SystemExit('Cache Kotlin belum tersedia. Periksa GRADLE_USER_HOME untuk build Android yang sesuai.')
def short(path):
    return 'commonMain/'+path[len(SHARED):] if path.startswith(SHARED) else path.removeprefix(LAB)
def parse(data):
    # Extend a temporary copy only. Kotlin PSI excludes comments and plain string contents.
    src=data[PARSER].decode()
    marker='if (!Set.of("Panel",'
    if src.count(marker)!=1:raise SystemExit('LedgerCalls berubah. Periksa format parser sebelum memakai indeks.')
    src=src.replace("for (String path : paths)", 'for (String path : Files.readAllLines(Path.of("sources.txt")))')
    src=src.replace(marker,'''if (type.equals("LajurSpacing") && ref.getSelectorExpression() instanceof KtCallExpression gap &&
                            gap.getCalleeExpression()!=null && gap.getCalleeExpression().getText().equals("space"))
                            emit(path,doc.getLineNumber(ref.getTextOffset())+1,"LajurSpacing","space",owner(ref),"");
                    if (ref.getSelectorExpression() instanceof KtNameReferenceExpression prop) {
                        String id=prop.getReferencedName();
                        if (ref.getReceiverExpression() instanceof KtConstantExpression &&
                                Set.of("dp","sp").contains(id))
                            emit(path,doc.getLineNumber(ref.getTextOffset())+1,"unit",id,owner(ref),"");
                        if (ref.getReceiverExpression().getText().endsWith(".Cue")) type="Cue";
                        if (type.equals("Cue") || type.equals("Color") || type.equals("UiPart") || type.equals("UiSpacing"))
                            emit(path,doc.getLineNumber(ref.getTextOffset())+1,type,id,owner(ref),"");
                    }
                    '''+marker)
    rows=[]
    with tempfile.TemporaryDirectory(prefix='lajur-impact-') as work:
        tmp=Path(work)
        (tmp/'LedgerCalls.java').write_text(src,encoding='utf8')
        paths=sorted(k for k in data if k.endswith('.kt'))
        for path in paths:
            (tmp/path).parent.mkdir(parents=True,exist_ok=True)
            (tmp/path).write_bytes(data[path])
        if any(not re.fullmatch(r'[\w./-]+',s) for s in paths):raise SystemExit('Periksa nama sumber Kotlin.')
        (tmp/'sources.txt').write_text('\n'.join(paths),encoding='utf8')
        cmd=['java','-Xmx1g','-Dfile.encoding=UTF-8','-cp',compiler(data[VERSIONS].decode()),'LedgerCalls.java']
        raw=subprocess.check_output(cmd,cwd=work,encoding='utf8')
        for line in raw.splitlines():
            f,n,kind,sym,fn,_=line.split('\t',5)
            if kind not in ('call','compose','unit','LajurSpacing','Motion','Cue','Color','UiPart','UiSpacing'):continue
            if kind in ('LajurSpacing','Motion','Cue','Color','UiPart','UiSpacing'):sym=kind+'.'+sym
            if kind=='unit':sym='literal.'+sym
            rows.append((short(f),int(n),kind,sym,fn))
    if not rows:raise SystemExit('Indeks kosong.')
    return rows
def load(mode,refresh=False):
    rev,data=source(mode)
    sig=hashlib.sha256(Path(__file__).read_bytes())
    for k in sorted(data):sig.update(k.encode()+b'\0'+hashlib.sha256(data[k]).digest())
    key=sig.hexdigest()
    cache=Path(os.environ.get('XDG_CACHE_HOME',Path.home()/'.cache'))/'lajur-ui-impact'/hashlib.sha256(str(ROOT).encode()).hexdigest()[:16]
    cache.mkdir(parents=True,exist_ok=True,mode=0o700)
    file=cache/(mode+'.json.gz')
    try:
        with gzip.open(file,'rt',encoding='utf8') as fh:prev=json.load(fh)
    except (ValueError,OSError,EOFError):prev={}
    if not refresh and prev.get('key')==key:rows=prev['rows']
    else:
        rows=parse(data)
        with tempfile.NamedTemporaryFile(dir=cache,delete=False) as fh:
            fh.write(gzip.compress(json.dumps(dict(key=key,rows=rows),separators=(',',':')).encode(),compresslevel=3))
        os.replace(fh.name,file)
    return rev,key,data,rows
