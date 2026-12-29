from pathlib import Path
p=Path('draw.cjs')
s=p.read_text().replace('8 transaksi','7 transaksi').replace("const d='M0 86 L24 82 L49 18 L73 20 L97 26 L122 27 L146 29 L170 30 L194 32 L219 35 L243 38 L267 65 L292 68 L316 73'",'''const changes=[0,5000,0,-500,0,0,0,-335,0,0,0,-1850,-200,-550]
 let total=0
 const d=changes.map((v,i)=>{total+=v;return (i?'L':'M')+(316*i/13).toFixed(2)+' '+(86-total*.0136).toFixed(2)}).join(' ')
 if(total!==1565)throw Error('saldo')''').replace('dot(311,68,10,V);dot(314,71,4,D)','dot(311,59.72,10,V);dot(314,62.72,4,D)').replace('i===5?A:', 'i===5?A:')
s=s.replace("if(i===0||i===2||i===3)use('Periode',i===3?142:100,20)","if(i===0||i===2||i===3)use('Periode',i===3?142:96,20)")
s=s.replace("let x=6;tabs", "let x=6;tabs")
s=s.replace("for(let i=0;i<4;i++)def('Navigasi", """def('Tambah',64,64,()=>{dot(0,0,64,A);ico('plus',18,18,28,B)},'ds.dock · aksi mandiri',undefined,0,802,1180)
for(let i=0;i<4;i++)def('Navigasi""").replace("dot(294,0,64,A);ico('plus',312,18,28,B)","use('Tambah',294,0)")
s=s.replace("function field(label,value,icon,x,y,w=358){\n group(label,x,y,w,72,F,'$rField',()=>{ico(icon,14,26,20,T);sub(label,44,13,w-56);tx(value,44,34,w-50,15,600)})", """for(let w of [173,358])def('Pemilih '+w,w,72,()=>{
 named(ico('landmark',14,26,20,T),'glyph');named(tx('Rekening',44,13,w-56,'$meta',400,M),'label');named(tx('BCA · Harian',44,34,w-50,15,600),'value')
},'ds.picker',F,'$rField',395,w===173?1280:1376)
function field(label,value,icon,x,y,w=358){
 use('Pemilih '+w,x,y,{label,value,glyph:{icon}})""")
s=s.replace("const series=[2100","const series=[2100").replace("const y=446+72*i","const y=441+66*i").replace("if(on)rect(14,y-4,362,70","if(on)rect(14,y-4,362,64").replace("}\nscreen(0,'04'", """ tx('Semua laporan',16,708,302,15,600,A);ico('arrow-right',352,708,20,A)
}
screen(0,'04'""")
s=s.replace("sub('2 hari lagi',14,103,80)","sub('2 hari lagi',14,103,80)")
p.write_text(s)
