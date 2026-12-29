package lajur.motion
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import lajur.motion.Cue.*

internal fun Stage.feedback(c:Cue){
    when(c){
        Badge -> {
            rect(119f,73f,82f,70f,21f)
            rect(138f,93f,44f,30f,7f,Paper,edge=2.5f)
            line(140f,96f,160f,110f);line(160f,110f,180f,96f)
            val x=184+12*q
            val y=84-10*q
            soft(x-24,y-24,48f,48f,2*(1-q)){
                scaleAt(x,y,b){dot(x,y,16f,Ink,q);dot(x,y,13f,Coral,q);label("3",x,y,14,Ink,q)}
            }
        }
        Success -> {
            val k=t.part(.05f,.85f)
            val y=96-17*k.pulse()*(1-k)
            soft(100f,31f,120f,118f,3*(1-q)){
                scaleAt(160f,y,.55f+.45f*b){
                    spin(160f,y,80*(1-q)){
                        dot(160f,y,33f,lerp(Tile,Mint,q))
                        tick(160f,y,t.part(.26f,.92f),Ink,1.72f)
                    }
                }
            }
            label("Transaksi tersimpan",160f,157-7*q,15,Paper,q)
        }
        Cue.Error -> {
            val ms=t*3400
            val dx=when {
                ms<160 -> 6*sin(ms*PI.toFloat()/80)
                ms<280 -> 4*sin((ms-160)*PI.toFloat()/60)
                else -> 0f
            }
            val k=ms.part(0f,120f)*(1-ms.part(3110f,3400f))
            rect(39+dx,71f,242f,56f,16f,lerp(Fog,Coral,k),edge=1.6f)
            txt("Rp0",58+dx,99f,21)
            txt("Masukkan nominal di atas nol",43f,151-6*k,13,Coral,k)
        }
        Toast -> {
            row(66f,"Makan siang","Rp24.000",Sky)
            row(120f,"Air mineral","Rp4.000",Paper)
            val y=179+24*(1-q)
            soft(18f,y-31,284f,64f,3*(1-q)){
                scaleAt(160f,y,.92f+.08f*q){
                    rect(29f,y-22,262f,44f,22f,Paper,q)
                    txt("Dipindah ke arsip",49f,y,14,Ink,q)
                    label("Urungkan",273f,y,13,Ink,q,1)
                }
            }
        }
        Heart -> {
            val path=Path().apply{
                moveTo(160f,136f);cubicTo(75f,77f,146f,60f,160f,91f)
                cubicTo(174f,60f,245f,77f,160f,136f);close()
            }
            val k=t.part(0f,.22f)
            scaleAt(160f,108f,1-.15f*k.pulse()+.26f*t.part(.13f,.78f).pulse()){
                g.drawPath(path,lerp(Fog,Coral,k),style=Stroke(3f))
                g.clipRect(100f,140-70*q,220f,140f){g.drawPath(path,Coral)}
            }
            sparkle(160f,108f,t.part(.10f,1f),69f,Coral,11)
            sparkle(160f,108f,t.part(.20f,.93f),55f,Paper,9)
        }
        Matrix -> repeat(11){i->repeat(7){j->
            val radius=hypot(i-5f,j-3f)
            val k=(.5f+.5f*cos(2*PI.toFloat()*t-radius*1.13f)).pow(3)
            dot(65+19f*i,51+19f*j,2+4*k,lerp(Tile,Mint,k))
        }}
        Stack -> {
            for(i in 2 downTo 0){
                val k=t.part((2-i)*.095f,.79f+(2-i)*.105f).ease()
                val y=99+i*10+25*(1-k)
                scaleAt(160f,y,1-.065f*i-.12f*(1-k)){
                    rect(38f,y-32,244f,64f,18f,listOf(Paper,Sky,Mint)[i],k)
                    if(i==0){
                        dot(68f,y,16f,Ink,k)
                        if(k>.4f)tick(68f,y,k,Mint,.8f)
                        txt("3 transaksi baru",96f,y-8,15,Ink,k)
                        txt("Buku pribadi",96f,y+12,12,Ink,.67f*k)
                    }
                }
            }
        }
        Loading -> {
            val p=t.part(.69f,.88f)
            rect(65f,83f,190f,50f,25f,lerp(Paper,Mint,p))
            label("Simpan",160f,108-8*q,16,Ink,1-t.part(0f,.14f))
            arc(160f,108f,10f,720*t,226f,2.5f,Ink,t.part(.04f,.21f)*(1-p))
            scaleAt(160f,108f,p.pop()){tick(160f,108f,t.part(.76f,1f),Ink,1.3f)}
        }
        Progress -> {
            val sweep=t.part(0f,.636f)
            val z=t.part(.636f,1f)
            rect(42f,104f,236f,9f,5f)
            g.clipRect(42f,104f,278f,113f){
                rect(-20+303*sweep,104f,66f,9f,5f,Sky,1-z)
                repeat(5){i->rect(42+i*47.6f,104f,45.6f*z.part(i*.18f,i*.18f+.28f).ease(),9f,5f,Mint)}
            }
            label(if(z>0)"Menyimpan" else "Menyiapkan",160f,76f,15)
            label(if(z>0)"${(z*100).roundToInt()}%" else "•••",160f,141f,14,Fog)
        }
        Spin -> {
            arc(160f,108f,29f,0f,360f,5f,Tile)
            val k=.5f-.5f*cos(4*PI.toFloat()*t)
            arc(160f,108f,29f,1080*t-90-124*k,45+240*k,5f,Mint,.65f+.35f*k)
        }
        Upload -> {
            val f=t.part(0f,.23f).pop()
            val k=t.part(.22f,.887f)
            val done=t.part(.86f,1f)
            rect(42f,59f,236f,113f,19f,Tile)
            val y=30+46*f
            spin(160f,y,-12*(1-f)){
                rect(139f,y-26,42f,52f,5f,Paper)
                repeat(3){line(148f,y-10+it*9,172f-it*4,y-10+it*9,2f,Ink)}
            }
            label(if(done>.5f)"Struk tersimpan" else "Struk belanja",160f,126f,15)
            rect(67f,147f,186f,5f,3f,Ink)
            rect(67f,147f,k*186,5f,3f,Mint)
            dot(181f,91f,12*done);tick(181f,91f,done,Ink,.75f)
        }
        Copy -> {
            val k=t.part(0f,.13f)*(1-t.part(.87f,1f))
            rect(53f,78f,214f,60f,19f)
            txt("LJR–2438",77f,108f,18)
            soft(194f,80f,64f,56f,2.5f*k.pulse()){
                spin(225f,108f,-18*k){
                    rect(211f,95f,18f,21f,4f,Fog,1-k,2f)
                    rect(218f,101f,18f,21f,4f,Tile,1-k)
                    rect(218f,101f,18f,21f,4f,Paper,1-k,2f)
                }
                tick(225f,108f,k,Mint,1.2f)
            }
            label("Tersalin",160f,162-7*k,13,Mint,k)
        }
        else -> error(c)
    }
}
