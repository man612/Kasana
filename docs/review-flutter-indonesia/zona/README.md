# Zona buku dan tengah malam Indonesia

2 Januari 2027 WIB · Flutter dan API uji · Data sintetis

## Tampilan dan interaksi

Sebelumnya zona muncul sebagai tulisan di atas saldo. Kini pengguna bisa memeriksa tanggal di tiga zona dan mengubah zona akun dari panel saldo. Status tagihan terbuka mengikuti tanggal buku walaupun kalender UTC masih menunjukkan hari sebelumnya. Panel pemilih menampilkan waktu ketika panel dibuka.

| Layar baru dari tes widget                  | 320 × 640 dp           | 393 × 852 dp           |
| ------------------------------------------- | ---------------------- | ---------------------- |
| Pilih zona, tanda centang di WIB            | [PNG](320-zona.png)    | [PNG](393-zona.png)    |
| Periksa perubahan ke WITA                   | [PNG](320-periksa.png) | [PNG](393-periksa.png) |
| 29 Februari 2028, sebelum tengah malam WITA | [PNG](320-sebelum.png) | [PNG](393-sebelum.png) |
| 1 Maret 2028, setelah tengah malam WITA     | [PNG](320-sesudah.png) | [PNG](393-sesudah.png) |

[Video 320 × 640](320-zona.mp4) memperlihatkan pemilihan WITA, pemeriksaan dan penyimpanan. Sebanyak 106 bingkai Flutter host diambil setiap 40 ms waktu tes, berdurasi 4,24 detik. Laju pengambilan ini tidak mengukur performa HP. Kedua ukuran memakai DPR 1 tanpa zoom atau perubahan skala font. Penampil dapat menyesuaikan ukuran media.

[Tes widget](../../../apps/flutter/test/book_day_test.dart) memakai jam terkontrol dan API simulasi. Saldo contoh Rp820.000. Saat berganti hari, Internet rumah menjadi lewat jatuh tempo dan Air jatuh tempo hari ini tanpa permintaan jaringan baru. Kedua gambar tagihan membandingkan waktu pada implementasi yang sama. Tes juga memeriksa tinggi tombol zona dan pilihan minimal 48 dp, Kembali tanpa simpan, privasi, konflik, riwayat lunas dan dilewati, pemulihan dari latar di ketiga zona dan detail jadwal lokal. [Cara mereproduksi](../../../apps/flutter/README.md#zona-buku-dan-hari-jatuh-tempo).

## Pengujian layanan terpisah

[Integrasi HTTP](../../../apps/flutter/tool/server_zone_test.dart) ke API terisolasi di 127.0.0.1 port 8090 menggunakan dua akun sintetis dan brankas memori. Pengeluaran Rp6.000 pada 31 Desember 2025 pukul 16.30 UTC berada di Desember untuk WIB dan Januari untuk WITA atau WIT. Saldo Rp54.000 dan isi transaksi tetap sama. Dua sesi berbagi zona awal yang sama, satu berhasil dan satu mendapat 409. Zona akun lain tetap WIB. Simulasi respons hilang sesudah simpan memulihkan pilihan saat membuka ulang sesi tanpa mengulang perintah. Kontrak PATCH Expo lama juga diuji.

[API](../../../packages/backend/src/services/user-settings/patch-settings.ts) membandingkan nilai awal saat baris pengaturan dikunci. Perlindungan ini berlaku untuk rute baru. Sesi lain memperoleh perubahan saat memuat ulang. [Hari buku](../../../apps/flutter/lib/book_day.dart) mengubah jam ke zona yang dipilih dan mempertahankan tanggal kalender jatuh tempo. Nilai status mentah untuk pemeriksaan saat simpan tetap dipertahankan. Pada saat bukti visual ini direkam, pekerjaan terjadwal masih memakai UTC. Tidak ada email atau notifikasi nyata yang dikirim.

Belum diverifikasi pada Moto G45, TalkBack, penghentian proses oleh Android, penyimpanan kunci perangkat, HTTPS di HP atau iOS. Tidak ada rilis.

## Verifikasi dan APK uji

110 tes Flutter host dan 13 skenario API lulus. Analisis Flutter, format Dart, typecheck backend, oxlint dan oxfmt pada berkas terkait lulus. Inventaris statis cocok dengan 96 ID rute web dan 11 ID widget Expo. Lihat [batas fungsi](../../FLUTTER-PARITAS.md).

Kedua APK profile arm64-v8a memakai ID uji yang sama `id.lajur.lab.lajur`. Gunakan profil uji terpisah. Tanda tangan v2, integritas ZIP, libsqlcipher4.so dan keberadaan perintah migrasi persetujuan diperiksa. Hanya varian server memuat rute perubahan zona dan alamat https://127.0.0.1:8443 yang memerlukan API uji HTTPS tepercaya dari perangkat. Biner disimpan di luar Git.

| Varian | SHA-256                                                            |
| ------ | ------------------------------------------------------------------ |
| Lokal  | `6f3cc8166d1d77365635d31bf9bf30b0935f10385ddb22f61d9a0cd56fc7b638` |
| Server | `2139f78a20f14eb3d5afa6d526df814c7a679425582d8042469171a4c7e93e63` |

## Lanjutan server · 2 Januari 2027 WIB

[Pengingat](../../../packages/backend/src/services/subscriptions/check-subscription-reminders.e2e.ts) diuji sebelum dan sesudah tengah malam tahun baru. [Pencatatan](../../../packages/backend/src/services/subscriptions/subscription-auto-record.e2e.ts) diuji pada 29 Februari dalam tiga zona dan saat pengaturan berubah sesudah pemindaian. Gunakan tanggal kalender pemilik, WIB bila belum diatur. Periode yang sudah terlambat tidak otomatis dibayar. Frekuensi tugas tetap satu jam untuk pencatatan dan dua jam untuk pengingat. Uji memanggil fungsi tugas dengan PostgreSQL dan Redis terisolasi, tanpa menunggu jam produksi atau mengirim email nyata.
