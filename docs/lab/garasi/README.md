# Lajur. · Garasi

Untuk Android, mulai dari [alur native build 50](compose/NATIVE.md), [Garasi di Jetpack Compose](compose/README.md), [aturan dan video gerak](compose/MOTION.md) serta [cara uji G45](g45/README.md). Kode Kotlin di apps/android memakai buku besar Lajur. Folder compose/src memuat contoh tambahan khusus pengujian komponen.

## Prototipe web awal

Bagian berikut mendokumentasikan studi historis pada basis `lajur/motion-g45` di `6834ac59b`. Data sintetisnya bertanggal 15 Desember 2026. Simulasi di peramban hanya bertahan selama halaman terbuka. Aplikasi Android menjalankan Compose secara native.

Jalankan dari `docs/lab/garasi` dengan Python 3.10 atau lebih baru. Perintah pertama bekerja luring. Buka berkas hasilnya di peramban dengan JavaScript aktif.

```sh
python build.py
python install_skills.py
```

- Build menghasilkan `garasi.html`. Tanpa gambar katalog, setiap model memakai pelat identitas di Garasi. Pengguna tetap bisa mencatat nilai dan memilih foto. Buka detail lewat baris atau gambar, pilih kamera untuk mengubah foto.
- Installer menyalin [lajur-garasi](skills/lajur-garasi/SKILL.md) dan [lajur-motion-review](skills/lajur-motion-review/SKILL.md) ke `.agents/skills` di root repo. Direktori konfigurasi pribadi tetap diabaikan Git. Salinan lama tidak ditimpa. Agen yang tidak memiliki penemuan skill otomatis dapat membaca kedua berkas itu langsung.
- Baca [spesifikasi, ukuran, gerakan dan uji penerimaan](DESIGN.md). Ikuti [Living Ledger](../../design-system/README.md) dan [governance](../../design-system/governance.md) saat memindahkan konsep ke UI produk. Semua ukuran dan perilaku visual di folder ini adalah kandidat khusus Garasi.

### Versi dengan empat model contoh

Untuk studi lokal dengan akses ke referensi produsen, gunakan lingkungan Python terisolasi. Pengunduhan hanya terjadi saat build dengan opsi eksplisit.

```sh
python -m pip install requests
python build.py --fetch-references
```

Build memeriksa SHA-256 dari [39 gambar acuan](prototype/assets/references.json) lalu menyimpannya di `.local/`. Jalankan ulang jika server sedang tidak tersedia. Build mencetak jumlah model yang tersedia. Hanya 4/4 yang menghasilkan seluruh katalog contoh dan 36 sudut Fazzio. Jika sudah memiliki salinan acuan dengan hash yang sama, gunakan `python build.py --assets DIREKTORI`. Nama berkas mengikuti kunci registri ditambah `.png`. Jangan masukkan foto pribadi atau gambar katalog yang belum mendapat izin distribusi ke Git.

### Skill pendukung

[Daftar 31 skill](skills.lock.json) mencatat repo, commit dan jalur tiap sumber. Tinjau sumber dan lisensinya sebelum mengaktifkan skill dari pihak ketiga. Perintah berikut memerlukan Git dan jaringan. Installer memeriksa commit dan menolak symlink. Installer tidak menjalankan skrip dari skill yang diunduh.

```sh
python install_skills.py --external impeccable design-anti-slop choreograph gestures
python install_skills.py --all --dest .local/review
```

Untuk memulihkan semuanya ke folder skill proyek, jalankan `python install_skills.py --all`. Aktifkan seperlunya. Gunakan Impeccable dan design-anti-slop untuk mengaudit hierarki, Choreograph dan Gestures untuk interaksi, Adaptive dan Edge-to-edge untuk geometri, serta Jetpack Compose Performance untuk pengukuran native. Skill 3D bersifat opsional. Garasi tidak membutuhkan mesin 3D.

### Verifikasi

```sh
python -m pip install playwright
python -m playwright install chromium
python test_garasi.py
python measure.py
```

Jika Chromium sudah ada, skrip mencari perintah `chromium` atau lokasi pada variabel `CHROMIUM`. Kedua skrip menerima jalur HTML sebagai argumen pertama. Pengujian memuat isi HTML tanpa jaringan, memeriksa urutan gestur, pergantian cepat, pembatalan warna, nominal, urungkan, sensor nilai, empat lebar dan pencarian 25 kendaraan dalam dua mode gerak. Bandingkan hasil ukur dengan [metrics.json](metrics.json) yang diambil menggunakan seluruh katalog. Periksa perbedaan visual sebelum memperbarui acuan.

## Struktur

| Berkas                                                                        | Tanggung jawab                                                             |
| ----------------------------------------------------------------------------- | -------------------------------------------------------------------------- |
| [app.js](prototype/app.js)                                                    | Data simulasi, pengelompokan kendaraan, perhitungan, formulir dan tampilan |
| [motion.js](prototype/motion.js)                                              | Gestur Garasi, pegas, perpindahan objek dan cahaya                         |
| [layout.css](prototype/layout.css)                                            | Geometri, material, tipografi, media query dan variasi warna               |
| [index.template.html](prototype/index.template.html) dan [build.py](build.py) | Merakit HTML mandiri dan menyertakan lisensi                               |
| [test_garasi.py](test_garasi.py) dan [measure.py](measure.py)                 | Uji perilaku dan ukur geometri tanpa mengakses data pengguna               |

Untuk implementasi native, mulai dari [VehiclePanel.kt](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/VehiclePanel.kt), [VehiclesNative.kt](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/VehiclesNative.kt) dan [uji domain](../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/VehicleNativeTest.kt). Lanjutkan dengan komponen Compose milik aplikasi. Pertahankan sumber kebenaran finansial di domain.

### Rekam demo gerak

Dengan katalog lengkap, Playwright dan FFmpeg yang menyediakan libx264, jalankan `python record.py` dari folder ini. Hasilnya `.local/demo.mp4` pada 24 fps dengan penanda sentuh, viewport 390 × 844 dan resolusi video 780 × 1688. Parameter opsional pertama adalah jalur HTML dan kedua jalur MP4 tujuan. Gunakan nama keluaran baru jika ingin menyimpan versi sebelumnya. Skrip mengatur waktu animasi untuk rekaman sintetis. Evaluasi performa native memerlukan pengukuran perangkat terpisah.
