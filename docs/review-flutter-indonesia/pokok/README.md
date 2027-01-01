# Pinjaman · Tautkan pokok yang sudah dibayar

2 Januari 2027 WIB · Flutter, data sintetis

## Pembayaran lama yang mencakup bunga

Pilih **Pisahkan pokok dan bunga** dan isi bagian bunga berdasarkan bukti pembayaran. Pratinjau [320 dp](320-campuran.png) dan [393 dp](393-campuran.png) memisahkan Rp20.000 menjadi pokok Rp18.000 dan bunga Rp2.000. Utang turun dari Rp100.000 menjadi Rp82.000. Saldo rekening tetap Rp179.000.

[Uji HTTP](../../../apps/flutter/tool/principal_test.dart) memakai contoh pelunasan Rp81.000 dengan bunga Rp1.000. Dua sesi berlomba dan satu berhasil. Server menolak kategori asing, rincian yang tidak cocok dan pelepasan tanpa bukti lengkap. Saldo bank tetap Rp98.000. Saat tautan dilepas, utang kembali Rp80.000 dan jurnal memuat dua pengeluaran terpisah. Jangan pakai alur ini bila jumlah juga mencakup biaya atau denda. Hasil host belum membuktikan perilaku HP.

## Arsip alur khusus pokok

Sebelumnya, **Catat cicilan** membuat transaksi baru. Bila pengeluaran sudah tercatat sebagai pokok, cara itu mendebit rekening dua kali. Sekarang buka **Pinjaman → pilih pinjaman → Tautkan pokok lama**. Periksa transaksi, tanggal, rekening dan sisa utang. Setelah ditautkan, buka **Kelola cicilan → Lepas tautan** untuk mengembalikannya ke pengeluaran biasa.

| Tahap di Flutter host      | 320 × 640 dp           | 393 × 852 dp           |
| -------------------------- | ---------------------- | ---------------------- |
| Pilih pengeluaran          | [PNG](320-pilih.png)   | [PNG](393-pilih.png)   |
| Periksa perubahan pokok    | [PNG](320-tinjau.png)  | [PNG](393-tinjau.png)  |
| Kelola cicilan dari jurnal | [PNG](320-tertaut.png) | [PNG](393-tertaut.png) |
| Periksa pelepasan          | [PNG](320-lepas.png)   | [PNG](393-lepas.png)   |

[Gerak pilih, tinjau dan simpan](320-pokok.mp4) · 320 × 640 dp. Tes widget dengan API simulasi, 92 bingkai pada interval 40 ms waktu tes, 3,68 detik. Semua tangkapan baru memakai DPR 1, tanpa zoom atau perubahan skala huruf. Penampil bisa menyesuaikan ukuran. Rekaman ini tidak mengukur kinerja HP.

## Uang yang berubah

[Uji HTTP terpisah](../../../apps/flutter/tool/principal_test.dart) memakai API lokal, dua sesi pemilik dan akun lain. Rekening awal Rp200.000. Bunga Rp1.000 dan pokok Rp20.000 sudah tercatat sebagai dua pengeluaran.

| Keadaan | Rekening sumber | Sisa utang | Saldo bersih dua rekening |
| ------- | --------------: | ---------: | ------------------------: |
| Sebelum |       Rp179.000 |  Rp100.000 |                  Rp79.000 |
| Tertaut |       Rp179.000 |   Rp80.000 |                  Rp99.000 |
| Dilepas |       Rp179.000 |  Rp100.000 |                  Rp79.000 |

Sumber tetap karena uang sudah keluar. Saat pokok diklasifikasikan sebagai transfer ke pinjaman, kewajiban turun. Bunga terpisah tetap menjadi pengeluaran. Uji memeriksa ID, tanggal, rekening, nominal, kategori, catatan serta jenis transaksi saat dilepas. Dua sesi bersamaan menghasilkan satu sukses dan satu konflik. Perintah lama tidak bisa membatalkan cicilan tertaut. Mengulangi bukti tidak menambah cicilan. Tes ulang mensimulasikan penutupan sesi setelah simpan dan sebelum pengakuan antrean. Saat dibuka ulang, pemeriksaan bukti menyelesaikan antrean tanpa mengirim ulang.

## Batas

- Hanya pengeluaran IDR satu rekening milik sendiri yang seluruh nominalnya pokok, pada atau setelah tanggal acuan UTC layanan pinjaman. Tanggal tampil mengikuti zona buku. Pemilik harus memastikan nominal tidak mengandung bunga. Aplikasi tidak bisa menyimpulkan komposisi pembayaran dari catatan. Penautan pembayaran lama campuran belum tersedia.
- Pemilih menyaring per halaman 30 transaksi. Server memeriksa ulang kedua saldo, nama, versi transaksi, tanggal acuan, transaksi terpisah, tautan tagihan dan pengembalian. Beberapa kandidat baru bisa ditolak saat penyimpanan. Alur ini tidak memindahkan uang bank atau mengubah buku lokal.
- [Kode Flutter](../../../apps/flutter/lib/loans.dart) · [Pemeriksaan API](../../../packages/backend/src/services/transactions/reviewed-principal.ts) · [Bukti asal](../../../packages/backend/src/services/transactions/reviewed-installments.ts) · [Tes widget](../../../apps/flutter/test/loans_test.dart)
- Belum diverifikasi pada Moto G45, TalkBack, Android Keystore, penghentian proses oleh Android, jaringan HTTPS di perangkat atau iOS. Tidak ada rilis.

## Verifikasi

112 tes Flutter host dan 14 skenario HTTP ke API terisolasi lulus. Uji principal diulang dengan pemulihan bukti setelah putus sesi. Analisis dan format Dart, typecheck backend, oxlint dan oxfmt terkait lulus. Inventaris statis mencakup 96 ID rute web dan 11 ID widget Expo. [Matriks fungsi](../../FLUTTER-PARITAS.md).

APK profile arm64-v8a dengan ID uji yang sama `id.lajur.lab.lajur` disimpan terpisah dari Git. Tanda tangan v2, integritas ZIP, libsqlcipher4.so dan migrasi persetujuan diperiksa. Hanya APK server memuat perintah penautan dan alamat https://127.0.0.1:8443 yang membutuhkan server uji HTTPS tepercaya di perangkat. Gunakan profil uji terpisah.

| Varian | SHA-256                                                            |
| ------ | ------------------------------------------------------------------ |
| Lokal  | `f7e5d98e75388e480da6dafc3e66be0cef6ab34a382e4e8ce0193380108fea97` |
| Server | `2a14d0540becc220f9f24c3ef163e64ec0e1719a84e884009623a26576bbcff7` |
