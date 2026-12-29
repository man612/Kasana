package lajur.motion
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import lajur.motion.Cue.*

internal fun Stage.control(c:Cue){
    when(c){
        Tabs,Pager,Focus,Radio -> {
            val tabs=c==Tabs
            val radio=c==Radio
            val focus=c==Focus
            val names=when(c){
                Tabs->listOf("Harian","Pekan","Bulan")
                Focus->listOf("Nama","Nominal")
                Radio->listOf("Bulanan","Tahunan")
                else ->listOf("1","2","3","4","5")
            }
            val w=264f/names.size
            val center=28+w/2+(264-w)*selected
            if(tabs||c==Pager){
                rect(24f,82f,272f,52f,26f)
                val width=if(tabs)w else 44f
                rect(center-width/2,86f,width,44f,22f,Mint)
            }
            names.forEachIndexed{i,v->
                val x=28+w*(i+.5f)
                val a=(1-abs(center-x)/w).unit()
                when {
                    focus -> {
                        rect(x-61,84f,122f,48f,14f,Tile)
                        rect(x-65,80f,130f,56f,18f,Mint,a,edge=1.5f)
                        label(v,x,108f,15,lerp(Fog,Paper,a))
                        rect(x-14,124f,28*a,2f,2f,Mint)
                    }
                    radio -> {
                        val phase=if(u.reverse)1-t else t
                        val entering=(i==1)!=u.reverse
                        val z=if(entering)androidx.compose.animation.core.CubicBezierEasing(.34f,1.36f,.64f,1f).transform(phase) else 1-phase.part(0f,80f/180f).ease()
                        arc(x-46,108f,10f,0f,360f,1.5f,lerp(Fog,Mint,a))
                        dot(x-46,108f,6*z)
                        label(v,x+13,108f,15,lerp(Fog,Paper,a))
                    }
                    else -> label(v,x,108f,15,lerp(Fog,Ink,a))
                }
            }
        }
        Icon -> {
            dot(160f,108f,38f,Tile)
            repeat(2){i->
                val a=if(i==0)1-s else s
                soft(123f,72f,74f,74f,2*(1-a)){
                    scaleAt(160f,108f,.25f+.75f*a){
                        if(i==0){
                            line(147f,108f,173f,108f,3.2f,Paper,a)
                            line(160f,95f,160f,121f,3.2f,Paper,a)
                        } else {
                            line(150f,98f,170f,118f,3.2f,Mint,a)
                            line(150f,118f,170f,98f,3.2f,Mint,a)
                        }
                    }
                }
            }
        }
        Link -> {
            label("Lihat rincian",142f,108f,19)
            val x=215+9*q
            line(x,102f,x+6,108f)
            line(x,114f,x+6,108f)
            line(x+6-18*q,108f,x+6,108f,2f,Paper,q)
            rect(85f,126f,112*q,1.6f,1f,Mint)
        }
        Check -> {
            rect(51f,94f,28f,28f,9f,lerp(Tile,Mint,t.part(0f,.42f)))
            rect(51f,94f,28f,28f,9f,lerp(Fog,Mint,q),edge=1.6f)
            tick(65f,108f,s)
            txt("Ingat pilihan saya",94f,108f,18)
        }
        Switch -> {
            val k=when {
                t<.56f -> 1.06f*smooth(t/.56f)
                else -> 1+.06f*cos((t-.56f)*24)*(1-t.part(.56f,1f))
            }
            val stretch=7*sin(s*PI.toFloat())
            rect(113f,82f,94f,52f,26f,lerp(Tile,Mint,t.part(0f,.26f)))
            rect(118+42*k-stretch/2,87f,42+stretch,42f,22f,lerp(Paper,Ink,s))
        }
        Magnet -> {
            val idx=mix(u.origin,u.target,b)
            val pos=if(u.force>0)mix(idx,u.x,u.force) else idx
            val x=46+228*pos
            rect(38f,104f,244f,8f,4f)
            rect(38f,104f,x-38,8f,4f,Mint)
            repeat(5){i->dot(46+i*57f,108f,2f,if(pos*4>i)Ink else Fog)}
            dot(x,108f,16+4*u.force,Paper)
            dot(x,108f,5f,Ink)
            label(((pos*4).roundToInt().coerceIn(0,4)*25).toString()+"%",160f,65f,20)
        }
        Press -> {
            val dip=if(t<.348f)t/.348f else 1-t.part(.348f,1f).pop()
            val f=max(u.force,dip)
            scaleAt(160f,108f,1-.03f*f){pill("Catat transaksi",108+2*f,180f,lerp(Mint,Paper,f.unit()))}
        }
        Stars -> {
            val from=(u.origin*5).roundToInt()
            val to=(u.target*5).roundToInt()
            repeat(5){i->
                val p=if(to<=from || i<from)1f else (1160*t).part((i-from)*40f,(i-from)*40+350f)
                val active=i<to
                val x=60+50f*i
                val z=if(active && i>=from)1+.23f*p.pulse() else 1f
                val path=Path()
                repeat(10){j->
                    val r=(if(j%2==0)20 else 10)*z
                    val a=(j*PI/5-PI/2).toFloat()
                    if(j==0)path.moveTo(x,108-r) else path.lineTo(x+r*cos(a),108+r*sin(a))
                }
                path.close()
                g.drawPath(path,if(active)lerp(Tile,Mint,p.ease()) else Tile)
                if(active && i>=from)sparkle(x,108f,(1160*t-i*40).part(0f,1000f),28f,Mint,5)
            }
        }
        else -> error(c)
    }
}
