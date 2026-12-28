import java.awt.*
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.*

val bg=Color(0x0e1014)
val ink=Color(0xf7f8fb)
val muted=Color(0xb4bcc8)
val orange=Color(0x84bcff)
val fonts=File("../../../../apps/android/app/src/lab/res/font")
val bold=Font.createFont(Font.TRUETYPE_FONT,File(fonts,"garage_jakarta730.ttf"))
val regular=Font.createFont(Font.TRUETYPE_FONT,File(fonts,"garage_jakarta500.ttf"))
val cache=mutableMapOf<String,BufferedImage>()
fun load(name:String)=cache.getOrPut(name){ImageIO.read(File((if(name.startsWith("zoom"))"native/" else "")+name+".png"))}
class Board(val h:Int=1610){
    val b=BufferedImage(1800,h,BufferedImage.TYPE_INT_RGB)
    val g=b.createGraphics().apply{
        setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON)
        setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        color=bg;fillRect(0,0,1800,h)
    }
    fun txt(t:String,x:Int,y:Int,size:Int,c:Color=ink,f:Font=bold,align:Int=0){
        g.font=f.deriveFont(size.toFloat());g.color=c
        val w=g.fontMetrics.stringWidth(t)
        if(x-w*align/2<0||x+w-w*align/2>1800) println("Overflow $t")
        g.drawString(t,x-w*align/2,y)
    }
    fun head(index:String,t:String,sub:String){
        g.color=orange;g.fillOval(73,68,21,21)
        txt("Lajur.    /    Living Ledger",112,90,29)
        txt("STUDI GELAP"+"     /     COMPOSE     /     $index",1727,90,23,muted,bold,2)
        txt(t,70,200,76);txt(sub,74,263,34,muted,regular)
    }
    fun rect(x:Int,y:Int,w:Int,h:Int,r:Int,c:Color){g.color=c;g.fillRoundRect(x,y,w,h,r*2,r*2)}
    fun shadow(x:Int,y:Int,w:Int,h:Int,r:Int){
        for(i in 1..30){
            val d=(i*4.6).toInt()
            rect(x+10-d/2,y+40-d/2,w+d-20,h+d-18,r+d/2,Color(0,0,0,if(i<8)10 else 4))
        }
    }
    fun image(id:String,x:Int,y:Int,w:Int,h:Int,r:Int=0,sx:Int=0,sy:Int=0,sw:Int=390,sh:Int=844){
        val img=load(id)
        val clip=g.clip
        if(r>0)g.clip=RoundRectangle2D.Float(x.toFloat(),y.toFloat(),w.toFloat(),h.toFloat(),2f*r,2f*r)
        g.drawImage(img,x,y,x+w,y+h,sx*3,sy*3,(sx+sw)*3,(sy+sh)*3,null)
        g.clip=clip
    }
    fun phone(id:String,cx:Int,y:Int,w:Int=492){
        val h=w*844/390
        val x=cx-w/2
        shadow(x-12,y-12,w+24,h+24,76)
        rect(x-13,y-13,w+26,h+26,77,Color(0x555962))
        rect(x-11,y-11,w+22,h+22,75,Color(0x282b31))
        image(id,x,y,w,h,65)
    }
    fun label(x:Int,y:Int,t:String,s:String){
        txt(t,x,y,36);txt(s,x,y+51,27,muted,regular)
    }
    fun save(name:String){g.dispose();ImageIO.write(b,"png",File("galeri/$name.png"))}
}
fun trio(index:String,t:String,sub:String,ids:List<String>,labels:List<String>,name:String){
    Board(1600).apply{
        head(index,t,sub)
        ids.forEachIndexed{i,id->
            val x=341+i*559
            phone(id,x,343,472)
            txt(labels[i],x,1477,31,ink,bold,1)
        }
        save(name)
    }
}
fun main(){
    Board(1460).apply{
        listOf("aktif","Garasi","sheet").forEachIndexed{i,id->phone(id,332+i*568,if(i==1)89 else 228,506)}
        save("00-Portfolio")
    }
    Board(1480).apply{
        head("01","Sudut kartu","Bidang dan panjang sudut sama. Hanya kurva luar dan bingkai foto yang berubah.")
        listOf("round","widget").forEachIndexed{i,id->
            val x=75+843*i
            rect(x,340,806,847,63,Color(0x090b0e))
            image(id,x+13,372,780,802,0,0,83,390,401)
            label(x+22,1278,if(i==0)"01    Busur lingkaran" else "02    Sudut kontinu",
                if(i==0)"Radius 66 dp   ·   n = 2" else "Superelips lokal 66 dp   ·   n = 3,5")
            if(i==1){rect(x+610,1240,160,52,26,ink);txt("Usulan",x+690,1276,24,bg,bold,1)}
        }
        save("01-Sudut")
    }
    Board(1660).apply{
        head("02","Riwayat nilai","Lembar baru mengambang di atas detail Vario. Tekstur dan cahaya mengikuti bidang panel.")
        phone("sheet",351,345,506)
        val x=687
        image("sheet",x,329,1038,515,40,0,248,390,194)
        label(x,926,"01    Bibir, pegangan, dan tombol tutup","Foto dan nama menjaga konteks saat riwayat terbuka.")
        image("sheet",x,1055,1038,314,40,0,438,390,118)
        label(x,1445,"02    Bidang nominal","Angka tetap solid di atas tekstur silang yang lebih redup.")
        save("02-Modal")
    }
    Board(1700).apply{
        head("03","Kontrol Garasi","Tampilan penuh di kiri. Detail dan variasi keadaan di kanan.")
        phone("controls",350,341,505)
        val x=670
        image("controls",x,302,1050,585,39,15,156,360,201)
        label(x,932,"01    Aksi dan ikon","Simpan aktif dan nonaktif. Urungkan tampak redup.")
        image("controls",x,1008,515,264,33,32,416,327,168)
        image("active",x+535,1008,515,264,33,32,416,327,168)
        label(x,1320,"02    Sakelar","Mati, aktif dan nonaktif. Perhatikan posisi tombol geser.")
        image("active",x,1402,1050,215,38,28,649,334,68)
        txt("03    Pilihan warna dengan tanda centang",x,1650,30)
        save("03-Kontrol")
    }
    Board(1600).apply{
        head("04","Input rupiah","Penggaris, keypad, privasi, dan umpan balik setelah simpan.")
        phone("keys",351,345,505)
        val x=680
        image("keys",x,336,1038,376,39,25,154,340,123)
        label(x,801,"01    Penggaris","Penunjuk biru tetap di tengah saat skala bergeser.")
        image("keys",x,914,505,289,12,141,338,108,62)
        image("pressed",x+531,914,505,289,12,141,338,108,62)
        label(x,1295,"02    Respons tombol angka","Saat ditekan, permukaan turun dan bayangan memendek.")
        save("04-Nominal")
    }
    Board(1550).apply{
        head("05","Bahan kartu","Tahap render di atas bidang yang sama. Periksa pertemuan tepi dan sisi lurus.")
        val captions=listOf("Grafit dasar","Tekstur silang","Pantulan biru","Garis tepi","Bayangan luar","Bingkai foto")
        for(i in 0..5){
            val x=74+(i%3)*555
            val y=344+i/3*569
            val id=if(i<4)"layer$i" else "widget"
            if(i==4)image(id,x,y,531,413,37,0,393,95,74)
            else if(i==5)image(id,x,y,531,413,37,4,209,116,90)
            else image(id,x,y,531,413,37,0,98,121,94)
            txt("0${i+1}    "+captions[i],x,y+63+413,31)
        }
        save("05-Material")
    }

    trio("06","Daftar kendaraan","Satu bidang daftar. Nominal rata kanan, pemisah dimulai sejajar dengan nama.",
        listOf("list","filter","multi"),listOf("Semua aset","Filter motor","Pilih banyak"),"06-Daftar")
    trio("07","Formulir","Label tetap terlihat. Garis terang menandai fokus. Pesan kesalahan berada di bawah isian.",
        listOf("form","focus","invalid"),listOf("Terisi","Fokus di model","Validasi"),"07-Form")
    trio("08","Menu dan tanggal","Pilihan aktif memakai tanda centang. Tanggal di masa depan diredupkan.",
        listOf("form","menu","date"),listOf("Tertutup","Dropdown terbuka","Pilih tanggal"),"08-Pemilih")
    trio("09","Pengaturan dan konfirmasi","Aksi hapus dibedakan dari sakelar. Data di layar ini hanya untuk simulasi.",
        listOf("settings","delete","undo"),listOf("Pilihan tunggal","Konfirmasi hapus","Urungkan"),"09-Konfirmasi")
    trio("10","Warna modal","Dasar Garasi tetap #141517. Gradasi tema hanya di atas panel.",
        listOf("sheet","blue","copper"),listOf("Hitam bawaan","Baja biru","Tembaga"),"10-Tema")
    trio("11","Pencarian dan pilihan","Pertahankan pencarian saat mengubah filter. Sediakan cara menghapus pencarian.",
        listOf("empty","multi","settings"),listOf("Hasil kosong","Kotak centang","Radio dan sakelar"),"11-Pilihan")
    Board(1630).apply{
        head("12","Ukuran dan jarak","Ukuran komponen dalam dp. Huruf memakai sp. Angka di bawah mengikuti studi gelap.")
        fun line(y:Int,name:String,items:String,number:String){
            txt(name,78,y,31,ink,bold)
            txt(items,630,y,28,muted,regular)
            txt(number,1715,y,30,orange,bold,2)
            rect(76,y+32,1644,1,0,Color(0x34383e))
        }
        line(367,"Grid","Mikro  /  terkait  /  antaritem  /  bagian","4   ·   8   ·   12   ·   24")
        line(456,"Tepi layar","Daftar  /  formulir, per sisi","16   /   20")
        line(545,"Wadah baris","Bentang sudut  /  tinggi baris kendaraan","35   /   77")
        line(634,"Foto daftar","Lebar × tinggi  /  jarak ke nama","56 × 48   /   12")
        line(723,"Ikon pengaturan","Gambar  /  wadah  /  bentang sudut","21   /   40   /   17")
        line(812,"Aksi ikon","Gambar  /  lingkaran  /  target sentuh","19   /   35–42   /   48")
        line(901,"Pencarian","Tinggi minimal  /  sudut  /  inset sisi","56   /   23   /   16")
        line(990,"Formulir","Tinggi baris  /  inset sisi","54   /   17")
        line(1079,"Dropdown","Jarak ke menu  /  tinggi opsi","8   /   50")
        line(1168,"Sakelar","Lintasan  /  diameter tombol  /  target","50 × 30   /   24   /   60 × 48")
        line(1257,"Aksi utama","Tinggi minimal  /  radius kapsul","56   /   28")
        line(1346,"Sudut kontinu","Bentang kartu  /  modal  /  foto","66   /   59   /   39")
        txt("Superelips panel memakai n = 3,5. Ujung kapsul lebih bulat dengan n = 2,3.",78,1486,30,muted,regular)
        save("12-Ukuran")
    }
    Board(1620).apply{
        head("13","Anatomi daftar","Satu kelompok, satu sumbu nama, satu sumbu rupiah. Tinggi baris mengikuti isi.")
        image("list",78,341,1044,511,40,10,264,370,181)
        image("multi",78,927,1044,513,40,10,264,370,182)
        fun note(y:Int,title:String,sub:String){
            txt(title,1190,y,35,ink,bold)
            txt(sub,1190,y+49,28,muted,regular)
        }
        note(410,"01    Foto","56 × 48 dp, rasio asli")
        note(575,"02    Nama","14,5 sp, subteks 11 sp")
        note(740,"03    Nominal","Inter 14 sp, rata kanan")
        note(1002,"04    Terpilih","Centang putih, lapis 5,2%")
        note(1166,"05    Pemisah","Indentasi awal 82 dp")
        note(1330,"06    Interaksi","Ketuk seluruh baris pilihan")
        save("13-Baris")
    }
    Board(1610).apply{
        head("14","Anatomi formulir","Jenis, fokus, kesalahan, dan menu. Tombol simpan menunggu isian yang sah.")
        image("form",78,346,778,234,30,21,174,348,105)
        image("focus",78,715,778,245,30,21,268,348,110)
        image("invalid",78,1084,778,246,30,21,95,348,110)
        txt("Jenis   /   ikon 22 dp, bidang 43 dp",78,644,29)
        txt("Fokus   /   garis 1 dp",78,1013,29)
        txt("Kesalahan   /   ikon dan teks 12 sp",78,1403,29)
        image("menu",936,346,778,582,30,21,370,348,260)
        txt("Terpilih   /   centang 18 dp",936,996,29)
        txt("Pill grafit dan centang putih di kanan.",936,1057,28,muted,regular)
        txt("Tiap opsi setinggi 50 dp.",936,1107,28,muted,regular)
        save("14-Kolom")
    }
    Board(1600).apply{
        head("15","Warna dan huruf","Grafit menjaga angka tetap terbaca. Aksen berubah sesuai konteks.")
        val swatches=listOf("Layar" to "090B0E","Modal" to "141517","Baris" to "1B1E23","Pill aktif" to "393D44","Pilihan" to "FAFAFA","Error" to "FF8286")
        for((i,pair) in swatches.withIndex()){
            val x=76+i*277
            rect(x-2,340,252,196,42,Color(0x44474d))
            rect(x,342,248,192,40,Color.decode("#"+pair.second))
            txt(pair.first,x+4,591,30)
            txt("#"+pair.second,x+4,637,27,muted,regular)
        }
        val fonts2=File("../../../../apps/android/app/src/lab/res/font")
        val inter=Font.createFont(Font.TRUETYPE_FONT,File(fonts2,"garage_inter600.ttf"))
        val semi=Font.createFont(Font.TRUETYPE_FONT,File(fonts2,"garage_jakarta650.ttf"))
        for((i,t) in listOf("Rp18.000.000","Semua kendaraan","Penyusutan standar","Yamaha Fazzio","Tanggal penilaian").withIndex()){
            val y=828+i*143
            txt(t,76,y,listOf(100,68,48,44,39)[i],if(i==4)muted else ink,listOf(inter,bold,semi,semi,regular)[i])
            txt(listOf("Nominal    /    Inter","Judul    /    Jakarta","Pilihan    /    Jakarta","Baris    /    Jakarta","Label    /    Jakarta")[i],1100,y-6,27,muted,regular)
            txt(listOf("40 sp","27 sp","15 sp","14,5 sp","13 sp")[i],1718,y-6,32,orange,bold,2)
            rect(76,y+43,1644,1,0,Color(0x34383e))
        }
        save("15-Palet")
    }

    Board(1510).apply{
        head("16","Pill Garasi","Pilihan grafit di atas dasar gelap. Label tetap di tempat selama tab bergeser.")
        phone("Garasi",350,357,488)
        val x=690
        image("Garasi",x,340,1032,312,36,207,404,172,52)
        label(x,723,"Nilai kini","Tinggi wadah 37 dp. Jarak ke pilihan aktif 3 dp.")
        image("study2",x,885,1032,312,36,193,187,172,52)
        label(x,1268,"Sejak beli","Pilihan aktif 31 dp, warna #393D44. Area sentuh 48 dp.")
        txt("Geser 420 ms. Langsung berpindah saat gerak dikurangi.",x,1404,28,muted,regular)
        save("16-Pill")
    }
    Board(1470).apply{
        head("22","Sakelar dan filter","Posisi dan warna sakelar menunjukkan statusnya. Filter memakai pill yang sama dengan Garasi.")
        phone("study",350,342,465)
        val x=673
        for(i in 0..1){
            val pos=x+535*i
            image("study",pos,355,505,329,35,287,if(i==0)414 else 474,78,51)
            txt(if(i==0)"Mati" else "Aktif",pos,745,35)
        }
        txt("Lintasan 50 × 30 dp    /    tombol 24 dp    /    area sentuh 60 × 48 dp",x,815,27,muted,regular)
        image("study",x,894,1040,175,32,23,666,344,58)
        image("study2",x,1102,1040,175,32,23,666,344,58)
        txt("Empat pilihan    /    gerak 420 ms    /    tanpa gerak bila diminta",x,1355,30)
        save("22-Sakelar")
    }
    Board(1600).apply{
        head("23","Sudut kontinu","Peralihan dari sisi lurus ke sudut lebih landai. Kontrol bulat tetap berbentuk lingkaran.")
        txt("Sebelumnya",76,355,35,muted)
        txt("Revisi",920,355,35,orange)
        for(i in 0..1){
            val x=76+i*844
            image(if(i==0)"before-list" else "list",x,388,799,272,28,2,84,212,72)
            image(if(i==0)"before-settings" else "settings",x,760,799,277,28,3,376,196,68)
            image(if(i==0)"before-editor" else "zoom-editor",x,1140,799,301,28,15,507,228,86)
        }
        txt("01    Pencarian    /    bentang sudut 23 dp",76,718,29)
        txt("02    Grup pengaturan 35 dp    /    wadah ikon 17 dp",76,1096,29)
        txt("03    Keypad 35 dp    /    tombol angka 22 dp",76,1500,29)
        save("23-Sudut")
    }
    Board(1590).apply{
        head("17","Penanda pilihan","Bentuk dan tanda centang tetap terbaca ketika warna tema berganti.")
        image("form",78,340,778,209,40,21,177,348,94)
        image("category",940,340,778,209,40,21,177,348,94)
        label(78,618,"Jenis kendaraan","Ikon gelap di lingkaran putih. Diameter 43 dp.")
        label(940,618,"Pindah pilihan","Ikon terpilih membesar dari 88% dalam 160 ms.")
        image("multi",78,748,778,336,34,15,270,360,155)
        image("settings",940,748,778,336,34,15,128,360,155)
        label(78,1142,"Banyak pilihan","Kotak 26 dp, sudut 10 dp, centang 16 dp.")
        label(940,1142,"Satu pilihan","Lingkaran 26 dp dan tanda centang.")
        image("active",78,1270,778,228,40,24,616,342,100)
        label(940,1360,"Palet Garasi","Warna asli, cincin, dan centang mengikuti pilihan.")
        save("17-Selected")
    }


    trio("18","Input kendaraan","Dari kolom kosong ke data lengkap. Nilai akhir dan aksi simpan tetap berada di bawah.",
        listOf("blank","form","invalid"),listOf("Masukan awal","Terisi","Validasi"),"18-Input")
    trio("19","Konfirmasi","Simpan berwarna putih, Batal grafit, Hapus dan Buang merah. Semua tombol ini solid.",
        listOf("confirm","delete","discard"),listOf("Simpan perubahan","Hapus kendaraan","Buang perubahan"),"19-Popup")
    Board(1620).apply{
        head("20","Warna dan tindakan","Ikon mengikuti Garasi. Tombol teks tetap solid di atas modal gelap.")
        phone("confirm",346,346,501)
        image("confirm",687,338,1038,242,40,30,541,330,77)
        label(694,644,"01    Simpan","Putih solid dan tinta gelap. Batal tetap grafit.")
        image("delete",687,785,1038,242,40,30,541,330,77)
        label(694,1093,"02    Hapus dan Buang","Merah untuk tindakan yang menghilangkan data.")
        image("controls",687,1210,1038,199,38,23,292,344,66)
        label(694,1479,"03    Ikon","Tutup 35 dp. Foto dan Lihat 42 dp. Area sentuh 48 dp.")
        save("20-Tindakan")
    }
    trio("21","Edit kendaraan","Tombol tutup mengikuti modal Garasi. Bidang input tetap terbaca saat aktif dan saat ada kesalahan.",
        listOf("awal","aktif","koreksi"),listOf("Belum diubah","Nama aktif","Tahun tidak valid"),"21-Identitas")
}
