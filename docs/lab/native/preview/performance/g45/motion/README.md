# Lajur Android · gerak dan respons di Moto G45

Kode UI `33b37905dd8f05bdf8033cebaa88edcfdfd5340f` pada cabang `lajur/motion-g45`. Titik awal `bd611334d`. [Pembanding B dan C](../pacing/Profile-120.md) dan [aturan pengukuran](../pacing/README.md) tetap berlaku. Paket Profile G45 terpisah memakai data contoh. Tak ada perubahan skema buku maupun migrasi saldo.

## Versi terpasang · Motion 3

[100 skenario fisik M3](profile-motion3-menu.csv) · [Peringatan kinerja](review-M3-menu.txt) · [181 tes lokal](host-M3.txt)

Pada M3, penggelapan layar memakai lapisan sendiri. Panel tidak digambar ulang hanya karena kepekatan latar berubah. Selama panel terbuka, kedua lensa dok memakai kembali hasil gambar bilah yang sama. Lapisan tetap mengikuti perubahan konten dan dinonaktifkan saat privasi, tampilan opak atau gerak terbatas aktif. Aplikasi tidak menyimpan tangkapan saldo keluar. Durasi, palet, ukuran dan kurva gerak dipertahankan.

| Jalur | Interval C | Interval M2 | Interval M3 | Terlambat M3 | >50 ms M3 |
|---|---:|---:|---:|---:|---:|
| Tab otomatis | 526/561 (93,8%) | 514/557 (92,3%) | 460/522 (88,1%) | 60/534 (11,2%) | 41/534 (7,7%) |
| Fitur | 1058/1141 (92,7%) | 1037/1123 (92,3%) | 1053/1128 (93,4%) | 81/1156 (7,0%) | 36/1156 (3,1%) |
| Laporan | 387/412 (93,9%) | 369/403 (91,6%) | 390/405 (96,3%) | 17/414 (4,1%) | 20/414 (4,8%) |
| Panel | 235/273 (86,1%) | 216/267 (80,9%) | 308/313 (98,4%) | 9/320 (2,8%) | 6/320 (1,9%) |
| 44 pembukaan | 1680/1826 (92,0%) | 1622/1793 (90,5%) | 1751/1846 (94,9%) | 107/1890 (5,7%) | 62/1890 (3,3%) |
| Pemulihan Dasbor | 742/904 (82,1%) | 734/891 (82,4%) | 962/1009 (95,3%) | 72/1057 (6,8%) | 9/1057 (0,9%) |
| panel-Directory | 18/29 (62,1%) | 21/32 (65,6%) | 38/40 (95,0%) | 1/41 (2,4%) | 2/41 (4,9%) |
| panel-Period | 39/41 (95,1%) | 34/39 (87,2%) | 43/43 (100,0%) | 1/44 (2,3%) | 0/44 (0,0%) |
| panel-WidgetLayout | 33/41 (80,5%) | 29/40 (72,5%) | 48/50 (96,0%) | 3/51 (5,9%) | 1/51 (2,0%) |
| panel-AccountCreate | 31/37 (83,8%) | 31/36 (86,1%) | 42/43 (97,7%) | 1/44 (2,3%) | 1/44 (2,3%) |
| panel-AccountSort | 39/41 (95,1%) | 34/39 (87,2%) | 43/43 (100,0%) | 1/44 (2,3%) | 0/44 (0,0%) |
| panel-Trend | 41/46 (89,1%) | 38/45 (84,4%) | 51/51 (100,0%) | 1/52 (1,9%) | 1/52 (1,9%) |
| panel-Editor | 34/38 (89,5%) | 29/36 (80,6%) | 43/43 (100,0%) | 1/44 (2,3%) | 1/44 (2,3%) |

Hasil panel dan pemulihan Dasbor membaik pada lintasan ini. **Pemeriksaan otomatis belum lolos untuk kelompok tab**. Dari dua kunjungan pertama ke Akun dan Jurnal, hanya 17 dari 50 interval yang berada di sekitar 120 FPS. Sebanyak 26 dari 52 frame terlambat. Maksimum UI mencapai 129,8 ms dan 128,4 ms. Delapan transisi ulang menghasilkan 362 dari 380 interval dekat 120 FPS (95,3%). Urutan ini langsung mengikuti pemasangan APK. Pengaruh pemasangan, pemanasan atau operasi lain belum dapat dipisahkan dari pengaruh kode. Jangan menyimpulkan semua menu stabil di 120 FPS.

## Pengukuran sentuh Motion 3

[40 ketukan dan geseran](profile-motion3-taps.csv) · [18 gerakan khusus](profile-motion3-actions.csv) · [Perbandingan sentuhan dengan B](review-M3-taps.txt)

| Skenario | Interval 7,7–9 ms | Terlambat | >50 ms |
|---|---:|---:|---:|
| 24 ketukan tab | 1078/1105 (97,6%) | 34/1225 (2,8%) | 46/1225 (3,8%) |
| Delapan kunjungan awal | 348/361 (96,4%) | 12/401 (3,0%) | 16/401 (4,0%) |
| 16 kunjungan ulang | 730/744 (98,1%) | 22/824 (2,7%) | 30/824 (3,6%) |
| 16 geseran | 1426/1498 (95,2%) | 61/1578 (3,9%) | 0/1578 (0,0%) |
| Geser Akun | 298/335 (89,0%) | 34/355 (9,6%) | 0/355 (0,0%) |
| Ketuk Akun | 265/273 (97,1%) | 9/303 (3,0%) | 12/303 (4,0%) |
| Geser Jurnal | 406/427 (95,1%) | 16/447 (3,6%) | 0/447 (0,0%) |
| Ketuk Jurnal | 279/281 (99,3%) | 6/311 (1,9%) | 12/311 (3,9%) |
| Geser Analisis | 367/370 (99,2%) | 2/390 (0,5%) | 0/390 (0,0%) |
| Ketuk Analisis | 278/281 (98,9%) | 6/311 (1,9%) | 10/311 (3,2%) |
| Geser Dasbor | 355/366 (97,0%) | 9/386 (2,3%) | 0/386 (0,0%) |
| Ketuk Dasbor | 256/270 (94,8%) | 13/300 (4,3%) | 12/300 (4,0%) |

Aksi khusus menggunakan data contoh dan urutan yang sama pada layar 720 × 1600. Masing-masing diukur satu kali.

| Skenario | Interval 7,7–9 ms | Terlambat | >50 ms |
|---|---:|---:|---:|
| Tarik dompet | 55/73 (75,3%) | 15/78 (19,2%) | 0/78 (0,0%) |
| Kembali ke atas | 53/69 (76,8%) | 12/74 (16,2%) | 0/74 (0,0%) |
| Buka Jurnal | 47/47 (100,0%) | 1/52 (1,9%) | 2/52 (3,8%) |
| Jurnal ke Aktivitas | 41/41 (100,0%) | 1/46 (2,2%) | 2/46 (4,3%) |
| Aktivitas ke Jurnal | 47/47 (100,0%) | 1/52 (1,9%) | 2/52 (3,8%) |
| Kembali ke Dasbor | 42/45 (93,3%) | 3/50 (6,0%) | 2/50 (4,0%) |
| Buka Akun | 43/45 (95,6%) | 3/50 (6,0%) | 2/50 (4,0%) |
| Buka komposisi | 45/50 (90,0%) | 5/55 (9,1%) | 0/55 (0,0%) |
| Tutup komposisi | 68/72 (94,4%) | 5/77 (6,5%) | 0/77 (0,0%) |
| Jatuhkan kartu | 20/29 (69,0%) | 9/34 (26,5%) | 6/34 (17,6%) |
| Sembunyikan saldo | 25/25 (100,0%) | 1/30 (3,3%) | 0/30 (0,0%) |
| Tampilkan saldo | 24/25 (96,0%) | 1/30 (3,3%) | 1/30 (3,3%) |
| Rapatkan tumpukan | 63/78 (80,8%) | 16/83 (19,3%) | 0/83 (0,0%) |
| Pulihkan tumpukan | 77/86 (89,5%) | 6/91 (6,6%) | 0/91 (0,0%) |
| Tambah transaksi | 39/39 (100,0%) | 1/44 (2,3%) | 2/44 (4,5%) |
| Pilih Transfer | 31/36 (86,1%) | 6/41 (14,6%) | 0/41 (0,0%) |
| Pilih Masuk | 22/28 (78,6%) | 5/33 (15,2%) | 0/33 (0,0%) |
| Pilih Keluar | 27/27 (100,0%) | 1/32 (3,1%) | 0/32 (0,0%) |

Pada lintasan sentuh terpisah, M3 lulus pemeriksaan terhadap B. Hasil awal via sentuhan (96,4%) dan hasil otomatis setelah pemasangan adalah dua pengukuran berbeda. Status termal 0 saat lintasan otomatis, 18 aksi dan 40 skenario sentuh dimulai dan selesai. Tidak ada perubahan data buku atau pengaturan HP untuk menguji gerakan ini.

**Yang perlu ditindaklanjuti.** Kedua arah Jurnal dan Aktivitas mencapai 88 dari 88 interval dekat 120 FPS, tetapi masing-masing masih mempunyai satu frame terlambat. Periksa kartu jatuh (20/29 interval), tarikan dompet (55/73), pemulihannya (53/69), tumpukan kartu (63/78) dan pilihan Masuk (22/28) secara terpisah. Saat menutup komposisi, M3 mencatat 68/72 interval dekat 120 FPS, sedangkan M2 sempat di 90 Hz. Perbedaan itu tidak membuktikan perubahan pilihan mode pada OS. Perubahan kode M3 terbatas pada cara menggambar panel dan bilah navigasi.

## Cara mencoba

Buka **Lajur. G45 120** dan pilih **Jelajahi data contoh**. Dari Jurnal, buka Aktivitas lalu kembali ke daftar. Kembali ke Dasbor. Di paling atas, tarik ke bawah perlahan sampai tiga kartu menyebar, lalu lepaskan. Geser halaman kembali ke atas. Tarikan pendek hanya melenturkan dompet. Jika widget saldo dipindah dari urutan pertama, tarikan eksperimental tidak aktif.

Di Akun, ketuk komposisi saldo lalu tutup lagi. Pindah ke tumpukan, gulir, pilih kartu dan coba ikon mata. Buka Tambah dan ketuk Keluar, Transfer, Masuk secara cepat. Ketik nominal tanpa menyimpan. Untuk memeriksa aksesibilitas, ulangi dengan gerak terbatas, huruf besar dan navigasi keyboard.

## Peta perubahan

| Interaksi | Respons dan batas |
|---|---|
| 1 · Navigasi | Pergantian tab memakai arah tujuan. Jurnal dan Aktivitas punya urutan masuk berbeda, posisi daftar Jurnal dipertahankan. Konten lama tidak menjadi sasaran sentuh. |
| 2 · Ikon | Tekanan dan pelepasan mengubah proporsi ikon. Batang tambah memendek, tutup tempat sampah terangkat, garis daftar menyusut, panah transfer berlawanan arah. |
| 3 · Nominal | Digit berubah dihitung dari kanan pada saldo dan dari kiri pada input. Digit tetap, tanda dan pemisah dipertahankan. Dua jejak gambar lokal mengikuti kecepatan. Lebih dari 12 sel berubah, lebar berlebih atau tata letak lama memakai teks biasa. |
| 4 · Dompet | Saat kembali, alas bergeser, kantong terbuka dan kartu muncul bergiliran. Gestur horizontal dan dua jari tetap terpisah. |
| 5 · Komposisi Akun | Kartu mengipas dalam ruang tiga dimensi, mengubah jarak, skala dan sudut sesuai urutan. Baris komposisi muncul bertahap. |
| 6 · Tampilan kartu | Jatuh dipercepat ke titik kontak lalu memantul dua kali dengan amplitudo menurun. Mode baris memulihkan posisi dari sisi lain. |
| 7 · Tumpukan | Perpindahan setiap kartu mengikuti jarak daftar dan indeks. Model kompresi mempertahankan jarak sasaran minimum 48 dp pada konfigurasi yang mendukungnya. |
| 8 · Privasi | Nominal dan aksi terlarang dihapus saat status berubah. Enam titik sintetis dan partikel mengikuti fase kelopak mata, tanpa menyalin jumlah digit. |
| 9 · Tepi gulir | Posisi relatif, arah dan kecepatan daftar mengatur kompresi dan kemiringan item. Batas daftar memperhitungkan apakah masih bisa digulir. |
| 10 · Formulir | Satu draf aktif. Sumber, kategori atau tujuan, pembayaran atau tukar akun dan bagian lanjutan mengikuti tinggi baru. |
| 11 · Ekspansi | Saat diperlukan, pengguliran mempertahankan judul dan hingga 112 dp isi pertama. Sasaran yang sedang menutup kehilangan semantik dan masukan sentuh. |
| 12 · Menu samping | Judul, pintasan, kelompok, baris dan ikon berbagi jam gerak menu. Urutannya berbalik saat ditutup. |
| 13 · Panel | Jam per panel menyelaraskan judul, baris dan aksi. Laporan, tinjauan editor, daftar, pemilih logo dan desain kartu memakai tahap tersendiri. |
| 14 · Kontrol kecil | Tekanan, lepas, pembatalan, centang, sakelar, arah pengungkapan dan perubahan ikon merespons status aktif. |
| 15 · Navigasi bawah | Penanda berpindah saat label lama menutup dan label baru terbuka. Ikon dan tulisan mengikuti tujuan terbaru. |
| 16 · Tarikan Dasbor | Ambang 148 dp pada sisa tarikan vertikal. Setelah dilepas, daftar bergerak hingga 110 dp bila ruang tersedia. Kartu berkumpul kembali mengikuti posisi atas. Gerak terbatas menonaktifkannya. |
| 17 · Pilihan | Pegas mengikuti ukuran dan posisi pilihan terukur pada tab panel, pivot, logo, pilihan akun, format dan periode ekspor, serta filter register. Kontrol jenis transaksi, perbandingan laporan dan kendaraan menyesuaikan lebar penanda. Pilihan jamak dan sejumlah chip mandiri memakai perubahan warna lokal. |

## Cakupan dan pencegahan

Audit statis mencakup 207 berkas Kotlin UI lab beserta editor bersama, termasuk pemakaian gestur langsung, komponen sistem desain dan jalur layar utama. Pencarian sumber menemukan 17 pemakaian modifier pointerInput pada 12 berkas dan 34 titik dengan penyesuaian fokus saat ekspansi. Angka ini menunjukkan titik kode. Satu komponen dapat dipakai banyak layar. Pengujian data contoh tidak mencakup setiap kombinasi isi, tema, perangkat, konfigurasi dan gerakan.

- Gunakan pengendali tekanan bersama. Pengecualian untuk aksi Compose langsung saat ini adalah tab dok dan area luar panel. Pemeriksa menandai penambahan pemanggilan langsung yang melewati keduanya.
- Gunakan satu fase per kelompok dan baca nilainya saat menggambar. Hindari alokasi efek kabur layar penuh. Pastikan nilai dan semantik finansial selalu sesuai keadaan terbaru saat animasi dipotong.
- Saat menambah menu, sertakan jalur buka dan kembali pada pengukuran. Periksa kelompok dan skenario tunggal. Jangan menggeser ambang atau mengganti acuan B/C agar kandidat lolos.
- Periksa ketuk cepat, batal, tombol kembali, pembesaran huruf, pembaca layar, gerak terbatas, privasi di tengah transisi, daftar panjang, geser miring dan kondisi hemat daya.

## Rekaman dan reproduksi

Video menggunakan tangkapan Compose asli dari Robolectric API 35, data contoh, tema gelap, 390 × 844 mdpi. Jarak sampel 32 ms dengan jeda singkat antaraksi. Video ini membantu menilai koreografi. Untuk kecepatan di perangkat, gunakan CSV fisik. Jalankan dari akar proyek dengan lingkungan Android siap.

```sh
(cd apps/android && ./gradlew -I ../../scripts/lab/native-preview/preview-only.gradle :app:testLabDebugUnitTest --tests '*LabRenderTest.motionTour*' --tests '*LabRenderTest.interruptedEditor*' --tests '*LabRenderTest.pocket*' --tests '*MotionContinuityTest' --tests '*DesignContractTest' :shared:testAndroidHostTest)
python3 scripts/lab/native-preview/g45/render-motion.py apps/android/app/build/previews Lajur-Motion.mp4
python3 -B scripts/lab/native-preview/g45/test-check-pacing.py
python3 -B scripts/lab/native-preview/g45/check-pacing.py
```

Gunakan [prosedur Profile G45](../../../../../../../scripts/lab/native-preview/g45/README.md) untuk pengukuran terpisah. Alat uji sementara hanya dipasang pada varian G45. Peluncuran biasa tidak memulai rangkaian otomatis.

## Verifikasi lokal

[Hasil host](host.txt) · [Tanda tangan APK uji](signature.txt) · [Tampilan kartu setelah 70 dp guliran](wallet-folded-390.png)

Keluarga yang diperiksa dari [registri desain](../../../../../../design-system/components.md) mencakup `ds.dock/backdrop-over-content`, `ds.lensed-glass/edge-refraction`, `ds.directory-panel/search` dan `ds.directory-panel/empty`. Skrip kontrak desain mencakup 61 keluarga. Periksa efek lensa di perangkat karena jalur perangkat lunak pada rekaman host menggunakan pengganti opak. Pengujian otomatis belum mencakup eksplorasi TalkBack manual, setiap akun terhubung atau setiap kombinasi tema dan ukuran teks.

Tes `MotionContinuityTest` memeriksa lintasan jatuh, batas jarak antarkartu dan regangan penanda. `DigitMotionTest` memisahkan digit berubah dari pemisah. Tes render memeriksa ambang tarik dompet, pembatasan gerak, posisi kepala kartu dan pemulihan tumpukan, ketukan berulang, privasi serta draf yang sama selama perpindahan. Kunci penandatanganan tidak disertakan.

## Metode dan hasil sebelumnya di Moto G45 5G

Pengukuran pada HP fisik dengan layar 720 × 1600 memakai data sintetis berisi enam akun dan 572 transaksi. Profile dioptimalkan R8. Status termal tercatat 0 pada awal dan akhir lintasan menu M2 serta akhir lintasan sentuh standar M2. Preferensi aplikasi mengikuti mode layar dan hemat daya Android. Tidak ada perubahan pengaturan sistem untuk memaksa hasil.

- M1 memakai kode `0c660734a`. [Tes host M1](host-M1.txt), [100 skenario otomatis](profile-motion-menu.csv), [40 skenario sentuh](profile-motion-taps.csv).
- M2 memakai kode `c989542c6`. [Tes host M2](host-M2.txt), [100 skenario otomatis](profile-motion2-menu.csv), [40 skenario sentuh](profile-motion2-taps.csv). Perubahan utama mencakup pengelompokan kartu pada daftar pendek dan pengurangan lapisan panel yang tidak bergerak. Tumpukan dihitung dari posisi item pertama yang terlihat. Perubahan posisi dan tinggi kepala kartu menjaga area sentuh pada batas yang diuji.
- B menjadi pembanding sentuhan dan C pembanding menu. Satu skenario otomatis mengubah model secara langsung. Skenario sentuh menggunakan ADB pada kontrol yang ditemukan di layar. Jangan gabungkan kedua metode. Pemulihan Dasbor mengembalikan keadaan awal model melalui alat ukur, sehingga tidak mewakili semua cara menutup panel.

Kolom interval menghitung selisih waktu presentasi yang lebih dari 7,7 ms dan kurang dari 9 ms. Persentase dihitung dari jumlah interval yang memenuhi syarat dibagi jumlah interval valid. Kolom terlambat dan >50 ms memakai jumlah frame. VSync, interval presentasi, waktu di UI dan tenggat adalah ukuran berbeda. Angka tinggi di kolom interval tidak menjamin 120 FPS konstan atau respons sentuh tanpa jeda.

| Skenario | Jumlah | Interval C | Interval M1 | Interval M2 | Terlambat M2 | >50 ms M2 |
|---|---:|---:|---:|---:|---:|---:|
| Tab otomatis | 12 | 526/561 (93,8%) | 539/568 (94,9%) | 514/557 (92,3%) | 40/569 (7,0%) | 30/569 (5,3%) |
| Fitur | 28 | 1058/1141 (92,7%) | 1026/1127 (91,0%) | 1037/1123 (92,3%) | 77/1151 (6,7%) | 55/1151 (4,8%) |
| Laporan | 9 | 387/412 (93,9%) | 375/398 (94,2%) | 369/403 (91,6%) | 16/412 (3,9%) | 16/412 (3,9%) |
| Panel | 7 | 235/273 (86,1%) | 223/268 (83,2%) | 216/267 (80,9%) | 41/274 (15,0%) | 6/274 (2,2%) |
| Seluruh pembukaan | 44 | 1680/1826 (92,0%) | 1624/1793 (90,6%) | 1622/1793 (90,5%) | 134/1837 (7,3%) | 77/1837 (4,2%) |
| Pemulihan Dasbor | 44 | 742/904 (82,1%) | 722/881 (82,0%) | 734/891 (82,4%) | 135/939 (14,4%) | 23/939 (2,4%) |

Lima pembukaan dengan proporsi interval terendah pada M2

| Tujuan | Interval M2 | Terlambat | UI maksimum |
|---|---:|---:|---:|
| feature-Inventory | 15/26 (57,7%) | 10/27 (37,0%) | 23,7 ms |
| panel-Directory | 21/32 (65,6%) | 8/33 (24,2%) | 22,6 ms |
| panel-WidgetLayout | 29/40 (72,5%) | 10/41 (24,4%) | 45,8 ms |
| report-Drivers | 33/43 (76,7%) | 4/44 (9,1%) | 29,8 ms |
| feature-Trackers | 28/36 (77,8%) | 7/37 (18,9%) | 43,6 ms |

| Skenario | Jumlah | Interval B | Interval M1 | Interval M2 | Terlambat M2 | >50 ms M2 |
|---|---:|---:|---:|---:|---:|---:|
| Ketuk tab | 24 | 984/1035 (95,1%) | 1055/1099 (96,0%) | 1043/1094 (95,3%) | 51/1214 (4,2%) | 46/1214 (3,8%) |
| Geser | 16 | 1390/1460 (95,2%) | 1408/1493 (94,3%) | 1429/1505 (95,0%) | 68/1585 (4,3%) | 0/1585 (0,0%) |

| Tab M2 | Pindah | Geser | Terlambat saat pindah | Terlambat saat geser |
|---|---:|---:|---:|---:|
| Akun | 250/266 (94,0%) | 297/333 (89,2%) | 17/296 (5,7%) | 36/353 (10,2%) |
| Jurnal | 269/276 (97,5%) | 406/435 (93,3%) | 9/306 (2,9%) | 21/455 (4,6%) |
| Analisis | 278/283 (98,2%) | 373/373 (100,0%) | 6/313 (1,9%) | 2/393 (0,5%) |
| Dasbor | 246/269 (91,4%) | 353/364 (97,0%) | 19/299 (6,4%) | 9/384 (2,3%) |


Lintasan sentuh M2 melewati pemeriksaan acuan B. Dua kelompok masih perlu perhatian. Pada Akun, 36 dari 353 frame gulir melewati tenggat. Pada Jurnal, 21 dari 455 frame gulir terlambat. Tidak ada frame gulir lebih dari 50 ms. Rekaman otomatis M1 dan M2 memicu peringatan kelompok panel terhadap C. M2 memperlihatkan 41 dari 274 frame panel terlambat, dibanding 30 dari 280 pada C. Perubahan tingkat ini belum menjelaskan sebab. Beberapa skenario memiliki sampel kecil, pemanasan antarproses berbeda dan satu lintasan dapat dipengaruhi pekerjaan lain di perangkat.

## Interaksi langsung pada Motion 2

[11 aksi pertama](profile-motion2-actions-first.csv) dan [7 aksi lanjutan](profile-motion2-actions-resumed.csv) disimpan terpisah. Saat aplikasi kehilangan fokus, pengukur menghentikan input. Pengujian dilanjutkan dari tumpukan yang masih tersembunyi sesudah fokus dan tampilan akun diperiksa. Satu hasil per aksi tidak cukup untuk menyimpulkan performa setiap pengulangan.

| Gerakan | Interval dekat 120 FPS | Terlambat | Median presentasi | VSync dekat 120 Hz |
|---|---:|---:|---:|---:|
| Tarik dompet | 60/76 (78,9%) | 13/81 | 8,34 ms | 81/81 |
| Kembali ke atas | 58/71 (81,7%) | 12/76 | 8,34 ms | 76/76 |
| Buka Jurnal | 47/47 (100,0%) | 1/52 | 8,35 ms | 51/52 |
| Jurnal ke Aktivitas | 41/41 (100,0%) | 1/46 | 8,34 ms | 44/46 |
| Aktivitas ke Jurnal | 43/45 (95,6%) | 1/50 | 8,34 ms | 48/50 |
| Kembali ke Dasbor | 43/45 (95,6%) | 3/50 | 8,34 ms | 49/50 |
| Buka Akun | 43/45 (95,6%) | 3/50 | 8,34 ms | 48/50 |
| Buka komposisi | 47/51 (92,2%) | 4/56 | 8,33 ms | 56/56 |
| Tutup komposisi | 0/56 (0,0%) | 1/61 | 11,11 ms | 0/61 |
| Jatuhkan kartu | 20/29 (69,0%) | 9/34 | 8,60 ms | 33/34 |
| Sembunyikan saldo | 24/24 (100,0%) | 1/29 | 8,33 ms | 27/29 |
| Tampilkan saldo | 25/25 (100,0%) | 1/30 | 8,33 ms | 29/30 |
| Rapatkan tumpukan | 67/80 (83,8%) | 13/85 | 8,36 ms | 85/85 |
| Pulihkan tumpukan | 71/82 (86,6%) | 8/87 | 8,34 ms | 87/87 |
| Tambah transaksi | 29/34 (85,3%) | 5/39 | 8,34 ms | 37/39 |
| Pilih Transfer | 32/36 (88,9%) | 5/41 | 8,34 ms | 41/41 |
| Pilih Masuk | 17/24 (70,8%) | 6/29 | 8,34 ms | 28/29 |
| Pilih Keluar | 25/27 (92,6%) | 1/32 | 8,35 ms | 31/32 |

Saat komposisi ditutup, median 11,11 ms dan 0 dari 61 VSync dekat 120 Hz konsisten dengan 90 Hz. Hanya satu frame melampaui tenggat saat itu. Situasinya berbeda pada tarikan dompet dan tumpukan yang memiliki VSync dekat 120 Hz tetapi lebih banyak frame terlambat. Periksa pengiriman perintah gambar dan presentasi pada kedua gestur tersebut, kemudian pergantian jenis transaksi. Jangan mengubah setelan global HP.
