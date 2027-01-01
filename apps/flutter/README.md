# LAJUR · Flutter Indonesia

**[Daftar migrasi per menu dan widget](../../docs/FLUTTER-PARITAS.md)** mencatat bukti lokal, simulasi, batas fitur dan kriteria pengujian yang tersisa.

Cabang migrasi terpisah `product/flutter-indonesia`. Android memakai ID uji `id.lajur.lab.lajur`. iOS masih memerlukan Mac. Gunakan data sintetis saja. Penyimpanan lokal di sandbox perangkat, tanpa enkripsi tambahan untuk buku SQLite, tanpa cadangan, tanpa impor Expo, dan tanpa koneksi otomatis ke server. Privasi menyamarkan angka pada layar.

## Menjalankan

Gunakan Flutter stable 3.50.4 dan Dart 3.14.4. Dari direktori ini jalankan `flutter pub get`, `flutter analyze`, `flutter test` dan `flutter run` pada perangkat uji. Android memerlukan JDK 17, SDK 36 dan NDK Flutter. Untuk pemeriksaan APK lokal gunakan `flutter build apk --debug --target-platform android-arm64`. Jangan unggah kunci atau APK.

Mulai dengan Tambah rekening, isi saldo awal dan pilih satu dari sembilan gambar asli. Gunakan + untuk memeriksa draf sebelum disimpan. Saat memilih tanggal lampau, saldo sesudahnya adalah saldo buku saat ini setelah posting. Grafik memuat enam bulan terakhir, jurnal mencakup seluruh riwayat. Data contoh hanya ada di test/demo.dart.

## Struktur dan alasan

- lib/book.dart mengelola uang rupiah bulat, waktu UTC dan proyeksi WIB/WITA/WIT. Satu entri transfer mendebit dan mengkredit dua rekening berbeda. Identitas rekening lokal memakai indeks tetap dan hanya mendukung penambahan.
- lib/data/ledger.dart menyimpan buku dengan Drift dan SQLite di isolate. lib/controller.dart mengurutkan operasi melalui Riverpod. Perubahan finansial baru dikirim ke tampilan sesudah penulisan diterima. Seluruh tab membaca snapshot yang sama. Daftar jurnal masih dimuat sekaligus, perlu paginasi sebelum evaluasi data besar.
- lib/design.dart mengatur token, angka, ikon, ukuran sentuh dan gerak bersama. lib/main.dart merakit halaman. lib/wallet.dart memisahkan respons pegas kartu dari perpindahan halaman. lib/entry.dart memuat Catat, Periksa dan kalender. lib/reports.dart memakai bulan yang sama untuk batang, cincin dan daftar.
- Aset Pipit dari studi di apps/flutter_studio menggunakan WebP dan timeline klip. Renderer Rive dan Blender tidak dibawa ke aplikasi ini. Kaca terbatas pada dock. Privasi, kontras tinggi dan reduced motion memakai permukaan solid.

Modifikasi LAJUR berasal dari proyek MoneyMatter. AGPL-3.0-only sesuai LICENSE dan pemberitahuan repositori. Font Inter mengikuti assets/OFL.txt. Pertahankan atribusi dan hak pemilik masing-masing merek kartu.

## Pertimbangan pustaka

Cuplikan pub.dev pada 1 Januari 2027 waktu lingkungan uji. Kolom unduhan adalah downloadCount30Days dari API publik saat pemeriksaan. Angka ini berubah, mencakup unduhan otomatis dan tidak mengukur pengguna unik atau pertumbuhan.

| Paket | Unduhan 30 hari | Pertimbangan |
|---|---:|---|
| [Flutter Riverpod](https://pub.dev/api/packages/flutter_riverpod/score) | 5.261.109 | Notifier dengan override untuk menguji pemasok data serta jam. Pembanding [flutter_bloc](https://pub.dev/api/packages/flutter_bloc/score) 2.633.211 dan [provider](https://pub.dev/api/packages/provider/score) 2.127.230. |
| [Drift](https://pub.dev/api/packages/drift/score) | 2.391.321 | Transaksi, migrasi serta isolate bawaan. [sqflite](https://pub.dev/api/packages/sqflite/score) lebih banyak diunduh, 5.014.723. |
| [Dio](https://pub.dev/api/packages/dio/score) | 6.217.174 | Batas waktu dan kebijakan pengalihan eksplisit untuk rute terautentikasi. |
| [Flutter Secure Storage](https://pub.dev/api/packages/flutter_secure_storage/score) | 7.902.759 | Tempat sesi dan antrean terpisah dari data lokal. Plugin perangkat belum diuji. |
| [Liquid Glass Widgets](https://pub.dev/api/packages/liquid_glass_widgets/score) | 225.313 | Efek eksperimental di satu lapis dock. Biaya GPU belum diukur. |

Ikuti [arsitektur Flutter](https://docs.flutter.dev/app-architecture/guide) untuk membatasi dependensi antarlapis. Tab menggunakan PageController agar geometri dan konflik gestur dapat dibandingkan dengan Kotlin. Belum ada kebutuhan deep link di buku lokal. Detail kajian ada di [riset migrasi](../../docs/riset-flutter/README.md).

## Batas integrasi

- lib/data/reviewed.dart adalah adaptor terpisah untuk kontrak [perintah Expo](../mobile/src/ledger.ts), [pengiriman](../mobile/src/api.ts) dan [rute backend](../../packages/backend/src/routes/transactions.route.ts). Antrean berisi hingga 24 perintah per kombinasi server HTTPS, pengguna dan buku. Klien mengikat satu cookie ke permintaan, memeriksa profil dan memvalidasi bukti sebelum melepas perintah. Hanya pengeluaran, pemasukan dan transfer biasa yang dimodelkan.
- Pengujian memakai penyimpanan memori dan transport simulasi. Login Better Auth, kredensial perangkat, sinkronisasi sesi dan pemulihan setelah kehilangan koneksi ke server nyata belum terintegrasi. Jangan menyambungkan antrean ke indeks rekening lokal. Hindari dua pengirim aktif selama migrasi. Pengujian penolakan harus diulang pada server terisolasi sebelum aktivasi.
- lib/dashboard.dart mengatur susunan dompet, arus kas, ringkasan kategori dan tren, daftar terbaru serta anggaran. Batas per bulan disimpan di preferensi. Koreksi, rencana, pemisahan transaksi, impor, pinjaman, tagihan dan seluruh katalog widget Expo masih perlu dipindahkan.

Jalankan `bash tool/evidence.sh /tmp/lajur-bukti-baru` untuk membuat ulang [bukti](../../docs/review-flutter-indonesia/README.md) dari tes dengan data sintetis. Gunakan direktori baru.
