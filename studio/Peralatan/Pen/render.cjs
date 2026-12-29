const fs=require('fs'),{createCanvas,Path2D,loadImage,GlobalFonts}=require('./tools/node_modules/@napi-rs/canvas')
for(const w of [400,500,600,700])GlobalFonts.registerFromPath(w+'.ttf','Roboto')
const dir='../Lajur-Pen/',doc=JSON.parse(fs.readFileSync(dir+'Lajur.pen')),m={}
function scan(n){m[n.id]=n;n.children?.forEach(scan)}
doc.children.forEach(scan)
let theme={},ctx
function val(v){
 if(typeof v==='string'&&v.startsWith('$')){
 let k=doc.variables[v.slice(1)].value
 return val(Array.isArray(k)?k.filter(s=>Object.keys(s.theme||{}).every(t=>theme[t]===s.theme[t])).at(-1).value:k)
 }
 return v
}
let icons={}
async function draw(n,ov={},root=false){
 n={...n,...ov[n.id]}
 if(n.type==='ref')return draw({...m[n.ref],x:n.x,y:n.y},n.descendants)
 const {width:w,height:h,children=[]}=n
 let r=val(n.cornerRadius)||0
 ctx.save();if(!root)ctx.translate(n.x,n.y)
 let fill=val(n.fill)
 if(fill?.type==='gradient'){let a=ctx.createLinearGradient(0,0,0,h);for(const s of fill.colors)a.addColorStop(s.position,val(s.color));fill=a}
 if(fill&&!fill.type)ctx.fillStyle=fill
 if(n.type==='text'){
 const size=val(n.fontSize)
 ctx.font=n.fontWeight+' '+size+'px Roboto'
 ctx.textBaseline='middle';ctx.textAlign=n.textAlign
 ctx.letterSpacing=n.letterSpacing+'px'
 const a=n.content.split('\n')
 for(const [i,t] of a.entries()){
  const width=ctx.measureText(t).width
  if(width>w+1)console.log('wrap',t,Math.round(width),w)
  ctx.fillText(t,n.textAlign==='right'?w:n.textAlign==='center'?w/2:0,h/2+(i-(a.length-1)/2)*size*1.18+size*.065)
 }
 }else if(n.type==='icon'){
 const key=n.icon+fill
 if(!icons[key]){
 let svg=fs.readFileSync('tools/node_modules/lucide-static/icons/'+n.icon+'.svg','utf8').replace('currentColor',fill).replace('width="24"','width="96"').replace('height="24"','height="96"').replace('stroke-width="2"','stroke-width="1.8"')
 icons[key]=await loadImage(Buffer.from(svg.slice(svg.indexOf('<svg'))))}
 ctx.drawImage(icons[key],0,0,w,h)
 }else{
 let p
 if(n.type==='path')p=new Path2D(n.geometry)
 else{p=new Path2D();if(n.type==='ellipse')p.arc(w/2,h/2,w/2,0,Math.PI*2);else p.roundRect(0,0,w,h,r)}
 if(n.clip||fill?.type==='image')ctx.clip(p)
 if(fill?.type==='image'){
 let image=await loadImage(dir+fill.url),s=Math.min(w/image.width,h/image.height)
 ctx.drawImage(image,(w-image.width*s)/2,(h-image.height*s)/2,image.width*s,image.height*s)
 }else if(fill)ctx.fill(p)
 if(n.stroke){ctx.strokeStyle=val(n.stroke);ctx.lineWidth=n.strokeWidth;ctx.lineCap='round';ctx.lineJoin='round';ctx.stroke(p)}
 for(let child of children)await draw(child,ov)
 }
 ctx.restore()
}
async function go(){
 fs.mkdirSync(dir+'pratinjau',{recursive:true})
 for(const p of doc.children){
 for(const n of p.children){
 if(n.reusable) continue
 theme={Mode:'Gelap',Aksen:'Netral',...n.theme}
 let s=p===doc.children[4]?1:2,c=createCanvas(n.width*s,n.height*s);ctx=c.getContext('2d');ctx.scale(s,s)
 await draw(n,{},true)
 const name=n.name.split('   ')[0]
 fs.writeFileSync((name.startsWith('Indeks')?'':dir+'pratinjau/')+name+'.png',c.toBuffer('image/png'))
 }}
}
go()
