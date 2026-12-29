import re,csv,json,subprocess,hashlib
from pathlib import Path
root=Path('../Lajur-Pen')
def rows(path):
 return list(csv.reader(open('ui/'+path+'.csv',encoding='utf-8-sig')))[1:]
fams=rows('keluarga')
routes={r[0]:r[3] for r in fams}
assert all(r[4]=='OK' for r in fams)
assert len(routes)==61 and sum(v.startswith('UiPart.') for v in routes.values())==46
usage={r[0]:r[4:] for r in rows('aktual/keluarga')}
links=[x for x in rows('aktual/lokasi') if x[3]=='LajurSlot']
assert len(links)==129 and len({x[0] for x in links})==66
images=rows('gambar')
assert len(images)==491 and all(re.fullmatch('[0-9a-f]{64}',x[1]) and x[1]==x[2] and x[3]=='Ya' for x in images)
assert len(set(x[0] for x in images))==491
doc=json.loads((root/'Lajur.pen').read_text())
patch=Path('ui/Lajur-UI.patch').read_text()
src=patch.split('+++ b/apps/android/shared/src/commonMain/kotlin/id/lajur/mobile/LajurUi.kt\n')[1].split('diff --git ')[0].splitlines()[1:]
source='\n'.join(t[1:] for t in src)+'\n'
assert len(src)==148
assert hashlib.sha1(b'blob '+str(len(source.encode())).encode()+b'\x00'+source.encode()).hexdigest().startswith('a1e4f4f32')
assert all('UiPart.' not in role or role[7:] in source.split('enum class UiPart {')[1].split('}')[0] for role in routes.values())
v=doc['variables']
ren={'micro':'caption','rCard':'cardRadius','rGroup':'groupRadius','rField':'fieldRadius','rButton':'buttonRadius','face':'iconFace','row':'rowHeight','touch':'touchTarget'}
for a,b in ren.items():
 v[b]=v.pop(a)
for k,a,b in re.findall(r'val (\w+) = (?:space\((\d+)\)|(\d+).dp)',source.split('object UiSpacing {')[1].split('}')[0]):
 n=int(a or b)
 if k in v:assert n==v[k]['value']
 v[k]={'type':'number','value':n}
for k,n in [('fieldHeight',52),('prominentHeight',56)]:v[k]={'type':'number','value':n}
def walk(obj):
 if type(obj)==dict:
  if obj.get('reusable'):
   s=obj.get('context','')
   if obj['name'].startswith('Pemilih'):s='ds.picker · ds.text-entry'
   obj['context']=s+' | '+', '.join(routes[i] for i in re.findall(r'ds\.[a-z-]+',s))
  for key,val in obj.items():obj[key]=walk(val)
 elif type(obj)==list:return [walk(x) for x in obj]
 elif type(obj)==str and obj.startswith('$'):return '$'+ren.get(obj[1:],obj[1:])
 return obj
walk(doc)
seen=[]
for g in doc['children'][4]['children']:
 for t in g['children']:
  s=t.get('content','')
  if s in routes:
   seen.append(s);t['content']=s+'   /   '+routes[s];t['fontSize']=12;t['width']=335;t['fill']='$muted'
  if s.startswith('Kasana  ·'):t['content']='lab/aturan-komponen   /   031368d9c'
assert set(seen)==set(routes)
g={'type':'frame','name':'Kontrak Kasana','id':'mapBody','x':0,'y':0,'width':1320,'height':1340,'fill':'$canvas','cornerRadius':32,'layout':'none','children':[]}
doc['children'].append({'type':'page','id':'P5','name':'06   Sambungan Kasana','children':[g]})
def put(typ,x,y,w,h,fill,**args):
 g['children'].append(dict(type=typ,name=args.get('content','Panel'),id='b'+str(len(g['children'])),x=x,y=y,width=w,height=h,fill='$'+fill,**args))
def txt(x,y,w,h,t,s=19,weight=500,c='text'):
 put('text',x,y,w,h,c,fontFamily='$family',content=t,fontSize=s,fontWeight=str(weight),lineHeight=1.25,textGrowth='fixed-width-height',textAlign='left',textAlignVertical='middle',letterSpacing=0)
txt(44,30,400,40,'Lajur.    /    Sistem desain',24,600)
txt(842,30,440,40,'lab/aturan-komponen    ·    031368d9c',21,500,'muted')
txt(44,100,1220,65,'Satu jalur untuk 61 keluarga komponen',46,700)
txt(44,180,1240,40,'Kontrak Kotlin dari patch    /    LocalLajurUi → LajurUi → komponen Kasana',23,400,'muted')
for j,(n,label,d) in enumerate([('46','keluarga dengan UiPart','Isi aktif tetap satu.'),('15','jalur khusus','Termasuk aksi, tema dan gerak.'),('129','pemanggilan LajurSlot','Tersebar di 66 berkas.')]):
 x=44+j*414;put('rectangle',x,256,400,158,'card',cornerRadius=24)
 txt(x+22,267,350,58,n,40,600,['symbolPurple','symbolGold','Green'][j])
 txt(x+22,330,362,33,label,21,600);txt(x+22,368,362,29,d,17,400,'muted')
for j,(name,det) in enumerate([('UiSpacing','Tepi 16, kartu 24, baris 64 dan sentuh 48 dp. Jarak konten terpisah dari area sentuh.'),('UiMetrics','Bidang 52 dan aksi menonjol 56 dp. Uji override terisolasi pada dua editor.'),('UiMotion','MotionClock menerapkan skala sekali. Digit input 270 ms, pembaruan 415 ms.'),('LajurUi.Action','Tombol biasa dan Garasi. Pertahankan modifier, status aktif dan satu klik.'),('Card · Segments · Form','Pertahankan konten, tag, pilihan, fokus, gulir dan keyboard di pemiliknya.'),('Content · typography','Atur tampilan per peran. Slot umum tidak memuat data finansial baru.')]):
 y=453+j*82;put('rectangle',44,y,1232,1,'field');txt(44,y+10,345,62,name,22,600);txt(380,y+10,900,62,det,19,400,'muted')
txt(44,976,1232,54,'Yang harus dijaga saat berganti gaya',32,600)
for j,(left,right) in enumerate([('Jurnal → bukti','UiPart.Transaction melayani dua keluarga. Jaga ID, filter dan posisi kembali.'),('Akun → dompet','UiPart.Wallet menjaga isi. WalletDeck tetap memiliki gestur dan privasi.'),('Tambah transaksi','UiPart.Editor mempertahankan draf. Form mengatur header, isi dan aksi.')]):
 txt(44,1047+j*62,324,52,left,20,600,'symbolPurple');txt(380,1047+j*62,900,52,right,19)
txt(44,1261,1220,42,'Audit statis dari paket pengguna. Hubungan Pen ke Kotlin masih berupa spesifikasi.',18,400,'muted')
(root/'Lajur.pen').write_text(json.dumps(doc,indent=2,ensure_ascii=False))
Path('check.ts').write_text("import type {Document} from './schema';\nconst layout:Document="+json.dumps(doc,ensure_ascii=False)+';')
with open(root/'Komponen.csv',encoding='utf-8-sig') as f:reg=list(csv.reader(f))
assert sorted([r[0],r[2],r[1]] for r in reg[1:])==sorted(r[:3] for r in fams)
with open(root/'Komponen.csv','w',encoding='utf-8-sig',newline='') as f:
 w=csv.writer(f);w.writerow(reg[0][:3]+['Jalur patch','Rujukan sintaksis','Jumlah berkas','Jangkauan langsung','Pemanggil']+reg[0][3:])
 for r in reg[1:]:w.writerow(r[:3]+[routes[r[0]]]+usage[r[0]]+r[3:])
print(len(v),len(seen),len(g['children']),len(source))
