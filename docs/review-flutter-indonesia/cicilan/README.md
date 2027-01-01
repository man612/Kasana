# Pinjaman · Kelola cicilan

Buka **Buku server → Rencana, aset dan pengaturan → Pinjaman → Motor → Kelola cicilan** pada skenario uji. Tombol tetap ada ketika pinjaman lunas. Kembali dari konfirmasi tidak mengirim perintah.

| Viewport | Tercatat | Konfirmasi batal | Dibatalkan | Konfirmasi pulih |
| --- | --- | --- | --- | --- |
| 320 × 640 dp | [Daftar](320-tercatat.png) | [Saldo bertambah](320-periksa.png) | [Daftar](320-dibatalkan.png) | [Saldo berkurang](320-pulihkan.png) |
| 393 × 852 dp | [Daftar](393-tercatat.png) | [Saldo bertambah](393-periksa.png) | [Daftar](393-dibatalkan.png) | [Saldo berkurang](393-pulihkan.png) |

Delapan tangkapan baru dari [tes widget Flutter](../../../apps/flutter/test/loans_test.dart), DPR 1, tema dasar, Inter, tanpa zoom atau perubahan skala teks. Viewer bisa menyesuaikan skala tampilan. Data dan respons layar disimulasikan. Satu pelunasan yang bisa dikelola ditampilkan. Rp80.000 pokok dan Rp1.000 bunga menaikkan saldo rekening dari Rp98.000 ke Rp179.000 saat dibatalkan, lalu mengembalikannya ke Rp98.000 saat dipulihkan. Saldo gabungan juga menghitung utang. Pemeriksaan ini tidak mengukur kinerja GPU atau TalkBack di HP.

## Uji API terpisah

[Uji integrasi](../../../apps/flutter/tool/loans_test.dart) menggunakan API HTTP lokal terisolasi, PostgreSQL, Redis dan dua pengguna sintetis. Nominal bunga terakhir di sini sengaja berbeda dari uji layar.

1. Sumber Rp200.000 dan utang Rp100.000. Cicilan pertama Rp21.000 termasuk bunga Rp1.000, lalu pelunasan Rp80.800 termasuk bunga Rp800. Saldo akhir Rp98.200.
2. Batalkan pelunasan dua kali bersamaan dengan UUID sama. Hilangkan respons, buka sesi kembali dan baca bukti. Hasil satu pembatalan, saldo Rp179.000, sisa pokok Rp80.000, satu pembayaran aktif.
3. Coba pulihkan bunga atau pokok saja, hapus bunga saja, gunakan akun lain, ubah urutan, versi, saldo atau bukti asal. Server menolak masing-masing.
4. Bayar pokok tanpa bunga. Pemulihan pelunasan sebelumnya ditolak karena akan melebihi sisa pokok. Batalkan, pulihkan dan batalkan lagi pembayaran tanpa bunga, lalu pulihkan pelunasan semula. Saldo Rp98.200, dua pembayaran dan dua pengeluaran bunga. Perintah lama tetap ditolak meski saldo kembali sama.

Hanya transaksi dengan bukti asal lengkap dan rekening aktif milik sendiri yang ditawarkan. Riwayat lama tanpa bukti tidak direkonstruksi dari teks atau nominal. Sampah mengikuti masa retensi server. Pengujian tidak mencakup semua jalur perubahan dari klien web lama.

## Membuat ulang tangkapan

Jalankan dari apps/flutter dengan direktori keluaran baru.

```sh
RECEIPT_OUT="$(mktemp -d)" flutter test --no-pub test/loans_test.dart
```
