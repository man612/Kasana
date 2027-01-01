# Dua sesi dengan saldo akhir yang sama

Pada [ca35fe2c6](https://github.com/man612/Kasana/commit/ca35fe2c6d6e59f4fa13a510638b9398e8b635bb), perangkat membandingkan entri mirip sebelum mengirim. Pengeluaran dan pemasukan yang tiba setelah pemeriksaan itu dapat saling mengimbangi. Saldo akhir tidak cukup untuk membedakan transaksi baru dari perubahan yang sudah diperiksa.

## Hasil pada server uji

[Uji tiga zona](../../../apps/flutter/tool/simultaneous_test.dart) memakai dua sesi sintetis milik orang yang sama. Perangkat pertama dijalankan dengan Flutter host, SQLCipher sementara dan brankas sesi memori. Sesi kedua menghubungi API melalui HTTP loopback agar tidak berbagi kunci antrean dalam proses Flutter. PostgreSQL dan Redis terisolasi. Urutan dua pencatatan berlawanan dikendalikan oleh pengujian. Pengiriman ulang dengan UUID identik menggunakan dua permintaan paralel.

| Langkah | Lokal | Server | Pemeriksaan |
|---|---:|---:|---|
| Awal | Rp100.000 | Rp100.000 | Rekening aktif IDR, pasangan dan izin masuk |
| Draf pengeluaran Rp12.000 disetujui lalu disimpan | Rp88.000 | Rp100.000 | Pengeluaran lokal pukul 23.59.59,999 |
| Sesi kedua mencatat pengeluaran Rp12.000 tepat tengah malam pada awal hari yang sama dan pemasukan Rp12.000 | Rp88.000 | Rp100.000 | Setelah pemindaian klien, sebelum POST pertama. Server menolak dengan 409, tersisa dua baris server |
| Buka ulang, periksa bukti lalu minta pembatalan | Rp88.000 | Rp100.000 | Tidak ada POST transaksi ulang. Reservasi dilepas setelah pembatalan |
| Salin pemasukan dan tautkan pengeluaran | Rp100.000 | Rp100.000 | Pengeluaran tidak dihitung dua kali |
| Pembelian lain Rp12.000, dua sesi mengirim perintah identik | Rp88.000 | Rp88.000 | Satu ID transaksi, kedua sesi memperoleh bukti sama |
| Buka ulang lalu ambil perubahan dua kali | Rp88.000 | Rp88.000 | Enam transaksi di tiap buku, antrean kosong |

Pada langkah pembelian lain, sesi kedua juga mencatat satu pengeluaran pada milidetik terakhir hari sebelumnya, satu lagi tepat pada awal hari berikutnya dan pemasukan Rp24.000. Ketiganya berjumlah bersih nol. Batas tanggal dan arah membedakan ketiganya dari pembelian yang diperiksa. Mengganti satu ID atau satu versi dengan jumlah baris tetap menghasilkan penolakan. Pengujian diulang untuk WIB, WITA dan WIT.

## Bukti tampilan baru

Tangkapan dan rekaman berasal dari Flutter host dengan respons simulasi, DPR 1, tanpa zoom atau perubahan skala teks. Penampil dapat menyesuaikan ukuran. Saldo contoh tampilan Rp250.000 terpisah dari skenario HTTP di atas.

| Keadaan | 320 × 640 dp | 393 × 852 dp |
|---|---|---|
| Konflik, tanggal dan zona, tanpa tombol kirim ulang | [Ditahan](320-tahan.png) | [Ditahan](393-tahan.png) |
| Server belum mengonfirmasi perintah | [Periksa bukti](320-bukti.png) | [Periksa bukti](393-bukti.png) |
| Konfirmasi sebelum meminta pembatalan | [Batalkan](320-batal.png) | [Batalkan](393-batal.png) |

[Video, 320 × 640 dp](320-periksa.mp4) memperlihatkan pemeriksaan bukti, pembukaan konfirmasi dan Kembali tanpa pembatalan. Durasi 4,6 detik, 115 bingkai dari jam uji berlangkah 40 ms. Durasi simulasi tidak menunjukkan latensi jaringan atau performa perangkat. Untuk membuat ulang dari apps/flutter jalankan `RACE_MOTION=1 RECEIPT_OUT=<direktori-sementara> flutter test --no-pub test/incoming_test.dart --plain-name 'Saldo sama'`.

## Kontrak dan batas

- [Flutter](../../../apps/flutter/lib/data/outgoing.dart) menyertakan zona saat pemindaian, batas waktu izin masuk dan ID beserta versi transaksi yang sudah tertaut pada hari lokal, arah, nominal dan rekening yang sama. [Server](../../../packages/backend/src/services/transactions/incoming.ts) memeriksa kesamaan himpunan itu setelah rekening dikunci di [transaksi pencatatan](../../../packages/backend/src/services/transactions/reviewed-command.ts). Pemeriksaan dibatasi 256 tautan sejenis per draf. Jika melebihi batas, pengiriman otomatis ditahan. Tidak ada migrasi database.
- [Antrean](../../../apps/flutter/lib/data/reviewed.dart) memblokir kirim ulang sesudah konflik 409 pada perintah berizin. Perintah lama yang belum menyertakan pembandingan ini dan antrean yang direkonstruksi setelah kehilangan status penyimpanan aman hanya dapat diperiksa atau dimintakan pembatalan. Bukti lama tetap berlaku. Pasangkan aplikasi dan server dari revisi yang sama.
- Cakupan hanya transaksi pribadi biasa yang dibuat sesudah batas izin, termasuk entri bertanggal lampau, pada pengiriman otomatis. Ini tidak menyatukan dua perintah manual ber-ID berbeda, tidak mencegah entri yang baru ditulis sesudah transaksi pertama selesai dan tidak mengubah transfer, jadwal, penyesuaian saldo atau riwayat sebelum izin. Perubahan yang membuat data meragukan memerlukan pemeriksaan. Tidak ada klaim sinkronisasi latar.
- Penghentian proses Android, penyimpanan kunci perangkat, HTTPS Android, TalkBack, performa Moto G45 dan iOS belum diverifikasi.

## Hasil verifikasi tahap ini

Analisis Flutter, pemeriksaan format Dart, typecheck backend, oxlint dan oxfmt untuk ketiga berkas TypeScript lulus. Sebanyak 101 tes Flutter host dan 11 kasus integrasi API lulus. Inventaris statis cocok dengan 96 ID rute web dan 11 ID widget Expo. Lihat [matriks fungsi](../../FLUTTER-PARITAS.md).

Kedua APK profile berisi libsqlcipher4.so dan migrasi v9, khusus arm64-v8a. Tanda tangan v2 dan integritas ZIP diperiksa. Varian server memuat alamat https://127.0.0.1:8443 dan memerlukan API uji HTTPS tepercaya yang bisa dijangkau dari perangkat. Varian lokal tidak memuat alamat itu. ID paket sama, gunakan profil uji Android terpisah. Biner disimpan di luar Git.

| Varian | SHA-256 |
|---|---|
| Lokal | `e30ad30cb34936cb95679ff36ca3d2c3d4fe9cafbc865eccedea5c79124f25ef` |
| Server | `6b172c8ad99feae72cc0afcd4b639257fd5c182e16ceea3061b58330fcb0cacf` |
