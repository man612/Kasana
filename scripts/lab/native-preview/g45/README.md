# Uji gerak G45 di perangkat fisik

[Bukti perangkat dan batas cakupan](../../../../docs/lab/native/preview/performance/g45/pacing/README.md) · [Rumus frame](../measure-g45.py)

Dari root repo, jalankan `python3 -B scripts/lab/native-preview/g45/test-measure-menus.py` untuk tes lokal tanpa HP. Untuk merekam ulang, gunakan `python3 -B scripts/lab/native-preview/g45/measure-menus.py` dengan Python 3.11 dan ADB pada satu Moto G45 5G terbuka 720 × 1600. Pengukur hanya menerima SHA-256 APK uji G45 B, C, Motion, Motion2, Motion3, Motion4, Motion5, Motion6, Motion7, Motion8, Motion9, Motion10, Motion11, Motion12, Motion13, Motion14, Motion15, Motion16, Motion17, Motion18, Motion19, Motion20 dan Motion21 yang sudah dipasang. Ia memulai ulang proses Profile G45, membuka contoh sintetis, membaca penanda proses tersebut, dan membuat CSV lokal setelah 100 skenario lengkap. Biarkan layar di aplikasi selama sekitar dua menit. Tidak ada perintah memasang atau menghapus aplikasi.

Untuk [Motion 23](../../../../docs/lab/native/preview/MOTION23.md), gunakan paket terpisah `id.lajur.lab.profile.g45.m23` hanya sesudah izin pemasangan. Skrip menolak paket atau SHA-256 lain. Aktifkan bahasa Indonesia dan buka sampel lokal di depan sebelum pengukuran sentuhan. Jalankan dari root repo.

```sh
LAJUR_G45_VARIANT=m23 python3 -B scripts/lab/native-preview/g45/measure-menus.py
LAJUR_G45_VARIANT=m23 python3 -B scripts/lab/native-preview/g45/measure-touch.py taps
LAJUR_G45_VARIANT=m23 python3 -B scripts/lab/native-preview/g45/measure-touch.py actions
LAJUR_G45_VARIANT=m23 python3 -B scripts/lab/native-preview/g45/measure-touch.py optics
```

Mode `optics` mengambil 11 jendela frame saat masuk direktori, membuka Laporan, menggulir bolak-balik, memilih Setelan dan Buku, menutup direktori, menggulir dasbor dan membuka lalu menutup tambah. Mode ini mengukur waktu frame. Tinjau pembiasan, keterbacaan dan respons seret secara langsung. Pengukuran ini tidak menyimpan gambar. Swipe aksi menggunakan dua pasang koordinat tetap dan durasi eksplisit. Bandingkan hasil dengan input dan build yang tercatat.

Untuk **Lajur. M22b G45** yang dipasang terpisah, pilih paket secara eksplisit. Masing-masing perintah hanya menerima `id.lajur.lab.profile.g45.m22b` dengan SHA-256 yang terdaftar. Jika paket atau sidik berbeda, pengukuran berhenti. Pada salinan sementara ProfileSweep.kt untuk build ini, pemeriksaan paket juga memakai akhiran `.m22b`.

```sh
LAJUR_G45_VARIANT=m22b python3 -B scripts/lab/native-preview/g45/measure-menus.py
LAJUR_G45_VARIANT=m22b python3 -B scripts/lab/native-preview/g45/measure-touch.py taps
LAJUR_G45_VARIANT=m22b python3 -B scripts/lab/native-preview/g45/measure-touch.py actions
```

Dua berkas Kotlin adalah salinan alat temporer untuk merekam pengujian. Keduanya mendefinisikan Sweep dan tidak boleh digabungkan. Kode aplikasi reguler tidak memanggil alat ini. Saat pengukuran, satu salinan ditempatkan sebagai Sweep.kt di samping MainActivity.kt pada checkout sementara, dengan satu panggilan `Sweep()` tepat sesudah `LabApp(model)`. Profile memakai ProfileSweep.kt, labProfile track sample, versionCode 1, init script Gradle di direktori kerja terpisah dengan AndroidManifest.xml di sebelahnya, dan sertifikat lab terpisah. APK hasil build ulang memiliki sidik berbeda. Kunci privat tidak disertakan.

Profile memerlukan ekstra boolean g45_synthetic_sweep pada peluncuran awal. Alat berhenti bila penyimpanan aktif, data contoh tidak cocok, atau fokus hilang. PreviewSweep.kt khusus debug lama memakai penanda cache. Tidak ada pemicu pengukuran otomatis di Preview akhir. Penanda hanya menyimpan nama aksi, waktu monotonic, tab dan panel. Timestamp presentasi yang tidak tersedia dikeluarkan dari penyebut.

## Rekaman gerak

[Laporan Motion dan perintah](../../../../docs/lab/native/preview/performance/g45/motion/README.md) memuat dua tes host yang menghasilkan 428 PNG. Gunakan direktori keluaran bersih. `render-motion.py` membutuhkan FFmpeg dengan libx264. Program menolak adegan yang seluruh gambarnya sama atau tidak lengkap dan tidak menimpa video lama.

## Ketukan dan gestur langsung

Untuk mengukur Profile Motion yang sudah terpasang, buka paket G45 dengan data contoh pada satu Moto G45 720 × 1600 yang tidak terkunci. Jalankan dari akar repo pada PC yang terhubung ke HP.

```sh
python3 -B scripts/lab/native-preview/g45/measure-touch.py taps
python3 -B scripts/lab/native-preview/g45/measure-touch.py actions
```

Mode `taps` mengikuti 24 ketukan dan 16 guliran acuan. Mode `actions` mencatat 18 aksi spesifik dengan label bahasa Indonesia. Keduanya memulai ulang proses uji G45 dan masuk lewat tombol data contoh. Pengujian memerlukan fokus tetap di aplikasi. Jangan menggabungkan CSV kedua mode. Periksa jumlah dan urutan baris setelah selesai. Jika ada interupsi, data parsial tidak boleh dilaporkan sebagai lintasan lengkap. Pengukur tidak mengubah pengaturan atau menyimpan transaksi.

Gunakan `python3 -B scripts/lab/native-preview/g45/check-pacing.py --menu file-menu.csv --taps file-taps.csv` dengan berkas lengkap. Hasil `actions` mempunyai urutan terpisah yang belum memiliki acuan B atau C.
