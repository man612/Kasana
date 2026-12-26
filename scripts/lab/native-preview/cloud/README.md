# Audit Android di cloud

Jalankan `/workspace/.lajur-android/lajur-audit` di workspace Kasana yang sudah disiapkan. Perintah ini hanya memakai host dan cache Gradle. Tidak memerlukan perangkat, emulator, koneksi Windows, akun aplikasi, kunci atau data pengguna.

Untuk checkout lain, gunakan JDK 17, JDK 21 di `JAVA_HOME_21_X64`, Node sesuai `.nvmrc`, SDK Android 35/36, build-tools 35.0.0, Python 3.10+ dan Pillow 9.1+. Dari root jalankan perintah berikut. Gunakan `--online` hanya untuk dependensi Gradle yang belum tersimpan.

```sh
python3 -B scripts/lab/native-preview/cloud/test_audit.py
python3 -B scripts/lab/native-preview/cloud/audit.py
```

## Membaca hasil

- Pemeriksaan desain dan pacing dijalankan sebelum Compose. Init script `preview-only.gradle` melarang tugas pemasang. Tiap proses mendapat direktori baru di `apps/android/app/build/cloud-audit/`. Baca alamatnya dari baris `Run`. Hasil lama tidak bisa meluluskan pemeriksaan baru.
- `source.txt` memuat SHA dan tanda perubahan lokal. `tests/` berisi XML Gradle. Tes yang absen, gagal atau dilewati menggagalkan audit. Jika Gradle gagal, baca kasus yang gagal terlebih dahulu. Perbaiki sumbernya dan jalankan ulang. Tidak ada pengulangan otomatis yang menyembunyikan kegagalan.
- `routes.tsv` berasal dari enum aplikasi saat tes, mencakup tab, fitur, laporan dan panel. Fitur dan laporan harus bisa dicari dan dibuka, memiliki tujuan yang sesuai dan bisa ditutup jika berupa panel. Audit juga memeriksa tab dan benturan aksi yang terlihat pada panel. `opened` berarti dibuka lewat uji direktori. `inventory` hanya menandai panel terdaftar, tanpa klaim pengujian interaksi detailnya. Gunakan data contoh lokal.
- `review.txt` merangkum perbedaan visual setelah Gradle lulus. Buka hanya render terkait di `renders/` dan bandingkan dengan checkout acuan dalam lingkungan yang setara. Untuk perubahan yang disengaja, pisahkan tinjauan acuan dari perbaikan fitur. Jangan otomatis memperbarui referensi atau melonggarkan ambang agar lulus.
- `visual.json` mencatat ukuran dan rata-rata RGB 16 × 32 area dari 26 tampilan sintetis Motion 18. Aplikasi pada saat pengambilan identik dengan `a83ed1f6c`. Audit menandai ukuran berubah, rata-rata selisih kanal di atas 2,5 dari 255, atau sedikitnya lima area dengan perubahan kanal sedikitnya 24. Perbedaan kecil di dalam satu area bisa luput. Pemeriksaan semantik, gerak, kontras dan tumpang tindih tetap diperlukan. Referensi awal ini belum menyatakan persetujuan visual.

## GitHub Actions

[Workflow](../../../../.github/workflows/android-cloud-audit.yml) dibatasi ke repo publik ini, branch `lajur/motion-g45`, satu job standar Ubuntu, maksimal 25 menit. Gunakan penanda `[cloud-audit]` pada pesan commit terakhir ketika membutuhkan uji emulator. Setelah workflow masuk branch default, pemicu manual juga dapat memilih branch ini. Push biasa tidak menjalankan emulator. Jangan mengirim commit kosong hanya untuk mengulang tes. Periksa pemakaian dan kegagalan lebih dulu.

Setelah host lulus, runner membangun Debug sementara dan menjalankan emulator baru API 30. Skrip hanya menerima emulator GitHub yang ditentukan. UI Automator membuka data contoh, memeriksa tab aktif dan membandingkan isi layar di luar dock. Tidak ada unggahan APK, tangkapan layar atau rekaman. Hasil ini tidak mengukur latensi sentuhan, kualitas GPU atau 120 FPS Moto G45. Gunakan [prosedur perangkat](../g45/README.md) untuk pengukuran fisik terpisah.

## Pilihan alat

Compose UI Testing, Robolectric native graphics, pemeriksaan kontrak desain dan analisis frame sudah ada. Audit menambah perbandingan visual ringan dan pengujian AVD tanpa dependensi aplikasi baru. Roborazzi dapat dipertimbangkan jika butuh pembandingan piksel lebih rinci, Detekt untuk analisis Kotlin tambahan, Maestro untuk alur lintas aplikasi dan Macrobenchmark untuk metrik build teroptimasi di perangkat khusus. Keempatnya belum dipasang atau divalidasi kompatibilitasnya.
