# LAJUR · Dompet Flutter

Studi baru dari kode `faa78dc4e`. Seluruh gambar di folder ini diambil melalui Flutter widget test. Viewport 320 × 640 dp dan 393 × 852 dp, DPR 1, satu piksel per dp, tanpa zoom atau perubahan skala huruf. Viewer dapat menyesuaikan gambar ke ruang yang tersedia. [Inventaris](inventaris.csv) · [Gerak 320 × 640](320-gerak.mp4) · [Model, keputusan dan sumber riset](../../apps/flutter_studio/README.md).

## Yang berbeda dari draf sebelumnya

- Bidang biru lebar dan garis dekoratif di belakang saldo diganti dompet 2,5D dengan saku nyata dari dua render Blender. Saldo gabungan tetap di tempat saat kartu bertukar. Saldo rekening beserta tombol detail menyatu di bawahnya. Acuan [Bato](https://dribbble.com/shots/27604844) dan [Synqvo](https://dribbble.com/shots/27745177) pada pemisahan tingkatan.
- Batang ganda tipis menjadi enam batang bulat. Masuk atau Keluar dipilih langsung pada nominal. Penanda bulan dan arsiran memberi dua petunjuk. Grafik berganti skala sesuai seri sehingga perbandingan antarseri harus memakai angka. Acuan [Transitions](https://transitions.dev/community.html) dan [Bencho](https://bencho.dev/blocks) dari tangkapan yang diberikan.
- Catat mengikuti bank aktif. Periksa menyajikan satu struk, dan Simpan menampilkan centang di posisi tombol tambah. Latar arang, CTA biru dan pilihan putih mengacu pada hierarki tombol [Meowny](https://meowny.app). Kontras teks terang di biru 5,33:1, metadata di permukaan terangkat 7,46:1, arang di mint 11,24:1. Grafik nonaktif pada track diuji minimal 3:1.

## Verifikasi

Flutter 3.50.4. Lima tes lulus, analisis Dart bersih, bundle Flutter debug ARM64 berhasil. Skenario mencakup pergantian rekening, privasi, bulan lewat tap dan seret, pindah halaman, filter kosong, input, ubah, simpan, perubahan kategori, Back dengan gerak dikurangi, perhitungan transfer dan kontras. Ukuran kontrol yang diketuk melalui helper diuji minimal 48 dp. Bulan mendapat 48 dp per kolom di 320 dp. Uji ini tidak mencakup semua kontrol aplikasi.

Video H.264 hasil 473 frame widget setiap 50 ms, durasi 23,65 detik. Interaksi sintetis. Waktu tunggu saat tes menstabilkan UI dapat dipotong. Urutan kira-kira 0–4 detik kartu dan privasi, 4–9 detik grafik dan bulan, 9–15 detik navigasi dan filter, 15–24 detik transaksi dan kategori. Belum ada pengukuran frame rate perangkat, TalkBack, keyboard fisik, APK atau pengujian Moto G45. Uang contoh hanya tersimpan selama sesi.

## Layar baru

| Keadaan | 320 × 640 dp | 393 × 852 dp |
|---|---|---|
| Dasbor · BCA | [320](320-home.png) |[393](393-home.png) |
| Mandiri aktif | [320](320-bank.png) |[393](393-bank.png) |
| Privasi | [320](320-hidden.png) |[393](393-hidden.png) |
| Arus masuk | [320](320-income.png) |[393](393-income.png) |
| Agustus 2026 | [320](320-month.png) |[393](393-month.png) |
| Pilih bulan | [320](320-period.png) |[393](393-period.png) |
| Analisis awal | [320](320-analysis.png) |[393](393-analysis.png) |
| Akun | [320](320-accounts.png) |[393](393-accounts.png) |
| Mutasi BCA | [320](320-mutasi.png) |[393](393-mutasi.png) |
| Jurnal | [320](320-journal.png) |[393](393-journal.png) |
| Transfer kosong | [320](320-empty.png) |[393](393-empty.png) |
| Catat | [320](320-input.png) |[393](393-input.png) |
| Periksa | [320](320-review.png) |[393](393-review.png) |
| Sesudah simpan | [320](320-saved.png) |[393](393-saved.png) |
| Kategori diperbarui | [320](320-after-analysis.png) |[393](393-after-analysis.png) |
