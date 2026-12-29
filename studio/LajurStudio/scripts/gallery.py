"""Create a portable comparison page from the actual desktopTest renders."""
import base64
import json
from pathlib import Path

root=Path(__file__).resolve().parents[1]
images=root/'design/build'
groups={
    "Studio":[("PenHome","Dasbor"),("PenWallet","Akun"),("PenJournal","Jurnal"),("PenAnalysis","Analisis")],
    "Telusuri":[("PenAnalysis","Pengeluaran"),("PenFood","Makan · 4 transaksi"),("PenDetail","Detail transaksi")],
    "Pengaturan":[("PenForm","Tambah transaksi"),("PenLook","Tampilan"),("PenLight","Terang")],
    "Layar kecil":[("PenNarrow","Dasbor"),("PenSmallList","Jurnal"),("PenSmallEntry","Tambah transaksi")],
    "Cahaya":[("Ink","Tinta"),("Glass","Kaca"),("Beam","Sorot")],
    "Kristal":[("Beam","Akun"),("GemGoal","Target"),("BeamChart","Grafik")],
    "Dompet":[("Ink","Kipas  ·  Tinta"),("Stack","Susun  ·  Tinta"),("Mandiri","Koleksi kartu")],
    "Kartu":[("Blue","BCA Blue  ·  Mandiri Platinum"),("BCA","Koleksi BCA"),("Swipe","Saldo BCA")],
    "Warna":[("Ink","Tinta"),("Mix","Neon"),("Soft","Lembut")],
    "Ilustrasi":[("Mix","Kombinasi"),("Paint","Lukis"),("Toy","2,5D"),("Sketch","Doodle"),("Flat","Datar"),("Graphic","Grafik"),("Off","Polos")],
    "Grafik":[("InkGraph","Target tabungan"),("InkSummary","Juli"),("Historic","April")],
    "Interaksi":[("Motion","Saat digeser"),("Goal","Dana liburan"),("GoalDoodle","Doodle"),("Options","Pengaturan")]
}
data={name:"data:image/png;base64,"+base64.b64encode((images/(name+'.png')).read_bytes()).decode() for group in groups.values() for name,_ in group}
font=base64.b64encode((root/'app/src/main/res/font/jakarta600.ttf').read_bytes()).decode()
page="""<!doctype html>
<html lang="id"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Lajur Studio · Galeri</title>
<style>
@font-face{font-family:Jakarta;src:url(data:font/ttf;base64,FONTDATA)}
*{box-sizing:border-box}
body{background:#0d0d10;color:#fff;margin:auto;font:14px Jakarta,sans-serif;padding:0 24px 20px;max-width:1330px}
header,nav,section,footer{display:flex;align-items:center;gap:8px}
header{justify-content:space-between;flex-wrap:wrap;margin:25px auto}
h1{font-size:24px;letter-spacing:-1.3px;display:flex;align-items:center;margin:0;gap:10px}
strong{color:#ffffff}
svg{width:29px}
nav{flex-wrap:wrap}
button{border:none;color:inherit;font:inherit;background:#222225;border-radius:99px;min-height:44px;padding:0 18px;cursor:pointer}
button[aria-pressed=true]{color:#080808;background:#ffffff}
button:hover{outline:1px solid #bbb}
section{justify-content:center;align-items:flex-start;gap:clamp(18px,3vw,44px);flex-wrap:wrap}
figure{margin:0;flex:none;width:min(29vw,calc((100svh - 203px)*.462),390px);min-width:min(245px,100%);text-align:center}
figure img{width:100%;display:block;border:1px solid #313135;border-radius:8%/4%;background:black;cursor:zoom-in}
figcaption{margin:14px auto;font-size:15px}
footer{color:#aba9b3;justify-content:center;flex-wrap:wrap;margin-top:10px;font-size:12px;text-align:center}
dialog{background:#000;border:none;padding:0;cursor:zoom-out;max-height:97svh;max-width:98vw;margin:auto;border-radius:24px}
dialog img{width:min(780px,96vw);display:block}
dialog::backdrop{background:#000c}
@media(max-width:810px){header{justify-content:center;gap:15px;margin:18px auto}body{padding:0 8px 16px}h1{font-size:22px}nav{justify-content:center;gap:5px}button{font-size:12px;padding:0 11px}figure{width:min(94vw,330px)}figcaption{margin:10px auto}section{gap:12px}}
</style>
<header><h1><svg viewBox="0 0 30 18" fill="#ffffff" aria-hidden="true"><path d="M0 18 8 0H14L6 18ZM9 18 17 0H23L15 18ZM18 18 23 7H29L24 18Z"/></svg>Lajur Studio</h1><nav aria-label="Perbandingan"></nav></header>
<main><section aria-live="polite"></section></main>
<footer>Render Compose · Data contoh · Ketuk gambar untuk memperbesar. Coba gerakannya di APK.</footer>
<dialog aria-label="Tampilan penuh"><img alt=""></dialog>
<script>
const sets=ALLGROUPS, sources=ALLIMAGES;
const nav=document.querySelector('nav'),gallery=document.querySelector('section'),modal=document.querySelector('dialog');
modal.onclick=()=>modal.close();
function show(k){
 for(const b of nav.children)b.setAttribute('aria-pressed',String(b.textContent===k));
 gallery.replaceChildren();
 for(const [id,label] of sets[k]){
  const f=document.createElement('figure'),cap=document.createElement('figcaption'),img=new Image();
  img.alt=cap.textContent=label; img.src=sources[id];img.tabIndex=0;img.setAttribute('role','button');
  img.onclick=()=>{modal.firstElementChild.src=img.src;modal.firstElementChild.alt=label;modal.showModal();modal.scrollTop=0};
  img.onkeydown=e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();img.click()}};
  f.append(img,cap);gallery.append(f)
 }
}
for(const k of Object.keys(sets)){let b=document.createElement('button');b.textContent=k;b.onclick=()=>show(k);nav.append(b)}
show('Studio')
</script></html>"""
(root/'build').mkdir(exist_ok=True)
(root/'build/Galeri.html').write_text(page.replace('FONTDATA',font).replace('ALLGROUPS',json.dumps(groups)).replace('ALLIMAGES',json.dumps(data)),encoding='utf-8')
