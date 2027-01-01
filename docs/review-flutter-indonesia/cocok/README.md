# Bandingkan transaksi mirip

Perubahan setelah [708cec07b](https://github.com/man612/Kasana/commit/708cec07b38648041c91142b3f3d52de914e5eaa). Sebelumnya **Salin otomatis** menghitung entri yang ditunda. Setelah salah satu catatan lokal berubah, hasil pemindaian berikutnya bisa berbeda. Kini ID transaksi yang berpotensi ganda disimpan di SQLCipher v7 bersama revisi izin. Ketika satu transaksi ditautkan, entri lainnya tetap menunggu keputusan, termasuk setelah aplikasi dibuka lagi.

## Bukti baru di Flutter host

Tangkapan widget dengan data sintetis, respons API simulasi, font Inter dan Lucide. DPR 1, tanpa zoom atau perubahan skala teks. Penampil dapat menyesuaikan skala tampilan. Dua ukuran memakai komponen dari [layar perbandingan](../../../apps/flutter/lib/match_review.dart).

| Keadaan | 320 × 640 dp | 393 × 852 dp |
|---|---|---|
| Catatan server dan kandidat lokal | [Pilih](320-bandingkan.png) | [Pilih](393-bandingkan.png) |
| Pertahankan saldo dan isi lokal | [Tautkan](320-tautkan.png) | [Tautkan](393-tautkan.png) |
| Dampak bila disalin sebagai transaksi baru | [Terpisah](320-terpisah.png) | [Terpisah](393-terpisah.png) |
| Buku disamarkan | [Privat](320-privat.png) | [Privat](393-privat.png) |

[Rekaman panel 320 × 640 dp](320-perbandingan.mp4) berdurasi 8,48 detik. Sebanyak 212 bingkai dirender Flutter dengan langkah jam uji 40 ms. Tidak ada pengukuran kecepatan layar perangkat. Jeda untuk pemeriksaan test tidak mewakili latensi jaringan. Urutan menampilkan pembandingan, pilihan terpisah yang dibatalkan, penautan, mode privat dan buka kembali. Panel tunggal mempertahankan nominal server. Isi pilihan berganti dalam 190 ms dengan perpindahan 6 dp. Bagian ini mengikuti preferensi pengurangan gerak. Tombol Kembali dan event Back pada langkah konfirmasi kembali ke pilihan.

Contoh menunjukkan pengeluaran Rp12.000 pada 07.00 WIB via QRIS dan catatan lokal pada 07.03 WIB via tunai. Kesamaan nominal serta tanggal hanya memberi kandidat. Konfirmasi **Tautkan tanpa menyalin** menjaga saldo lokal Rp988.000. Catatan berbeda tetap bisa muncul di laporan koreksi. Memilih **Salin sebagai transaksi baru** menunjukkan saldo akhir Rp976.000. Pengguna harus mengonfirmasi sebelum nilai berubah.

## Pemeriksaan keamanan dan data

- [Flutter](../../../apps/flutter/test/incoming_test.dart) menguji perubahan transaksi lokal saat panel terbuka, pembatalan penulisan di tengah transaksi, pencabutan izin saat membaca, pilihan di antara kandidat dengan ID berbeda, kembali tanpa menyimpan, serta saldo setelah kedua keputusan. Dalam mode privat, nama rekening, catatan dan nominal contoh tidak ditemukan di pohon semantik Flutter. Tidak ada klaim TalkBack perangkat.
- [Penyimpanan](../../../apps/flutter/lib/data/incoming_store.dart) memeriksa revisi izin, antrean pengiriman yang belum selesai dan tautan. Pembuatan tautan, penghapusan tanda tertahan dan perubahan jurnal diselesaikan dalam satu transaksi lokal. [Migrasi SQLCipher](../../../apps/flutter/test/protected_test.dart) mempertahankan izin v6 dan tidak menambahkan izin pada buku v5. Yang disimpan di tabel penahanan hanya ID dan revisi izin. Pencabutan menghapus antrean tinjauan izin itu tanpa menghapus jurnal.
- [Uji integrasi](../../../apps/flutter/tool/incoming_test.dart) memakai dua sesi pengguna yang sama serta satu aktor lain pada API, PostgreSQL dan Redis sintetis terisolasi. Ketika catatan server berubah sesudah perbandingan, versi lama ditolak. Dua entri Rp9.000 menyerupai satu transaksi perangkat. Tautan pertama menjaga saldo Rp88.000. Yang kedua tetap tertahan setelah buku SQLCipher dibuka ulang. Menyalin terpisah menghasilkan Rp79.000. Pengulangan tidak mengurangi saldo lagi.
- Transaksi terencana, transfer, catatan di sampah, entri jadwal dan tautan lama tidak ditawarkan sebagai kandidat yang bisa ditautkan. Konflik metadata tidak digabung otomatis. Tidak ada penguncian server ketika perangkat menyimpan perubahan lokal. Perubahan server sesudah pembacaan terakhir masih mungkin. Pemeriksaan berkala pada halaman membandingkan nominal dan catatan. Penautan tidak dapat dibatalkan sendiri melalui UI. Penyalinan otomatis satu arah memerlukan halaman Buku server aktif dan izin yang sesuai.

## Reproduksi

Dari apps/flutter, dengan Flutter dan dependensi yang sudah disiapkan. Tes tool membutuhkan server uji terisolasi pada 127.0.0.1 port 8090. Jangan gunakan server atau data pribadi.

```sh
flutter analyze --no-pub
flutter test --no-pub -r expanded
flutter test --no-pub -r expanded --concurrency=1 tool/*_test.dart
out="$(mktemp -d)"
MATCH_MOTION=1 RECEIPT_OUT="$out" flutter test --no-pub -r expanded test/incoming_test.dart --plain-name Bandingkan
ffmpeg -framerate 25 -i "$out/320-frame-%03d.png" -vcodec libx264 -crf 15 -pix_fmt yuv420p -movflags +faststart "$out/320-perbandingan.mp4"
```

## Verifikasi paket

Flutter analyze bersih, 88 pengujian host serta 7 uji integrasi API terisolasi lulus. Inventaris statis mencakup 96 rute dan 11 widget. Tidak ada perubahan backend pada tahap ini. Gunakan [perintah build dan prasyarat HTTPS](../masuk/README.md) untuk dua konfigurasi profile ARM64. Keduanya lolos verifikasi arsip, tanda tangan v2, libsqlcipher4.so arm64-v8a dan keberadaan tabel penahanan di libapp.so. Hanya varian server memuat menu perbandingan. ID aplikasi uji sama pada kedua paket. Gunakan profil Android uji terpisah. ADB tidak mendeteksi perangkat. Moto G45, TalkBack perangkat, kinerja, HTTPS Android dan iOS belum diuji.

| Varian | SHA-256 |
|---|---|
| Lokal | `319cc888596594e675a9f2f7baa734c321bab2f7f46fb2a6567adc1070002aff` |
| Buku server, https://127.0.0.1:8443 | `6d7d8d7a48512219e33f74ab664ed2b1339919e92bd5e71cea03ead828c25d60` |
