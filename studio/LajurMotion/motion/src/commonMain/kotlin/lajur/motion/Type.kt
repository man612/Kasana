package lajur.motion
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import lajur.motion.Cue.*

internal fun Stage.type(c:Cue) {
    when(c){
        Pop,Reel,Quiet -> {
            label("Saldo tersedia",160f,67f,13,Fog)
            val old="12.480.195"
            val new="12.480.620"
            txt("Rp",36f,114f,19,Fog)
            old.forEachIndexed { i,v ->
                val x=81f+i*21f
                if(v==new[i])label(v.toString(),x,110f,34)
                else when(c){
                    Pop -> {
                        val ms=t*730-(i-7)*40
                        val exit=ms.part(0f,155f)
                        val p=ms.part(50f,650f)
                        val rise=when {
                            p<.16f -> -.14f*p/.16f
                            p<.5f -> mix(-.14f,1.22f,smooth(p.part(.16f,.5f)))
                            else-> 1+.22f*(1-p.part(.5f,1f)).let{it*it}*cos((p-.5f)*10)
                        }
                        soft(x-21,56f,42f,108f,2.6f*exit.pulse()){
                            label("$v",x,110-18*exit,34,Paper,1-exit)
                        }
                        val y=110+18*(1-rise)
                        soft(x-21,54f,42f,109f,3.6f*(1-p.part(.1f,.56f))){
                            scaleAt(x,y,.70f+.3f*p.pop()){label(new[i].toString(),x,y,34,Paper,p.part(.02f,.38f))}
                        }
                    }
                    Quiet -> {
                        val step=if(new[i]>v)4.76f else -4.76f
                        soft(x-15,78f,30f,64f,1.43f*q){
                            label("$v",x,110-step*q,34,Paper,1-q)
                        }
                        soft(x-15,78f,30f,64f,1.43f*(1-q)){
                            label(new[i].toString(),x,110+step*(1-q),34,Paper,q)
                        }
                    }
                    else -> {
                        val delta=(new[i]-v+10)%10
                        val ms=t*1970-(i-7)*90
                        val reel=ms.part(100f,100f+delta*130)
                        val finish=ms.part(100f+delta*130,840f+delta*130)
                        val phase=delta*reel-.11f*ms.part(0f,100f).pulse()+.23f*sin(finish*10)*(1-finish).pow(3)
                        g.clipRect(x-11,86f,x+11,134f){
                            for(k in floor(phase).toInt()-1..floor(phase).toInt()+2){
                                val d=k-phase
                                if(abs(d)<1.25f)scale(1f,max(.2f,1-.64f*abs(d)),Offset(x,110+32*d)){
                                    label(((v.digitToInt()+k+10)%10).toString(),x,110+32*d,34,Paper,1-.79f*abs(d))
                                }
                            }
                        }
                    }
                }
            }
        }
        Status -> {
            dot(80f,108f,5f,lerp(Fog,Mint,s))
            soft(84f,77f,195f,66f,2*s.pulse()){
                label("Mengirim dana",169f,108-4*s,18,Fog,1-s)
                label("Dana terkirim",169f,112-4*s,18,Paper,s)
            }
        }
        Clear -> {
            rect(23f,82f,274f,52f,18f)
            listOf("Kopi","pagi","di","Jogja").forEachIndexed{i,w->
                val h=(t*1000).part(i*110f,400+i*110f)
                val x=listOf(43f,87f,128f,149f)[i]
                soft(x-7,75f,68f,59f,h*3){txt(w,x,108-12*h.ease(),16,Paper,1-h)}
            }
            txt("Cari transaksi",43f,108f,16,Fog,t.part(.6f,1f))
            dot(272f,108f,11f,Fog,1-q)
            label("×",272f,107f,16,Ink,1-q)
        }
        Reveal -> {
            listOf("Anggaran Desember","Rp3.240.000 tersisa").forEachIndexed{i,v->
                val k=(540*t).part(i*40f,500+i*40f).ease()
                soft(16f,60+i*33f,286f,54f,3*(1-k)){
                    txt(v,34f,86+i*33f+12*(1-k),if(i==0)16 else 24,if(i==0)Fog else Paper,k)
                }
            }
        }
        Shimmer -> label("Menyusun laporan",160f,108f,23,brush=glint(t))
        Thinking -> {
            val swap=t.part(.455f,.492f)
            label("Memeriksa struk",160f,108-6*swap,19,a=1-swap,brush=glint(t*2.2f))
            label("Mencocokkan total",160f,114-6*swap,19,a=swap,brush=glint((t-.5f)*2.2f))
            repeat(3){dot(148+it*12f,137f,2.6f,Mint,.55f+.45f*cos(26*t-it*1.1f))}
        }
        Reason -> {
            val offset=t.part(.31f,.5f).ease()+t.part(.81f,1f).ease()
            g.clipRect(18f,74f,301f,142f){
                listOf("Merangkum mutasi","Memisahkan transfer","Menghitung pengeluaran","Menyusun ringkasan").forEachIndexed{i,v->
                    val y=93+i*30-offset*30
                    dot(47f,y,3f,if(i<=offset+.5f)Mint else Fog)
                    txt(v,62f,y,16,Paper,(1-abs(y-108)/49).unit())
                }
            }
        }
        Stream -> {
            val words=listOf("Belanja","minggu","ini","turun","dua","belas","persen.")
            val xs=listOf(39,114,188,215,39,83,142)
            words.forEachIndexed{i,v->
                val k=(t*950).part(i*60f,i*60+350f)
                val x=xs[i].toFloat()
                val y=if(i<4)93f else 121f
                soft(x-5,y-20,96f,45f,2*(1-k)){txt(v,x,y+3*(1-k),17,if(i>=4)Mint else Paper,k.ease())}
            }
        }
        Label -> {
            rect(32f,72f,256f,60f,15f,lerp(Tile,Mint,q),edge=1+q)
            g.scale(1-.24f*q,1-.24f*q,Offset(49f,102-14*q)){txt("Catatan",49f,102-14*q,16,lerp(Fog,Mint,q))}
            txt("Sarapan",49f,113f,16,Paper,q)
            line(123f,106f,123f,121f,1.4f,Mint,q)
            txt("Opsional",37f,150-3*q,12,Fog,1-q)
            txt("7 dari 60 karakter",37f,153-3*q,12,Fog,q)
        }
        else -> error(c)
    }
}
internal fun smooth(v:Float)=v*v*(3-2*v)
