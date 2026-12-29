package lajur.samples

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import lajur.kit.*
import kotlin.math.*

class Example(val api:String,val instruction:String)
val examples=listOf(
    Example("LajurExpand","Ketuk kartu untuk mengubah lebar dan rincian."),
    Example("LajurPopNumber","Ketuk nominal untuk melewati batas satu juta."),
    Example("LajurBadge","Ketuk kotak masuk untuk membaca atau menerima pesan."),
    Example("LajurStatus","Ketuk untuk mengganti status pengiriman."),
    Example("LajurMenu","Buka menu lalu pilih satu tindakan."),
    Example("LajurDialog","Buka konfirmasi. Terima atau ketuk area luar."),
    Example("LajurPanel","Ketuk untuk menampilkan atau menutup panel."),
    Example("LajurPage","Ketuk halaman untuk maju dan kembali."),
    Example("LajurIconToggle","Ketuk untuk menukar ikon."),
    Example("LajurSuccess","Ketuk tanda untuk menampilkan konfirmasi."),
    Example("LajurPeople","Geser antaranggota lalu lepas untuk memilih."),
    Example("LajurValidation","Ketuk untuk menguji pesan kesalahan dan pemulihan."),
    Example("LajurClearField","Hapus pencarian dengan × lalu ketik ulang."),
    Example("LajurSkeleton","Ketuk untuk beralih dari pemuatan ke data."),
    Example("LajurReveal","Ketuk untuk menampilkan kedua baris bertahap."),
    Example("LajurTabs","Pilih salah satu periode."),
    Example("LajurShimmer","Ketuk teks untuk memulai atau menghentikan sorotan."),
    Example("LajurChartPicker","Usap batang, balik arah, lalu lepas pada hari pilihan."),
    Example("LajurTilt","Geser pada kartu lalu lepas agar kembali rata."),
    Example("LajurTransformMenu","Buka pilihan dari tombol dan pilih tindakan."),
    Example("LajurFold","Ketuk judul untuk membuka atau melipat rincian."),
    Example("LajurToast","Ketuk Urungkan atau tampilkan kembali."),
    Example("LajurHeart","Ketuk untuk menambah atau membatalkan favorit."),
    Example("LajurLink","Ketuk tautan untuk membuka atau menutup rincian."),
    Example("LajurCheck","Ketuk kotak atau labelnya."),
    Example("LajurReel","Ketuk untuk menggulir masing-masing digit."),
    Example("LajurQuietNumber","Ketuk untuk mengoreksi digit terakhir."),
    Example("LajurSwitch","Ketuk sakelar atau labelnya."),
    Example("LajurThinking","Ketuk untuk berpindah tahap proses."),
    Example("LajurSteps","Ketuk untuk maju ke langkah berikutnya."),
    Example("LajurStream","Ketuk untuk menambah atau mengurangi teks."),
    Example("LajurMatrix","Ketuk untuk mengaktifkan atau menghentikan gelombang."),
    Example("LajurStack","Ketuk tumpukan untuk membuka semua pesan."),
    Example("LajurReorder","Seret baris ke prioritas baru, lalu lepas."),
    Example("LajurSlider","Geser cepat atau ketuk salah satu titik."),
    Example("LajurButton","Tekan dan tahan. Keluar dari tombol untuk batal."),
    Example("LajurLoadingButton","Ketuk simpan dan tunggu hingga selesai."),
    Example("LajurFocusGroup","Pilih kontrol atau gunakan tombol Tab."),
    Example("LajurFloatingField","Fokuskan kolom dan ketik catatan."),
    Example("LajurRadio","Pilih periode pembayaran."),
    Example("LajurSheet","Seret pegangan ke bawah atau ke atas."),
    Example("LajurProgress","Ketuk untuk memperbarui progres tiap tahap."),
    Example("LajurSpinner","Ketuk cincin untuk memulai atau menghentikan."),
    Example("LajurFilter","Ketuk Kas atau seret vertikal untuk memindahkannya."),
    Example("LajurRows","Ketuk Sisip untuk memasukkan atau melepas transaksi."),
    Example("LajurCarousel","Geser kartu ke kiri atau kanan."),
    Example("LajurPager","Pilih nomor halaman."),
    Example("LajurUpload","Ketuk dokumen untuk mensimulasikan tahap unggah."),
    Example("LajurStars","Ketuk bintang untuk menentukan nilai."),
    Example("LajurCopy","Ketuk untuk simulasi salin tanpa menulis clipboard."),
    Example("LajurSort","Ketuk judul untuk membalik urutan nominal."),
    Example("LajurPrivacy","Sembunyikan nominal dan tampilkan lagi."),
    Example("LajurLineChart","Usap garis untuk memilih pengamatan."),
    Example("LajurBudget","Ketuk untuk melewati ambang peringatan."),
    Example("LajurRupiahField","Ketik digit rupiah. Pemisah muncul di atas input."),
    Example("LajurSwipe","Usap ke kiri, lalu ketuk Hapus atau usap kembali."),
    Example("LajurTransfer","Ketuk untuk memindahkan token antarposisi.")
)

/** All data, state and business simulations are owned by this consumer, not the component kit. */
@Stable class ExampleState(val id:Int) {
    var n by mutableIntStateOf(if(id==41 || id==44)1 else 0)
    var text by mutableStateOf(if(id==13)"Kopi pagi di Jogja" else "")
    var order by mutableStateOf(listOf(0,1,2))
    var touching by mutableStateOf(false)
    var peak by mutableFloatStateOf(0f)
    var focused by mutableStateOf(false)
    var preview by mutableFloatStateOf(0f)
    var moves by mutableIntStateOf(0)
    val active get()=n!=0
    fun set(flag:Boolean) { n=if(flag)1 else 0 }
    fun toggle()=set(!active)
    fun move(i:Int,j:Int) {
        order=order.toMutableList().apply { add(j,removeAt(i)) }
        moves++
    }
}

private val mint=Color(0xffbff58c)
private val white=Color(0xfff3f5ef)
private val dim=Color(0xffb7c2bb)
private val muted=Color(0xff2c322f)
private val ink=Color(0xff121613)
private val rounded=RoundedCornerShape(16.dp)
private val big=TextStyle(color=white,fontSize=29.sp,fontWeight=FontWeight.Bold)
private val balances=listOf(240000L,120000L,64000L)
private val titles=listOf("Belanja","Transportasi","Hiburan")
private val counts=listOf(37000L,51000L,65000L,79000L,36000L,50000L,64000L)
private val days=listOf("Sen","Sel","Rab","Kam","Jum","Sab","Min")
private val colors=listOf(mint,Color(0xffb5ceff),Color(0xffffb5a3))

@Composable private fun TextLine(t:String,c:Color=white,size:Int=16,mod:Modifier=Modifier) {
    BasicText(t,mod,style=TextStyle(color=c,fontWeight=FontWeight.Medium,fontSize=size.sp))
}
@Composable private fun Action(title:String,onTap:()->Unit) {
    LajurButton(onTap) { TextLine(title,ink) }
}
@Composable private fun Tile(i:Int) {
    Row(Modifier.fillMaxWidth().height(50.dp).background(muted,rounded).padding(horizontal=14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        TextLine(titles[i],size=14)
        TextLine("Rp"+groupedNumber(balances[i]),colors[i],14)
    }
}
@Composable private fun SampleCard(name:String,color:Color,amount:Long) {
    Column(Modifier.fillMaxWidth().height(144.dp).background(color,rounded).padding(18.dp),
        verticalArrangement=Arrangement.SpaceBetween) {
        TextLine(name,ink,16)
        TextLine("Rp"+groupedNumber(amount),ink,24)
        TextLine("••••    2471",ink,14)
    }
}

@Composable fun ExamplePane(
    state:ExampleState, modifier:Modifier=Modifier, popupTarget:@Composable ()->Modifier={Modifier}
) = key(state) {
    val n=state.n
    val on=state.active
    val amount=if(on)1000000L else 999000L
    val full=Modifier.fillMaxWidth()
    val tap=Modifier.lajurClick(onClick=state::toggle).heightIn(min=56.dp)
    val mid=Alignment.Center
    val choose:(Int)->Unit={state.n=it}
    val options:@Composable ColumnScope.()->Unit={
        listOf("Terbaru","Terbesar","Terkecil").forEachIndexed { i,caption ->
            Box((if(i==0 && state.id==5)popupTarget() else Modifier).width(184.dp).height(48.dp).lajurClick { state.text=caption;state.n=0 },contentAlignment=mid) {
                TextLine(caption,if(i==0)mint else white)
            }
        }
    }
    Box(modifier,contentAlignment=mid) {
        when(state.id) {
            1 -> LajurExpand(on,state::set) { expanded ->
                Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    TextLine("Saldo harian",dim,14)
                    TextLine("Rp845.000",mint,23)
                    if(expanded)TextLine("3 transaksi hari ini")
                }
            }
            2 -> LajurPopNumber(amount,tap,big,"Rp")
            3 -> LajurBadge(if(on)0 else 3,tap) { TextLine("Kotak masuk",mod=Modifier.background(muted,rounded).padding(18.dp)) }
            4 -> LajurStatus(if(on)"✓   Dana terkirim" else "Mengirim dana…",tap)
            5 -> LajurMenu(on,state::set,anchor={
                TextLine(state.text.ifEmpty { "Urutkan  ⌄" },mint,17,Modifier.background(muted,rounded).padding(16.dp))
            }) { options() }
            6 -> {
                Action(if(state.text.isEmpty())"Konfirmasi" else "Tersimpan",state::toggle)
                LajurDialog(on,{state.n=0}) {
                    TextLine("Simpan catatan?",size=20)
                    TextLine("Dompet utama  ·  Rp72.000",dim,14)
                    Box(popupTarget()) { Action("Simpan") { state.text="ok";state.n=0 } }
                }
            }
            7 -> Column(tap.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
                TextLine(if(on)"Tutup panel" else "Buka rincian",mint,17,Modifier.padding(16.dp))
                LajurPanel(on) { Tile(1) }
            }
            8 -> LajurPage(n,tap) { i -> SampleCard(if(i==0)"Rekening" else "Dompet",colors[i],balances[i]) }
            9 -> LajurIconToggle(on,state::set,"Ganti ikon") { TextLine(if(it)"✓" else "+",mint,26) }
            10 -> LajurSuccess(on,if(on)"Transaksi tersimpan" else "Konfirmasi transaksi",tap)
            11 -> LajurPeople(listOf("YS","NA","RI","FA","DI"),n,choose,"Pilih anggota",full) { text,k ->
                Box(Modifier.size(46.dp).background(lerp(muted,mint,k),CircleShape),contentAlignment=mid) {
                    TextLine(text,if(k>.45f)ink else white,14)
                }
            }
            12 -> LajurValidation(if(on)"Masukkan nominal di atas nol" else null,tap) { TextLine("Rp0",size=22,mod=full) }
            13 -> LajurClearField(state.text,{state.text=it},"Cari transaksi",full)
            14 -> LajurSkeleton(!on,tap) { Column(verticalArrangement=Arrangement.spacedBy(8.dp)) { repeat(3){Tile(it)} } }
            15 -> Column(tap.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
                TextLine("Anggaran bulan ini",mint,15,Modifier.padding(12.dp))
                LajurReveal(listOf("Rp3.240.000 tersisa","12 hari menuju target"),on)
            }
            16 -> LajurTabs(listOf("Harian","Pekan","Bulan"),n,choose,full)
            17 -> LajurShimmer("Menyusun laporan",on,tap.padding(12.dp))
            18 -> LajurChartPicker(counts,n,choose,full,prefix="Rp",axis={days[it]})
            19 -> LajurTilt(full,onPosition={pt ->
                state.touching=pt!=null
                if(pt!=null) state.peak=max(state.peak,pt.getDistance())
            }) { SampleCard("Lajur",mint,845000) }
            20 -> LajurTransformMenu(on,state::set,trigger={
                TextLine(if(it)"Tutup  ×" else state.text.ifEmpty { "Lainnya  +" },mint)
            },items=options)
            21 -> LajurFold(on,state::set,full,header={TextLine("Rincian pengeluaran")}) { Tile(2) }
            22 -> Box(contentAlignment=mid) {
                if(on) Action("Arsipkan",state::toggle)
                LajurToast(!on,"Diarsipkan","Urungkan",state::toggle,full)
            }
            23 -> LajurHeart(on,state::set,"Favorit")
            24 -> Column(horizontalAlignment=Alignment.CenterHorizontally) {
                LajurLink("Lihat rincian",state::toggle)
                LajurPanel(on) {Tile(0)}
            }
            25 -> LajurCheck(on,state::set,"Ingat pilihan saya")
            26 -> LajurReel(if(on)9723500 else 1276000,tap,big,"Rp")
            27 -> LajurQuietNumber(if(on)845009 else 845000,tap,big,"Rp")
            28 -> LajurSwitch(on,state::set,"Notifikasi")
            29 -> LajurThinking(if(on)"Mencocokkan total" else "Memeriksa struk",true,tap)
            30 -> LajurSteps(listOf("Merangkum mutasi","Memisahkan transfer","Menghitung pengeluaran","Menyusun ringkasan"),
                n,Modifier.lajurClick {state.n=(n+1)%4}.padding(12.dp))
            31 -> LajurStream(if(on)"Belanja minggu ini turun dua belas persen." else "Belanja minggu ini",
                tap.padding(12.dp))
            32 -> LajurMatrix(on,"Gelombang titik",tap)
            33 -> LajurStack(state.order,on,state::set,full,keyOf={it}) {Tile(it)}
            34 -> LajurReorder(state.order,{it},state::move,full) {Tile(it)}
            35 -> Column(horizontalAlignment=Alignment.CenterHorizontally) {
                TextLine("${(state.preview*100).roundToInt()}%",mint,19)
                LajurSlider(n/4f,4,{state.n=(it*4).roundToInt()},"Persentase",full,onPreview={state.preview=it})
            }
            36 -> Action(if(n==0)"Catat transaksi" else "Tercatat  ·  $n") {state.n++}
            37 -> {
                LaunchedEffect(n){if(n==1){delay(650);state.n=2}}
                LajurLoadingButton(listOf(Feedback.Idle,Feedback.Working,Feedback.Success)[n],
                    listOf("Simpan","Menyimpan","Tersimpan")[n],{state.n=if(n==2)0 else 1})
            }
            38 -> LajurFocusGroup(listOf("Nama","Nominal"),n,choose)
            39 -> LajurFloatingField(state.text,{state.text=it},"Catatan",full,onFocus={state.focused=it})
            40 -> LajurRadio(listOf("Bulanan","Tahunan"),n,choose,full)
            41 -> LajurSheet(on,state::set,Modifier.fillMaxWidth().height(198.dp)) {
                TextLine("Pilih rekening",mint,18,Modifier.padding(8.dp))
                Tile(0)
            }
            42 -> LajurProgress(if(n==0)null else n/5f,if(n==0)"Menyiapkan…" else "Menyimpan  ·  ${n*20}%",
                Modifier.lajurClick {state.n=(n+1)%6}.padding(12.dp))
            43 -> LajurSpinner(!on,"Proses",Modifier.size(82.dp).lajurClick(onClick=state::toggle))
            44 -> LajurFilter(on,state::set,"Kas",full,
                before={TextLine("Bulan ini",white,13,Modifier.background(muted,CircleShape).padding(10.dp))},
                after={TextLine("Jajan",white,13,Modifier.background(muted,CircleShape).padding(10.dp))})
            45 -> Column(full,horizontalAlignment=Alignment.CenterHorizontally) {
                Action(if(on)"Lepas" else "Sisip",state::toggle)
                Spacer(Modifier.height(8.dp))
                LajurRows(if(on)listOf(2,0,1) else listOf(0,1),{it},Modifier.height(166.dp)) {Tile(it)}
            }
            46 -> LajurCarousel(listOf("Rekening","Dompet","Tunai"),n,choose,full,keyOf={it}) {
                val i=listOf("Rekening","Dompet","Tunai").indexOf(it)
                SampleCard(it,colors[i],balances[i])
            }
            47 -> LajurPager(5,n,choose,full)
            48 -> LajurUpload(if(n==2)"Struk tersimpan" else "Struk belanja  ·  ${n*50}%",n/2f,n==2,
                Modifier.lajurClick {state.n=(n+1)%3})
            49 -> LajurStars(n,{state.n=it})
            50 -> LajurCopy("LJR-2438",on,{state.text=it;state.toggle()},full)
            51 -> Column(full,horizontalAlignment=Alignment.CenterHorizontally) {
                Action(if(on)"Nominal ↓" else "Nominal ↑",state::toggle)
                Spacer(Modifier.height(8.dp))
                LajurSort(state.order,compareBy{balances[it]},on,{it},Modifier.height(166.dp)) {Tile(it)}
            }
            52 -> LajurPrivacy(8450000L,on,state::set,full,prefix="Rp")
            53 -> LajurLineChart(counts,n,choose,full,prefix="Rp",axis={days[it]})
            54 -> LajurBudget(if(on).87f else .41f,"Terpakai",tap)
            55 -> LajurRupiahField(state.text,{state.text=it},full,onFocus={state.focused=it})
            56 -> if(state.text.isNotEmpty()) Action("Urungkan"){state.text="";state.n=0}
                else LajurSwipe(on,state::set,"Hapus",{state.text="deleted"},full) { Tile(0) }
            57 -> LajurTransfer(on,tap,source={TextLine(if(on)"Kas · 0" else "Kas · 50",mint,16)},destination={TextLine(if(on)"Dompet · 50" else "Dompet · 0",white,16)}) {
                TextLine("Rp",ink,14,Modifier.background(mint,CircleShape).padding(10.dp))
            }
            else -> error("Unknown component")
        }
    }
}
