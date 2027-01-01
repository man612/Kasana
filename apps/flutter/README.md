# LAJUR · Flutter Indonesia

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
