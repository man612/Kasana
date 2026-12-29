# Lajur Studio 0.5 · Empat tab Compose Multiplatform

Buka **[panduan integrasi](CODEX/KASANA.md)** untuk memasang komponen melalui kontrak LocalLajurUi. Proyek ini menampilkan sesi demo fiktif pada pertengahan Juli 2026. APK id.lajur.studio.preview memakai empat tab, tema gelap atau terang, 12 pilihan aksen dan empat profil gerak. Pilih pengaturan di kanan atas. Warna default putih di atas hitam dan warna semantik untuk transaksi. Kaca dan sorot dibatasi ke dompet dan kontrol. Isi formulir solid.

## Coba perjalanan ini

- Di Dasbor, geser grafik untuk melihat nilai per tanggal. Panah bulat membuka Akun. Pengeluaran membuka Analisis. Tagihan dari tanggal 16 belum masuk saldo.
- Di Akun, geser kartu atau saldo. Ketuk muka kartu untuk membuka koleksi. Pilihan ilustrasi mengatur target. Mode privat menyembunyikan nominal dan artwork kartu.
- Di Analisis, ketuk Makan. Periksa empat transaksi dengan total Rp985.000, buka Kopi sore, tutup dan kembali ke bulan yang sama. Batang membandingkan tanggal 1–14 selama tujuh bulan. Data historis disimulasikan.
- Di Jurnal, cari nama atau kategori, pilih periode dan rekening. Tekan + untuk mencatat. Tombol simpan mengikuti nominal. Transfer internal mengubah kedua rekening, tanpa mengubah saldo total atau arus kas. Coba Urungkan.

## Kode

- Android memakai setContent. Sumber lintas platform berada di design/src/commonMain dan modul lajur. Komponen terpisah dari DashboardState dan data contoh. integration/kasana/StudioAdapter.kt berisi implementasi untuk penghubung Kasana. verification/contract hanya berisi fixture kontrak asli untuk kompilasi terpisah.
- Pilihan data, gaya dan nomor contoh hanya hidup selama sesi. Pencatatan di demo dibatasi satu hingga sembilan digit, dua tanggal relatif dan dua akun. Draf, split, validasi, biaya, izin, sinkronisasi dan penulisan sesungguhnya tetap dikelola aplikasi utama. Jangan memakai APK contoh sebagai pencatatan keuangan.
- Render uji berasal dari ImageComposeScene. Tidak ada HTML di APK. Versi desktop adalah target pengujian. Pembuatan dan peluncuran framework iOS memerlukan toolchain Apple.

## Dompet

Pada tab Akun, dua kartu contoh terselip di belakang panel saldo. Geser kartu atau nominal untuk berpindah antara total, BCA dan Mandiri. Ketuk kartu untuk langsung membuka desain bank tersebut. Panah aksen di lekukan kanan membuka koleksi kartu. Pilih gambar, susunan Kipas atau Susun, lalu gaya angka Ekspresif atau Klasik. Pilihan desain langsung diterapkan selama sesi. Gunakan tombol saldo untuk memilih rekening atau tombol silang untuk kembali tanpa berpindah. Saat nominal disembunyikan, muka kartu juga ditutup.

Aset produk BCA dan Mandiri adalah contoh dari proyek Kasana. Asal dan catatan penggunaan dicatat di [KARTU.md](CODEX/KARTU.md). Data saldo tidak berasal dari bank. Modul design menerima Painter dari aplikasi, jadi aplikasi lain dapat memasok desain sendiri. Lihat WalletDeck di Wallet.kt untuk tiga halaman saldo dan dua wajah kartu. StudioDashboard menerima katalog opsional berisi dua kelompok BankCard. Tanpa katalog, komponen lama BalanceDeck tetap tersedia.


Buka APK di Android 8 atau lebih baru. Tekan ikon pengaturan kanan atas untuk membandingkan lima gaya dompet, delapan pilihan ilustrasi, keluarga huruf, bentuk, kerapatan dan paralaks. Geser kartu saldo untuk mengganti akun. Ketuk Dana liburan untuk mencoba simulasi target. Ketuk ikon batang di bawah lalu sentuh atau geser grafik untuk melihat pengeluaran per bulan.

## Menjalankan proyek

Gunakan JDK 21, Gradle 8.11.1, dan Android SDK 35. Arahkan ANDROID_HOME ke SDK. Gunakan gradlew.bat di Windows. Jalankan dari direktori yang berisi settings.gradle.kts.

    ./gradlew :design:desktopTest :design:assembleRelease :app:assembleRelease
    python3 scripts/gallery.py

Render ada di design/build, galeri ada di build/Galeri.html. APK ada di app/build/outputs/apk/release. Build release prototipe memakai kunci debug lokal untuk percobaan. Proyek tidak membawa berkas kunci. Jika membuat APK sendiri, tanda tangannya bisa berbeda.

## Pemakaian ulang

Modul design berisi sumber Compose Multiplatform di commonMain. Di proyek ini modul tersebut memerlukan modul lajur. Arsip sumber menyertakan keduanya. Jika folder lajur tidak ada, Gradle memakai ../LajurMotion/lajur dari workspace. Pada aplikasi lain daftarkan dua modul itu dan tambahkan implementation(project(":design")). Gunakan LocalStudio untuk memasok tema dan LajurMotion untuk profil animasi. MainActivity.kt juga memakai adapter khusus Kasana dari folder integration dan kontrak uji dari verification. Aplikasi lain dapat langsung memanggil komponen tanpa adapter ini.

Komponen mandiri memakai paket lajur.studio. BalanceDeck menerima daftar Balance dan PagerState. GoalCard menerima judul, teks, progres 0–1 atau null, callback dan slot ilustrasi. CapsuleChart menerima tujuh nilai Long dari periode terlama ke terbaru, label periode opsional, indeks terpilih dan callback. StudioTheme tersedia lewat LocalStudio. Contoh pemakaian di dalam fungsi Compose dengan data dari pemanggil dan state yang dikendalikan layar.

    var week by remember { mutableIntStateOf(6) }
    CompositionLocalProvider(LocalStudio provides StudioTheme(palette = Palette.Ink)) {
        CapsuleChart(weeklyExpenses, week, { week = it })
    }

StudioDashboard mencontohkan perakitan layar. Gambar dan font disediakan aplikasi. Plus Jakarta Sans bobot 400, 500, 600 dan 700 berasal dari font variabel google/fonts, ofl/plusjakartasans, blob 0cb13a998ed525ba226d911b10d6c4c4f923a961. Lisensi SIL OFL ada di app/src/main/res/raw/ofl.txt. Ilustrasi baru dibuat dengan generator gambar. Garis kartu, grafik, ikon dan lingkaran progres digambar lewat Canvas.
