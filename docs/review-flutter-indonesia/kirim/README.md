# Pengiriman satu transaksi lokal dengan izin

Pada [b5b450ffe](https://github.com/man612/Kasana/commit/b5b450ffea75c68ed0bacaacfe1f87039787c125), pengiriman dimulai dari Buku server setelah mencatat di perangkat. Kini [Periksa transaksi](../../../apps/flutter/lib/entry.dart) juga menawarkan satu pengiriman untuk draf yang memenuhi syarat. Pilihan mati setiap kali membuka atau mengubah draf. Urutan catat tetap sama. Tanpa izin, jurnal tetap lokal.

## Layar dan gerak baru

Semua gambar dan video berasal dari Flutter host, DPR 1, tanpa zoom atau perubahan skala teks. Penampil dapat menyesuaikan ukuran. Widget asli menggunakan Inter dan Lucide dengan data dan respons server simulasi. Pada kedua ukuran, tes mengukur **Ubah isian** dan **Simpan** minimal 48 × 48 dp. Ruang antarbaris metadata pada struk berpasangan dikurangi agar nominal, akun, izin dan perubahan saldo terlihat bersama pada contoh sempit.

| Keadaan | 320 × 640 dp | 393 × 852 dp |
|---|---|---|
| Periksa pengguna, catatan dan saldo acuan server | [Izin](320-izin.png) | [Izin](393-izin.png) |
| Kembali ke draf, saldo awal dan akhir lokal | [Periksa](320-periksa.png) | [Periksa](393-periksa.png) |
| Konfirmasi satu pengiriman | [Diterima](320-diterima.png) | [Diterima](393-diterima.png) |
| Saldo berubah, cabut izin tanpa menghapus jurnal | [Tertahan](320-tertahan.png) | Tidak direkam |

[Gerak persetujuan, 320 × 640 dp](320-persetujuan.mp4) menunjukkan pembukaan panel dari struk, pemilihan izin dan kembalinya pengguna ke draf. Durasi 3,56 detik dari 89 bingkai dengan langkah jam tes 40 ms. Tidak mengukur kecepatan perangkat atau waktu jaringan. Untuk membuat ulang gunakan `SEND_MOTION=1 RECEIPT_OUT=<direktori sementara> flutter test --no-pub test/incoming_test.dart --plain-name 'Izin keluar'` dari apps/flutter.

## Skenario yang teruji

- [Uji widget dan buku lokal](../../../apps/flutter/test/incoming_test.dart) menggunakan pengeluaran Rp12.000. Saldo lokal turun dari Rp1.000.000 menjadi Rp988.000 saat disimpan. Buku server yang disamarkan belum mengirim. Setelah ditampilkan, saldo server menjadi Rp238.000 dari Rp250.000. Memuat ulang tidak mengulang debit. Dalam kasus terpisah, perubahan saldo sebelum kirim memblokir transaksi. Pembatalan izin mempertahankan nominal lokal. Tes juga memeriksa dugaan ganda dengan saldo acuan tetap, perubahan draf, edit dan pembuangan catatan, pencabutan dan putusnya proyeksi antrean.
- [Migrasi](../../../apps/flutter/test/protected_test.dart) dari SQLCipher v7 mempertahankan saldo, izin masuk dan ID yang perlu diperiksa. Tidak ada izin keluar bawaan. [Penyimpanan v8](../../../apps/flutter/lib/data/outgoing_store.dart) menyimpan jurnal dan izin secara atomik. Peralihan dari izin ke reservasi juga atomik. Salinan perintah memungkinkan pemulihan UUID dan isi yang sama bila antrean aman belum tertulis. Status pembatalan yang sudah tersimpan tetap dihormati.
- [Integrasi dua sesi](../../../apps/flutter/tool/outgoing_test.dart) memakai akun sintetis, API lokal melalui HTTP, PostgreSQL dan Redis terisolasi serta berkas SQLCipher sementara di host. Dari saldo awal Rp100.000, Rp2.000 tetap lokal. Server menerima Rp15.000 lalu respons sengaja diputus. Setelah antrean aman simulasi dihilangkan dan buku dibuka ulang, pembacaan bukti menautkan ID tanpa mendebit ulang. Pengiriman Rp5.500 menghasilkan Rp79.500 di server dan Rp77.500 di perangkat. Selisih sesuai pengeluaran lokal.
- Sesi kedua membelanjakan Rp1.000. Pengiriman Rp4.200 tertahan hingga dibuka ulang. Kasus berikutnya menjeda halaman saat pemeriksaan bukti sebelum POST. Pemeriksaan ulang dan pembatalan dengan UUID sama mempertahankan saldo server Rp78.500 dan membebaskan catatan lokal.

## Batas

[Pengiriman](../../../apps/flutter/lib/data/outgoing.dart) berlaku untuk pemasukan dan pengeluaran baru dengan pasangan rekening pribadi IDR aktif dan kategori terpetakan satu-satu. Belum berlaku untuk transfer, jadwal, penghapusan atau perubahan lama. Jalur manual tetap ada. Hingga tiga izin diproses berurutan per pemuatan aktif dengan nominal terbuka. Konflik pertama menghentikan pemrosesan. Jika bukti belum jelas, pengguna perlu memeriksa atau menyetujui percobaan ulang. Tidak ada sinkronisasi latar. Server memeriksa saldo saat menulis. Pemeriksaan awal nama rekening dan entri mirip di klien tidak mengunci metadata server terhadap perubahan serentak.

Uji perangkat fisik, TalkBack, penyimpanan kunci Android, proses Android dihentikan paksa, HTTPS perangkat, iOS dan performa Moto G45 masih terbuka. Dua varian APK profile ARM64 memakai ID uji yang sama. Pisahkan profil Android dan gunakan hanya data sintetis. Varian server membutuhkan endpoint uji terpercaya di https://127.0.0.1:8443 dari perangkat.

## Pemeriksaan tahap ini

Analisis Flutter bersih. 95 tes host lulus, termasuk migrasi SQLCipher. Enam tes izin keluar juga lulus saat merekam ulang dengan waktu sintetis yang sama pada kedua buku dan mengukur tombol. Delapan tes integrasi dari tool lulus. Inventaris statis memuat 96 ID rute web dan 11 ID widget Expo. Periksa [matriks](../../FLUTTER-PARITAS.md) untuk status fungsi masing-masing.

Dua APK terpisah diperiksa dengan apksigner v2, aapt, uji integritas ZIP dan pemeriksaan libapp.so. Keduanya memuat libsqlcipher4.so. URL loopback dan menu pengiriman lokal hanya terdeteksi pada varian server. APK disimpan di luar Git.

| Profile ARM64 | SHA-256 |
|---|---|
| Lokal | `012f48abad0b762f8e39cc1f37fc08ee4b584a5da0f4752b9d5a5d0a1ce12993` |
| Server | `493c9cfe200c65b190a8bbc9c5b07ac7380ed015b0dca184ed89b72b51f23c3a` |
