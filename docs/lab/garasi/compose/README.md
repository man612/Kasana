# Garasi di Jetpack Compose

[Integrasi build 50](NATIVE.md) mencakup formulir kendaraan, kalender, konfirmasi, pilihan jamak, preferensi dan galeri interaktif di aplikasi. Media di tabel ini mendokumentasikan acuan sebelum integrasi. Hasil baru dibuat secara lokal melalui `native.sh`.

| Tinjau                                                | Cakupan                                                                                             |
| ----------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| [Garasi dalam aplikasi · 21 detik](Garasi-Motion.mp4) | Panggung putih, detail, warna, grafik, koreksi angka, Urungkan, panel riwayat dan Fazzio.           |
| [Interaksi komponen · 12 detik](Garasi-Komponen.mp4)  | Studi Compose untuk kategori, dropdown, kalender, konfirmasi, pilihan, sakelar, hapus dan batalkan. |
| [Pill dan sakelar · 8 detik](Garasi-Pill.mp4)         | Gerak diperlambat dengan jeda pada tiap kondisi akhir.                                              |
| [Galeri 24 halaman](Garasi-Pill.pdf)                  | Portofolio, ukuran, material, tipografi dan susunan standar pada 390 × 844 dp.                      |
| [Motor harian](Garis-Garasi.png)                      | Perbandingan garis pada baris pertama sebelum dan sesudah perbaikan.                                |

[Studi latar dan permukaan form](MATERIAL.md) membandingkan grafit dan cahaya studio dengan acuan yang sama. Kedua kandidat hanya aktif di pengujian Compose.

## Lokasi implementasi

- [Halaman aplikasi](../../../../apps/android/app/src/lab/kotlin/id/lajur/lab/Garage.kt) memakai data Lajur. Lihat [gerak per interaksi](MOTION.md) dan [cara mencoba build 50](../g45/README.md).
- [Studi komponen](src/ReviewTest.kt) menggunakan data sintetis dan callback contoh. Aplikasi memakai buku aktif dan komponen yang ditandai `native-lab`. Studi yang berlabel `review-only` hanya dipakai untuk perbandingan.
- [Peta untuk agen](components.json) memisahkan sumber Android dari studi. Cocokkan simbol, konteks, token dan nama tes sebelum mengubah kode. Nilai durasi umum tetap mengikuti Motion.kt. Ketika menambah pilihan, uji perubahan arah, pembatalan, semantik, status nonaktif dan mode ringan.
- Sumber gambar produk ada di katalog eksternal. Gunakan hanya data contoh dan aset yang diizinkan. Galeri dan video berasal dari host API 35.

## Reproduksi

Dari akar repositori, siapkan toolchain Android proyek dan ZIP contoh yang tervalidasi. Jalankan perintah berikut untuk mengambil tangkapan galeri dan menguji komponennya. Direktori sumber studi hanya ditambahkan pada testLab melalui review.gradle.

```sh
export GARAGE_CATALOG=/path/to/Katalog-Garasi.zip
bash docs/lab/garasi/compose/render.sh
```

Hasil ada di `apps/android/app/build/garasi-review`. Tambahkan `GARAGE_BOOK=1` untuk menyusun PDF memakai kotlinc, Java, Python 3, Pillow dan ReportLab. Direktori references berisi tiga tangkapan sebelum revisi untuk perbandingan. Tambahkan `GARAGE_VIDEO=1` untuk menjalankan pula pengujian video dan enkode lokal dengan FFmpeg. Reproduksi ulang tidak mengganti berkas yang disimpan dalam Git.

```sh
GARAGE_VIDEO=1 GARAGE_BOOK=1 bash docs/lab/garasi/compose/render.sh
```
