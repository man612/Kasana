# Uji portofolio investasi LAJUR

1. Gunakan buku uji dengan rekening lokal dan portofolio kosong. Tampilkan nominal. Buka **Analisis → Portofolio investasi → Impor CSV**.
2. Salin teks mentah [contoh CSV](contoh.csv) dan tempel. Periksa lima baris untuk dua aset sebelum menyimpan. Tutup lalu buka lagi. Saldo rekening dan jurnal seharusnya tetap sama.
3. Cocokkan hasil di bawah. Coba impor ulang berkas yang sama dan jual dua unit DANA A. Keduanya harus ditolak karena referensi sudah dipakai dan DANA A hanya tersisa 1,5 unit.
4. Buka riwayat DANA A dan batalkan perubahan harga terakhir. Harga kembali ke Rp15.000. EMAS tetap bernilai Rp10.000. Ekspor CSV hanya menyertakan empat catatan aktif.

| Hasil setelah impor          |        Nilai |
| ---------------------------- | -----------: |
| Nilai DANA A dan EMAS        |     Rp34.000 |
| Modal tersisa                |     Rp25.085 |
| Laba terbuka                 |      Rp8.915 |
| Laba penjualan setelah biaya |      Rp4.860 |
| Hasil bersih                 |      Rp1.100 |
| **Laba total**               | **Rp14.875** |

## Gambar dari uji Flutter

[Uji tampilan](../../../apps/flutter/test/portfolio_widget_test.dart) memakai tanggal simulasi Januari 2027. Dua transaksi pertama dicatat lewat formulir, tiga sisanya lewat impor. Contoh CSV memakai tanggal lebih awal dan memuat kelimanya sekaligus. Uji pada Moto G45 masih diperlukan.

| Langkah            | 320 dp                    | 393 dp                    |
| ------------------ | ------------------------- | ------------------------- |
| Beli unit          | [Buka](320-beli.png)      | [Buka](393-beli.png)      |
| Jual melebihi unit | [Buka](320-tolak.png)     | [Buka](393-tolak.png)     |
| Periksa impor      | [Buka](320-impor.png)     | [Buka](393-impor.png)     |
| Portofolio         | [Buka](320-portfolio.png) | [Buka](393-portfolio.png) |
| Detail aset        | [Buka](320-detail.png)    | [Buka](393-detail.png)    |
| Batalkan           | [Buka](320-batal.png)     | [Buka](393-batal.png)     |
| Riwayat            | [Buka](320-riwayat.png)   | [Buka](393-riwayat.png)   |

<img src="393-portfolio.png" width="320" alt="Portofolio dengan DANA A dan EMAS">

[Panduan rencana, jurnal, pinjaman dan tagihan](../panduan/README.md)
