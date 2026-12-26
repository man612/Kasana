# Akun · Pengujian anyaman pada Moto G45 5G

Pada 23 Desember 2026, penggantian satu path bersilangan dengan satu kumpulan garis menurunkan median waktu pengiriman perintah gambar sebesar **76%** saat masuk ulang ke daftar Akun. Pembukaan pertama masih tersendat.

## Hasil pengukuran

Delapan transisi ulang per versi, empat di tiap proses. Durasi pada tabel adalah median dari P50 tiap transisi. Persentase memakai seluruh frame dalam kelompok tersebut.

| Metrik saat masuk ulang     |     A · Sebelum |     B · Sesudah |
| --------------------------- | --------------: | --------------: |
| Pengiriman perintah gambar  |        26,93 ms |         6,41 ms |
| Waktu total frame           |         83,9 ms |         42,8 ms |
| Waktu UI                    |        17,08 ms |        16,02 ms |
| Antrean sinkronisasi        |         6,77 ms |         0,64 ms |
| Frame di atas 50 ms         |  133/133 (100%) |  44/188 (23,4%) |
| Frame lewat tenggat Android | 125/133 (94,0%) | 114/188 (60,6%) |

Pada **kunjungan pertama** ke Akun setelah memulai proses, 21/23 frame A dan 23/28 frame B terlambat. P50 waktu total dua percobaan A mencapai 188,01 dan 95,70 ms. Pada B nilainya 79,07 dan 71,26 ms. Sampel ini kecil dan rentan terhadap pemanasan setelah pemasangan. Angka ini tidak mengukur FPS.

## Perubahan yang diuji

- A memakai kode dari `8fc7eafc7`. B hanya mengubah [portfolioWeave](../../../../../apps/android/app/src/lab/kotlin/id/lajur/lab/AccountPortfolio.kt) pada panel portofolio dan detail akun. Geometri kedua arah disimpan dalam satu `FloatArray` dan digambar dengan `drawRawPoints(PointMode.Lines)`. Jarak 5 dp, tebal 0,65 dp, warna, bayangan, animasi, dan baris rekening dipertahankan.
- Pada satu cuplikan panel contoh yang sudah diam (x 28–691, y 180–639), rata-rata selisih absolut tiap kanal RGB kurang dari 0,35 pada skala 255. Persilangan garis bisa berbeda tipis. Uji host `portfolioWeaveKeepsBothDiagonalsAtFractionalDensity` memeriksa kedua arah dan ruang kosong pada kepadatan 1,75. Kontrak terkait `ds.account-layers` mencakup saldo positif, utang dan nol.
- APK B tetap terpasang di perangkat. Pengujian menggunakan sesi contoh sementara. Tidak ada reset data atau perubahan skala animasi.

## Cara membaca data

[CSV per transisi](Akun-weave.csv) mencatat urutan B1, A1, A2, B2. Setiap putaran memulai proses preview baru, membuka data contoh, lalu menjalankan lima kali Dasbor → Akun → Dasbor. Entri 0 adalah pembukaan pertama. Entri 1–4 adalah pembukaan ulang. Pengambilan sampel hanya mencakup arah menuju Akun. Setiap ketukan diikuti jeda 1,25 detik. Pemasangan ulang APK dengan `adb install -r` berlangsung saat berganti versi. Urutan pemasangan dan cache sistem tetap dapat memengaruhi hasil.

Perangkat Moto G45 5G, Android 15, 720 × 1600, animator 0,5×, status termal 0 di awal tiap putaran. Paket offline `id.lajur.lab.preview` versi 1, labDebug, 6 akun dan 572 transaksi sintetis. Metode mengikuti [audit awal](Audit-Lajur.md#metode-batasan-dan-data) dengan penanda IntendedVsync terakhir sebelum ketukan. Setiap baris frame harus memiliki flags 0, tenggat setelah IntendedVsync dan durasi positif di bawah 5 detik. Kolom `vsync_delay_p50_ms` mengukur Vsync dikurangi IntendedVsync.

### Identitas artefak

SHA-256 file APK hasil build dan file terpasang berbeda. Untuk setiap pasangan, pemeriksaan SHA-256 gabungan isi entri ZIP terurut di luar `META-INF/` serta pemeriksaan terpisah gabungan DEX menghasilkan nilai yang sama.

| Versi | SHA-256 APK build                                                  | SHA-256 base.apk di HP                                             |
| ----- | ------------------------------------------------------------------ | ------------------------------------------------------------------ |
| A     | `0e41899f04f5c482593c2b19ef6f5e8ccecca9aafa8a329673a4809f883db229` | `e938448803ceece25b2aea1764bda4cb98494d4c9e01621c9e6b9bfb6768c6a6` |
| B     | `b541c01da0d6931984a400bb82da81488b20596719b01a4e58d724c1033d7e50` | `b577a44dae5cb380f81aa011f1d3cde92b86d1840af46c33f9a4d8ea38e6a053` |

Langkah berikutnya adalah mengukur komposisi awal, tata letak teks dan penggambaran ulang baris dengan trace UI dan RenderThread. Data saat ini menunjukkan waktu UI masih tinggi. Belum ada bukti bahwa build debug ini mempertahankan 120 fps.
