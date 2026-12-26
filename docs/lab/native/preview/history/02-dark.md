# Lajur Android • Preview mode gelap

## Keputusan visual

Riwayat Android di `8326a9a14` dan [kontrak desain](../../DESIGN-CONTRACT.md) menetapkan sans-serif Android, digit tabular, judul 24–30 sp, saldo utama 36–40 sp dan ukuran adaptif. Pengaturan itu masih ada di `typeSize`. Revisi ini menaikkan judul utama ke 30 sp, nama rekening dan transaksi ke 16 sp, serta bulan ke 14 sp pada skala standar. Nominal panjang mengecil sesuai lebar yang ada. Pilihan gelap, terang dan mengikuti sistem tetap berfungsi.

- **Dasbor** — Ketuk saldo untuk tren. Geser kartu atau ketuk sisi dompet untuk mengganti kartu terdepan. Ketuk kartu tengah untuk mengangkatnya. Grafik memakai satu klip untuk seluruh batang. Warna cincin mengikuti kategori pengeluaran terbesar. Daftar terbaru menyatukan tanggal dan baris. Jadwal menampilkan transaksi arus kas dari hari ini hingga enam hari berikutnya. Rencana belum memengaruhi saldo.
- **Akun** — Roda brankas berputar saat komposisi dibuka. Jumlah dan proporsi tetap berasal dari buku. Kewajiban dihitung terpisah dari saldo positif.
- **Jurnal** — Ketuk buku atau angka untuk rincian masuk dan keluar. Ketuk kalender untuk jadwal. Ketika hanya melihat transfer, ringkasan menjelaskan bahwa transfer tidak memengaruhi arus kas.
- **Analisis** — Jarum menunjukkan pengeluaran dibanding pemasukan. Warna kuning dimulai pada 100% dan posisi maksimum di 125%. Jika pemasukan nol dan ada pengeluaran, jarum berada di ujung. Angka di bawah tetap nilai aktual. Ubah bulan atau pilih batang untuk membandingkan.
- **Menu** — Pencarian tetap di atas. Notifikasi, panduan, widget dan tema punya akses langsung. Fitur dikelompokkan per bagian, dengan ikon dan garis pemisah.

## Kaca dan animasi

Kaca pada kontrol di atas latar polos memakai lapisan lokal dengan kilau arah dan tepi tipis. Di perangkat Android 13+ dengan akselerasi perangkat keras, dock dan tombol tambah mengambil sampel konten di belakangnya pada setengah resolusi tiap sumbu. Blur turun dari 11 ke 5 dp, opasitas warna gelap turun dari 46% ke 31% pada dock dan dari 45% ke 28% pada tombol tambah. Shader meredam area terang di bawah ikon. Header lembar punya zona optik terbatas. Mode solid, ringan dan penyembunyian saldo tetap mengutamakan keterbacaan dan privasi.

Sebelumnya jarak geser dompet dan tab dibaca dalam komposisi. Sekarang perubahan posisi dibaca saat menggambar layer. Animasi pegas hanya berjalan saat dilepas. Bukaan dompet mengikuti fase layout. Bayangan kontak kartu turun dari lima kali gambar ke dua kali. Ini mengurangi pekerjaan per interaksi, tetapi belum bisa menjelaskan seluruh lag di HP. Preview wajib debuggable dan pengukuran host bukan pengganti pengukuran waktu frame di perangkat.

Di HP, gunakan **Menu → Desain → Waktu render → Mulai pengukuran** pada perangkat yang mendukungnya. Geser kartu, buka dan tutup dompet, pindah tab dan gulir jurnal. Buka lagi panel yang sama dan pilih **Berhenti dan lihat hasil**. Bandingkan dengan kaca dimatikan lewat Desain pada kecerahan, refresh rate dan urutan yang sama. Periode satu frame pada 120 Hz sekitar 8,33 ms.

## Dasar riset

* [Apple · Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/) untuk pembiasan di tepi, kontras, dan peran cahaya
* [Apple · Get to know the new design system](https://developer.apple.com/videos/play/wwdc2025/356/) untuk hierarki kontrol, navigasi, dan konten
* [Apple · Build a SwiftUI app with the new design](https://developer.apple.com/videos/play/wwdc2025/323/) untuk pengelompokan tindakan, sebagai referensi visual
* [Android · Jetpack Compose Performance](https://developer.android.com/develop/ui/compose/performance) untuk batas pengukuran pada debug
* [Android · Rendering](https://developer.android.com/topic/performance/rendering) untuk waktu frame dan frame terlambat
* [Android · Brush](https://developer.android.com/develop/ui/compose/graphics/draw/brush) untuk gradien dan sumber cahaya
* [Android · Benchmark your app](https://developer.android.com/topic/performance/benchmarking/benchmarking-overview) untuk perbedaan bukti host dan pengukuran perangkat
* [Android · Lazy lists](https://developer.android.com/develop/ui/compose/lists) untuk identitas dan pemakaian ulang baris
* [Android · Stability](https://developer.android.com/develop/ui/compose/performance/stability) untuk stabilitas input komposisi
* [Android · Compose phases](https://developer.android.com/develop/ui/compose/performance/phases) untuk menunda pembacaan posisi hingga layout atau draw
* [Nielsen Norman Group · Recognition and Recall](https://www.nngroup.com/articles/recognition-and-recall/) untuk konteks tanggal dan nominal di dalam daftar
* [Android · Graphics modifiers](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers) untuk penyimpanan brush dan transformasi layer
* [Android · AGSL](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl) untuk pemrosesan konten lewat shader Android

## Aset lokal

Model orisinal dibuat untuk preview ini dengan Blender 4.3.2 Cycles. [Skrip sumber](../../../../../scripts/lab/native-preview/art/render.py) menghasilkan render transparan. Ekspor akhir berupa WebP 320 × 320 piksel di `apps/android/app/src/lab/res/drawable-nodpi/`. Tidak memakai model pihak ketiga. Status distribusi produksi belum ditinjau. Android memuat drawable lewat `painterResource`. Gerak terbatas pada bagian yang berubah dan mengikuti preferensi pengurangan gerak. Nominal dan teks tetap komponen native. Hero baru tidak memuat data pengguna di tekstur.

| Sumber | Peran | Byte | SHA-256 WebP |
|---|---|---:|---|
| hero_gauge.webp | Dial Analisis | 22536 | `cf0444a15c2dafaafa9944b5317f8d323fe970324e992ae7207f8b00005473a3` |
| hero_journal.webp | Buku Jurnal | 19810 | `4f7d5d6dd3e30abe5f8a6551423739e27148d079e441c8e53e0c6a88187c5661` |
| hero_needle.webp | Jarum rasio pengeluaran | 3422 | `fde446c4883c0b86036bfed80499563e8e49d48856f387ff9cbd5941e04134d7` |
| hero_vault.webp | Badan brankas Akun | 14352 | `a81a61595aeb1e19a3eb3237583eb2f58fb96dcbc9895651d92cceff35e7ba8c` |
| hero_wheel.webp | Roda saat komposisi akun dibuka | 19526 | `68c9c8cad25bb7ef1b59d61bce0331e6d5a4ee9e52c23dc421c7d67155912c6e` |

## Pemeriksaan gerakan

Pada uji host Robolectric Android 35, layar 390 dp xhdpi, jam Compose dimajukan 32 ms per cuplikan. Pengujian menahan sentuhan selama empat langkah geser awal, lalu mengamati sepuluh langkah lanjutan masing-masing 1,9% lebar area kartu. Satu Recomposer aktif. Nilai `changeCount` tetap 3 dari awal hingga akhir sepuluh langkah yang diukur. Ini mengukur perubahan yang diterapkan ke komposisi. Tidak mengukur GPU, jumlah operasi layout, frame tersendat, atau FPS perangkat. Tidak ada angka pembanding dari APK sebelumnya.

[Video interaksi](Lajur-Dark.mp4) direkam dari Compose pada host dengan data sintetis. Bayangan kaca di video memakai jalur perangkat lunak. Refraksi AGSL perangkat keras memerlukan uji HP.
