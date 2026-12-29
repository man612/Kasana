/**
 * @schema 2.28
 * @input divisions: number = 13
 * @input minor: number = 3
 * @input progress: number = 1
 * @input color: color = #DDD0FF
 */
const n = Math.round(pencil.input.divisions*pencil.input.minor)
const nodes = []
for(let i=0;i<=n;i++){
 const major=i%pencil.input.minor===0
 const h=major?pencil.height:pencil.height*.46
 const w=major?1.45:1
 nodes.push({type:"rectangle",name:"Tanda "+i,x:(pencil.width-1.5)*i/n,y:(pencil.height-h)/2,width:w,height:h,cornerRadius:1,fill:pencil.input.color,opacity:(major?.9:.44)*(i/n>pencil.input.progress?.35:1)})
}
return nodes