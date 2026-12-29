const fs=require('fs'),dir='../Lajur-Pen/',docs='../../Kasana/docs/design-system/',read=p=>fs.readFileSync(p,'utf8')
let seq=0,box,components={},vars={},screens=[],links=[]
const pages=['01   Alur utama','02   Dari angka ke bukti','03   Input dan keadaan lain','04   Sistem dan komponen','05   Indeks 61 keluarga'].map((name,i)=>({id:'P'+i,name,type:'page',children:[]}))
const data=read(docs+'components.md').split('\n').filter(x=>x.startsWith('| `ds.')).map(x=>x.split('|').slice(1,-1).map(k=>k.replaceAll('`','').trim()))
if(data.length!==61)throw Error(data.length)
const pal={}
for(const m of read(docs+'palette.md').matchAll(/\| `(\w+)` \| `(#[A-F0-9]+)` \| `(#[A-F0-9]+)`/g)){
 pal[m[1]]=m.slice(2)
 vars[m[1]]={type:'color',value:m.slice(2).map((value,i)=>({theme:{Mode:i?'Terang':'Gelap'},value}))}
}
const tones={Netral:'$text',Biru:'$Blue',Ungu:'$Purple',Hijau:'$Green'}
vars.accent={type:'color',value:Object.entries(tones).map(([Aksen,value])=>({value,theme:{Aksen}}))}
vars.onAccent={type:'color',value:[{value:'$selectionInk'},{theme:{Aksen:'Netral'},value:'$canvas'}]}
for(let [key,value] of Object.entries({micro:4,related:8,item:12,inset:16,section:24,focus:32,rCard:24,rGroup:22,rField:16,rButton:18,rSheet:32,face:42,row:64,touch:48,hero:36,title:27,sectionTitle:18,money:46,label:15,meta:13,axis:12}))vars[key]={type:'number',value}
vars.family={type:'string',value:'Roboto'}
const T='$text',M='$muted',C='$canvas',A='$accent',B='$onAccent',D='$card',F='$field',G='$green',V='$symbolPurple',O='$symbolGold',R='$red',U='$Blue',S='$sheetCard'
const obj=(type,name,x,y,width,height,rest={})=>({type,name,id:'N'+(++seq),x,y,width,height,...rest})
function put(n){box.children.push(n);return n}
function group(name,x,y,w,h,fill,r,fn,extra={}){
 const parent=box;box=put(obj('frame',name,x,y,w,h,{layout:'none',fill,cornerRadius:r,children:[],...extra}));let b=box;fn?.();box=parent;return b
}
const rect=(x,y,w,h,fill,r=0,name='Bidang')=>put(obj('rectangle',name,x,y,w,h,{fill,cornerRadius:r}))
const dot=(x,y,w,fill)=>put(obj('ellipse','Titik',x,y,w,w,{fill}))
const line=(x,y,w,c='$field')=>rect(x,y,w,1,c,0,'Pemisah')
const path=(name,x,y,w,h,geometry,fill,stroke,strokeWidth=1.8)=>put(obj('path',name,x,y,w,h,{geometry,viewBox:[0,0,w,h],fill,stroke,strokeWidth,strokeLinecap:'round',strokeLinejoin:'round'}))
function tx(content,x,y,w,sz=15,wt=500,fill=T,textAlign='left',height){
 const size=typeof sz==='number'?sz:vars[sz.slice(1)].value
 return put(obj('text',String(content).slice(0,35),x,y,w,height||Math.ceil(size*1.35),{content:String(content),fontFamily:'$family',fontSize:sz,fontWeight:String(wt),letterSpacing:size>=26?-.85:size>=18?-.3:0,textGrowth:'fixed-width-height',textAlign,textAlignVertical:'middle',lineHeight:1.18,fill}))
}
const ico=(icon,x,y,size=20,fill=T)=>put(obj('icon',icon,x,y,size,size,{library:'lucide',icon,fill}))
const img=(file,x,y,w,h,r=0)=>rect(x,y,w,h,{type:'image',url:'images/'+file,mode:'contain'},r,file)
function def(k,w,h,fn,id='',bg,r,x=0,y=0){
 box=pages[3];let n=group(k,x,y,w,h,bg,r,fn,{reusable:true,context:id});components[k]=n;return n
}
function use(k,x,y,overrides={},rest={}){
 let master=components[k],descendants={}
 for(let [key,val] of Object.entries(overrides)){
  const id=master.children.find(n=>n.name===key)?.id
  if(!id)throw Error(k+' '+key)
  descendants[id]=typeof val==='string'?{content:val}:val
 }
 return put(obj('ref',k,x,y,master.width,master.height,{ref:master.id,descendants,...rest}))
}
function face(icon,x,y){return use('Kontrol',x,y,{glyph:{icon}})}
function main(label,x,y){use('Aksi utama',x,y,{label})}
function pill(label,x,y,w,active=false){group(label,x,y,w,36,active?A:F,18,()=>tx(label,4,0,w-8,13,600,active?B:T,'center',36))}
function sub(text,x,y,w=160,align='left'){tx(text,x,y,w,'$meta',400,M,align)}
function sec(text,y,more=''){tx(text,16,y,230,'$sectionTitle',600);if(more)tx(more,250,y+3,124,13,500,A,'right')}
let named=(n,name)=>(n.name=name,n)
def('Kontrol',48,48,()=>{dot(3,3,42,F);named(ico('sliders-horizontal',14,14),'glyph')},'ds.lajur-icon-button',null,0,0,920)
def('Aksi utama',358,56,()=>named(tx('Simpan transaksi',12,0,334,16,700,B,'center',56),'label'),'ds.intent-action',A,'$rButton',0,1000)
def('Baris transaksi',358,64,()=>{
 named(dot(12,12,40,F),'disc')
 named(ico('coffee',22,22,20,O),'glyph')
 named(tx('Kopi sore',64,10,148,'$label',500),'title')
 named(tx('BCA  ·  15.12',64,33,205,'$meta',400,M),'meta')
 named(tx('−Rp35.000',214,10,130,'$label',600,T,'right'),'sum')
},'ds.book-journal-row · ds.entry-line',D,0,0,1090)
function rows(y,list){
 group('Aktivitas',16,y,358,list.length*64,D,'$rGroup',()=>{
 list.forEach(([title,meta,sum,icon,col=O],j)=>{
 use('Baris transaksi',0,j*64,{title,meta,sum:{content:sum,fill:sum.startsWith('+')?G:T},glyph:{icon,fill:col}})
 if(j)line(64,64*j,280)
 })},{clip:true})
}
const kopi=['Kopi sore','BCA  ·  15.12','−Rp35.000','coffee'],ramen=['Ramen','Mandiri  ·  12.34','−Rp115.000','utensils'],train=['Isi kartu KRL','BCA  ·  08.00','−Rp400.000','train-front',U],shop=['Belanja bulanan','BCA  ·  18.45','−Rp200.000','shopping-bag',V],market=['Pasar pagi','BCA  ·  07.30','−Rp335.000','shopping-basket'],meal=['Katering','Mandiri  ·  09.00','−Rp500.000','utensils']
def('Periode',182,48,()=>{ico('chevron-left',13,14);tx('Juli 2026',42,0,98,14,600,T,'center',48);ico('chevron-right',149,14)},'ds.book-period-rail',null,0,80,920)
const tabs=['Dasbor','Akun','Jurnal','Analisis'],symbols=['house','wallet','notebook-text','chart-column']
def('Tambah',64,64,()=>{dot(0,0,64,A);ico('plus',18,18,28,B)},'ds.dock · aksi mandiri',undefined,0,802,1180)
for(let i=0;i<4;i++)def('Navigasi '+tabs[i],358,64,()=>{
 rect(0,0,286,64,D,32);use('Tambah',294,0)
 let x=6;tabs.forEach((v,j)=>{let on=j===i,w=on?118:52;if(on)rect(x,6,w,52,A,26)
 ico(symbols[j],x+16,22,20,on?B:T);if(on)tx(v,x+43,0,w-48,14,600,B,'left',64);x+=w})
},'ds.dock · ds.book-workspace',null,0,400,920+80*i)
function top(title,i){
 tx(title,16,24,170,'$title',700)
 if(i===0||i===2||i===3)use('Periode',i===3?142:96,20)
 if(i!==3)face(i===1?'plus':i===0?'sliders-horizontal':'calendar-days',278,20)
 face('menu',326,20)
}
function back(title,icon='ellipsis'){
 face('arrow-left',13,18);tx(title,72,18,246,18,600,T,'center',48);face(icon,329,18)
}
function screen(p,key,title,col,row,fn,nav,context,theme){
 box=pages[p]
 let n=group(key+'   '+title,col*432,row*900,390,844,C,36,()=>{fn();if(nav!=null)use('Navigasi '+tabs[nav],16,756);rect(142,833,106,4,M,2,'Sistem')},{clip:true,context,theme})
 screens.push([key,n])
}
function day(when,amount,y){tx(when,18,y,210,13,600,M);if(amount)tx(amount,232,y,140,13,500,M,'right')}
for(let w of [173,358])def('Pemilih '+w,w,72,()=>{
 named(ico('landmark',14,26,20,T),'glyph');named(tx('Rekening',44,13,w-56,'$meta',400,M),'label');named(tx('BCA · Harian',44,34,w-50,15,600),'value')
},'ds.picker',F,'$rField',395,w===173?1280:1376)
function field(label,value,icon,x,y,w=358){
 use('Pemilih '+w,x,y,{label,value,glyph:{icon}})
}
function grad(c1,c2){return {type:'gradient',gradientType:'linear',rotation:180,colors:[{position:0,color:c1},{position:1,color:c2}]}}
function graph(){
 const changes=[0,5000,0,-500,0,0,0,-335,0,0,0,-1850,-200,-550]
 let total=0
 const d=changes.map((v,i)=>{total+=v;return (i?'L':'M')+(316*i/13).toFixed(2)+' '+(86-total*.0136).toFixed(2)}).join(' ')
 if(total!==1565)throw Error('saldo')
 path('Luas saldo',0,0,316,100,d+' L316 100 L0 100 Z',grad('#B199ED55','#B199ED00'))
 path('14 observasi',0,0,316,100,d,undefined,V,2.6)
 dot(311,59.72,10,V);dot(314,62.72,4,D)
}
def('Saldo bulan',358,208,()=>{
 tx('Total saldo',18,16,200,14,500,M);ico('eye',311,14,21)
 tx('Rp12.430.000',16,39,322,'$hero',600)
 tx('+Rp1.565.000',18,92,112,14,600,G);sub('bulan ini',124,93,114)
 group('Saldo harian',19,103,316,100,undefined,0,graph)
},'ds.balance-folio · ds.trend',D,'$rCard',800,920)
function tile(x,spend){
 group(spend?'Pengeluaran':'Tagihan',x,300,173,144,D,'$rCard',()=>{
 tx(spend?'Pengeluaran':'Tagihan',14,14,118,14,500,M);ico('arrow-up-right',140,14,18,M)
 tx(spend?'Rp3.435.000':'Rp350.000',14,37,148,21,600)
 if(spend){
 tx('7 transaksi',14,103,84,13,500,M)
 path('Bon',104,78,50,56,'M0 0 H50 V56 L44 51 L38 56 L31 51 L25 56 L19 51 L12 56 L6 51 L0 56 Z',O)
 for(let i=0;i<3;i++)rect(113,90+i*9,i===1?21:31,3,'#542E17',2)
 }else{
 sub('2 hari lagi',14,103,80)
 rect(98,81,60,50,V,13);rect(98,81,60,15,'#7960B4',7)
 for(let j of [112,139])rect(j,75,5,14,'#E2D6FD',2.5)
 tx('16',100,96,56,22,700,'#251C39','center')
 }
 })
}
screen(0,'01','Dasbor',0,0,()=>{
 top('Lajur.',0);use('Saldo bulan',16,80);tile(16,true);tile(201,false)
 sec('Transaksi terbaru',467,'Buka jurnal');day('Hari ini',null,508);rows(534,[kopi,ramen,train])
},0,'Saldo → Akun. Pengeluaran → Analisis. Tagihan → rencana. Terbaru hanya cuplikan, tanpa subtotal.')

function bankrow(y,second=false){
 group(second?'Mandiri':'BCA',16,y,358,68,D,20,()=>{
 rect(12,14,40,40,'#FFFFFF',14);img(second?'issuer_mandiri.png':'issuer_bca.png',16,18,32,32)
 tx(second?'Mandiri':'BCA',64,12,152,15,600);sub(second?'Tabungan':'Harian',64,35,118)
 tx(second?'Rp4.180.000':'Rp8.250.000',186,22,137,15,600,T,'right');ico('chevron-right',328,26,16,M)
 })
}
def('Kartu BCA',322,203,()=>img('paspor_platinum.webp',0,0,322,203,15),'ds.wallet-deck',undefined,17,0,1200)
screen(0,'02','Akun',1,0,()=>{
 top('Akun',1);sub('Saldo bersih',16,94);tx('2 akun',240,94,134,13,500,M,'right')
 tx('Rp12.430.000',16,119,318,'$hero',600);face('eye',326,117)
 rect(16,184,235,7,U,4);rect(255,184,119,7,O,4)
 sec('Dompet',223,'Urutkan');ico('list',112,226)
 img('mandiri_1.webp',50,268,290,183,15);use('Kartu BCA',34,306)
 tx('BCA  ·  Harian',34,525,180,16,600);tx('Rp8.250.000',203,525,153,16,600,T,'right')
 rect(179,565,18,5,A,3);dot(202,565,5,M)
 sec('Akun & aset lainnya',609);rows(651,[['Grup akun','2 rekening','','layers',V]])
},1,'Geser horizontal untuk berpindah rekening. Ketuk kartu untuk detail. Pertahankan mode daftar, urutkan dan privasi.')
function search(y,value='Cari transaksi',filterIcon='sliders-horizontal'){
 group('Pencarian',16,y,300,50,F,'$rField',()=>{ico('search',14,15,20,M);tx(value,46,0,244,15,400,M,'left',50)})
 face(filterIcon,326,y+1)
}
function journal(scope=false){
 top('Jurnal',2);search(83)
 if(scope){
 pill('Makan  ×',16,149,100,true);pill('Keluar  ×',124,149,98,true)
 tx('4 transaksi',16,210,165,15,500,M);tx('−Rp985.000',190,206,184,19,600,T,'right')
 day('Hari ini','−Rp150.000',256);rows(283,[kopi,ramen])
 day('8 Juli','−Rp335.000',429);rows(456,[market]);day('4 Juli','−Rp500.000',538);rows(565,[meal])
 ico('arrow-left',24,679,18,A);tx('Kembali ke Analisis',53,676,214,15,600,A)
 }else{
 tx('Neto bulan ini',16,154,167,14,500,M);tx('+Rp1.565.000',177,148,167,20,600,G,'right');ico('chevron-down',354,153,18,M)
 ;['Semua','Masuk','Keluar','Transfer'].forEach((t,i)=>pill(t,16+91*i,199,85,i===0))
 day('Hari ini','−Rp550.000',261);rows(289,[kopi,ramen,train])
 day('Kemarin','−Rp200.000',503);rows(530,[shop])
 day('8 Juli','−Rp335.000',615);rows(642,[market])
 }
}
screen(0,'03','Jurnal',2,0,()=>journal(),2,'Cari dan filter tanpa kehilangan konteks. Ketuk baris untuk bukti. Mode pilih mengganti perilaku ketuk.')
const cats=[['Hunian',1850,'house',V],['Makan',985,'utensils',O],['Transportasi',400,'train-front',U],['Belanja',200,'shopping-bag','$Green']]
function analysis(sel=false){
 top('Analisis',3)
 pill('Pengeluaran',16,84,125,true);pill('Pemasukan',149,84,116);pill('Arus kas',273,84,101)
 group('Perbandingan periode',16,138,358,242,D,'$rCard',()=>{
 sub('1–14 Juli 2026',18,14,195);tx('Rp3.435.000',18,36,320,31,600)
 tx('Turun 8,4% dari 1–14 Juni',18,81,315,14,500,G)
 const series=[2100,2450,3100,2760,3750,3435]
 series.forEach((v,i)=>{
 let h=v/40,x=19+i*54
 rect(x,206-h,40,h,i===5?A:'$switchOff',13)
 tx(['Feb','Mar','Apr','Mei','Jun','Jul'][i],x,213,40,12,i===5?600:400,i===5?T:M,'center')
 })
 })
 sec('Per kategori',401,'Buka jurnal')
 cats.forEach(([name,val,icon,color],i)=>{
 const y=441+66*i,on=sel&&i===1
 if(on)rect(14,y-4,362,64,D,18)
 ico(icon,20,y+8,20,color);tx(name,52,y+7,130,15,600);tx(Math.round(val/3435*100)+'%',174,y+8,48,13,400,M,'right')
 tx('Rp'+(val*1000).toLocaleString('id-ID'),224,y+7,122,15,600,T,'right');ico('chevron-right',355,y+10,16,M)
 rect(52,y+41,294,6,F,4);rect(52,y+41,294*val/3435,6,color,4)
 })
 tx('Semua laporan',16,708,302,15,600,A);ico('arrow-right',352,708,20,A)
}
screen(0,'04','Analisis',3,0,()=>analysis(),3,'Setiap batang membandingkan tanggal 1–14. Pilih kategori untuk melihat transaksi pembentuknya. Transfer dikecualikan.')
screen(1,'05','Pilih Makan',0,0,()=>analysis(true),3,'Pilih Makan sebesar Rp985.000.')
screen(1,'06','Jurnal terfilter',1,0,()=>journal(true),2,'Nilai neto empat transaksi sesuai kategori. Hapus satu filter tanpa menghapus yang lain.')
function detail(){
 back('Detail transaksi')
 dot(159,111,72,D);ico('coffee',178,130,34,O)
 tx('Kopi sore',16,200,358,22,600,T,'center');tx('−Rp35.000',16,240,358,37,600,T,'center')
 tx('Selasa, 14 Juli 2026  ·  15.12',16,302,358,14,400,M,'center')
 group('Bukti',16,365,358,240,D,'$rCard',()=>{
 ;[['Jenis','Pengeluaran'],['Rekening','BCA  ·  Harian'],['Kategori','Makan'],['Pembayaran','QRIS']].forEach(([k,v],i)=>{
 tx(k,16,i*60,135,14,400,M,'left',60);tx(v,159,i*60,183,15,600,T,'right',60);if(i)line(16,i*60,326)})
 })
 tx('Pengembalian dana',16,638,358,15,600,A,'center')
 main('Edit transaksi',16,752)
}
screen(1,'07','Bukti transaksi',2,0,detail,null,'Kembali ke posisi yang sama di jurnal. Aksi berdasarkan hak. Konfirmasi hapus terpisah.')
screen(1,'08','Detail akun',3,0,()=>{
 back('BCA  ·  Harian');use('Kartu BCA',34,92);sub('Saldo rekening',16,326);tx('Rp8.250.000',16,352,330,'$hero',600)
 sec('Aktivitas rekening',437,'Buka jurnal')
 day('Hari ini',null,485);rows(512,[kopi,train]);day('Kemarin',null,664);rows(690,[shop])
},null,'Tampilkan hanya baris rekening aktif. Transfer tetap netral di total buku.')
def('Jenis transaksi',358,52,()=>{
 rect(4,4,120,44,A,15,'Indikator')
 ;['Keluar','Masuk','Transfer'].forEach((k,i)=>tx(k,4+i*117,0,116,14,600,i?T:B,'center',52))
},'ds.kind-track',F,'$rField',395,1200)
function editor(transfer=false){
 rect(0,49,390,795,S,'$rSheet');rect(169,60,52,4,M,2)
 tx('Tambah transaksi',18,84,294,21,600);face('x',326,73)
 if(transfer)use('Jenis transaksi',16,142,{Indikator:{x:234},Keluar:{fill:T},Transfer:{fill:B}})
 else use('Jenis transaksi',16,142)
 tx(transfer?'Rp500.000':'Rp35.000',16,224,358,'$money',600,T,'center')
 tx('Hari ini, 14 Juli  ·  15.12',58,303,274,14,500,M,'center');ico('calendar-days',83,304,17,M);ico('chevron-down',287,304,17,M)
 field(transfer?'Dari':'Rekening','BCA · Harian','landmark',16,363,173);field(transfer?'Ke':'Kategori',transfer?'Mandiri':'Makan',transfer?'wallet':'utensils',201,363,173)
 if(transfer){ico('arrow-left-right',111,461,20,A);tx('Tukar rekening',143,461,187,14,600,A)}
 else field('Pembayaran','QRIS','qr-code',16,447)
 field('Catatan',transfer?'Tabungan':'Kopi sore','pencil',16,531)
 tx('Rincian lainnya',19,636,280,16,500);ico('chevron-down',345,638)
 main(transfer?'Simpan transfer':'Simpan transaksi',16,752)
}
screen(2,'09','Catat pengeluaran',0,0,()=>editor(),null,'Editor mempertahankan jenis, nominal, waktu, rekening, kategori, pembayaran, catatan dan rincian. Aksi di atas keyboard.')
screen(2,'10','Transfer',1,0,()=>editor(true),null,'Dari dan ke harus berbeda. Biaya terpisah. Pertahankan draf saat membuka pemilih.')
screen(2,'11','Anggaran',2,0,()=>{
 back('Anggaran');use('Periode',104,83);sub('Sisa anggaran Makan',16,160,330);tx('Rp515.000',16,189,350,'$hero',600)
 rect(16,268,358,14,F,7);rect(16,268,235,14,O,7)
 tx('Rp985.000 terpakai',16,302,182,14,500);tx('dari Rp1.500.000',196,302,178,14,500,M,'right')
 sec('Riwayat pengeluaran',371,'Buka jurnal');day('Hari ini',null,420);rows(446,[kopi,ramen]);day('8 Juli',null,597);rows(623,[market])
 main('Atur anggaran',16,752)
},null,'Sisa memakai periode dan kategori yang sama. Jika melebihi batas, sebut nilai lebihnya.')
function menu(){
 back('Menu','x');search(90,'Cari menu','settings')
 ;[['Keuangan',[['Rekening','landmark'],['Anggaran','chart-pie'],['Tagihan','calendar-days']]],['Perencanaan',[['Target','target'],['Transaksi terjadwal','clock']]],['Preferensi',[['Tampilan','palette'],['Pengaturan','settings']]]].forEach(([h,items],j)=>{
 let y=[177,416,601][j];sec(h,y)
 group(h,16,y+40,358,items.length*56,D,22,()=>items.forEach(([title,icon],i)=>{
 ico(icon,16,56*i+18);tx(title,52,56*i,245,15,500,T,'left',56);ico('chevron-right',324,56*i+19,18,M);if(i)line(52,i*56,290)
 }))
 })
}
screen(2,'12','Direktori',3,0,menu,null,'Cuplikan kelompok. Tampilkan menu sesuai buku dan hak pengguna.')
screen(2,'13','Pencarian kosong',0,1,()=>{
 top('Jurnal',2);search(83,'Toko buku');pill('BCA  ×',16,149,92,true)
 ico('search',174,303,42,M);tx('Tidak ada yang cocok',16,377,358,21,600,T,'center')
 tx('Coba cari di semua rekening.',16,417,358,15,400,M,'center')
 main('Hapus filter BCA',16,481)
},2,'Pertahankan teks pencarian ketika pengguna menghapus satu kriteria.')
screen(2,'14','Daftar akun',1,1,()=>{
 top('Akun',1);sub('Saldo bersih',16,99);tx('Rp12.430.000',16,125,310,'$hero',600);face('eye',326,121)
 sec('Rekening',231,'Urutkan');ico('wallet',124,233)
 bankrow(282);bankrow(360,true);sec('Akun & aset lainnya',475)
 rows(529,[['Grup akun','2 rekening','','layers',V]])
},1,'Alternatif daftar tanpa mengubah identitas institusi.',{Mode:'Terang',Aksen:'Biru'})
screen(2,'15','Privasi',2,1,()=>{
 top('Akun',1);sub('Saldo bersih',16,95);tx('••••••',16,127,240,'$hero',600)
 face('eye-off',326,116);ico('eye-off',173,307,44,M)
 tx('Saldo dan rincian tersembunyi',16,383,358,20,600,T,'center');main('Tampilkan saldo',16,479)
},1,'Hapus nominal dan wajah kartu dari semantik serta semua lapisan transisi.')
screen(2,'16','Filter jurnal',3,1,()=>{
 back('Filter jurnal','x');sub('Bulan',16,101);use('Periode',0,125)
 ;[['Jenis',['Semua','Masuk','Keluar','Transfer']],['Rekening',['Semua','BCA','Mandiri']],['Kategori',['Makan','Hunian','Belanja']]].forEach(([label,v],j)=>{
 let y=205+125*j;sec(label,y);v.forEach((k,i)=>pill(k,16+i*91,y+44,85,i===(j===0?2:0)))})
 tx('Atur ulang',16,658,358,15,600,A,'center')
 main('Tampilkan 4 transaksi',16,752)
},null,'Terapkan setelah konfirmasi. Batal tidak mengubah hasil sebelumnya.')

box=pages[3]
group('Panduan sistem',0,0,1160,860,C,32,()=>{
 tx('Lajur.',36,28,240,36,700);tx('Living Ledger    /    Rancangan 01',620,41,504,18,500,M,'right')
 tx('Angka dulu. Rincian saat dibutuhkan.',36,104,1100,45,600)
 tx('Roboto mewakili Sans Android di kanvas. Nominal utuh, tanda jelas, angka rata kanan.',36,183,1080,19,400,M)
 ;[['Saldo','Rp12.430.000',36,600],['Judul','Jurnal',27,700],['Bagian','Transaksi terbaru',18,600],['Baris','Kopi sore',15,500],['Keterangan','BCA  ·  15.12',13,400],['Grafik','1–14 Juli',12,500]].forEach(([l,v,size,wt],i)=>{
 let y=264+i*60;tx(l,36,y,116,15,500,M,'left',48);tx(v,167,y,285,size,wt,T,'left',48);tx(size+' / '+wt,422,y,100,14,500,M,'right',48)
 })
 ;[['Dasar',C],['Kartu',D],['Isian',F],['Teks',T],['Sekunder',M],['Aksen',A],['Masuk',G],['Keluar',R],['Biru',U],['Ungu',V],['Emas',O],['Alternatif','$Green']].forEach(([l,v],i)=>{
 let x=607+(i%4)*132,y=262+Math.floor(i/4)*116
 let sw=rect(x,y,114,62,v,17);if(i===0){sw.stroke=F;sw.strokeWidth=1}
 tx(l,x,y+70,120,14,500,M)
 })
 line(36,648,1088)
 ;[['Jarak','4   8   12   16   24   32'],['Radius','16 isian  ·  24 kartu  ·  32 panel'],['Area sentuh','48 minimum  ·  64 baris']].forEach(([l,v],i)=>{let x=36+365*i;tx(l,x,683,330,18,600);tx(v,x,721,336,17,400,M)})
 tx('Aksen Netral adalah opsi uji. Biru, Ungu dan Hijau mengikuti pilihan bawaan Lajur.',36,792,1060,16,500,M)
})
box=pages[4]
for(let i=0;i<data.length;i+=10){
 const rows=data.slice(i,i+10)
 group('Indeks '+(i+1)+'–'+(i+rows.length),i%20?1290:0,Math.floor(i/20)*1140,1240,155+rows.length*91,C,30,()=>{
 tx('Keluarga komponen',32,20,700,29,600)
 tx('Kasana  ·  51eab03f4',814,29,390,16,500,M,'right')
 ;['Simbol dan ID','Perilaku yang dijaga','Skenario'].forEach((l,j)=>tx(l,[32,378,900][j],90,278,15,600,V))
 rows.forEach(([id,file,sym,desc,bound,mat,stories],j)=>{
 const y=128+j*91;line(32,y,1176)
 tx(sym,32,y+13,330,16,600);tx(id,32,y+42,330,14,400,M)
 const wrap=(s,n)=>s.split(' ').reduce((r,k)=>{if((r.at(-1)+' '+k).length>n)r.push(k);else r[r.length-1]=(r.at(-1)+' '+k).trim();return r},['']).join('\n')
 tx(wrap(desc,63),378,y+2,501,15,400,T,'left',84)
 tx(wrap(stories.replaceAll(',',', '),38),900,y+2,305,14,500,M,'left',84)
 })
 })
}
const doc={version:'2.28',themes:{Mode:['Gelap','Terang'],Aksen:Object.keys(tones)},variables:vars,children:pages}
function clean(n){if(n.children)n.children.forEach(clean);if(n.fill===null)delete n.fill}
pages.forEach(clean)
const json=JSON.stringify(doc,null,2)
fs.writeFileSync(dir+'Lajur.pen',json)
fs.writeFileSync('check.ts',"import type {Document} from './schema';\nconst layout:Document="+json+';')
const ids={},refs=[]
function walk(n){
 if(ids[n.id])throw Error('Duplicate '+n.id)
 ids[n.id]=n
 if(n.type==='ref')refs.push(n)
 if(n.type==='icon'&&!fs.existsSync('tools/node_modules/lucide-static/icons/'+n.icon+'.svg'))throw Error(n.icon)
 if(n.type==='text'&&n.content.length>150)console.log('long',n.content)
 n.children?.forEach(walk)
}
pages.forEach(walk)
for(let r of refs){if(!ids[r.ref]?.reusable)throw Error(r.ref);for(let k in r.descendants)if(!ids[r.ref].children.some(x=>x.id===k))throw Error(k)}
console.log('screens',screens.length,'nodes',Object.keys(ids).length,'masters',Object.keys(components).length,'refs',refs.length,'vars',Object.keys(vars).length)
const quote=v=>'"'+v.replaceAll('"','""')+'"'
fs.writeFileSync(dir+'Komponen.csv','\uFEFF'+[['ID','Berkas Kotlin','Simbol','Perilaku','Batas','Material dan gerak','Skenario'],...data].map(r=>r.map(quote).join(',')).join('\r\n'))
