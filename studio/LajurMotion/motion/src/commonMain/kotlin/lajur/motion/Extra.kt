package lajur.motion
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import lajur.motion.Cue.*

internal fun Stage.extra(c:Cue){
    when(c) {
        Privacy -> {
            val hidden=t>0f
            rect(24f,50f,272f,116f,22f)
            txt("Saldo tersedia",44f,81f,14,Fog)
            if(!hidden)txt("Rp8.450.000",44f,122f,24)
            else repeat(8){i->
                val k=t.part(i*.055f,.60f+i*.055f)
                dot(51+i*16f,122f-5*k.pulse(),4+1.6f*k.pulse(),Paper)
            }
            arc(251f,108f,15f,210f,120f,2f,Fog)
            arc(251f,94f,15f,30f,120f,2f,Fog)
            dot(251f,101f,5f,Mint)
            line(238f,88f,238f+26*q,88f+26*q,2.2f,Paper,q)
        }
        Chart -> {
            fun pos(i:Float)=143-64*i-15*sin(i*16)-7*cos(i*31)
            val k=mix(.08f+.92f*s,u.x,u.force)
            val x=34+252*k
            val y=pos(k)
            repeat(100){i->
                val d=i*.01f
                line(34+252*d,pos(d),34+252*(d+.01f),pos(d+.01f),2.4f,if(d<k)Mint else Tile)
            }
            line(x,y,x,180f,1f,Fog,.6f)
            dot(x,y,10f,Mint,.21f);dot(x,y,4.5f)
            txt("Arus kas",34f,36f,14,Fog)
            label("Rp${((200-y)*3).roundToInt()}.000",286f,36f,18,Paper,align=1)
            label("Hari ${(1+29*k).roundToInt()}",x.coerceIn(36f,284f),191f,12,Fog)
        }
        Budget -> {
            val k=.41f+.46f*s
            val color=lerp(Mint,Coral,k.part(.70f,.85f))
            arc(160f,119f,75f,144f,252f,13f,Tile)
            arc(160f,119f,75f,144f,252*k,13f,color)
            val a=(144+252*k)*PI.toFloat()/180
            dot(160+75*cos(a),119+75*sin(a),3.5f,Ink)
            label("${(k*100).roundToInt()}%",160f,112f,32)
            label("Terpakai",160f,141f,14,Fog)
        }
        Keypad -> {
            val states=listOf("0","8","84","845","8.450","84.500","845.000")
            val phase=t*6
            val i=phase.toInt().coerceAtMost(5)
            val h=(phase-i).ease()
            label("Nominal",160f,62f,14,Fog)
            val prev=states[i]
            val next=states[i+1]
            val w=mix(prev.length.toFloat(),next.length.toFloat(),h)
            val x=165-10*w
            label("Rp",x-18,108f,21,Fog)
            g.clipRect(x,84f,300f,132f){
                soft(x,76f,180f,64f,1.3f*h.pulse()){
                    txt(prev,x+4,108-22*h,32,Paper,1-h)
                    txt(next,x+4,130-22*h,32,Paper,h)
                }
            }
            rect(163+9*w,91f,2f,34f,1f,Mint)
            repeat(6){j->dot(125+j*14f,158f,3f,if(j<phase)Mint else Tile)}
        }
        Swipe -> {
            val k=if(u.force>0)u.x else q
            rect(173f,86f,117f,44f,13f,Coral)
            label("Hapus",253f+9*(1-k),108f,14,Ink,k)
            row(108f,"Makan","Rp35.000",Paper,30-74*k)
        }
        Transfer -> {
            val p=t.part(.13f,.86f)
            val x=74+172*symmetric.transform(p)
            val y=108-54*p.pulse()
            repeat(2){i->
                val xx=74+172f*i
                val k=if(i==0)t.part(0f,.29f) else t.part(.76f,1f)
                dot(xx,108f,32f*(1+.12f*k.pulse()),Tile)
                label(if(i==0)"Kas" else "Bank",xx,108f,14)
                label(if(i==0)if(k>.5f)"Rp90.000" else "Rp100.000" else if(k>.5f)"Rp60.000" else "Rp50.000",xx,164f,15)
            }
            repeat(5){i->
                val a=(p-i*.03f).unit()
                dot(74+172*symmetric.transform(a),108-54*a.pulse(),(6-i)*p.pulse(),Mint,.7f)
            }
            dot(x,y,16*p.pulse(),Mint)
            label("Rp",x,y,12,Ink,p.pulse())
            sparkle(246f,108f,t.part(.75f,1f),51f,Mint)
        }
        else -> error(c)
    }
}
