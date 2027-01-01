# LAJUR · bukti Flutter 7213f722e

[Lihat portofolio investasi](investasi/README.md) · [Panduan rencana, pinjaman dan tagihan](panduan/README.md)

**Draf untuk ditinjau.** Seluruh PNG dan video pada folder ini dibuat ulang dari kode Flutter di product/flutter-indonesia. Data sintetis. Tangkapan berasal dari flutter test Linux dengan viewport 320 × 640 dan 393 × 852 piksel logis, DPR 1, tanpa zoom atau ubah skala font. Tanpa bilah sistem pada render. Viewer bisa mengecilkan gambar. Angka dan tanggal sintetis berasal dari test/demo.dart. Instalasi baru memulai buku kosong.

[Rekaman interaksi 320 × 640](interaksi-320.mp4) · 772 frame pada selang 50 milidetik, 38,6 detik, H.264 tanpa audio. Waktu dikendalikan pengujian. Beberapa jeda dan perpindahan antarskenario dilewati. Kinerja frame perangkat belum diukur. [Galeri lokal](index.html) dapat dibuka setelah mengekstrak ZIP.

## Perubahan terhadap Studio dan referensi

| Bagian            | Studi 7eb519c32                                                                  | Hasil uji baru                                                                                                                                                                                                                                                                                                                                  |
| ----------------- | -------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Saldo dan kartu   | Dua rekening contoh tetap. Geser 55 dp selama 750 ms mengganti kartu.            | Buku lokal kosong. Sembilan aset identik bita demi bita dengan apps/mobile/assets/cards. Satu rekening memberi akses mutasi dan satu nominal. Geser pelan 55 dp batal. Ambang 64 dp atau 20 dp dengan kecepatan searah 950 dp/detik.                                                                                                            |
| Komposisi         | Pipit menempati ruang bawah dompet di kedua lebar. Angka dan bulan diatur tetap. | Di 320 Pipit naik ke header agar dua panel 143 × 143 muat sebelum dock pada viewport uji tanpa inset. Di 393 tetap di lipatan. Kolom 1:1 mengikuti lebar. Di perangkat dengan inset lebih besar, bagian bawah memerlukan gulir.                                                                                                                 |
| Grafik dan teks   | Kategori hanya Januari. Riwayat bulan lama memakai agregat.                      | Batang dari transaksi per bulan. Gaya pilihan dari Balance Bar Chart dan Bato, angka dikelompokkan seperti Synqvo. Arsiran dan label menandai pilihan. Cincin dan bar memakai warna konsisten seperti Monveo. Jurnal semua waktu. Inter 12–15 untuk isi, 23–26 untuk saldo, angka tabular. Nominal panjang masih dapat mengecil.                |
| Navigasi          | Rel solid, perpindahan saat usap tanpa ambang acuan.                             | Urutan dan batas gestur mengikuti [Kotlin](https://github.com/man612/Kasana/tree/29a65798c/apps/android) dan [rail.ts](../../apps/mobile/src/rail.ts). Maksimum 490 dp, tambah 60 dp, target ≥48 dp untuk kontrol yang diuji. Lepas untuk pindah, batal tetap di tab awal. Lapisan kaca dibatasi pada dock. Uji Linux memakai kualitas minimal. |
| Catat dan Periksa | Tanggal tunggal, saldo hilang ketika root dilepas.                               | Tanggal dan hari per baris 52 dp, tanda hari ini, centang putih pada pilihan, tanggal mendatang terkunci. Transfer dapat ditukar. Bukti simpan muncul setelah operasi berhasil. Batas bulanan bertahan di preferensi.                                                                                                                           |

Acuan gambar pengguna meliputi [Bencho](https://bencho.dev/blocks), [Transitions](https://transitions.dev/community.html), [Meowny](https://meowny.app), [Synqvo](https://dribbble.com/shots/27745177), [Bato](https://dribbble.com/shots/27604844) dan [Monveo](https://www.threads.com/@monveo.app). Perbandingan bentuk memakai lampiran. Tidak ada klaim mengukur durasi animasi situs atau meninjau ulang disk F. [Studi lama](../review-pipit/) hanya arsip.

## Hasil pengujian

APK Android ARM64 debug dan profile berhasil dibangun. Keduanya lolos apksigner verify. Paket profile 32,3 MB memakai kunci uji, API minimal 24 dan ID id.lajur.lab.lajur. APK dan kunci tidak disimpan di Git. Gunakan hanya pada perangkat uji dengan data sintetis.

- Flutter 3.50.4, Dart 3.14.4. Analisis bersih. 18 tes lulus. [Ringkasan](hasil.txt) dan [skrip bukti](../../apps/flutter/tool/evidence.sh).
- Rp32.500 keluar dari Mandiri. Saldo gabungan Rp7.448.000 menjadi Rp7.415.500. Mandiri Rp734.500 menjadi Rp702.000. Kategori makan menjadi Rp221.000, pengeluaran Rp379.500. Batas Rp600.000 menyisakan Rp220.500.
- Tes penyimpanan menutup dan membuka file SQLite sementara untuk tiga rekening, transfer, UUID ganda, waktu dan privasi. Pengujian UI memakai buku sintetis dalam memori. Simulasi transport menguji pemilik salah, konflik, bukti transfer salah, pembatalan serta balasan hilang. Login nyata, penyimpanan rahasia di perangkat serta sinkronisasi belum aktif.
- Keyboard dan inset simulasi pada 320 × 568, 320 × 640, 360 × 800, 393 × 852. Pengujian mencakup tombol kembali dari Periksa, reduced motion, pemilihan kartu dan bulan. Belum diukur di emulator atau HP, termasuk TalkBack, beban GPU, status bar fisik dan gesture vendor. iOS menunggu Mac. Fitur tersisa tercantum pada [batas integrasi](../../apps/flutter/README.md).

## Inventaris tangkapan baru

| Layar                      | 320 × 640                          | 393 × 852                          |
| -------------------------- | ---------------------------------- | ---------------------------------- |
| Dasbor                     | [PNG](apps/320-home.png)           | [PNG](apps/393-home.png)           |
| Daftar setelah digulir     | [PNG](apps/320-scroll.png)         | [PNG](apps/393-scroll.png)         |
| Mandiri dipilih            | [PNG](apps/320-bank.png)           | [PNG](apps/393-bank.png)           |
| Privasi                    | [PNG](apps/320-hidden.png)         | [PNG](apps/393-hidden.png)         |
| Arus masuk                 | [PNG](apps/320-income.png)         | [PNG](apps/393-income.png)         |
| Bulan lain                 | [PNG](apps/320-month.png)          | [PNG](apps/393-month.png)          |
| Pilih bulan                | [PNG](apps/320-period.png)         | [PNG](apps/393-period.png)         |
| Akun                       | [PNG](apps/320-accounts.png)       | [PNG](apps/393-accounts.png)       |
| Mutasi BCA                 | [PNG](apps/320-mutasi.png)         | [PNG](apps/393-mutasi.png)         |
| Jurnal                     | [PNG](apps/320-journal.png)        | [PNG](apps/393-journal.png)        |
| Transfer kosong            | [PNG](apps/320-empty.png)          | [PNG](apps/393-empty.png)          |
| Catat                      | [PNG](apps/320-input.png)          | [PNG](apps/393-input.png)          |
| Hari ini                   | [PNG](apps/320-calendar.png)       | [PNG](apps/393-calendar.png)       |
| Tanggal lain               | [PNG](apps/320-calendar-pick.png)  | [PNG](apps/393-calendar-pick.png)  |
| Periksa                    | [PNG](apps/320-review.png)         | [PNG](apps/393-review.png)         |
| Sesudah simpan             | [PNG](apps/320-saved.png)          | [PNG](apps/393-saved.png)          |
| Analisis awal              | [PNG](apps/320-analysis.png)       | [PNG](apps/393-analysis.png)       |
| Analisis sesudah simpan    | [PNG](apps/320-after-analysis.png) | [PNG](apps/393-after-analysis.png) |
| Susun widget               | [PNG](apps/320-layout.png)         | [PNG](apps/393-layout.png)         |
| Batas bulanan tanpa dompet | [PNG](apps/320-budget.png)         | [PNG](apps/393-budget.png)         |
| Buku kosong                | [PNG](apps/320-first-use.png)      | [PNG](apps/393-first-use.png)      |
| Buat rekening              | [PNG](apps/320-create.png)         | [PNG](apps/393-create.png)         |
| Satu rekening              | [PNG](apps/320-single.png)         | [PNG](apps/393-single.png)         |
| Sapa Pipit                 | [PNG](apps/320-wave.png)           | [PNG](apps/393-wave.png)           |
