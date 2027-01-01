# Perubahan tujuan setelah pengguna memberi izin

Pada [e21be1899](https://github.com/man612/Kasana/commit/e21be1899916ca3c93a8c387e790ad5e8be73192), perangkat memeriksa tujuan sebelum mengirim, sedangkan server memeriksa saldo dan kepemilikan. Perubahan nama sesudah pembacaan terakhir bisa luput jika saldo tetap. Kini **Kirim saat terhubung?** menampilkan nama kategori server di bawah rekening tujuan. Sebagai contoh, kategori lokal **Makan & minum** dipasangkan dengan **Makan di luar**.

## Bukti layar dari tahap ini

Seluruh PNG dan video di direktori ini dirender ulang oleh Flutter host dengan data sintetis dan respons API simulasi, DPR 1. Tanpa zoom atau perubahan skala teks. Penampil bisa mengecilkan gambar. Layar Periksa dan Diterima dipertahankan sebagai pembanding alur. Bagian yang berubah adalah persetujuan serta penanganan konflik.

| Keadaan | 320 × 640 dp | 393 × 852 dp |
|---|---|---|
| Kategori lokal, tujuan server dan saldo sebelum menyetujui | [Izin](320-izin.png) | [Izin](393-izin.png) |
| Kembali ke struk sebelum menyimpan | [Periksa](320-periksa.png) | [Periksa](393-periksa.png) |
| Server menerima satu catatan | [Diterima](320-diterima.png) | [Diterima](393-diterima.png) |
| Nama kategori berganti saat saldo tetap Rp250.000 | [Tertahan sebelum kirim](320-berubah.png) | Tidak direkam |
| Saldo berubah menjadi Rp238.000 | [Tertahan sebelum kirim](320-tertahan.png) | Tidak direkam |
| Nama berubah sesudah pemeriksaan terakhir | [Periksa perubahan](320-konflik.png) | Tidak direkam |

[Gerak persetujuan, 320 × 640 dp](320-persetujuan.mp4) memuat 89 bingkai dari jam uji Flutter berlangkah 40 ms, selama 3,56 detik. Rekaman menunjukkan pembukaan panel, persetujuan dan kembali ke draf. Tidak mengukur latensi jaringan atau kecepatan Android.

## Dua keadaan yang memerlukan tindakan berbeda

- **Tertahan** berarti belum ada perintah yang dikirim. Bandingkan nilai lama dengan keadaan sekarang di Pengiriman lokal. Membatalkan izin mempertahankan jurnal. Warna kuning disertai keterangan tentang perubahan.
- **Periksa perubahan** tampil ketika perintah sudah disiapkan dan masih memerlukan bukti. Muat ulang bukti terlebih dahulu. Jika belum ada bukti, pengguna dapat meminta pembatalan dengan UUID yang sama. Permintaan terlambat yang sudah tersimpan menghasilkan bukti transaksi. Jika pembatalan menang, server mencegah pencatatan dengan UUID tersebut. Tombol kirim ulang manual dan otomatis disembunyikan selama perbedaan terdeteksi.

## Pengujian dan batas

1. [Migrasi SQLCipher v8 ke v9](../../../apps/flutter/test/protected_test.dart) mempertahankan saldo Rp7.000 dan menahan izin lama yang belum menyimpan nama kategori. Pembacaan server baru tidak mengisi persetujuan lama. [Uji antrean](../../../apps/flutter/test/reviewed_test.dart) memeriksa penyelesaian lewat bukti atau pembatalan tanpa mengirim ulang perintah lama.
2. [Uji widget](../../../apps/flutter/test/incoming_test.dart) memeriksa perubahan nama sebelum dan saat pengiriman. Setelah penolakan, Periksa bukti tidak mengulang POST. Dua tombol struk berukuran minimal 48 × 48 dp. Untuk merekam ulang, jalankan `SEND_MOTION=1 RECEIPT_OUT=<direktori-sementara> flutter test --no-pub test/incoming_test.dart --plain-name 'Izin keluar'` dari apps/flutter.
3. [Uji integrasi](../../../apps/flutter/tool/outgoing_test.dart) menggunakan dua sesi akun sintetis, API HTTP lokal, PostgreSQL dan Redis terisolasi serta SQLCipher sementara. Sesi kedua mengganti nama rekening, lalu pada percobaan lain mengganti nama kategori tepat sebelum POST. Dua penolakan HTTP 409 bertahan saat dicoba ulang setelah membuka kembali buku. Saldo Rp78.500 tetap dan jurnal tidak memiliki kedua catatan. Pembatalan melepaskan reservasi lokal.
4. Setelah meninjau nama baru, pengeluaran Rp3.000 tercatat satu kali. Pengulangan identik sesudah penggantian nama berikutnya mengembalikan bukti lama, saldo Rp75.500. Mengganti isi izin dengan UUID lama ditolak. Kunci kategori yang keliru juga ditolak. Pemasukan Rp12.000 tercatat sekali, saldo akhir Rp87.500.
5. [Kontrak API](../../../packages/backend/src/controllers/transactions.controller/reviewed.ts) menerima kolom approval untuk [pengiriman berizin](../../../apps/flutter/lib/data/outgoing.dart). [Server](../../../packages/backend/src/services/transactions/reviewed-command.ts) memeriksa nama rekening, nama dan kunci kategori pribadi di bawah kunci baris sebelum pencatatan baru. Jalur manual tanpa kolom tersebut tetap memakai kontrak sebelumnya. Gunakan aplikasi dan API dari revisi yang sama. Tidak ada migrasi PostgreSQL.

Pemeriksaan ini tidak mendeteksi perubahan yang dikembalikan persis ke nilai lama sebelum penulisan. Catatan mirip yang tiba sesudah pemeriksaan perangkat dan diimbangi transaksi lain masih dapat luput jika saldo akhirnya sama. Sinkronisasi latar, perangkat Android fisik, TalkBack, HTTPS perangkat serta iOS belum diuji di tahap ini.

## Hasil verifikasi tahap ini

Analisis Flutter, pemeriksaan format Dart, typecheck backend, oxlint dan oxfmt untuk kedua berkas TypeScript lulus. Sebanyak 99 tes Flutter host dan 8 kasus integrasi API lulus. Inventaris statis cocok dengan 96 ID rute web dan 11 ID widget Expo. Lihat [matriks fungsi](../../FLUTTER-PARITAS.md).

Kedua APK profile berisi libsqlcipher4.so dan migrasi v9, khusus arm64-v8a. Tanda tangan v2 dan integritas ZIP diperiksa. Varian server memuat alamat https://127.0.0.1:8443 dan memerlukan API uji HTTPS tepercaya yang bisa dijangkau dari perangkat. Varian lokal tidak memuat alamat itu. ID paket sama, gunakan profil uji Android terpisah. Biner disimpan di luar Git.

| Varian | SHA-256 |
|---|---|
| Lokal | `505e0d4f10843cd82440ef9e715e98d5f82d7b4816498c2ce5fb8c1be6f2a060` |
| Server | `4fd7bf77f878dbb27bd6ac9c5cc6d028f7903c371f0beeefbb000a594a2782b0` |
