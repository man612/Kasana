# Lajur Studio di Kasana

Salinan kerja mandiri pada branch `lajur/studio`, berbasis CP47 (`6834ac59b`). Semua sumber untuk membuka desain dan membangun dua aplikasi uji ada di folder ini. Aplikasi Kasana dan modul produksi tetap seperti pada commit dasar. Prototipe ini belum menjadi keputusan desain dalam [Living Ledger](../docs/design-system/README.md).

```sh
git clone --branch lajur/studio --single-branch https://github.com/man612/Kasana.git
cd Kasana/studio
```

Baca [status Studio](LajurStudio/CODEX/STATUS.md), [status Motion](LajurMotion/CODEX/STATUS.md), serta [catatan CP47](../docs/lab/native/preview/LANJUT.md). Jalur PC lama dalam catatan historis sudah tidak berlaku untuk checkout baru.

## Buka desain lama

1. Buka [Dasbor.pen](Pen/Desain-03/Dasbor.pen) di Pen Desktop. Pertahankan seluruh folder Desain-03, termasuk gambar di sebelah file, images, scripts dan shaders. Dokumen ini memuat sembilan halaman saat serah terima. Eksplorasi visual terakhir dihentikan dan belum disetujui.
2. Untuk kontrak dan peta 61 keluarga, lihat [panduan sistem](Pen/Desain-02/Baca-dulu.md), [register](Pen/Desain-02/Komponen.csv) dan [audit](Pen/Desain-02/Audit-sambungan.md). Indeks keluarga belum berarti semua komponen selesai. Desain-01 dan Desain-02 adalah revisi terdahulu. Gambar pratinjau merupakan rekaman saat ekspor.
3. [Studio 0.5](LajurStudio/CODEX/STATUS.md) merupakan aplikasi uji dengan data fiktif. Perubahan di Pen dan Compose tidak tersinkron otomatis. [Motion](LajurMotion/KOMPONEN.md) memuat 57 contoh. [Susunan](LajurStudio/CODEX/SUSUNAN.md) mencatat rancangan kerja.
4. Tinjau ulang arah visual dengan pemilik sebelum menerapkan perubahan berikutnya ke produk.

## Periksa dan bangun dari folder ini

Gunakan Python 3.9+, JDK 21, Android SDK 35 dan Gradle Wrapper 8.11.1 di LajurStudio. Atur JAVA_HOME dan ANDROID_HOME ke instalasi lokal. Koneksi diperlukan saat mengambil dependensi untuk pertama kali. Gunakan gradlew.bat pada Windows.

```sh
python3 Peralatan/periksa.py
./LajurStudio/gradlew -p LajurStudio :app:assembleRelease :design:desktopTest
./LajurStudio/gradlew -p LajurMotion :lajur:desktopTest :motion:desktopTest :fokus:desktopTest :playground:assembleRelease
```

APK uji ada di LajurStudio/app/build/outputs/apk/release dan LajurMotion/playground/build/outputs/apk/release. Kunci debug lokal yang berbeda dapat menghalangi pembaruan langsung di perangkat. Jaga data aplikasi. Verifikasi iOS memerlukan toolchain Apple.

## Hubungan ke Kasana

[Patch asli](Integrasi/Kasana/Ringkasan.md) berasal dari pekerjaan lokal lab/aturan-komponen dengan dasar 031368d9c. Arsip ini tidak menerapkan patch ke checkout Kasana mana pun. Gunakan [panduan adapter](LajurStudio/CODEX/KASANA.md) dan [kit 18 sumber](Integrasi/Lajur-Kasana.zip) hanya pada checkout dengan kontrak yang cocok. Fixture verification/contract dipakai Studio untuk tes terpisah. Jangan duplikasi LajurUi.kt ke aplikasi. Riwayat pengujian bersama kontrak terisolasi tidak membuktikan seluruh aplikasi sudah terintegrasi.

## Isi tambahan

- Pengujian menyimpan bukti sintetis, laporan perangkat dan hasil Render Compose. [Audit Motion](Pengujian/Motion/0.3/Audit-57.html) dapat dibuka secara lokal. Lihat [empat tab](Pengujian/Studio/0.5/Studio.png) dan [alur kategori](Pengujian/Studio/0.5/Alur.png). Target 120 fps stabil belum tercapai.
- Aset menyimpan ilustrasi tambahan. Desain kartu contoh berasal dari Kasana. Baca [catatan pemakaian](LajurStudio/CODEX/KARTU.md).
- Riset/Desain berisi peta dan sumber referensi. Peralatan memuat skrip studi historis. Sebagian mengandalkan struktur direktori lama, perangkat fisik atau paket pihak ketiga. Jangan jalankan pemasang hanya untuk membuka desain. Untuk QA Android, isi ANDROID_SERIAL sendiri.
- SDK, cache, data pribadi, kredensial, kunci penandatanganan dan APK pihak ketiga tidak disertakan. Instal alat dari penyedia resminya.
