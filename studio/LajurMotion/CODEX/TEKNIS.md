# Bukti 0.3.0 · 29 Desember 2026 WIB

## Build dan verifikasi

- Windows PEMILIK membangun APK release internal dengan kunci debug lokal yang sama dengan 0.1.2. Paket id.lajur.motion.playground, versionCode 5, versionName 0.3.0, minSdk 26, targetSdk 35. apksigner, aapt, adb install -r dan dumpsys package diperiksa. SHA-256 Lajur-Motion-0.3.0-verified.apk dan base.apk terpasang sama, df5005423cc90498ec66507ad3605d4ba2ee711e1bb631458b7679aad6c62527.
- Putaran pertama rc1, 57/57 dalam 53 detik. Putaran kedua final, 57/57 dalam 58 detik. Putaran ketiga verified, 57/57 dalam 57 detik. Durasi mencakup jeda dan pengambilan gambar. Gunakan G45-030-verified/results.tsv dan 171 gambar dari putaran ketiga. Berkas a.png, b.png dan c.png merangkum tiap tahap.
- Pada Cloud, perintah Gradle :lajur:desktopTest :motion:desktopTest :fokus:desktopTest :lajur:assembleRelease :playground:assembleRelease lulus. XML memuat 9 tes kit, 10 motion dan 1 fokus. ZIP mandiri memuat lajur, fokus dan examples. Setelah ekstraksi, assembleRelease untuk lajur dan examples serta desktopTest ketiga modul lulus (9 + 2 + 1). Kedua suite contoh menjalankan tiap ID dengan pointer desktop. Tes tambahan merender semua nomor memakai reduced dan beberapa data batas. Hasil desktop di motion/build/compose.tsv atau examples/build/compose.tsv. Tidak ada ketergantungan contoh pada Cue, Activity atau katalog Canvas.

## Metode di Moto G45 5G

- DeviceAudit berjalan dari tombol di Playground, mengirim MotionEvent ke View Compose pada area uji 300 × 260 dp dan profil Default. Berhenti saat Activity dijeda. IME diuji lewat InputConnection dengan teks buatan pada 13, 39 dan 55. Uji desktop memeriksa fokus 39 dan 55. Menu dan dialog memakai window sendiri dan diuji dengan memilih aksi yang tersedia.
- results.tsv memuat keadaan awal, setelah batal, sesudah tindakan utama, sasaran, tindakan lanjutan, sasaran lanjutan, uji tambahan, jumlah gambar dan hasil. Cancel dibandingkan dengan awal untuk 53 ID. Nomor 19 diuji batal sesudah lepas. Nomor 38, 39 dan 55 berfokus saat disentuh. Aksi tambahan mencakup pembalikan cepat 02/09/23/25/28/52, pratinjau dan titik tengah 35, lima ketukan beruntun 36, ketukan di kedua posisi 44 serta geser, hapus dan urungkan 56.
- Gambar a sebelum tindakan, b ketika ditahan atau sesaat setelah tindakan, c sesudah jeda sebelum aksi lanjutan. PixelCopy untuk permukaan utama dan View.draw untuk popup. Bukti berisi data buatan. Pemeriksaan otomatis memvalidasi state dan keberhasilan perekaman gambar. Ketepatan tiap frame, pengalaman jari manusia, keamanan di aplikasi lain dan aksesibilitas menyeluruh belum terukur.
- Di luar mode audit, adb input swipe pada build kedua berhasil memindah lalu mengembalikan urutan 34, persentase 35, pegangan 41, filter 44 dan kartu 46 pada layar 720 × 1600. Bukti G45-030-N-maju dan balik, untuk 44 gunakan bawah dan atas. Perubahan build ketiga hanya menyentuh LajurNumber dan tesnya.

## Keputusan hasil audit

- Tab dan pager menghindari scroll otomatis saat muat di layar. Sheet dan filter menghitung perpindahan relatif ke root agar pergeseran pegangan tidak melawan jari. Area klik Kas mengikuti chip. Reorder baru mengirim perpindahan saat lepas. Swipe memerlukan konfirmasi terpisah untuk menghapus.
- Pratinjau slider mengikuti posisi, nilai pilihan disimpan saat lepas. Nominal grafik mengikuti sampel terdekat agar digit tidak bertumpuk selama geser. Progres memakai jalur yang kontras. Pergantian jumlah digit menampilkan seluruh nominal tanpa menganimasikan batas potong. Tes digitCountChangeShowsCompleteAmountImmediately membandingkan gambar pertama dengan 24 frame selanjutnya. Nomor 55 menerima 845000, menampilkan Rp845.000 dan menolak x.
- Lihat KOMPONEN.md untuk peta per nomor. Daftar pendek 34 memakai baris sama tinggi. Sheet 41 membutuhkan wadah terbatas. Tema gelap bawaan bisa diganti. Efek bisnis, penyimpanan data dan kebijakan privasi milik aplikasi. Simpan katalog referensi untuk evaluasi internal.

---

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

# Catatan teknis dan bukti

## Peta kerja

- Modul motion, direktori motion/src/commonMain/kotlin/lajur/motion. Motion.kt berisi Cue, MotionClock dan subset pose. Jangan panggil pose untuk semua cue. Stage.kt merender Canvas ukuran logis 320 × 216. Kelompok demo ada di Type, Surfaces, Controls, Feed, Feedback dan Extra. Dua perilaku khusus ada di ChartPicker dan FilterMotion.
- Modul playground, direktori playground/src/main/kotlin/lajur/play. MainActivity.kt memuat katalog, kecepatan, blur dan pemutar. Player.kt mengurus sentuhan, pembatalan dan pergantian arah. Metrics.kt mengukur jendela aplikasi. Periksa keduanya ketika pemutar terlihat mulus tetapi interaksi terasa mati.
- motion/src/desktopTest/kotlin/lajur/motion berisi RenderTest, GestureTest, FilterTest. Laporan lokal di motion/build/test-results/desktopTest. Build terakhir chip3.log. Tidak perlu build ulang untuk sekadar melanjutkan sesi.
- Android dan desktop sudah dibangun. Konfigurasi iOS hanya muncul pada Mac dan belum diuji. Android minimum 26, target 35. Blur perlu Android 31+. APK uji release memakai kunci debug lokal. Jangan uninstall jika tanda tangan berbeda.

## Menjalankan di PC asli

Perintah PowerShell dari folder proyek, hanya bila tugas berikutnya memerlukannya.

~~~powershell
Set-Location studio/LajurMotion
.\build.cmd :motion:desktopTest --tests '*FilterTest*'
.\build.cmd :motion:desktopTest :playground:assembleRelease
~~~

Gunakan tes terarah saat iterasi. Setelah tes berfilter, periksa hasil tugas tanpa filter sebelum mengklaim seluruh suite lulus. Build memakai JDK 21, Gradle 8.11.1 dan SDK 35 di lingkungan lokal sesuai build.cmd. Hasil ada di playground\build\outputs\apk\release\playground-release.apk. Salin ke nama versi baru di studio/LajurMotion bila membuat kandidat. Pertahankan versi sebelumnya.

Untuk tugas instalasi yang sudah diizinkan, identifikasi perangkat lewat adb.exe devices -l, gunakan -s dengan serial target yang terkonfirmasi, verifikasi APK dengan apksigner dan pastikan versi paket sesudah pemasangan. Contoh membuka nomor tertentu pada perangkat tunggal yang benar.

~~~powershell
adb.exe shell am start -W -n id.lajur.motion.playground/lajur.play.MainActivity --ei demo 44
~~~

Jika aplikasi masih aktif, pilih nomor di Katalog agar tidak bergantung pada intent saat membuka ulang. Pastikan aplikasi berada di depan dan periksa koordinat layar saat itu sebelum otomatisasi. Jangan mengganggu saat pemilik sedang memakai HP. Jangan menganggap izin instalasi versi lama berlaku untuk rilis berikutnya.

## Hasil lapangan yang sudah ada

Koreksi untuk README lama yang menyebut belum ada pengukuran G45. Catatan berikut berasal dari sesi uji sebelumnya, bukan pengujian baru saat serah terima.

| Versi | Sampel | Rata-rata FPS | Folder rekaman di PC |
|---|---|---:|---|
| 0.1 | 01, 02, 08, 19 selama pemutaran | 119,99–120,01 | G45-095956 |
| 0.1.1 | 18 usap kanan dan kiri | 120,00 dan 119,99 | G45-Touch-100613 |
| 0.1.2 | 44 seret turun dan naik | 118,45 dan 119,25 | G45-Drag44-101408 |

Sampel terakhir nomor 44 memakai 153 dan 154 selang frame. Sebanyak 2 dan 1 selang melewati 12,5 ms. Tidak ada yang melampaui 25 ms pada jendela terpilih. Jangan memasukkan uji 44 sebelumnya yang tercampur perubahan tempo atau nomor 46 saat layar berpindah demo. Jangan menyimpulkan semua 57 komponen stabil 120 FPS.

Gunakan data lapisan aplikasi SurfaceFlinger untuk interval tampilan. Pada rekaman ini kolom kedua berisi waktu presentasi. Singkirkan nol, nilai menunggu, duplikasi dan waktu lama sebelum START. Hitung rata-rata dari jumlah interval dibagi lama pengamatan. Jendela aktif 18 sekitar 150–3450 ms dan 44 sekitar 150–1450 ms. Layar 120 Hz memberi sekitar 8,33 ms per frame. FrameMetrics di aplikasi memakai intended vsync dan TOTAL_DURATION. Metrik itu berbeda dari interval presentasi. Ukur juga jeda panjang, bukan rata-rata saja.

## Identitas baseline 0.1.2

- SHA-256 ZIP sumber asli 065da2bc8fefd20fc5e4705c48e63baffb791f7a82355e3c3000520945db1fb9
- SHA-256 APK 2e27c09a91a5157edd493883b81bbe3f38ce0b0b7438304e9a11419670a9bea1
- Arsip serah terima memuat isi sumber yang diekstrak dan dokumentasi tambahan sehingga hash arsip gabungan berbeda. SDK, APK, cache, kunci, kredensial, dan pengaturan akun tidak disalin. Di mesin lain sediakan JDK 21, Gradle 8.11.1 serta Android SDK 35 dan gunakan gradle langsung. build.cmd mengacu ke instalasi PC pemilik.
