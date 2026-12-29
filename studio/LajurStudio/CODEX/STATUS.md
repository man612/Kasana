# Checkpoint Lajur Studio 0.5

Rancangan 02 Lajur.pen memuat 6 halaman, 16 layar dan keadaan, komponen induk dan indeks 61 keluarga. Aplikasi Studio menerapkan sebagian dari rancangan tersebut dengan empat tab, tombol catat terpisah, pilihan tema, penelusuran Analisis ke Jurnal dan transfer contoh. Perubahan KMP tidak tersinkron otomatis ke Pen. Baca SUSUNAN.md dan KASANA.md.

Paket 18 sumber diuji di salinan shared Kasana 51eab03f4 dengan LajurUi.kt identik dari patch. Android dan kompilasi Kotlin iOS arm64 serta simulator arm64 lulus. Ada peringatan nama ganda annotation_commonMain dan collection_commonMain. Framework iOS dan seluruh branch lokal belum diuji. Aplikasi produksi tidak diubah.

14 tes desktop lulus. APK demo di Moto G45 lolos alur Makan, detail, kembali, transfer Rp25.000 dan Urungkan. Build terakhir menambahkan permintaan 120 Hz khusus jendela Android. Mode 120 Hz aktif. Pengujian SurfaceFlinger pada build terakhir memakai dua swipe langsung di muka kartu per mode, 680 ms masing-masing, total ke BCA lalu kembali. Tinta 89,2 dan 109,1 fps. Kaca 96,5 dan 106,4 fps. Sorot 113,1 dan 109,1 fps. Belum stabil di 120 fps. Pengujian singkat ini mencakup gambar pertama tanpa pemanasan. Setelah tes kembali ke Tinta dan Dasbor.

# Checkpoint Lajur Studio 0.4

Pengembangan APK dijeda untuk merancang sistem di pen.dev dan memeriksa sambungan ke Kasana. Desain terpisah ada di studio/Pen/Desain-02. Kasana 51eab03f4 tetap utuh. Prototipe 0.4 memiliki tiga tab. Rancangan selanjutnya mempertahankan empat tab asli, termasuk Akun, dan tambah terpisah.

0.4.0 terpasang di Moto G45 5G. Pengeluaran contoh Rp25.000 menurunkan saldo dari Rp12.430.000 menjadi Rp12.405.000 dan Urungkan memulihkannya. Belanja tiga pekan lalu Rp995.000 sesuai detail Jurnal. Panel detail masih menampilkan pilihan ilustrasi yang tidak relevan. Rerata empat swipe horizontal per mode, masing-masing 680 ms pada area saldo, dari waktu presentasi SurfaceFlinger adalah Tinta 110,4 fps, Kaca 113,8 dan Sorot 112,9. Ini bukan hasil untuk gestur langsung di gambar kartu, versi 0.4.1 atau aplikasi utama. Layar 120 Hz, target konsisten 120 fps belum tercapai.

0.4.1 lokal menghapus pilihan ilustrasi dari detail dan memindahkan pembacaan offset paralaks ilustrasi ke lapisan gambar. Build Android dan sepuluh tes desktop lulus. Tidak dipasang di HP. Belum ada verifikasi iOS atau integrasi dengan Kasana.

## Riwayat 0.3

Arah awal yang diusulkan adalah Kaca dengan ilustrasi Kombinasi. Sorot dan Kristal bisa dipilih terpisah. UI bersama berasal dari modul design dan lajur. Aplikasi Android dan tes Compose Desktop memakai StudioDashboard yang sama. Lihat README.md untuk pembuatan klip serta pemeriksaan APK. Android 8–11 memakai efek tanpa blur. Pengujian pada HP dan kompilasi iOS belum dilakukan untuk versi ini.

## Dompet 0.2

Prototipe dompet memakai dua wajah kartu dalam susunan kipas atau bertumpuk. Default Paspor Platinum dan Mandiri Visa Gold. Versi 0.2 memperkenalkan WalletDeck, tipografi DisplayBalance dengan Rp terangkat dan dua bentuk Recess. Kartu produk menggunakan salinan WebP yang cocok byte demi byte dengan Kasana. Asal berkas ada di KARTU.md. Semua perubahan hanya di Lajur Studio.

Hasil 0.2 — enam tes desktop lulus termasuk perpindahan akun lewat kartu dan saldo, koleksi, privasi, grafik dan gerak. APK terverifikasi skema v2. Belum diuji pada perangkat fisik. Galeri dan klip berasal dari Compose Desktop.

## Fondasi 0.1

Prototipe Android tersendiri id.lajur.studio.preview. Modul lajur berasal dari Lajur Motion 0.3.0 (f9fc698). Aplikasi lama tetap terpisah.

Arah yang diajukan untuk pemilik adalah Tinta + Kombinasi, latar hitam #000000, gradasi lokal pada kartu, garis berlipat, aksen lime #BBFF19, radius 32 dp dan Plus Jakarta Sans. Alternatif Neon dan Lembut bisa dipilih langsung. Judul, ilustrasi dan garis bergeser relatif terhadap kartu. Angka saldo mengikuti bidang kartu. LajurMagnet mengatur grafik tujuh pekan. Matikan paralaks pada pengaturan atau gunakan skala animator nol.

Lima tes di desktop mencakup render, interaksi, kontrol palet dan grafik, pembalikan geser dengan gerak normal dan dikurangi, serta saldo simulasi. Ukuran Moto di sini adalah simulasi. Tes zoom besar ditunda sesuai arahan. Periksa kontras di panel fisik dan rasa geser di HP sebelum menetapkan palet produksi. Jangan menyimpulkan penghematan baterai dari nilai warna piksel.
