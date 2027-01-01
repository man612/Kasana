# Buku server · Pemulihan setelah koneksi putus

Skenario sintetis pada Flutter 3.50.4 dengan tema dasar LAJUR. Tangkapan widget host, DPR 1, tanpa zoom atau perubahan skala teks. Viewer bisa menyesuaikan ukuran gambar. Gambar tidak berasal dari Android, server produksi atau APK lokal.

| Viewport | Bukti belum tersedia | Bukti diterima saat kembali |
| --- | --- | --- |
| 320 × 640 dp | [Menunggu](320-tertunda.png) | [Pulih](320-pulih.png) |
| 393 × 852 dp | [Menunggu](393-tertunda.png) | [Pulih](393-pulih.png) |

[Uji layar](../../../apps/flutter/test/server_widget_test.dart) memakai respons HTTP simulasi. Saldo tunai Rp50.000. Satu permintaan mencatat Nasi Rp2.500, lalu koneksi bermasalah. Tanda terima belum tersedia. Di 320 dp, pemulihan sesi pertama juga gagal. Coba pulihkan sesi membuka kembali akun yang sama. Saat privasi aktif, pemeriksaan bukti menunggu sampai nominal ditampilkan.

1. Periksa bukti membaca status tanpa menulis transaksi. Respons 404 mempertahankan antrean.
2. Aktifkan percobaan otomatis dan tinggalkan aplikasi sebelum jadwal pertama. Setelah lima detik di latar belakang, jumlah pembacaan bukti tetap dua.
3. Kembali saat server sudah mengonfirmasi. Pembacaan ketiga mengosongkan antrean. Saldo Rp47.500 dan satu baris Nasi muncul. Jumlah pengiriman transaksi tetap satu.

## Membuat ulang

Dari apps/flutter, gunakan direktori tujuan baru.

```sh
RECEIPT_OUT=/tmp/lajur-bukti flutter test --no-pub test/server_widget_test.dart --plain-name 'Pemulihan buku server'
```

## Uji terpisah dengan server lokal

[Pengeluaran](../../../apps/flutter/tool/server_test.dart), [tautan lokal dan transfer](../../../apps/flutter/tool/bridge_test.dart), [cicilan](../../../apps/flutter/tool/loans_test.dart) dan [tagihan](../../../apps/flutter/tool/bills_test.dart) diuji lewat HTTP loopback dengan PostgreSQL dan Redis terisolasi. Aplikasi biasa memerlukan origin HTTPS. Uji host memakai brankas memori. TLS, penyimpanan sesi pada perangkat, penghentian proses Android dan perilaku jaringan Moto G45 belum dibuktikan.
