package lajur.motion
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import lajur.motion.Cue.*

internal fun Stage.feed(c:Cue) {
    val names=listOf("Belanja","Transportasi","Hiburan")
    val amounts=listOf("Rp240.000","Rp120.000","Rp64.000")
    val hues=listOf(Mint,Sky,Coral)
    when(c) {
        People -> {
            val focus=mix(.5f,u.x,u.force)
            val strength=max(q,u.force)
            repeat(5){i->
                val weight=(1-abs(i-4*focus)/2.1f).unit().pow(2)*strength
                val x=58+i*51f
                val y=111-22*weight
                val r=26+7*weight
                dot(x,y,r+2,Ink);dot(x,y,r,hues[i%3])
                label(listOf("YS","NA","RI","FA","DI")[i],x,y,16,Ink)
            }
            label("Anggota buku bersama",160f,161f,13,Fog)
        }
        Skeleton -> repeat(3){i->
            val k=t.part(.54f+i*.065f,.87f+i*.065f).ease()
            val y=55f+i*53
            val shade=lerp(Tile,Fog,(.16f+.16f*sin(12*t-i)))
            dot(54f,y,16f,shade,1-k)
            rect(83f,y-10,91f-i*12,8f,5f,shade,1-k)
            rect(83f,y+4,52f,6f,4f,shade,1-k)
            rect(204f,y-6,76f,12f,7f,shade,1-k)
            row(y+6*(1-k),names[i],amounts[i],hues[i],a=k)
        }
        Fold -> {
            val top=82-40*q
            rect(26f,top,268f,52+80*q,18f)
            txt("Rincian pengeluaran",44f,top+26,16)
            spin(265f,top+26,180*q){line(259f,top+23,265f,top+29);line(265f,top+29,271f,top+23)}
            g.clipRect(26f,top+49,294f,top+52+80*q){
                repeat(2){i->
                    txt(names[i],44f,top+64+i*34,14,Fog,q)
                    label(amounts[i],274f,top+64+i*34,14,Mint,q,1)
                }
            }
        }
        Reorder -> {
            val from=u.grab
            val order=u.order
            val to=u.slot
            val p=if(u.force>0f)1f else q
            repeat(3){i->
                if(i!=from){
                    val off=when{
                        i in (from+1)..to -> -p
                        i in to until from -> p
                        else -> 0f
                    }
                    val id=order[i]
                    row(55+53*(i+off),names[id],amounts[id],hues[id])
                }
            }
            val y=if(u.force>0) (216*u.y).coerceIn(42f,174f) else 55+53*mix(from.toFloat(),to.toFloat(),p)
            val lift=max(t.pulse(),u.force)
            spin(160f,y,.6f*lift){scaleAt(160f,y,1+.02f*lift){
                rect(30f,y-17,260f,45f,13f,Ink,lift)
                val id=order[from]
                row(y,names[id],amounts[id],hues[id])
                rect(30f,y-22,260f,44f,13f,Mint,lift,1.4f) }
            }
        }
        Chip -> filterChip()
        Row -> {
            val p=if(u.reverse)t.part(0f,200f/350).ease() else t.part(0f,250f/1200).ease()
            val show=if(u.reverse)t.part(200f/350,1f).ease() else p
            repeat(2){i->row(55f+53*(i+p),names[i],amounts[i],hues[i])}
            g.clipRect(20f,25f,300f,30+50*p){
                row(55-4*(1-show),"Kopi","Rp24.000",Coral,a=show)
                rect(30f,33f,260f,44f,13f,Mint,if(u.reverse)0f else .10f*t.pulse())
            }
        }
        Carousel -> {
            val pos=if(u.force>0f)u.x else selected
            repeat(3){i->
                val d=i-pos*2
                val x=49+238*d
                val w=(1-abs(d)).unit()
                scaleAt(x+111,99f,.90f+.1f*w){
                    rect(x,30f,222f,135f,20f,hues[i])
                    txt(listOf("Rekening","Dompet","Tunai")[i],x+19,56f,15,Ink)
                    txt(amounts[i],x+19,111f,23,Ink)
                    txt("••••   "+(2181+i*1521),x+19,142f,12,Ink)
                }
                dot(138+i*22f,187f,3.5f,Tile)
            }
            val w=12+10*abs(sin(pos*2*PI.toFloat()))
            rect(138+44*pos-w/2,183.5f,w,7f,5f,Mint)
        }
        Sort -> {
            txt("Nominal",36f,31f,13,Fog)
            spin(267f,31f,s*180){line(267f,23f,267f,39f);line(262f,34f,267f,39f);line(272f,34f,267f,39f)}
            repeat(3){i->
                val p=t.part(i*.06f,.88f+i*.06f).ease()
                val x=30+(i-1)*13*p.pulse()
                row(71+50*mix(i.toFloat(),(2-i).toFloat(),p),names[i],amounts[i],hues[i],x)
            }
        }
        else -> error(c)
    }
}
