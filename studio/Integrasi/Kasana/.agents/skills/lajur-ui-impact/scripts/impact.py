"""Small, local impact reports for Android Lab and shared Kotlin."""
import argparse, csv, re, json
from collections import defaultdict, Counter
from pathlib import Path
from scan import load, short, DOC, ROOT

TERMS=json.loads((Path(__file__).resolve().parents[1]/'references/istilah.json').read_text(encoding='utf8'))
WRAP={'IntentAction':['Action','CountAction'],'TextEntry':['Field'],
      'ScrollableFormWithPinnedAction':['FormWithPinnedAction'],'motionSelect':['ChoiceSegments']}
EXTRA=set('LajurSlot UiSpacing CatalogRow CatalogGroup SheetRule ActionFace BareAction LedgerTextInput LajurIconAction motionToggle motionOption cardPress motionDeltaMillis changePhase garageCue garageColor'.split())
RAW={
    'Isian dasar':'BasicTextField TextField OutlinedTextField',
    'Teks dasar':'BasicText Text',
    'Kontrol dasar':'Button IconButton RadioButton Switch Checkbox',
    'Sentuhan':'clickable combinedClickable selectable toggleable',
    'Gestur':'pointerInput draggable detectTapGestures detectDragGestures',
    'Animasi':'animate animateColorAsState animateFloatAsState animateDpAsState animateContentSize AnimatedVisibility AnimatedContent updateTransition tween spring rememberInfiniteTransition',
    'Bentuk':'SoftCorner RoundedCornerShape CircleShape CutCornerShape',
    'Warna':'Color pigment',
    'Ukuran':'literal.dp literal.sp',
    'Gulir':'verticalScroll horizontalScroll LazyColumn LazyRow',
}
SIGNAL={s:group for group,names in RAW.items() for s in names.split()}
def norm(sym):
    return sym.split('.')[0] if sym.startswith(('LajurSpacing.','Motion.','UiSpacing.')) else sym
def unique(rows):return sorted({r[0] for r in rows})
def freq(xs):
    return ', '.join(k+(f' ×{v}' if v>1 else '') for k,v in Counter(xs).most_common())
def status(files,owner):
    outside=[f for f in files if f!=owner]
    if not files:return 'Tanpa rujukan'
    if not outside:return 'Di berkas sendiri'
    if len(outside)==1:return 'Satu berkas luar'
    return 'Beberapa berkas luar'
class Index:
    def __init__(self,mode,refresh=False):
        self.mode=mode
        self.rev,self.key,data,rows=load(mode,refresh)
        self.files=sorted(short(k) for k in data if k.endswith('.kt'))
        self.registry={}
        for id_,path,sym in re.findall(r'^\| `(ds\.[\w-]+)` \| `([\w/]+\.kt)` \| `(\w+)`',data[DOC].decode(),re.M):
            self.registry[id_]=('commonMain/'+path if path=='SharedEditor.kt' else path,sym)
        if not self.registry:raise SystemExit('Format registri tidak dikenali.')
        self.family={n:i for i,(_,s) in self.registry.items() for n in [s]+WRAP.get(s,[])}
        self.functions=defaultdict(list)
        self.byfile=defaultdict(list)
        self.byname=defaultdict(list)
        self.events=[]
        self.defs=[]
        for f,n,kind,s,fn in sorted(rows):
            if kind=='compose':
                self.functions[s].append(f)
                self.defs.append((f,n,s,fn))
                continue
            row=(f,n,fn,s)
            self.events.append(row)
            self.byfile[f].append(row)
            self.byname[s].append(row)
            if norm(s)!=s:self.byname[norm(s)].append(row)
        self.labels={s.casefold():s for s in set(self.byname)|set(self.functions)|set(self.registry)}
    def title(self):
        return f'{self.mode} · {self.rev[:9]} · indeks {self.key[:9]} · {len(self.files)} berkas · {len(self.defs)} fungsi Compose'
    def lookup(self,key):
        if key.lower().endswith('.kt'):
            paths=[f for f in self.files if f.lower()==key.lower() or f.lower().endswith('/'+key.lower())]
            if len(paths)!=1:raise SystemExit('Berkas tidak ditemukan atau ambigu. Pakai jalur relatif.')
            return paths[0],self.byfile[paths[0]]
        if key.lower().startswith('motion.') and 'cue.'+key[7:].lower() in self.labels:
            key='Cue.'+key[7:]
        s=self.labels.get(key.casefold())
        if not s:raise SystemExit('Nama tidak terindeks. Coba --find atau nama fungsi Kotlin.')
        if s in self.registry:
            path,sym=self.registry[s]
            names=[sym]+WRAP.get(sym,[])
            return s+' · '+path+' · '+', '.join(names),sorted(r for name in names for r in self.byname[name])
        return s,self.byname[s]
    def group(self,s):
        x=norm(s)
        if x in self.family:return 'Registri'
        if x.startswith('UiPart.') or x in EXTRA or x=='Motion':return 'Pendukung'
        if (x.startswith('Garage') and x in self.functions) or x.startswith('Cue.'):return 'Garasi / gerak'
        if x in SIGNAL:return SIGNAL[x]
        return ''
    def describe(self,key,limit,find):
        print(self.title())
        if find:
            matches=sorted(k for k in set(self.registry)|set(self.functions)|EXTRA|set(SIGNAL)|{s for s in self.byname if s.startswith(('Cue.','UiPart.'))} if key.lower() in (k+' '+TERMS.get(k,'')+' '+self.registry.get(k,('',''))[1]).lower())
            print(len(matches),'cocok ·',', '.join(k+(' ('+TERMS[k]+')' if k in TERMS else '') for k in matches[:limit]))
            return
        if not key:return
        if '#' in key:
            fname,_,fn=key.partition('#')
            name,items=self.lookup(fname)
            if not name.endswith('.kt'):raise SystemExit('Gunakan Berkas.kt#Fungsi.')
            rows=[r for r in items if r[2]==fn or r[2].startswith(fn+'.')]
            if not rows:raise SystemExit('Fungsi tidak ditemukan atau tidak memiliki panggilan.')
            print(fn,'· termasuk fungsi di dalamnya')
        else:name,rows=self.lookup(key)
        if name.endswith('.kt'):
            print(name)
            for label in ('Registri','Pendukung','Garasi / gerak','Langsung'):
                vals=[s for f,n,fn,s in rows if (self.group(s)==label if label!='Langsung' else s in SIGNAL)]
                if vals:print(label,'·',', '.join(freq(vals).split(', ',limit)[:limit]))
        else:
            print(name,'·',len(rows),'rujukan di',len(unique(rows)),'berkas')
            for f,n,fn,s in rows[:limit]:print(f+'#'+str(n),fn,'→',s)
    def export(self,folder):
        folder=Path(folder).resolve()
        if folder.is_relative_to(ROOT):raise SystemExit('Ekspor ke folder baru di luar repo.')
        folder.mkdir(exist_ok=False,parents=True)
        def write(name,headers,values):
            with (folder/(name+'.csv')).open('w',encoding='utf-8-sig',newline='') as fh:
                w=csv.writer(fh)
                w.writerow(headers.split('|'))
                w.writerows(values)
        (folder/'versi.txt').write_text(self.title()+'\n'+self.rev+'\n'+self.key+'\n',encoding='utf8')
        families=[]
        for k,(owner,sym) in self.registry.items():
            _,rs=self.lookup(k)
            files=unique(rs)
            families.append([k,sym,owner,', '.join(WRAP.get(sym,[])),len(rs),len(files),status(files,owner),', '.join(files)])
        write('keluarga','ID|Simbol|Pemilik|Nama tambahan|Rujukan|Berkas|Jangkauan langsung|Berkas pemanggil',families)
        files=[]
        for f in self.files:
            events=self.byfile[f]
            sets=['Registri','Pendukung','Garasi / gerak']
            parts=[freq(norm(s) for *_,s in events if self.group(s)==g) for g in sets]
            files.append([f,*parts,freq(SIGNAL[s] for *_,s in events if s in SIGNAL),*[sum(SIGNAL.get(s)==g for *_,s in events) for g in RAW]])
        write('berkas','Berkas|Registri|Pendukung|Garasi dan gerak|Periksa langsung|'+'|'.join(RAW),files)
        funcs=[]
        for f,n,s,fn in self.defs:
            owners=self.functions[s]
            fs=unique(self.byname[s])
            scope='Nama ganda' if len(owners)>1 else status(fs,f)
            name=fn+'.'+s if fn!='-' else s
            items=[v for _,_,o,v in self.byfile[f] if o==name or o.startswith(name+'.')]
            funcs.append([f,n,name,self.family.get(s,''),scope,', '.join(fs),freq(norm(v) for v in items if self.group(v) in ('Registri','Pendukung','Garasi / gerak')),freq(v for v in items if v in SIGNAL)])
        write('fungsi','Berkas|Baris|Fungsi|Keluarga|Jangkauan langsung|Pemanggil menurut nama|Memakai|Periksa langsung',funcs)
        write('lokasi','Berkas|Baris|Fungsi|Simbol|Jenis|Keluarga',([f,n,fn,s,self.group(s),self.family.get(norm(s),'')] for f,n,fn,s in self.events if self.group(s)))
def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('query',nargs='?',default='')
    p.add_argument('--source',choices=('work','head','both'),default='work')
    p.add_argument('--limit',type=int,default=5,choices=range(1,31),metavar='1..30')
    p.add_argument('--find',action='store_true')
    p.add_argument('--refresh',action='store_true')
    p.add_argument('--export',type=Path)
    args=p.parse_args()
    for m in (['head','work'] if args.source=='both' else [args.source]):
        idx=Index(m,args.refresh)
        idx.describe(args.query,args.limit,args.find)
        if args.export:idx.export(args.export/m if args.source=='both' else args.export)
if __name__=='__main__':main()
