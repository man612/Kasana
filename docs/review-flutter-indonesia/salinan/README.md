# Salinan lintas periode · Buku server

Buku server memeriksa transaksi tertaut saat layar aktif kembali. Tab **Rencana** tetap terbuka ketika perubahan terjadi pada pengeluaran lama di jurnal. Pengguna bisa meninjau perubahan itu tanpa melepas filter.

| Viewport | Hasil pemeriksaan | Daftar salinan | Konfirmasi saldo lokal |
| --- | --- | --- | --- |
| 320 × 690 dp | [Terdeteksi](320-terdeteksi.png) | [Ringkasan](320-salinan.png) | [Koreksi](320-koreksi.png) |
| 393 × 852 dp | [Terdeteksi](393-terdeteksi.png) | [Ringkasan](393-salinan.png) | [Koreksi](393-koreksi.png) |

Enam tangkapan Flutter host pada DPR 1, tanpa zoom dan tanpa perubahan skala teks. Viewer bisa menyesuaikan ukuran tampilannya. Tema dasar, font Inter, respons HTTP simulasi dan data sintetis. Uji integrasi API dilakukan terpisah.

## Membaca bukti layar

- Pengeluaran Nasi di perangkat Rp1.400. Nilai server berubah menjadi Rp1.650. Tab Rencana tidak menampilkan transaksi Nasi, tetapi **1 salinan berbeda** muncul saat layar kembali aktif.
- Daftar menampilkan satu transaksi cocok dan satu berbeda. Di **Periksa koreksi**, pengeluaran naik Rp250 sehingga saldo lokal akan turun dari Rp6.100 ke Rp5.850. Saldo rekening server dan saldo lokal sengaja berbeda.
- [Tes widget](../../../apps/flutter/test/server_widget_test.dart) memastikan buku lokal baru berubah setelah **Terapkan koreksi lokal**, jumlah baris tetap dua, dan privasi menonaktifkan pemeriksaan otomatis. Uji 51 salinan memeriksa permintaan 50 + 1, kegagalan permintaan terakhir, penghentian, pengulangan ID, pemilik salah dan revisi kedaluwarsa.

Dari apps/flutter, gunakan direktori tujuan kosong untuk menghasilkan ulang bukti.

```sh
RECEIPT_OUT=/tmp/lajur-salinan flutter test --no-pub test/server_widget_test.dart --plain-name 'Salin dua arah'
```

## Uji server terpisah

[Uji integrasi](../../../apps/flutter/tool/bridge_test.dart) memakai dua sesi dengan brankas berbeda untuk akun sintetis yang sama di server loopback dengan PostgreSQL dan Redis terisolasi. Sesi kedua mengubah Roti dari Rp3.000 menjadi Rp3.200 lalu Rp3.300. Sesi pertama menolak persetujuan yang kedaluwarsa. Setelah persetujuan baru, aplikasi mempertahankan saldo lokal Rp81.700 dan tiga entri saat buku dibuka ulang. Saat transaksi dipindahkan ke sampah server, data lokal tetap ada. Setelah dipulihkan, kedua salinan cocok. Akun lain dengan akses baca tidak menerima baris milik pengirim melalui permintaan tinjauan. Dua sesi lain kehilangan akses setelah pencabutan.

## Batas

Pemeriksaan mencakup nominal dan catatan pemasukan serta pengeluaran yang sudah ditautkan. Transfer, jadwal, penghapusan, data yang belum ditautkan dan perubahan kategori atau waktu tidak disalin otomatis. Setiap kelompok dibaca terpisah. Perubahan setelah pemeriksaan terakhir bisa muncul pada pemuatan berikutnya. Server tidak dikunci selama penulisan lokal. APK standar hanya memuat buku lokal. Pengujian dua HP, latensi jaringan seluler, HTTPS dan penyimpanan sesi Android masih diperlukan.
