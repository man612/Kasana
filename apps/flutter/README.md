# LAJUR · Flutter Indonesia

**[Daftar migrasi per menu dan widget](../../docs/FLUTTER-PARITAS.md)** mencatat bukti lokal, simulasi, batas fitur dan kriteria pengujian yang tersisa.

Cabang migrasi terpisah `product/flutter-indonesia`. Android memakai ID uji `id.lajur.lab.lajur`. iOS masih memerlukan Mac. Gunakan data sintetis saja. Penyimpanan lokal di sandbox perangkat, tanpa enkripsi tambahan untuk buku SQLite, tanpa cadangan, tanpa impor Expo, dan tanpa koneksi otomatis ke server. Privasi menyamarkan angka pada layar.

## Menjalankan

Gunakan Flutter stable 3.50.4 dan Dart 3.14.4. Dari direktori ini jalankan `flutter pub get`, `flutter analyze`, `flutter test` dan `flutter run` pada perangkat uji. Android memerlukan JDK 17, SDK 36 dan NDK Flutter. Untuk pemeriksaan APK lokal gunakan `flutter build apk --debug --target-platform android-arm64`. Jangan unggah kunci atau APK.

Mulai dengan Tambah rekening, isi saldo awal dan pilih satu dari sembilan gambar asli. Gunakan + untuk memeriksa draf sebelum disimpan. Saat memilih tanggal lampau, saldo sesudahnya adalah saldo buku saat ini setelah posting. Grafik memuat enam bulan terakhir, jurnal mencakup seluruh riwayat. Data contoh terpisah di test dan katalog tool/studio.dart.

## Struktur dan alasan

- lib/book.dart mengelola uang rupiah bulat, waktu UTC dan proyeksi WIB/WITA/WIT. Satu entri transfer mendebit dan mengkredit dua rekening berbeda. Identitas rekening lokal memakai indeks tetap dan hanya mendukung penambahan.
- lib/data/ledger.dart menyimpan buku dengan Drift dan SQLite di isolate. lib/controller.dart mengurutkan operasi melalui Riverpod. Perubahan finansial baru dikirim ke tampilan sesudah penulisan diterima. Seluruh tab membaca snapshot yang sama. Widget jurnal lokal dibangun sesuai area terlihat. Pembacaan awal SQLite masih memuat seluruh buku.
- lib/design.dart mengatur token, angka, ikon, ukuran sentuh dan gerak bersama. lib/main.dart merakit halaman. lib/wallet.dart memisahkan respons pegas kartu dari perpindahan halaman. lib/entry.dart memuat Catat, Periksa dan kalender. lib/reports.dart memakai bulan yang sama untuk batang, cincin dan daftar.
- Aset Pipit dari studi di apps/flutter_studio menggunakan WebP dan timeline klip. Renderer Rive dan Blender tidak dibawa ke aplikasi ini. Kaca terbatas pada dock. Privasi, kontras tinggi dan reduced motion memakai permukaan solid.

Modifikasi LAJUR berasal dari proyek MoneyMatter. AGPL-3.0-only sesuai LICENSE dan pemberitahuan repositori. Font Inter mengikuti assets/OFL.txt. Pertahankan atribusi dan hak pemilik masing-masing merek kartu.

## Pertimbangan pustaka

Cuplikan pub.dev pada 1 Januari 2027 waktu lingkungan uji. Kolom unduhan adalah downloadCount30Days dari API publik saat pemeriksaan. Angka ini berubah, mencakup unduhan otomatis dan tidak mengukur pengguna unik atau pertumbuhan.

| Paket                                                                               | Unduhan 30 hari | Pertimbangan                                                                                                                                                                                                               |
| ----------------------------------------------------------------------------------- | --------------: | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| [Flutter Riverpod](https://pub.dev/api/packages/flutter_riverpod/score)             |       5.261.109 | Notifier dengan override untuk menguji pemasok data serta jam. Pembanding [flutter_bloc](https://pub.dev/api/packages/flutter_bloc/score) 2.633.211 dan [provider](https://pub.dev/api/packages/provider/score) 2.127.230. |
| [Drift](https://pub.dev/api/packages/drift/score)                                   |       2.391.321 | Transaksi, migrasi serta isolate bawaan. [sqflite](https://pub.dev/api/packages/sqflite/score) lebih banyak diunduh, 5.014.723.                                                                                            |
| [Dio](https://pub.dev/api/packages/dio/score)                                       |       6.217.174 | Batas waktu dan kebijakan pengalihan eksplisit untuk rute terautentikasi.                                                                                                                                                  |
| [Flutter Secure Storage](https://pub.dev/api/packages/flutter_secure_storage/score) |       7.902.759 | Tempat sesi dan antrean terpisah dari data lokal. Plugin perangkat belum diuji.                                                                                                                                            |
| [Liquid Glass Widgets](https://pub.dev/api/packages/liquid_glass_widgets/score)     |         225.313 | Efek eksperimental di satu lapis dock. Biaya GPU belum diukur.                                                                                                                                                             |

Ikuti [arsitektur Flutter](https://docs.flutter.dev/app-architecture/guide) untuk membatasi dependensi antarlapis. Tab menggunakan PageController agar geometri dan konflik gestur dapat dibandingkan dengan Kotlin. Belum ada kebutuhan deep link di buku lokal. Detail kajian ada di [riset migrasi](../../docs/riset-flutter/README.md).

## Design Studio

Buka **Atur dasbor → Design Studio**. Sesuaikan sudut, jarak, aksen putih atau biru dan waktu gerak. Pratinjau mengikuti rekening lokal dan mengunci privasi bila saldo sedang disamarkan. Coba formulir dan struk tanpa menyimpan transaksi. Terapkan desain menyimpan satu kode di preferensi Drift. Gunakan tampilan bawaan untuk kembali. Sakelar privasi dan pengurangan gerak di Studio hanya untuk pratinjau. Pengaturan aksesibilitas sistem tetap didahulukan.

Katalog browser menggunakan rekening sintetis dan komponen dari [components.dart](lib/components.dart). Jalankan `flutter run -d chrome -t tool/studio.dart` atau bangun dengan `flutter build web -t tool/studio.dart --no-web-resources-cdn --no-wasm-dry-run`. Sajikan direktori build/web melalui server HTTP lokal. Gunakan **Salin JSON** di katalog dan **Muat JSON** di aplikasi untuk mencoba preset. Skema LAJUR versi 1 hanya berisi radius, padding, motionMs dan accent selain nomor versi. Rentang valid 8–32 dp, 10–20 dp, 180–540 ms dan white atau blue. Tidak ada pemuatan kode atau URL dari preset.

Mix 2.5.0 mengatur permukaan, Naked UI 2.0.0-rc.4 menangani interaksi rekening, Remix 1.0.0-rc.7 menangani tombol, Motor 2.0.0 dan Motor Widgets 0.1.0+1 menggerakkan kapsul dan sentuhan. Flutter Animate memberi efek muncul pada struk. Widgetbook hanya untuk pengembangan. Versi kandidat rilis dikunci. Biarkan mode ini opsional sampai pengujian Moto. Tidak ada Mix Winds, Mix Protocol atau migrasi aset.

## Buku server sintetis

Secara bawaan tombol server tidak muncul dan aplikasi tetap lokal. Untuk pengujian, tetapkan origin HTTPS tepercaya tanpa path atau garis miring akhir melalui `flutter run --dart-define=LAJUR_API_ORIGIN=https://host-uji.example`. Ganti host contoh dengan server uji yang mengizinkan origin tersebut di Better Auth dan CORS. Jangan jalankan pengirim Expo untuk buku yang sama. Pilih **Atur dasbor → Buku server**, daftar atau masuk dengan akun sintetis. Mata uang awal IDR. Tutup layar untuk kembali ke SQLite. Gunakan Keluar untuk mencabut sesi. Perangkat menyimpan cookie dan antrean terpisah per origin, pengguna dan buku IDR di Secure Storage.

- Jurnal server memiliki filter rekening, bulan, catatan dan nominal. Setiap halaman berisi hingga 30 baris. Ekspor halaman CSV hanya menyalin ke papan klip setelah konfirmasi. Impor mutasi melalui **Catat di server** menerima hingga 20 baris seperti `R01;2026-12-31 10:15;-3000;Kopi` dengan waktu lokal buku.
- Perintah transaksi masuk antrean sebelum pengiriman. Gunakan Coba lagi dengan UUID tetap atau Minta pembatalan untuk memeriksa hasil di server. Perintah yang sudah dicatat tetap ada di jurnal. Perubahan saldo mengikuti pembacaan server. Pembuatan entitas, pembayaran tagihan dan pemulihan sampah memakai endpoint tersendiri tanpa antrean. Muat ulang jika koneksi terputus sebelum mencoba lagi.
- **Rencana, aset dan pengaturan** memuat tagihan, pinjaman, kendaraan, target, portofolio, kekayaan bersih, kategori, tag, anggaran dan sampah. Lihat [batas tiap alur](../../docs/FLUTTER-PARITAS.md). Tidak ada replikasi SQLite ke server atau impor data Expo.

### Uji integrasi terisolasi

Dari root dengan dependensi npm terpasang dan Docker siap, jalankan `bash scripts/mobile-dev.sh`. Setelah API lokal siap, jalankan `flutter test tool/server_test.dart` dari apps/flutter. Adaptor khusus tes mengarahkan permintaan sintetis ke 127.0.0.1:8090 dengan origin pengembangan, memeriksa pengalihan dinonaktifkan dan menggunakan memori untuk brankas. Tes ini tidak menguji TLS, Android Keystore atau pematian proses OS. Uji tanpa server tetap menggunakan `flutter test`.

Jalankan `bash tool/evidence.sh /tmp/lajur-bukti-baru` untuk membuat ulang [bukti](../../docs/review-flutter-indonesia/README.md) dari tes dengan data sintetis. Gunakan direktori baru.
