# Lajur Motion 0.3.0

Buka Motion Lab untuk mencoba interaksi Compose, mengetik nominal contoh, menyimpan dua preset dan membandingkan pegas. Buka **Katalog 57 → Compose**, pilih nomor, lalu coba langsung. **Uji nomor ini** dan **Audit 57** menjalankan skenario lokal dengan data buatan. [Indeks komponen](KOMPONEN.md) memetakan setiap nomor ke kode pemakaian. Mode **Referensi** mempertahankan studi Canvas sebelumnya. Lihat [panduan library](LAJUR.md) untuk API, contoh dan migrasi.

| Modul | Isi |
| --- | --- |
| lajur | Library KMP mandiri di package lajur.kit |
| playground | Aplikasi Android berisi Motion Lab, 57 contoh Compose, 57 studi dan alat ukur |
| motion | Contoh konsumen di lajur.samples dan katalog internal lama di lajur.motion |
| fokus | Aplikasi timer desktop independen yang memakai lajur |

Jalankan `gradle :lajur:desktopTest :motion:desktopTest :fokus:desktopTest :lajur:assembleRelease :playground:assembleRelease`. Di PC pemilik gunakan build.cmd sebagai pengganti gradle. Jalankan aplikasi kedua dengan `gradle :fokus:run`.

## Membuka langsung

Gunakan `adb shell am start -n id.lajur.motion.playground/lajur.play.MainActivity --ei demo 44 --ez compose true` untuk contoh Compose. Tanpa flag compose, intent lama membuka Referensi. Contoh Compose memakai profil A. Audit memakai Default dan area 300 × 260 dp. Bukti berada di folder aplikasi Android `files/audit-57/` atau `files/audit-N-single/`. Audit berikutnya pada rentang yang sama mengganti bukti sebelumnya.

## Katalog Referensi yang dipertahankan

Nomor 44 — Filter dinamis. Ketuk Kas untuk melepaskan, + Kas untuk mengembalikan. Seret ke bawah atau ke atas untuk mengatur perubahan langsung. Jalankan dengan adb shell am start -n id.lajur.motion.playground/lajur.play.MainActivity --ei demo 44.

Nomor 18 mendukung geser langsung, penanda lentur, peralihan nominal dan penguncian ke batang saat dilepas. Buka langsung via adb shell am start -n id.lajur.motion.playground/lajur.play.MainActivity --ei demo 18.

Playground pribadi untuk menilai gerak UI Lajur, terpisah dari aplikasi keuangan. Tidak menulis transaksi, membaca clipboard atau mengunggah data. Di Lab, tombol Salin Kotlin menulis konfigurasi yang dipilih ke clipboard. Semua nominal contoh. ID aplikasi id.lajur.motion.playground. APK release non-debuggable dengan kunci debug lokal untuk uji internal saja.

## Mencoba mode Referensi

- Buka Katalog. Cari nomor 01–57, nama, atau kategori. Panah kiri dan kanan berpindah contoh. Putar ulang mereset ke contoh semula.
- Ketuk area contoh, tekan lama atau geser sesuai petunjuk. Seret garis waktu untuk memeriksa gerak. 1× adalah waktu rancangan, 2× memangkas durasi menjadi separuh. Durasi pada layar menunjukkan putaran penuh. Skala animator nonnol dinormalisasi untuk contoh. Skala nol tetap dihormati. Kontrol di luar area contoh mengikuti sistem.
- Untuk membandingkan efek, gunakan daftar di REFERENSI.md. Versi layar sentuh memakai tekan atau seret sebagai pengganti hover. Efek blur Android membutuhkan API 31+. Perangkat lama tetap menunjukkan transformasi lain.
- Uji FPS mengulang satu contoh, menunggu 0,5 detik, lalu merekam 5 detik di jendela aplikasi. Hindari menyentuh layar saat mengukur. Catat nomor, tempo, blur dan hasil. Layar paling cepat diminta hingga 120 Hz pada resolusi saat ini. Sistem tetap memilih mode aktual.
- FPS dihitung dari selang INTENDED_VSYNC_TIMESTAMP antar sampel FrameMetrics, bukan penghitungan gambar yang benar-benar tampil di panel. P95 adalah batas waktu TOTAL_DURATION untuk 95% sampel. Bandingkan dengan 8,33 ms pada 120 Hz atau 16,67 ms pada 60 Hz. Angka hilang menunjukkan laporan metrik yang tidak diterima. Jika ada, ulangi pengukuran. Animasi yang sengaja diam di tengah siklus dapat menghasilkan angka berbeda. Uji awal yang berguna mencakup 02, 08, 19, 26, 41, 46 dan 53. Coba juga tanpa blur.
- Hasil lama pada Moto G45 ada di CODEX/TEKNIS.md. Belum ada pengukuran menyeluruh untuk versi ini.

## Proyek

- motion/src/commonMain memuat MotionClock, kurva, MotionStage, Touch dan implementasi visual. Cue.pose / Modifier.motionPose untuk Icon, Dialog, Menu, Toast, Badge, Status, Reveal, Panel, Chip, Page dan Success. Sisanya berupa koreografi spesifik komponen dalam MotionStage. Jangan memanggil pose untuk cue lain.
- Di Playground, mode Referensi berisi simulasi Canvas. Mode Compose memakai komponen lajur.kit. Belum terhubung ke mesin gerak atau sistem desain Kasana.
- Dari studio/LajurMotion jalankan build.cmd :playground:assembleRelease :motion:desktopTest. PC ini memakai tools lokal di folder tersebut, JDK 21, SDK Android 35, Gradle 8.11.1. Di mesin lain siapkan Gradle, JDK dan SDK sendiri lalu jalankan gradle :playground:assembleRelease :motion:desktopTest. ZIP tidak menyertakan SDK, cache, kunci atau hasil build. Target iOS dikonfigurasi di Mac dan belum diuji.
- RenderTest merender enam posisi untuk tiap contoh dengan blur dan enam lagi untuk jalur balik tanpa blur. Setiap rangkaian harus memiliki sedikitnya dua hasil berbeda. Hasil gambar gabungan di motion/build/contact.png diurutkan dari kiri ke kanan, enam contoh per baris. Ini pemeriksaan perubahan piksel desktop, bukan uji perangkat, sentuhan atau kesamaan gerakan.
- Implementasi Kotlin orisinal untuk evaluasi internal. Referensi perilaku publik https://transitions.dev/library.html dan ketentuan https://transitions.dev/terms.html. Jangan distribusikan sebagai koleksi pengganti. Tidak ada sumber web atau aset merek mereka di paket.
