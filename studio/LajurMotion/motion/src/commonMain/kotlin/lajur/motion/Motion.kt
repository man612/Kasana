package lajur.motion

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*

import kotlin.math.*

enum class Family(val title:String) {
 Money("Nominal"), Surface("Permukaan"), Control("Kontrol"), Text("Teks"), Feed("Daftar"), Feedback("Respons"), Extra("Khas Lajur")
}
enum class Cue(val title:String,val group:Family,val ms:Int,val closeMs:Int=ms,val action:String="Ketuk untuk mengubah",val replayOnly:Boolean=false) {
 Expand("Kartu lebar",Family.Surface,300),
 Pop("Digit memantul",Family.Money,730),
 Badge("Notifikasi",Family.Feedback,500,180),
 Status("Pergantian status",Family.Text,150),
 Menu("Menu dari tombol",Family.Surface,250,150),
 Dialog("Konfirmasi",Family.Surface,250,150),
 Panel("Panel rincian",Family.Surface,400,350),
 Page("Pindah halaman",Family.Surface,250),
 Icon("Pergantian ikon",Family.Control,250),
 Success("Transaksi berhasil",Family.Feedback,500),
 People("Anggota bersama",Family.Feed,320,320,"Geser di atas inisial"),
 Error("Koreksi nominal",Family.Feedback,3400,3400,"Ketuk untuk validasi",true),
 Clear("Hapus per kata",Family.Text,1000),
 Skeleton("Dari kerangka ke isi",Family.Feed,1400),
 Reveal("Teks bertahap",Family.Text,540),
 Tabs("Tab bergeser",Family.Control,250,250,"Pilih tab"),
 Shimmer("Sorot teks",Family.Text,2000,2000,"Ketuk untuk menyapu",true),
 Tip("Petunjuk grafik",Family.Surface,2120,160,"Usap antarbatang, lalu lepas untuk memilih",true),
 Tilt("Perspektif kartu",Family.Surface,1600,1000,"Geser untuk memiringkan",true),
 Transform("Tombol menjadi menu",Family.Surface,350,250),
 Fold("Rincian lipat",Family.Feed,250),
 Toast("Pesan singkat",Family.Feedback,350,250),
 Heart("Favorit",Family.Feedback,600,180),
 Link("Panah tautan",Family.Control,350),
 Check("Centang bergaris",Family.Control,350,150),
 Reel("Rol angka",Family.Money,1970),
 Quiet("Koreksi digit",Family.Money,455),
 Switch("Sakelar lentur",Family.Control,350),
 Thinking("Tahap pemrosesan",Family.Text,4400,4400,"Ketuk untuk memulai",true),
 Reason("Analisis berjalan",Family.Text,2680,2680,"Ketuk untuk mengulang",true),
 Stream("Kata mengalir",Family.Text,950),
 Matrix("Gelombang titik",Family.Feedback,1200,1200,"Ketuk untuk satu siklus",true),
 Stack("Pesan bertumpuk",Family.Feedback,650,420),
 Reorder("Pindah prioritas",Family.Feed,260,260,"Seret baris ke posisi baru"),
 Magnet("Penggeser magnet",Family.Control,380,380,"Seret lalu lepas"),
 Press("Tekanan tombol",Family.Control,230,150,"Tekan dan tahan",true),
 Loading("Simpan dan selesai",Family.Feedback,1350,1350,"Ketuk untuk simulasi",true),
 Focus("Fokus kontrol",Family.Control,160,160,"Pilih kolom atau gunakan Tab"),
 Label("Label mengambang",Family.Text,200),
 Radio("Pilihan tunggal",Family.Control,180,180,"Pilih periode"),
 Sheet("Lembar bawah",Family.Surface,400,250,"Seret ke bawah untuk menutup"),
 Progress("Progres bertahap",Family.Feedback,2200,2200,"Ketuk untuk simulasi",true),
 Spin("Cincin proses",Family.Feedback,1650,1650,"Ketuk untuk memulai",true),
 Chip("Filter dinamis",Family.Feed,420,380,"Ketuk Kas atau seret turun dan naik"),
 Row("Sisip transaksi",Family.Feed,1200,350),
 Carousel("Geser rekening",Family.Feed,400,400,"Geser kartu lalu lepas"),
 Pager("Nomor halaman",Family.Control,250,250,"Pilih halaman"),
 Upload("Unggah struk",Family.Feedback,1800,1800,"Simulasi tanpa berkas",true),
 Stars("Beri nilai",Family.Control,1160,1160,"Ketuk bintang"),
 Copy("Salin kode",Family.Feedback,1650,1650,"Simulasi tanpa clipboard",true),
 Sort("Urut nominal",Family.Feed,300),
 Privacy("Lindungi saldo",Family.Extra,320),
 Chart("Kurva arus kas",Family.Extra,710,440,"Seret sepanjang kurva"),
 Budget("Batas anggaran",Family.Extra,640),
 Keypad("Ketik rupiah",Family.Extra,1250,1250,"Ketuk untuk simulasi",true),
 Swipe("Usap transaksi",Family.Extra,360,300,"Usap ke kiri atau kanan"),
 Transfer("Pindah dana",Family.Extra,940)
}

internal fun Float.unit() = coerceIn(0f,1f)
internal fun Float.part(a:Float,b:Float)=((this-a)/(b-a)).unit()
internal val decel = CubicBezierEasing(.22f,1f,.36f,1f)
internal val symmetric = CubicBezierEasing(.42f,0f,.58f,1f)
internal fun Float.ease()=decel.transform(unit())
internal fun Float.pop():Float = if(this<=0f||this>=1f) unit() else 1f-exp(-6f*this)*cos(9f*this)
internal fun Float.pulse() = sin(unit()*PI.toFloat())
internal fun mix(a:Float,b:Float,p:Float) = a+(b-a)*p

/** A reversible clock. Read its value from a draw or graphicsLayer block. */
@Stable class MotionClock(initial:Float=0f) {
    private val playhead=Animatable(initial)
    val progress get()=playhead.value
    val running get()=playhead.isRunning
    suspend fun seek(position:Float)=playhead.snapTo(position.unit())
    suspend fun run(cue:Cue,forward:Boolean=true,speed:Float=1f,replay:Boolean=false){
        require(speed>0f && speed.isFinite())
        if(replay)seek(if(forward)0f else 1f)
        val end=if(forward)1f else 0f
        val time=(if(forward)cue.ms else cue.closeMs)*abs(end-progress)/speed
        playhead.animateTo(end,tween(time.roundToInt().coerceAtLeast(1),easing=LinearEasing))
    }
}
@Composable fun rememberMotionClock()=remember{MotionClock()}

/** Data-independent transforms usable with actual Compose content. */
data class Pose(val opacity:Float=1f,val scale:Float=1f,val yDp:Float=0f,
                val xDp:Float=0f,val angle:Float=0f,val blurDp:Float=0f)
fun Cue.pose(at:Float):Pose {
    val t=at.unit()
    val q=t.ease()
    val s=symmetric.transform(t)
    return when(this) {
        Cue.Icon -> Pose(s,.25f+.75f*s,blurDp=2*(1-s))
        Cue.Dialog -> Pose(q,.94f+.06f*q)
        Cue.Menu -> Pose(q,.92f+.08f*q,-5*(1-q))
        Cue.Toast -> Pose(q,.94f+.06f*q,22*(1-q),blurDp=2*(1-q))
        Cue.Badge -> Pose(t.part(0f,.8f),.35f+.65f*t.pop(),9*(1-q),-9*(1-q),blurDp=2*(1-q))
        Cue.Status -> Pose(s,yDp=4*(1-s),blurDp=2*(1-s))
        Cue.Reveal -> Pose(q,yDp=12*(1-q),blurDp=3*(1-q))
        Cue.Panel -> Pose(q,yDp=92*(1-q),blurDp=2*(1-q))
        Cue.Chip -> Pose(q,.74f+.26f*q,blurDp=3*(1-q))
        Cue.Page -> Pose(s,xDp=8*(1-q),blurDp=3*(1-s))
        Cue.Success -> Pose(q,.68f+.32f*t.pop(),-40*t.pulse()*(1-q),angle=80*(1-q),blurDp=3*(1-q))
        else -> error("Use the component timeline for $name")
    }
}
fun Modifier.motionPose(cue:Cue, progress:()->Float,blur:Boolean=true)=graphicsLayer {
    val a=cue.pose(progress())
    alpha=a.opacity
    scaleX=a.scale
    scaleY=a.scale
    translationX=a.xDp*density
    translationY=a.yDp*density
    rotationZ=a.angle
    val r=a.blurDp*density
    renderEffect=if(blur && r>.35f) BlurEffect(r,r,TileMode.Decal) else null
}
