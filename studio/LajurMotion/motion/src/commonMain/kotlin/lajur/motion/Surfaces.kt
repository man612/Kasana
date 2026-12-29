package lajur.motion
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import lajur.motion.Cue.*

internal fun Stage.surface(c:Cue){
    when(c){
        Expand -> {
            val w=166+114*q
            val x=160-w/2
            rect(x,60-24*q,w,96+48*q,22f,Paper)
            txt("Saldo harian",x+18,90-24*q,13,Ink)
            txt("Rp845.000",x+18,120-24*q,22,Ink)
            g.clipRect(x,110f,x+w,156+24*q){
                repeat(18){i->
                    val h=(19+12*sin(i*1.4f)+i*.8f)*q
                    rect(x+19+i*(w-36)/18,163-h,(w-36)/18-3,h,4f,Ink,q)
                }
            }
        }
        Menu,Transform -> {
            val m=c==Transform
            val h=if(m)t.pop() else q
            val w=if(m)116+95*h else 194f
            val x=if(m)160-w/2 else 257-w
            val top=if(m)86-48*h else 66f
            if(!m) {rect(146f,19f,111f,40f,18f,Paper);label("Urutkan",194f,39f,14,Ink);line(231f,37f,235f,41f,1.8f,Ink);line(235f,41f,239f,37f,1.8f,Ink)}
            scaleAt(if(m)160f else 257f,top,if(m)1f else .88f+.12f*q) {
                rect(x,top,w,if(m)44+96*h else 135f,18f,Tile,if(m)1f else q)
                if(m)label("Lainnya",160f,top+22,15,Paper,1-t.part(0f,.25f))
                g.clipRect(x,top,x+w,top+if(m)44+96*h else 135f){
                    listOf("Paling baru","Nominal tertinggi","Nama transaksi").forEachIndexed{i,v->
                        val k=t.part(if(m).23f else 0f,.72f+i*.14f)
                        txt(v,x+17,top+25+i*42+5*(1-k),14,Paper,k)
                        if(i<2)line(x+17,top+46+i*42,x+w-17,top+46+i*42,1f,Fog,k*.18f)
                    }
                    if(t>.35f) tick(x+w-24,top+25,t.part(.35f,1f),Mint,.8f)
                }
            }
        }
        Dialog,Sheet,Panel -> {
            row(55f,"Kebutuhan","Rp310.000")
            row(108f,"Jajan","Rp72.000",Sky)
            row(161f,"Transportasi","Rp40.000",Coral)
            val sheet=c==Sheet
            val panel=c==Panel
            val k=if(sheet && u.force>0)mix(q,1f-u.y.unit(),u.force) else q
            rect(-40f,-50f,400f,320f,0f,Color.Black,.54f*k)
            val y=if(sheet)224-153*k else if(panel)36+93*(1-k) else 40f
            val left=if(sheet)0f else 31f
            scaleAt(160f,y+68,if(sheet||panel)1f else .94f+.06f*k) {
                soft(16f,y-9,288f,165f,if(panel)2*(1-k) else 0f){
                    val a=if(sheet)1f else k
                    rect(left,y,320-2*left,if(sheet)230f else 138f,23f,Paper,a)
                    if(sheet) rect(143f,y+9,34f,4f,3f,Ink,.23f)
                    label(if(panel)"Rincian tagihan" else if(sheet)"Pilih rekening" else "Simpan catatan?",160f,y+34,19,Ink,a)
                    label(if(sheet)"Dompet utama" else "Rp72.000  ·  Jajan",160f,y+62,14,Ink,a*.65f)
                    rect(60f,y+85,200f,37f,19f,Ink,a)
                    label(if(sheet)"Gunakan" else "Selesai",160f,y+103,14,Paper,a)
                }
            }
        }
        Page -> {
            repeat(2){i->
                val a=if(i==0)1-s else s
                val x=38+8*(i-q)
                soft(16f,28f,290f,162f,3*(1-a)){
                    rect(x,37f,244f,142f,24f,if(i==0)Mint else Sky,a)
                    txt(if(i==0)"Ringkasan  →" else "←  Rincian",x+22,69f,15,Ink,a)
                    txt(if(i==0)"Rp845.000" else "Rp120.000",x+22,112f,26,Ink,a)
                    txt(if(i==0)"Saldo tersedia" else "Belanja bulan ini",x+22,145f,13,Ink,a*.75f)
                }
            }
        }
        Tip -> chartPicker()
        Tilt -> {
            val x=58+204*mix(.5f-.48f*cos(t*6.28f),u.x,u.force)
            val y=31+152*mix(.5f+.4f*sin(t*6.28f),u.y,u.force)
            rect(29f,27f,262f,162f,22f,Sky)
            g.drawRoundRect(Brush.radialGradient(listOf(Paper.copy(alpha=.83f),Color.Transparent),Offset(x,y),146f),Offset(29f,27f),Size(262f,162f),CornerRadius(22f))
            txt("Lajur",49f,57f,19,Ink)
            repeat(2){dot(248+it*13f,56f,12f,Ink,.78f)}
            txt("••••    ••••    2471",49f,126f,19,Ink)
            txt("REKENING UTAMA",49f,162f,11,Ink)
        }
        else -> error(c)
    }
}
