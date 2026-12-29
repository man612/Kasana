import csv,html,zipfile,base64,pathlib,re
P=pathlib.Path
out=P('../Lajur-030')
data=list(csv.DictReader((out/'results.tsv').open(),delimiter='\t'))
info=[list(map(str.strip,line.split('|')))[1:-1] for line in P('KOMPONEN.md').read_text().splitlines() if re.match(r'^\| \d\d ',line)]
assert len(data)==len(info)==57
duration=(out/'summary.txt').read_text().strip()
doc="""<!doctype html><html lang="id"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Lajur Motion · Audit 57</title><style>
*{box-sizing:border-box}body{background:#101412;color:#f2f5f1;font:16px/1.55 system-ui,sans-serif;margin:0 auto;max-width:1020px;padding:32px 22px}h1{font-size:clamp(31px,5vw,54px);line-height:1.1;letter-spacing:-.04em;margin:14px 0}p{max-width:76ch;color:#bec7c0}small,code,a,b{color:#bff58c}small{letter-spacing:.12em}section{padding:24px 0;border-top:1px solid #434e48;scroll-margin-top:12px}h2{font-size:22px;margin:0}code{font-size:15px}.panels{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:12px}img{display:block;width:100%;height:auto;border-radius:12px}figure{margin:0}figcaption{font-size:14px;color:#bec7c0;margin:8px 0}nav{display:flex;gap:6px;flex-wrap:wrap;margin:22px auto}nav a{font-variant-numeric:tabular-nums;border-radius:8px;background:#242d28;padding:6px 11px;text-decoration:none}nav a:hover,nav a:focus{background:#bff58c;color:#121613}.trace{font-size:14px;color:#b9c9be;margin:12px 0}section>a{float:right;font-size:14px}section:target h2{color:#bff58c}@media(max-width:610px){.panels{display:flex;overflow:auto;scroll-snap-type:x mandatory}.panels figure{flex:0 0 82%;scroll-snap-align:start}body{padding:21px 16px}section>a{float:none}h2{margin:8px 0}}
</style><body id="awal"><small>LAJUR MOTION　/　0.3.0　·　MOTO G45 5G</small><h1>Audit interaksi Compose</h1><b>"""+html.escape(duration)+"""　·　171 gambar</b>
<p>Sentuhan otomatis di aplikasi Android, profil Default, area 300 × 260 dp. Pilih nomor untuk melihat bukti. Di layar sempit, usap deretan gambar ke samping.</p>
<p>Gambar tengah diambil saat ditekan atau sesaat setelah aksi. Gambar terakhir mendahului aksi lanjutan. Angka merekam state contoh, termasuk indeks mulai nol. Tanda – berarti langkah tidak berlaku. Kelulusan mengukur hasil aksi dan tersimpannya bukti. Rasa gerak dan FPS perlu dinilai tersendiri.</p><nav>"""
doc+=''.join(f'<a href="#n{i:02d}">{i:02d}</a>' for i in range(1,58))+'</nav>'
for d,(n,title,api,hint,note) in zip(data,info):
    assert n==d['id'] and api.strip(chr(96))==d['api'] and d['status']=='PASS' and d['proof']=='3'
    assert d['action']==d['expected'] and d['return']==d['target'] and d['extra'] in ('-','true')
    doc+=f'<section id="n{n}"><a href="#awal">↑ Indeks</a><h2>{n}　{title}</h2><code>{d["api"]}</code><p>{hint} {note}</p><div class="panels">'
    for phase,label in zip('abc',['Awal','Interaksi','Setelah aksi']):
        raw=(out/'bukti'/f'{n}-{phase}.png').read_bytes()
        assert raw.startswith(b'\x89PNG') and raw[16:24]==bytes.fromhex('0000012c00000104')
        doc+=f'<figure><figcaption>{label}</figcaption><img width="300" height="260" alt="{title} / {label}" src="data:image/png;base64,{base64.b64encode(raw).decode()}"></figure>'
    trace='　·　'.join(k+' '+html.escape(d[key] if d[key]!='-' else '–') for k,key in [('Awal','initial'),('Batal','cancel'),('Aksi','action'),('Lanjutan','return')])
    doc+='</div><div class="trace"><b>Lulus</b>　·　'+trace+('　·　Uji tambahan lulus' if d['extra']=='true' else '')+'</div></section>'
(out/'Audit-57.html').write_text(doc+'</body></html>')
with zipfile.ZipFile(out/'Bukti-Moto-G45.zip','w',zipfile.ZIP_DEFLATED) as z:
    for f in sorted((out/'bukti').glob('*.png')):z.write(f,'bukti/'+f.name)
    for name in ['results.tsv','summary.txt','Audit-57.html','KOMPONEN.md','LAJUR.md']: z.write(out/name,name)
print('OK',len(data),doc.count('<img '),len(doc))
