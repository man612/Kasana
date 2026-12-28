# Pengukuran di Moto G45 5G

Mulai dari [hasil Profile B dan C](Profile-120.md) untuk pengukuran utama.

## Dua kandidat Preview debug

A memakai kode `1a0bcdecc` dari serah terima `f3fc71628`. B memakai `b9a59e48d`. Keduanya meminta refresh tinggi, memakai ulang gambar asli dan mempertahankan gerak serta lensa. B memakai satu lapisan GPU untuk latar ruang kerja yang dipakai bersama oleh lensa dan menunda penyusunan indeks menu sampai ada pencarian. Ini membutuhkan ruang tekstur tambahan saat kaca aktif, sekitar 4,4 MiB untuk satu lapisan RGBA 720 × 1600 penuh. Pemakaian nyata bergantung pada perangkat.

| Skenario | A lewat tenggat | B lewat tenggat | A interval 7,7–9 ms | B interval 7,7–9 ms |
| --- | ---: | ---: | ---: | ---: |
| 31 fitur | 181/1.147 (15,8%) | 123/1.223 (10,1%) | 904/1.116 (81,0%) | 1.041/1.192 (87,3%) |
| 9 laporan | 56/362 (15,5%) | 23/410 (5,6%) | 289/353 (81,9%) | 375/401 (93,5%) |
| 10 panel | 83/346 (24,0%) | 65/362 (18,0%) | 235/336 (69,9%) | 271/352 (77,0%) |
| Semua 50 pembukaan | 320/1.855 (17,3%) | 211/1.995 (10,6%) | 1.428/1.805 (79,1%) | 1.687/1.945 (86,7%) |
| 50 kali kembali ke Dasbor | 214/1.020 (21,0%) | 216/1.024 (21,1%) | 712/966 (73,7%) | 710/970 (73,2%) |
| 12 kali pindah tab | 166/320 (51,9%) | 168/317 (53,0%) | 117/308 (38,0%) | 113/305 (37,0%) |

**Keputusan**. Pertahankan B untuk pembukaan menu. Hasil kembali dan pindah tab belum membaik dalam perbandingan ini. Di antara 50 pembukaan, median dari P50 pengiriman perintah gambar turun dari 7,10 ke 5,78 ms. Median dari maksimum UI justru naik dari 69,70 ke 81,25 ms. Tiap kandidat mendapat satu lintasan. Urutan tes, pemanasan, penjadwalan dan beban latar bisa memengaruhi hasil.

[CSV A](pacing-menu-A.csv) · [CSV B](pacing-menu-B.csv) · [Tanda terima A](sweep-A.json) · [Tanda terima B](sweep-B.json)

Pengukuran sintetis menggunakan aplikasi di perangkat fisik. Alat sementara membuka contoh ketika instalasi berada pada layar awal dan penyimpanan mati. Ia memanggil aksi model untuk setiap tab, membuka direktori lalu memilih setiap FeatureRoute dan ReportKind dalam urutan enum. Panel lain meliputi direktori, periode, widget, pembuatan dan pengurutan akun, tren, lab desain, simulasi saldo, uji navigasi serta editor. Baris close mengembalikan sesi contoh ke Dasbor untuk menyamakan awal pengukuran berikutnya. Ini tidak menguji penyimpanan, tombol kembali pada setiap alur turunan, layanan daring atau gesture per menu.

Jendela pembukaan sekitar 970 ms dan jendela pengembalian sekitar 630 ms, dibatasi oleh penanda System.nanoTime() pada UI thread. Pengumpul membaca framestats secara berkala, menggabungkan IntendedVsync yang sama, lalu memakai [rumus pengukur](../../../../../../../scripts/lab/native-preview/measure-g45.py). Sebagian sampel presentasi di batas jendela bisa belum tersedia. Dua pengujian menghasilkan 112 baris unik, status termal 0 di awal dan akhir. Alat otomatis tidak ada dalam Preview akhir.

## Ketukan ADB terpisah

Urutan Akun → Jurnal → Analisis → Dasbor diulang tiga kali pada 720 × 1600, skala animator 0,5×. Setiap ketukan diikuti jeda 1,18 detik. Tangkapan per aksi bisa kehilangan beberapa timestamp presentasi terakhir. Jangan gabungkan penyebut dengan lintasan otomatis.

| Preview | VSync sekitar 120 Hz | Interval tampilan sekitar 8,33 ms | Lewat tenggat |
| --- | ---: | ---: | ---: |
| [Sebelum](pacing-before-327047ea.csv) | 1/292 | 0/232 | 148/292 |
| [A](pacing-f60455f8.csv) | 288/299 | 47/239 | 178/299 |
| [B](pacing-b226e548.csv) | 294/305 | 54/245 | 169/305 |

Layar kini mengizinkan 120 Hz saat transisi. Beban UI debug masih terlalu tinggi dan jumlah frame terlambat meningkat dibandingkan mode layar sebelumnya. Jangan menyatakan 120 FPS tercapai berdasarkan refresh rate.

[Menu, Pinjaman dan kembali sebelumnya](pacing-before-menu.csv) · [Ketukan A](pacing-f60455f8-menu.csv) · [Ketukan B](pacing-b226e548-menu.csv) · [Pencarian Anggaran dan Arus Kas di A](pacing-query1.csv)

SHA-256 kiriman Preview tersedia di [tanda terima A](pacing-f60455f8.json) dan [tanda terima B](pacing-b226e548.json). Pembacaan base.apk di perangkat berbeda dari kiriman Bridge. Identitas berikut membedakan artefak yang diukur. Revisi persis instalasi sebelum A belum terverifikasi.

| Instalasi | SHA-256 base.apk |
| --- | --- |
| Sebelum | `327047eabd2daf35797686248e85163064abc625ebffd50fced5b824f1ab2a0c` |
| A dengan ketukan | `132e5af16443a38e96a19cfdb51041bc3982cc35af35cdf29ee2b69b52887303` |
| B dengan ketukan | `15273977a9d5905d6a0462acfb6d6728da64c250181ad873c06ac74772b10bd2` |
| A otomatis | `486b33a21b9ca26c7b3d00659033ac81fad8bbbf921a9d08b1a255eb6e1f65f5` |
| B otomatis | `6bc95cdf1ba013db3fff8ecab6e6693a0440f2a25f366e0888457506a3c3ab03` |
