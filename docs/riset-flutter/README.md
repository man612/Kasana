# LAJUR · Keputusan migrasi Flutter

**Rekomendasi untuk Yasman.** Lanjutkan Flutter sebagai calon aplikasi utama lewat satu alur keuangan lengkap. Pertahankan Expo sebagai pembanding yang bisa dijalankan sampai alur itu aman saat aplikasi ditutup, koneksi hilang, dan perintah dikirim ulang. Beban terbesar ada pada kebenaran saldo dan sesi akun.

Audit lokal memakai `design/flutter-studio` di `cd4065658d057049cccba541e9c020efb9506bfe`, termasuk sumber Expo di pohon tersebut. Acuan Kotlin adalah `29a65798c102a4c965e23d4efd0697123e09df9e`. Ini kajian dan uji terisolasi. Aplikasi utama di `apps/mobile` tetap Expo.

## 1. Hasil yang menentukan keputusan

| Yang dicoba | Hasil teramati | Konsekuensi |
|---|---|---|
| Pilih Mandiri, catat Rp32.500, periksa, simpan | Dasbor Rp7.415.500, Mandiri Rp702.000, Jurnal −Rp32.500, pengeluaran Januari Rp379.500, makan dan minum Rp221.000 | Satu perubahan sudah mencapai empat tab dalam sesi yang sama. |
| Lepas widget aplikasi lalu buat lagi | Total kembali ke Rp7.448.000 | Objek Book hidup di memori. Uji ini membuat ulang root Flutter, tanpa mematikan proses Android. |
| Geser kartu ke kiri 55 dp dalam 750 ms | Flutter mengganti rekening. Fungsi Expo dengan jarak sama dan kecepatan rata-rata −73,33 dp/detik mempertahankan rekening, sesuai rumus Kotlin. | Sentuhan pelan dapat mengganti sumber dana tanpa disengaja. Perbaiki sebelum memakai data nyata. |
| Pasang GlassContainer pada Dock 320 dp | Ketukan Jurnal diterima pada permintaan kualitas minimal dan standard. Host melaporkan `isShaderFilterSupported=false`. | Integrasi dasar berfungsi. Belum ada bukti refraksi premium atau performa GPU Android. |

### Batas layar yang diukur

Flutter 3.50.4, Dart 3.14.4. Widget test Linux pada salinan Lite. Seluruh ukuran dalam dp, DPR 1, tanpa uji zoom atau perubahan skala font. Area sistem dan keyboard adalah masukan simulasi. Koordinat Y dihitung dari tepi atas.

| Viewport | Inset atas / bawah | Awal Privasi | Ujung bawah Tambah | Ujung Periksa / awal keyboard |
|---|---|---|---|---|
| 320 × 568 | 28 / 24 | 35 | 534 | 242 / 256 |
| 320 × 640 | 24 / 48 | 31 | 582 | 346 / 360 |
| 360 × 800 | 36 / 24 | 43 | 766 | 466 / 480 |
| 393 × 852 | 59 / 34 | 66 | 808 | 513 / 527 |

Tombol terukur menyisakan 7 dp setelah inset atas, 10 dp sebelum area navigasi, dan 14 dp sebelum keyboard. Pengujian juga memeriksa target 48 dp untuk privasi, pengaturan, empat tab dan tambah. Kolom nominal dan Periksa lolos pemeriksaan sentuh saat keyboard simulasi aktif. Ubah dan Simpan dapat diketuk di atas batas bawah setelah keyboard ditutup. Belum ada uji panel fisik, potongan kamera asli, rotasi, keyboard vendor, TalkBack, VoiceOver atau mode tiga tombol pada perangkat.

## 2. Apa yang dapat dipakai kembali

| Bagian | Keputusan |
|---|---|
| Server dan data | Pertahankan server, PostgreSQL, otorisasi dan rute perintah yang sudah ada. Cocokkan kontrak Dart dengan [rute transaksi](../../packages/backend/src/routes/transactions.route.ts) serta [klien Expo](../../apps/mobile/src/api.ts). Hindari pemindahan data server hanya karena UI berganti. |
| Aturan uang | Pindahkan perilaku pemrosesan rupiah bulat, zona WIB/WITA/WIT, versi saldo, transfer dua sisi, pembatalan dan konflik ke Dart. Pakai input dan hasil tes TypeScript sebagai acuan. Pertahankan mesin kurs internal. |
| Data pada perangkat | Login memakai Better Auth dengan plugin Expo dan SecureStore. Sesi, deep link, antrean yang belum terkirim dan pengaturan perlu rencana transisi. [SQLite Expo](../../apps/mobile/src/device-book.native.ts) diaktifkan lewat flag buku sintetis. Jangan menganggapnya seluruh penyimpanan produksi. |
| Komponen | Widget React Native dan Compose memerlukan implementasi Dart. Pertahankan identitas, sembilan gambar kartu asli, ikon yang relevan, font berlisensi, aturan gerak dan 11 ID [widget Expo](../../apps/mobile/src/widgets.ts). Studio baru memasang dua contoh kartu. |
| Flutter yang sudah ada | Gunakan [studi Flutter](../../apps/flutter_studio/README.md) sebagai titik awal untuk susunan, form, pengujian widget, dompet dan respons karakter. [Book](../../apps/flutter_studio/lib/book.dart) masih dua rekening, contoh waktu tetap dan riwayat buatan. |

## 3. Satu perubahan yang diikuti seluruh aplikasi

**Keputusan desain global** masuk ke ThemeExtension, tipografi, jarak, bentuk, warna status, permukaan, aturan gerak dan komponen bersama. Contohnya, ubah radius tombol primer sekali lalu uji Catat, Periksa dan pengaturan. Gunakan komponen tombol, pilihan rekening, nilai uang, baris jurnal dan sheet yang sama. Kartu bank tetap mengikuti rasio sumber. Kotak aksi tetap 1:1. Hindari satu radius untuk semua objek.

**Keputusan data** masuk lewat satu LedgerRepository per identitas server, pengguna dan buku. Pilihan rekening menggunakan ID stabil. Riverpod memproyeksikan saldo per rekening, total, jurnal, kategori, dan periode dari revisi buku yang sama. Gunakan provider terpisah untuk privasi global, posisi widget dan draf. Bulan grafik tidak otomatis menyaring transaksi semua waktu. Bila pengguna mengganti akun, batalkan permintaan lama dan lepaskan cache serta langganan akun sebelumnya.

**Contoh Simpan.** Simpan salinan isian yang sudah diperiksa dengan UUID tetap ke antrean persisten. Worker tunggal mengirim permintaan yang sama saat jaringan kembali. Sampai bukti cocok, tampilkan status Menunggu dan pisahkan proyeksi dari saldo terkonfirmasi. Konflik atau saldo berubah harus membawa pengguna ke tinjauan ulang. Setelah bukti diterima, perbarui catatan, kedua sisi transfer jika ada, dan antrean secara atomik. Terbitkan satu revisi untuk semua tampilan. Catatan terencana tidak mengurangi saldo saat dibuat. Transfer internal tidak menambah pengeluaran.

**Gerak mengikuti peristiwa.** Simpan satu ID peristiwa untuk setiap perubahan yang sudah dikonfirmasi. Hanya tampilan yang terlihat dan nilainya berubah yang bereaksi. Saat berpindah halaman, tampilkan data terbaru tanpa memutar ulang lambaian atau centang lama. Privasi aktif segera menghapus nilai dan semantik sensitif, termasuk frame transisi. Jangan menunggu animasi selesai untuk mencatat uang.

| Peristiwa | Perilaku usulan |
|---|---|
| Sentuh / lepas | Tekan singkat 70–100 ms dan pegas yang bisa dipotong jika disentuh lagi. |
| Pilih rekening | Gerak mengikuti jari. Sesudah dilepas, rekening aktif, saldo dan sumber draf baru berpindah serempak. Draf lama tetap utuh sampai pengguna memilih sumber lain. |
| Ganti periode | Label dan nilai aktual langsung berubah. Batang beralih 180–260 ms. Scrub tidak mengantrekan animasi. |
| Simpan terkonfirmasi | Nilai berubah, baris jurnal muncul dan kategori bergerak dari satu revisi. Pipit boleh merespons sekali. Pembaca layar menerima hasil akhir. |
| Gagal / privasi / gerak dikurangi | Pertahankan isian saat gagal. Sediakan label dan ikon. Hentikan pegas, efek optik dan animasi berulang sesuai preferensi. |

Durasi ini usulan awal. Ukur dengan Flutter DevTools dalam profile mode di Moto G45, termasuk saat bertukar kartu sambil menggulir, membuka keyboard dan mengubah grafik. Bandingkan waktu UI/raster persentil 95 dan 99, frame tersendat, memori dan panas terhadap versi solid. Anggaran satu frame sekitar 16,7 ms pada 60 Hz dan 8,3 ms pada 120 Hz.

## 4. Tata letak dan interaksi Kotlin yang harus kembali

Referensi berasal dari [direktori Kotlin pada commit acuan](https://github.com/man612/Kasana/tree/29a65798c102a4c965e23d4efd0697123e09df9e/apps/android/app/src/lab/kotlin/id/lajur/lab).

- **Navigasi.** Session.kt dan Dock.kt menetapkan Dasbor, Akun, Jurnal, Analisis. Kapsul mendukung tap dan seret ke posisi tujuan, tombol tambah terpisah di kanan berukuran 60 dp. Versi studio memakai 56 dp dan arah kecepatan akhir untuk pindah satu tab. WorkspaceSwipe.kt menghindari 62 dp di kiri dan 24 dp di kanan. Geser pindah halaman melewati 100 dp dan dominasi horizontal 1,8 kali. Grafik, kartu dan gulir anak memiliki prioritas. Jangan menghalangi Back sistem.
- **Dasbor.** Bedakan saldo gabungan dan rekening aktif. BalancePocket.kt mengangkat kartu, menyimpan kembali dan membuka detail. Pertahankan fitur lepas, atur ulang serta ukuran widget. Sediakan aksi alternatif selain gesture.
- **Akun.** WalletDeck.kt memiliki mode tumpuk dan daftar, bukaan detail, inspeksi dan Catat dari kartu. Gunakan rasio sekitar 1,586 untuk kartu penuh. Sembunyikan bagian sensitif artwork. Satu kartu tidak menawarkan perpindahan. Beberapa kartu berpindah setelah 64 dp atau minimal 20 dp disertai kecepatan minimal 950 dp/detik. Lihat juga [deck.ts](../../apps/mobile/src/deck.ts) dan [rail.ts](../../apps/mobile/src/rail.ts).
- **Tambah.** EntrySheet.kt mengurutkan jenis, nominal, tanggal dan waktu, sumber, kategori atau tujuan, dampak saldo, pembayaran bila berlaku, detail dan catatan. Tampilkan pilihan sumber dan kategori berpasangan bila cukup ruang. Gunakan susunan vertikal bila sempit atau nama panjang. Transfer bisa menukar rekening. Buka opsi jadwal, pembagian, mitra dan tag sesuai kelayakan. Overlay.kt memiliki cabang khusus kemiripan transaksi dan pencocokan transfer. Pertahankan Periksa → Ubah atau Simpan seperti [form Expo](../../apps/mobile/src/forms.tsx). Back dari Periksa menjaga draf.
- **Susunan visual.** Pertahankan arang netral, angka putih, aksi utama biru dan pilihan putih dengan cek. Warna kategori berpasangan antara cincin dan bar. Pada 320 dp, kurangi ruang dekoratif sebelum mengecilkan isi. Pertahankan Inter 12–14 sp untuk label dan isi, saldo awal 23–26 sp serta target sentuh 48 dp. Pipit opsional, hanya merespons keadaan.

## 5. Android penuh sampai tepi, iOS satu basis kode

Gambar latar di lapisan terluar sampai belakang status bar, kamera dan area navigasi. Sisakan inset untuk teks, kontrol dan akhir daftar. Hitung ruang gulir bawah dari tinggi dock aktual dan inset bawah yang belum dipakai. Pada sheet, tentukan satu pemilik kompensasi keyboard sehingga pengurangan tinggi oleh Scaffold dan viewInsets tidak terjadi dua kali. Ganti kecerahan ikon sistem mengikuti warna di bawahnya. Android dengan tiga tombol bisa memberi lapisan kontras sendiri.

Flutter mendukung widget bersama untuk Android dan iOS. Pisahkan perbedaan Back, swipe kembali, sesi/keychain, deep link, haptik, safe area dan izin dalam adaptor platform. Skrip host studi hari ini hanya menghasilkan Android. Tambahkan runner dan pengujian iOS melalui macOS/Xcode sebelum mengklaim dukungan iPhone. Pada Android, gunakan ID uji terpisah, lalu rancang jalur pembaruan bertanda tangan yang mempertahankan identitas aplikasi, akses akun dan data tertunda.

## 6. Pilihan teknologi

| Pilihan | Pemakaian dan batas |
|---|---|
| [Riverpod 3.5.0](https://pub.dev/packages/flutter_riverpod/versions/3.5.0) dan [Drift 2.36.0](https://pub.dev/packages/drift/versions/2.36.0) | Kandidat untuk proyeksi reaktif dan SQLite transaksional. Perlu validasi skema lokal dan kontrak. Tidak ditambahkan pada aplikasi. |
| Flutter AnimationController, SpringSimulation, [animations 3.0.0](https://pub.dev/packages/animations/versions/3.0.0) | Controller dan pegas untuk gerak mengikuti jari. Pertimbangkan container transform saat membuka kartu. [flutter_animate](https://pub.dev/packages/flutter_animate) opsional untuk urutan pendek. |
| [Rive](https://rive.app/docs/runtimes/flutter/flutter) dan Lite | Studio punya keduanya. Utamakan pose WebP Lite pada Android ringan. Rive berguna jika kebutuhan karakter melampaui klip pendek. Library ARM64 uji Rive terdahulu 8,74 MiB sebelum pengemasan. |
| [liquid_glass_widgets 1.35.0](https://github.com/sdegenaar/liquid_glass_widgets) | Kandidat utama untuk satu lapisan di belakang dock yang tetap memakai geometri Kotlin. Pilih minimal atau solid saat perlu, uji standard dan baru pertimbangkan premium setelah profil perangkat. Hindari efek per baris. |
| [liquid_glass_easy 5.2.0](https://github.com/AhmeedGamil/liquid_glass_easy) | Alternatif eksperimen lensa khusus. Jalur Impeller dan Skia berbeda. Mode Lite tersedia. Tidak diuji visual di sini. |
| [liquid_glass_renderer 1.0.0-dev.3](https://github.com/whynotmake-it/flutter_liquid_glass/tree/main/packages/liquid_glass_renderer) | Kontrol khusus, kebutuhan Flutter GPU untuk efek penuh serta status prarilis membuatnya kurang cocok sebagai dasar semua halaman. |
| [cupertino_native](https://github.com/serverpod/cupertino_native) | Opsi pengujian kontrol Apple tertentu. Android memakai implementasi Flutter. Material Liquid Glass milik Apple tidak otomatis tersedia di Android. |

Diperiksa melalui metadata, dokumentasi, manifest dan bagian sumber rilis terkait dari pub.dev. Hanya liquid_glass_widgets yang ditambahkan sementara ke salinan Lite dalam kajian ini. Jangan menumpuk beberapa mesin kaca. Dock studi sekarang berada dalam kolom sendiri dengan latar solid. Agar pembiasan terlihat, letakkan dock di atas konten bergulir dan pisahkan indikator aktif dari lapisan kaca. Jaga kontras dan tutup seluruh angka privat sebelum komposisi efek.

## 7. Urutan migrasi yang disarankan

1. Bekukan perilaku acuan dengan contoh input dan hasil dari Kotlin dan Expo. Bangun tema, gerak, model transaksi, identitas buku, sesi, penyimpanan, antrean dan kerangka empat tab di cabang terpisah.
2. Tuntaskan satu alur dari dompet ke pengeluaran hingga keempat tab. Buka ulang, uji balasan hilang sesudah server menyimpan, login pengguna berbeda, konflik, pembatalan serta perubahan bulan di tiga zona Indonesia. Uji pada buku sintetis saja.
3. Pindahkan transfer, koreksi, jadwal dan pembagian. Lanjutkan widget, laporan, anggaran, tagihan, pinjaman, aset, impor dan pengaturan sesuai inventaris. Bandingkan saldo per rekening dan hasil laporan dengan Expo. Pertahankan kontrol kualitas yang sudah ada.
4. Evaluasi Android dan iOS secara terpisah. Sebelum peralihan, selesaikan antrean lama atau pindahkan dengan UUID utuh secara teruji. Pastikan hanya satu pengirim aktif. Uji jalur kembali ke versi lama tanpa menggandakan transaksi. Persetujuan migrasi berbeda dari izin publikasi.

## Sumber teknis dan pengulangan

[Arsitektur Flutter](https://docs.flutter.dev/app-architecture/guide) dan [offline-first](https://docs.flutter.dev/app-architecture/design-patterns/offline-first) menjelaskan kepemilikan data. [Android edge-to-edge](https://developer.android.com/develop/ui/views/layout/edge-to-edge), [SystemChrome](https://api.flutter.dev/flutter/services/SystemChrome/setEnabledSystemUIMode.html) dan [SafeArea](https://api.flutter.dev/flutter/widgets/SafeArea-class.html) menjelaskan batas tampilan. [Impeller](https://docs.flutter.dev/perf/impeller), [BackdropFilter](https://api.flutter.dev/flutter/widgets/BackdropFilter-class.html), [DevTools](https://docs.flutter.dev/tools/devtools/performance) dan [setup iOS](https://docs.flutter.dev/platform-integration/ios/setup) menjelaskan batas penilaian perangkat.

Dari root repo, jalankan `bash docs/riset-flutter/uji/jalankan.sh` pada Linux dengan Flutter 3.50.4 dan Node 24. Skrip menyiapkan salinan sementara dari Lite dan menjalankan tujuh uji Flutter serta 22 tes TypeScript dari lima berkas. Satu tes Flutter mencatat dua observasi tentang geser dan pembuatan ulang root. Hasil lulus tidak menyatakan keduanya sudah setara Kotlin. Lihat [hasil ringkas](hasil.txt). Tidak ada pengujian server, migrasi uang, APK atau iOS pada riset ini.
