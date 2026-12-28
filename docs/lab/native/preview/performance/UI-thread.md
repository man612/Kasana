# Waktu frame di empat tab Lajur.

**Status 23 Desember 2026** · Preview `598e6d715` sudah dipasang dan diluncurkan melalui Bridge. Hasil dari HP di bawah ini mengukur **versi sebelumnya** `5072b9abc`, sesudah [optimasi anyaman](Akun-weave.md). Pengukuran versi baru masih diperlukan sebelum menyimpulkan besarnya perbaikan atau pencapaian 120 FPS.

## Kondisi awal di Moto G45 5G

Android 15, 720 × 1600, batas layar 120 Hz, pilihan mode layar 60/90/120 Hz, skala animator 0,5× dan status termal 0 saat mulai. Data contoh berisi 6 akun dan 572 transaksi. Satu proses preview debug baru membuka data contoh dan menjalani tiga putaran Dasbor → Akun → Jurnal → Analisis → Dasbor. [CSV per skenario](UI-5072b9abc.csv) menggunakan huruf A, J, N dan D untuk tab tujuan. Angka 0, 1, dan 2 menunjukkan urutan putaran.

| Tujuan   | UI P50 pertama | UI P50 ketiga | Gambar P50 ketiga | Frame lewat tenggat, tiga putaran |
| -------- | -------------: | ------------: | ----------------: | --------------------------------: |
| Akun     |       24,41 ms |      13,56 ms |          10,20 ms |                             43/64 |
| Jurnal   |       24,93 ms |      13,92 ms |          10,47 ms |                             46/62 |
| Analisis |       27,44 ms |      15,73 ms |          11,39 ms |                             41/60 |
| Dasbor   |       23,91 ms |      14,64 ms |          11,02 ms |                             43/64 |

Saat berpindah tab, 173/250 frame terlambat dan 84 melewati 50 ms. Pada empat geseran Dasbor, 63/279 frame terlambat. Interval VSync mendekati 120 Hz pada 278/279 frame geser. Hanya 184 dari 259 selisih waktu presentasi yang terukur berada di sekitar 8,33 ms. Sistem dapat menyesuaikan refresh rate. Frame yang memenuhi tenggat Android belum tentu tampil dalam satu periode 120 Hz.

## Perubahan kandidat

- [Entrance.kt](../../../../../apps/android/app/src/lab/kotlin/id/lajur/lab/designsystem/motion/Entrance.kt) memakai transformasi lapisan untuk teks dan ikon yang sebelumnya menjalankan ulang gambar konten saat jam animasi berubah. Durasi, kurva pegas, jeda per elemen, skala, jarak dan mode gerak terbatas dipertahankan. Kontrol dengan urutan berdasarkan posisi baris tetap menggunakan jalur gambar sebelumnya. Lapisan tambahan juga memiliki biaya memori dan komposisi yang harus diukur.
- Dasbor, daftar Akun dan Dompet menggunakan ulang urutan rekening aktif berdasarkan nama untuk revisi buku yang sama. Setiap salinan buku menghitung urutan sendiri. Pengurutan berdasarkan saldo dan penyaringan arsip tetap terpisah.
- Saat memuat contoh, penyusunan urutan awal Akun dan ringkasan Jurnal tanpa filter berlangsung di luar UI thread sebelum buku diterbitkan. Perlu dibandingkan juga waktu membuka data contoh karena sebagian pekerjaan berlangsung lebih awal.
- Regresi host mencakup urutan alami, penggantian revisi, privasi, interaksi kartu, gerak lambang dan teks pada lima posisi waktu, serta gerak terbatas. Hasil host tidak menentukan kelancaran GPU di HP.

## Pengujian ulang

Preview debug yang diterima Bridge memiliki SHA-256 `82cb1a7963e27fa19382192f4b8799f92f6b2878a651ebdcdadc9c1719359255`. Bridge mengonfirmasi pemasangan dan peluncuran. Tidak ada pembacaan ulang base.apk setelah pemasangan.

APK Profile terpisah `id.lajur.lab.profile.sample` memakai R8, tanda tangan sampel sekali pakai dan data contoh yang sama. SHA-256 berkasnya `1cd97371aadcffabe1d0dcb6da45d4fa84586ef23e3eccef5656ca9610ae772a`. Manifest tidak meminta akses internet dan mengizinkan profiling melalui shell. Ada profil DEX di APK. Cakupan profil untuk jalur kode aplikasi ini belum terbukti.

Dalam paket uji Windows, ekstrak seluruh berkas dan buka `Uji-Lajur.cmd` dengan satu Moto G45 5G yang sudah diizinkan untuk ADB dan layar terbuka. [Skrip lokal](../../../../../scripts/lab/native-preview/measure-g45.py) memeriksa SHA-256, memasang Profile bila belum ada, memulai ulang proses Profile dua kali dan menyimpan CSV lokal untuk 24 transisi dan 16 geseran. Skrip berhenti jika paket berbeda atau layar kehilangan fokus. Tidak ada penghapusan data, pengubahan pengaturan HP atau pengiriman hasil otomatis.

Saat menilai dampak kode, bandingkan kandidat debug dengan debug lama pada kondisi setara. Perbandingan Profile dengan debug juga mencakup perbedaan kompilasi dan optimasi runtime. Catat pembukaan pertama serta pengulangan secara terpisah. Satu pengujian tanpa frame terlambat tetap tidak menjamin semua jalur aplikasi akan selalu mulus.

## Definisi pengukuran

Metode mengikuti [audit awal](Audit-Lajur.md#metode-batasan-dan-data). UI diukur dari HandleInputStart ke SyncQueued, gambar dari DrawStart ke SyncQueued, layout dari PerformTraversalsStart ke DrawStart dan pengiriman gambar dari IssueDrawCommandsStart ke SwapBuffers. Sampel membatasi baris baru setelah penanda IntendedVsync terakhir, flags nol, tenggat valid, dan durasi positif kurang dari lima detik. Durasi ini dapat tumpang tindih antartahap dan tidak mengisolasi biaya satu fungsi Compose.

Pada Moto G45 ini nilai interval berada di indeks 11 meski judul kolom menyebut FrameStartTime. `vsync120` menghitung interval 7,9–8,8 ms. `intervals` menghitung selisih antarnilai DisplayPresentTime unik yang berada setelah IntendedVsync dan kurang dari lima detik sesudahnya. `intervals_120` menghitung selisih 7,7–9 ms. Nilai awal atau akhir yang belum tersedia di ring buffer tidak dihitung sebagai presentasi. Selisih yang panjang bisa juga memuat jeda di antara animasi.
