# Salinan otomatis ke perangkat

Tahap lanjutan dari [pemeriksaan tautan](../salinan/README.md). Basis Git b16b58fd9. Data sintetis di semua pengujian. Perubahan berada di cabang Flutter Indonesia, tanpa rilis.

## Layar baru

Flutter widget test dengan Inter dan Lucide, respons simulasi dan buku uji di memori. DPR 1, satu piksel berkas per dp. Pengaturan aplikasi dan skala teks standar, tanpa zoom. Penampil gambar bisa menyesuaikan ukuran.

| Keadaan | 320 × 640 dp | 393 × 852 dp |
|---|---|---|
| Konfirmasi pasangan rekening, saldo lokal dan cakupan izin | [Izin](320-izin.png) | [Izin](393-izin.png) |
| Hasil masuk dan jurnal sesudah kembali dari mode privat | [Jurnal setelah digulir](320-salinan.png) | [Jurnal](393-salinan.png) |
| Pengaturan izin tersimpan | [Kelola](320-kelola.png) | [Kelola](393-kelola.png) |

Sebelumnya pemeriksaan hanya menjangkau transaksi yang sudah punya tautan. Sekarang **Salin otomatis** di antara pengelolaan rekening dan pengiriman manual menjelaskan arus masuk. “1 disalin ke perangkat” berarti ada penambahan pada pemeriksaan terakhir. “1 salinan cocok” membandingkan catatan dan nominal dari semua tautan yang diperiksa. Angka tersebut bisa berbeda. Dalam contoh, saldo server dan saldo lokal memiliki nilai awal berbeda. Pengeluaran Rp12.000 hanya dikurangkan sekali di tiap buku.

## Cara memeriksa

1. Gunakan [server dari revisi yang sama](../../../packages/backend/src/services/transactions/incoming.ts). GET /transactions/reviewed/incoming hanya melayani rekening sistem IDR aktif yang dimiliki aktor. Permintaan awal mengambil batas waktu. Permintaan berikutnya membaca ID dan versi sejak batas tersebut, dengan kursor UUID sementara dan maksimal 50 baris per halaman. Rencana, penyesuaian saldo dan transfer dikecualikan.
2. Pada dua sesi uji untuk satu pengguna, buat transaksi sebelum izin. Pilih rekening server dan lokal di satu perangkat. Pastikan sebelum menyetujui tidak ada permintaan daftar masuk. Aktifkan lalu tutup buku ini. Di sesi kedua tambahkan satu pengeluaran bertanggal kemarin, satu yang menyerupai catatan lokal dan satu dari rekening lain.
3. Buka ulang buku. Hanya pengeluaran pertama disalin. Muat ulang tanpa perubahan, saldo harus tetap sama. Matikan dan aktifkan lagi, periksa bahwa transaksi pada masa izin mati tetap di luar cakupan. Gunakan pengaturan lokal untuk menghentikan seluruh izin tanpa login atau jaringan.
4. [Uji dua sesi API](../../../apps/flutter/tool/incoming_test.dart) menggunakan Better Auth, PostgreSQL dan Redis uji terisolasi di loopback, SQLCipher pada host dan penyimpanan kredensial simulasi. Sesi pengguna lain ditolak. [Uji Flutter](../../../apps/flutter/test/incoming_test.dart) menyimulasikan 51 ID, jaringan terputus di halaman dua, versi berubah, pencabutan saat membaca, pending kirim, pembatalan di dalam transaksi SQL, privasi, pencabutan luring, dan tombol Matikan setinggi minimal 48 dp. [Migrasi v5](../../../apps/flutter/test/protected_test.dart) mempertahankan saldo dan tautan tanpa memberi izin.
5. Dari apps/flutter, jalankan perintah berikut dengan lingkungan yang sudah disiapkan. Tes tool memerlukan API sintetis terisolasi di 127.0.0.1 port 8090. Jangan arahkan ke data pengguna.

```sh
flutter analyze --no-pub
flutter test --no-pub -r expanded
flutter test --no-pub -r expanded --concurrency=1 tool/*_test.dart
RECEIPT_OUT="$PWD/../../docs/review-flutter-indonesia/masuk" flutter test --no-pub test/incoming_test.dart
```

## Batas

- [Izin](../../../apps/flutter/lib/data/incoming_store.dart) disimpan dalam SQLCipher v6 di perangkat untuk satu origin, aktor dan buku. Penulisan atomik berlaku per pasangan rekening. Satu rekening lain dapat selesai meskipun ada yang gagal. Izin tetap ada setelah keluar dan baru berlaku kembali saat pengguna yang sama membuka buku. Mematikan tidak menghapus catatan lama.
- [Pemindaian](../../../apps/flutter/lib/data/incoming.dart) memeriksa semua ID sejak izin agar baris yang terlambat terlihat tidak dilompati. Waktu dan beban bertambah bersama riwayat. Isi baru dibaca dari by-ids dan dicocokkan dengan versi. Tidak ada kunci lintas jaringan. Perubahan setelah pembacaan dapat baru terlihat di pemeriksaan berikut. Kesamaan nilai dan tanggal lokal adalah alasan menunda transaksi yang berpotensi ganda, bukan bukti identitas. Catatan terpisah yang berbeda tanggal atau nominal tetap perlu ditinjau.
- Belum ada unggah otomatis, sinkronisasi latar belakang, penyamaan saldo awal, replikasi penghapusan atau penggabungan konflik tanggal, kategori dan metode pembayaran. Pengeluaran yang tidak punya pemetaan, catatan majemuk dan entri serupa perlu pemeriksaan di jurnal server. Salinan yang sudah tertaut dilindungi dari penghapusan manual lokal.

## Hasil dan APK uji

Flutter analyze dan pemeriksaan TypeScript backend bersih. 83 tes host dan 7 tes API terisolasi lulus. Pemeriksaan statis mencocokkan 96 rute web dan 11 widget Expo. Ini inventaris cakupan. Fungsi yang masih sebagian tercatat di [matriks](../../FLUTTER-PARITAS.md).

Kedua varian dibangun dengan Flutter profile ARM64, ID aplikasi `id.lajur.lab.lajur`. Gunakan profil Android uji terpisah karena keduanya memakai ruang data yang sama. Arsip, tanda tangan v2 dan libsqlcipher4.so arm64-v8a terverifikasi. Pemeriksaan libapp.so menemukan jalur incoming, asal loopback dan teks Salin otomatis hanya pada varian server. Tidak ada perangkat ADB terhubung. Moto G45, TalkBack, performa perangkat nyata, iOS dan HTTPS pada Android belum diuji.

```sh
flutter build apk --profile --split-per-abi --target-platform android-arm64 --no-pub
flutter build apk --profile --split-per-abi --target-platform android-arm64 --no-pub --dart-define=LAJUR_API_ORIGIN=https://127.0.0.1:8443
```

- Lokal, tanpa menu Buku server. SHA-256 `a21a2ba81f615b877f670116a6e2ddd45b93e110cdb78defe4f97e70788662a7`.
- Buku server, SHA-256 `db265d5c2ecb0277833512993a31a23e4bdecb2cb7eeafed7d256a635f1cb282`. Loopback mengarah ke Android itu sendiri. Server tidak disertakan. Diperlukan API uji terisolasi yang terjangkau di alamat tersebut, sertifikat HTTPS tepercaya yang sesuai, serta pengaturan Better Auth dan CORS yang mengizinkan origin itu. Jangan mematikan pemeriksaan sertifikat.
