# Uji fisik Lajur di Moto G45 5G

## Profile B dibandingkan dengan CSV pengguna

[CSV awal](../../hasil-20261223-141410.csv) · [Analisis awal](../../Profile-G45.md) · [40 skenario B](profile-g45-taps.csv)

Pada dua proses dengan data contoh, versi B mencapai 95,1% interval 7,7–9 ms saat berpindah tab. Sebelumnya semua pengulangan memiliki median sekitar 11,1 ms. Saat bergulir, proporsi interval dekat 120 FPS naik 1,6 poin persentase. Rasio frame terlambat saat berpindah tab nyaris tetap. Layar bisa menyegarkan lebih sering dan tetap tersendat saat membuka halaman.

| Aksi | Lewat tenggat | >50 ms | VSync dekat 120 Hz | Interval 7,7–9 ms |
| --- | ---: | ---: | ---: | ---: |
| 24 transisi lama | 44/895 (4,9%) | 71/895 | 0/895 | 0/775 (0%) |
| 24 transisi B | 55/1.155 (4,8%) | 74/1.155 | 1.125/1.155 | 984/1.035 (95,1%) |
| Putaran awal B | 22/361 | 28/361 | 349/361 | 303/321 (94,4%) |
| Pengulangan B | 33/794 | 46/794 | 776/794 | 681/714 (95,4%) |
| 16 geseran lama | 65/1.519 (4,3%) | 9/1.519 | 1.492/1.519 | 1.347/1.439 (93,6%) |
| 16 geseran B | 58/1.540 (3,8%) | 10/1.540 | 1.532/1.540 | 1.390/1.460 (95,2%) |

| Tab B | Pindah ke tab | Geser di tab | Terlambat saat pindah | Terlambat saat geser |
| --- | ---: | ---: | ---: | ---: |
| Akun | 226/239 | 287/322 | 16/269 | 27/342 |
| Jurnal | 257/268 | 382/402 | 12/298 | 17/422 |
| Analisis | 272/279 | 373/375 | 6/309 | 3/395 |
| Dasbor | 229/249 | 348/361 | 21/279 | 11/381 |

Dua kunjungan pertama ke Akun pada B berbeda tajam. Proses pertama menghasilkan 7/15 frame terlambat, 5/10 interval dekat 120 FPS dan UI maks. 116,1 ms. Proses kedua menghasilkan 3/50, 44/45 dan 107,6 ms. Pada versi lama ada 8/18 dan 3/40 frame terlambat. Hanya dua sampel per versi. Ketukan hingga tampilan pertama tidak tercakup utuh oleh interval antarpresentasi.

### Penelusuran per frame

Pada [proses terpisah B](profile-g45-stages.csv), frame pertama Akun memakan 108,75 ms di UI, termasuk 85,09 ms dari DrawStart hingga SyncQueued. Jurnal menghabiskan 84,55 ms di rentang itu. Rentang ini juga dapat mencakup pengukuran dan komposisi yang ditunda. Perlu trace Compose untuk mengaitkan biaya dengan satu fungsi.

Pada pembukaan Menu, dari 56,81 ms kerja UI pertama, 38,65 ms berada di rentang LayoutMeasureStart hingga DrawStart. Pengiriman perintah gambar berikutnya memakan 42,65 ms. Ada 9/30 frame terlambat. Ketukan Pinjaman mencatat 1/44 dan kembali lewat tombol sistem 1/25. Ini yang mendasari perubahan C pada baris tunggal.

[Pintasan dan gulir menu B](profile-g45-shortcuts.csv) · [Semua pengaturan B](profile-g45-settings.csv)

Delapan geseran daftar menu menghasilkan 727/738 interval (98,5%) dengan 12/778 frame terlambat. Widget dari pintasan menghasilkan 45/46 interval. Pembukaan Panduan, Notifikasi dan Semua pengaturan masing-masing hanya menghasilkan dua frame yang lolos filter dan nol interval terukur. FPS ketiganya tidak dapat disimpulkan. Tema diuji lewat perbandingan visual di host. Pengaturan HP tetap sama.

## Profile otomatis B dan C

[100 skenario B](profile-g45-menu.csv) · [100 skenario C](profile-g45-menu-C.csv)

| Kelompok | Versi | Terlambat | >50 ms | VSync dekat 120 Hz | Interval 7,7–9 ms |
| --- | --- | ---: | ---: | ---: | ---: |
| 12 transisi | B | 25/597 (4,2%) | 23/597 (3,9%) | 586/597 (98,2%) | 569/585 (97,3%) |
| 12 transisi | C | 37/573 (6,5%) | 23/573 (4,0%) | 557/573 (97,2%) | 526/561 (93,8%) |
| 28 fitur | B | 68/1166 (5,8%) | 42/1166 (3,6%) | 1166/1166 (100,0%) | 1046/1138 (91,9%) |
| 28 fitur | C | 71/1169 (6,1%) | 43/1169 (3,7%) | 1169/1169 (100,0%) | 1058/1141 (92,7%) |
| 9 laporan | B | 16/412 (3,9%) | 16/412 (3,9%) | 412/412 (100,0%) | 379/403 (94,0%) |
| 9 laporan | C | 13/421 (3,1%) | 14/421 (3,3%) | 421/421 (100,0%) | 387/412 (93,9%) |
| 7 panel | B | 37/273 (13,6%) | 12/273 (4,4%) | 271/273 (99,3%) | 218/266 (82,0%) |
| 7 panel | C | 30/280 (10,7%) | 10/280 (3,6%) | 278/280 (99,3%) | 235/273 (86,1%) |
| 44 pembukaan | B | 121/1851 (6,5%) | 70/1851 (3,8%) | 1849/1851 (99,9%) | 1643/1807 (90,9%) |
| 44 pembukaan | C | 114/1870 (6,1%) | 67/1870 (3,6%) | 1868/1870 (99,9%) | 1680/1826 (92,0%) |
| 44 kembali | B | 127/947 (13,4%) | 27/947 (2,9%) | 861/947 (90,9%) | 742/899 (82,5%) |
| 44 kembali | C | 136/952 (14,3%) | 20/952 (2,1%) | 864/952 (90,8%) | 742/904 (82,1%) |

**C mencapai 92,0% interval mendekati 120 FPS pada 44 pembukaan. Tidak satu pun pembukaan bebas dari frame terlambat.** Pada B ada tiga yang bebas keterlambatan. C menjadi kandidat uji terbaru. Hasilnya beragam dan satu lintasan per build belum cukup untuk membuktikan keunggulan menyeluruh.

- Atur dasbor meningkat dari 28/40 ke 33/41 interval (70,0% ke 80,5%). Jumlah frame terlambat turun dari 11/41 ke 7/42. Maksimum UI naik dari 48,6 ke 56,0 ms.
- Menu masih berat. Pada aksi model, B menghasilkan 18/28 (64,3%) dan C 18/29 (62,1%). Venture mencatat 18/28 dan Daftar akun 34/43 di C. Periksa juga pengembalian ke Dasbor yang hanya mencapai 82,1%. Transisi tab otomatis turun dari 97,3% ke 93,8%.
- Pada [ketukan langsung C](profile-g45-probe-C.csv), kunjungan pertama ke empat tab menghasilkan 181/186 interval (97,3%) dan 6/206 frame terlambat. Ini satu putaran terpisah. Jangan bandingkan langsung dengan dua proses dan 24 transisi B. Menu menghasilkan 19/28 interval (67,9%), Pinjaman 39/39 dan tombol kembali 19/20.
- Pada [rekaman per frame C](profile-g45-stages-C.csv), kerja layout frame pertama Menu turun dari 38,65 ke 35,96 ms, namun waktu UI keseluruhan naik dari 56,81 ke 59,30 ms dan 10/33 frame melewati tenggat. Ketukan B menghasilkan 16/25 interval. Kedua metode menempatkan Menu di bawah 70%. Pada Akun dan Jurnal, DrawStart hingga SyncQueued masih memakan 82,77 dan 81,02 ms pada frame pertama C.
- Prioritas selanjutnya adalah mengukur keterlambatan dari input hingga presentasi pertama, memisahkan kerja komposisi dari pengiriman gambar di Menu, lalu memeriksa Venture serta penutupan panel berulang. Jaga kurva animasi, ukuran target sentuh, batas privasi dan akurasi data. Hindari memanaskan seluruh panel berisi data keuangan sekaligus.

## Versi dan metode

Uji memakai Moto G45 5G fisik, Android 15, 720 × 1600, skala animator sistem 0,5×, enam akun dan 572 transaksi contoh. Status termal 0 pada awal dan akhir lintasan otomatis. Satu lintasan per versi. Urutan B lalu C, pemanasan cache, kompilasi, pekerjaan latar dan penginstalan ulang paket uji bisa memengaruhi hasil. Perbandingan B dengan CSV awal mencakup beberapa perubahan sekaligus. Tidak mengisolasi kontribusi setiap perubahan.

- Profile lama memakai `598e6d715`. Profile B memakai `b9a59e48d` termasuk perubahan `1a0bcdecc`. Aplikasi meminta mode tertinggi yang didukung sampai 120 Hz pada resolusi aktif saat di latar depan. Ia menghormati penghemat daya, gerak terbatas dan preferensi jendela lain. Menjaga mode cepat lebih lama bisa menambah pemakaian daya. Konsumsi belum diukur.
- B menyimpan tekstur WebP asli dalam cache terbatas 10 MiB, mempersiapkan empat gambar pertama di luar UI, menggunakan ulang pemformat waktu Jurnal, berbagi lapisan latar antarlensa dan menunda indeks buku hingga pencarian. Lihat [pengujian Preview A dan B](README.md).
- C memakai `20c14e1d6`. Baris tunggal Menu dan pratinjau widget tidak meminta tinggi intrinsik untuk menyamakan tinggi dengan tetangga. Baris berpasangan tetap menyamakannya. Perubahan notifikasi dibaca saat menggambar pintasan atau kotak masuk. Pratinjau melewati perhitungan nilai yang tidak dipakai. Waktu, kurva, gestur, gambar dan animasi tetap.
- B dan C adalah build Profile R8 sintetis, paket tambahan yang sama `id.lajur.lab.profile.g45` dengan label Lajur. G45 120. C memperbarui B. Paket lama `id.lajur.lab.profile.sample` tetap terpisah. [Kode sumber dan sidik](build.txt) · [Manifest](manifest.xml) · [Tanda tangan](signature.txt) · [Alat sementara](../../../../../../../scripts/lab/native-preview/g45/README.md).
- Pengukuran sentuh B memakai aksi dan rumus [pengukur awal](../../../../../../../scripts/lab/native-preview/measure-g45.py) dengan paket G45 terverifikasi. Jeda pencatatan 1,18 detik. Putaran pertama dan ulang dipisahkan. Persentase memakai jumlah pembilang dan penyebut, tanpa merata-ratakan persentase per skenario. Satu interval mendekati 120 FPS bila lebih dari 7,7 dan kurang dari 9 ms. VSync perangkat, tenggat Android dan interval presentasi dihitung terpisah.
- Pengukuran otomatis B dan C memakai aksi model yang sama, membuka direktori sebelum setiap fitur dan laporan. Penanda membatasi setiap jendela. Ada 12 perpindahan tab, 28 fitur, 9 laporan, 7 panel dan 44 pemulihan Dasbor. Kembali di sini memulihkan sesi acuan. Tidak semua alur turunan, pengisian formulir, penyimpanan dan layanan daring diuji. Beta menyembunyikan AI, koneksi, administrasi, desain, simulasi saldo dan uji navigasi. Preview debug mencakup keenamnya.

## Verifikasi tampilan dan perilaku

Di host, 80 tes LabDebug terpilih lulus pada C. Delapan PNG empat tab terang dan gelap sama persis dengan `4af73cc5a`. Delapan PNG lain di Menu dan widget sama persis antara B dan C, termasuk lebar 320 untuk Menu. Tes lain mencakup teks besar, pencarian, notifikasi, pembatalan widget dan privasi. Render host tidak memverifikasi shader GPU di HP maupun seluruh fase gerak.

Keluarga dan cerita yang terkait di [registri](../../../../../../design-system/components.md) meliputi `ds.dock/backdrop-over-content`, `ds.lensed-glass/edge-refraction`, `ds.directory-panel/search`, `ds.directory-panel/empty`, `ds.account-layers/positive`, `ds.wallet-deck/swipe`, `ds.balance-folio/populated`, `ds.entry-line/open` dan `ds.journal-day-heading/filter`. Pemeriksaan desain mencakup 205 sumber, 61 keluarga dan 8 tes pemeriksa. Build Profile, lintVital, 10 tes verifier dan pemutaran ulang pengukur tanpa HP lulus. Pengujian ini tidak memberi persetujuan desain atau rilis.
