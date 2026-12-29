# Bukti 0.2.0 · 29 Desember 2026 WIB

## Artefak dan cakupan

- Lajur-Motion-0.2.0-final.apk di PC ditandatangani dengan kunci debug lokal yang sama dengan 0.1.2. apksigner, aapt, pemasangan -r dan dumpsys package berhasil. SHA-256 PC dan base.apk Moto sama, 1318ce056fa3d860f8a36d4f9d473a558608112e140da1e01c9318fd36a6d6bc. Versi 0.2.0, kode 4. APK uji pertama sebelum optimasi memiliki SHA-256 0c65ec5bb6edd9c791fa8c2b489be76fb1d61394d296f1ba94e863286b33916e.
- Moto G45 5G, 720 × 1600. Tab Coba diuji dari Rp999.000 ke Rp1.000.000, geser 50% ke 75%, buka rincian Rp750.000 dan sembunyikan. Tab Setel diuji lewat slider kekakuan dan panel contoh. Bukti Lab-020-Coba, Rincian, Privasi, Setel, Setel2 berasal dari kandidat awal. Perubahan final hanya pada pemutar uji A/B. Tidak ada data keuangan nyata.
- Pengujian A/B memakai Lajur Default vs Elastic pada layar 120 Hz. Jeda pemanasan 500 ms, jendela 5 detik. FrameMetrics menghitung FPS dari INTENDED_VSYNC_TIMESTAMP, P95 dari TOTAL_DURATION. Kolom hilang menghitung laporan metrik yang tidak diterima.

| Sampel PC | FPS | P95 ms | Hilang |
| --- | ---: | ---: | ---: |
| Lab-020-Uji | 114,4 | 10,0 | 0 |
| Lab-020-UjiHangat | 114,6 | 9,6 | 0 |
| Lab-020-Final1 | 120,0 | 8,2 | 0 |
| Lab-020-Final2 | 120,0 | 9,2 | 0 |
| Lab-020-Final3 | 119,8 | 7,4 | 0 |

Optimasi mengganti pemutaran terpisah dengan pengulangan bolak-balik kontinu. Selama pengukuran, indikator waktu digambar langsung tanpa menyusun ulang slider dan memformat angka tiap frame. Kondisi UI pengukuran berubah, sehingga selisih tidak bisa diatribusikan hanya pada pegas. Nilai P95 kedua 9,2 ms masih di atas anggaran 8,33 ms.

Saat Final3 berjalan, sampel SurfaceFlinger lapisan id.lajur.motion.playground/lajur.play.MainActivity#390484 sekitar 3 detik setelah ketukan. Dari kolom kedua Lab-020-Surface.log, abaikan nol, penanda pending dan duplikasi. 126 presentasi unik, 125 selang selama 1,0413 detik, rata-rata 120,04 FPS, selang maksimum 8,605417 ms, nol di atas 12,5 ms. Ini sampel pendek dari dua pegas. Belum ada hasil serupa untuk semua interaksi atau latensi sentuhan.

## Reproduksi

Jalankan satu proses Gradle pada satu waktu di PC. Gunakan build.cmd :lajur:desktopTest :motion:desktopTest :fokus:desktopTest :lajur:assembleRelease :playground:assembleRelease. Build Windows APK lulus. Suite lengkap dijalankan di Linux Cloud dengan JDK 21. Di Linux, jika Skiko gagal ketika membaca font WOFF2 bawaan, gunakan FONTCONFIG_FILE khusus proses tes yang menunjuk font TrueType DejaVu dan Noto. Tidak perlu mengubah font sistem.

17 tes desktop lulus tanpa skip. Termasuk seret, pembalikan, pembatalan lewat gerak vertikal, tekan lalu keluar, 12 ketuk cepat, pelepasan, penyamaran digit ketika berubah, urutan daftar, render 57 studi, grafik dan filter. Perbandingan visual tombol dilakukan setelah fokus dilepas agar indikator fokus tidak mengotori perbandingan. Arsip library dan Fokus dibangun ulang secara offline dari direktori terpisah dengan cache dependensi yang tersedia, 9 tes lulus. Uji FocusTest merender dua lebar 320 dan 440, belum menguji keseluruhan siklus timer.
