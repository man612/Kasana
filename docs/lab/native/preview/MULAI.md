# Lanjutkan Lajur. di Moto G45

**[CP47 · Pilot Investasi](CP47.md)** mencakup [galeri perbandingan](galeri/CP47.pdf), APK Profile G45, kode dan bukti pengujian host pada `52b347ff7`. Coba lewat Jelajahi data contoh → Menu → Investasi → Saham Indonesia. Pengukuran di Moto G45 dan penilaian pemilik masih terbuka. Tahan perluasan desain ke fitur lain sampai pilot ditinjau.

**[CP46 · UX Architecture Reset](CP46.md)** berlaku setelah CP45. Mandat revisi final membolehkan perbaikan pada semua menu, dengan prioritas Akun dan Aktivitas/Jurnal. Gunakan tangkapan layar untuk menilai kemunduran. Pertahankan Living Ledger, palet, kaca, privasi dan integritas keuangan. Minta persetujuan desain hanya untuk perubahan arah fundamental. Catatan penguncian visual lama adalah riwayat.

**Posisi sebelum reset di CP45, koreksi garis kaca setelah tujuh tahap.** Buka [hasil dan batas pemeriksaan](CP45.md) pada [lajur/motion-g45](https://github.com/man612/Kasana/tree/lajur/motion-g45). Gunakan data contoh. Periksa kecocokan branch dan SHA remote. Izin integrasi, cache SDK, sesi masuk dan plugin perlu tersedia di lingkungan masing-masing.

## Pesan pembuka untuk percakapan baru

> Lanjutkan Lajur. Android native Jetpack Compose untuk Moto G45 dalam bahasa Indonesia. Buka https://github.com/man612/Kasana pada branch lajur/motion-g45 dan ikuti seluruh urutan baca di docs/lab/native/preview/MULAI.md. Mulai dari CP46. Periksa hasil host, temuan terbuka serta bukti Moto G45 yang benar-benar tersedia. Sempurnakan empat halaman depan dan Tambah transaksi sesuai mandat revisi final. Gunakan data sintetis, teks 100%, pilihan yang konsisten dan animasi yang berhenti saat diam. Sesuai arahan pemilik, segera push setiap checkpoint ke cabang ini lalu cocokkan SHA. Jangan merge, membuat rilis atau memasang aplikasi tanpa izin.

## Pastikan checkout

Untuk workspace baru, gunakan direktori tujuan yang belum ada. Jika repo sudah tersedia, periksa branch, status dan remote dahulu. Pertahankan perubahan lokal. Jangan melakukan reset otomatis.

```sh
git clone --single-branch --branch lajur/motion-g45 https://github.com/man612/Kasana.git Kasana-G45
cd Kasana-G45
git status -sb
git log -1 --oneline
git ls-remote origin refs/heads/lajur/motion-g45
git merge-base --is-ancestor 88050670e665557f21923fd97ad790ad6f08d52f HEAD
git log --oneline --reverse 270ad1c29..88050670e
```

CP41 sampai CP43 sudah tersimpan di cabang. Jalankan `git log --oneline c9698f670..HEAD` untuk memeriksa CP44. Cocokkan sumber APK `ac6c143b5`, tes `d332ea190` dan commit dokumentasi yang memuat [hasil CP44](CP44.md). Untuk CP45 jalankan `git log --oneline 070e34d0a..HEAD` dan cocokkan sumber APK `061099d84`. Periksa juga perubahan yang lebih baru sebelum melanjutkan.

Rentang CP28–40 memuat 49 commit setelah CP28 sampai bukti CP40. APK contoh dibuat dari `9e80e9ddd`, tes di `d9c7c8222`, dokumentasi di `88050670e`. Commit panduan ini menyusul. Bila ada commit yang lebih baru, periksa perubahannya dan ikuti status terbaru. Catatan “GitHub masih CP28” dalam arsip checkpoint menjelaskan kondisi ketika pengujian dilakukan. Periksa workflow cabang sebelum publikasi. Jangan menyamakan push cabang dengan merge, instalasi atau rilis.

## Urutan baca sebelum mengerjakan

1. [AGENTS utama](../../../../AGENTS.md), [AGENTS Android](../../../../apps/android/AGENTS.md), [LANJUT](LANJUT.md), [MOTION23](MOTION23.md) dan [sistem desain](../../../design-system/README.md).
2. [Arahan dan koreksi pemilik](ARAH-PEMILIK.md), [rencana tujuh tahap](TAHAP-DESAIN.md), [CP40](CP40.md), [CP41](CP41.md), [CP42](CP42.md), [CP43](CP43.md), [CP44](CP44.md), [CP45](CP45.md), [alat, skill, uji dan pengukuran token](ALAT-DAN-UJI.md). Buka [MOTION20](MOTION20.md) untuk latar proyek dan reproduksi.
3. [Keputusan](../../../design-system/decisions.md), [tata kelola](../../../design-system/governance.md), [komponen](../../../design-system/components.md), [pola](../../../design-system/patterns.md), [bukti penerimaan](../../../design-system/acceptance.md), [mandat Android](../EXECUTION-MANDATE.md) dan [pencegahan regresi G45](performance/g45/pacing/PENCEGAHAN.md). Baca bagian relevan dan telusuri pemanggil Kotlin yang nyata.

## Riwayat dan bukti yang bisa diperiksa

| Bagian                                           | Rujukan                                                                                                                                                        |
| ------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Penyelarasan awal CP24–28 dan perbaikan lanjutan | [Motion 23](MOTION23.md), [CP29](CP29.md), [CP30](CP30.md), [CP31](CP31.md)                                                                                    |
| Data contoh, simulasi, jadwal dan detail         | [CP32](CP32.md), [CP33](CP33.md), [CP34](CP34.md), [audit 369 entri](performance/g45/motion/cp34/cp34.csv), [galeri CP34](galeri/CP34.pdf)                     |
| Tahap 1, dasar desain dan interaksi              | [CP35](CP35.md), [peta komponen](performance/g45/motion/cp35/komponen.csv), [CP36–38](CP38.md), [galeri CP38](galeri/CP38.pdf)                                 |
| Tahap 2, akun dan dompet                         | [CP39](CP39.md), [galeri CP39](galeri/CP39.pdf)                                                                                                                |
| Tahap 3, jurnal dan transaksi                    | [CP40](CP40.md), [galeri CP40](galeri/CP40.pdf), [172 tes host](performance/g45/motion/cp40/lulus.txt), [rekaman gerak](performance/g45/motion/cp40/gerak.tsv) |
| Tahap 4, jadwal, anggaran dan rencana            | [CP41](CP41.md), [galeri CP41](galeri/CP41.pdf), [260 tes host](performance/g45/motion/cp41/lulus.txt), [rekaman gerak](performance/g45/motion/cp41/gerak.tsv) |
| Tahap 5, analisis dan laporan                    | [CP42](CP42.md), [galeri CP42](galeri/CP42.pdf), [354 tes host](performance/g45/motion/cp42/lulus.txt), [rekaman gerak](performance/g45/motion/cp42/gerak.tsv) |
| Tahap 6, investasi dan bebas finansial           | [CP43](CP43.md), [galeri CP43](galeri/CP43.pdf), [439 tes host](performance/g45/motion/cp43/lulus.txt), [rekaman gerak](performance/g45/motion/cp43/gerak.tsv) |
| Tahap 7, pengaturan dan pemeriksaan akhir        | [CP44](CP44.md), [galeri](galeri/CP44.pdf), [369 entri](performance/g45/motion/cp44/inventaris.csv), [tes](performance/g45/motion/cp44/lulus.txt)              |
| Setelah tahap 7, koreksi garis kaca              | [CP45](CP45.md), [galeri](galeri/CP45.pdf), [uji](performance/g45/motion/cp45/lulus.txt), [perbandingan](performance/g45/motion/cp45/banding.tsv)              |

Galeri memakai data contoh dan render komputer. Inventaris mencakup menu dan aksi. Jumlah entri tidak membuktikan semua tindakan sudah diuji. Penerimaan pemilik dan pengukuran GPU, 120 Hz, panas, TalkBack serta keyboard pada G45 masih terbuka. Pada 360 dp, kalender Jurnal CP40 memiliki sel 44 × 48 dp. Kalender penundaan CP41 lebih sempit. Cek ketepatan sentuhan kiri dan kanan.

## Setelah tahap 7

Periksa [arahan pemilik](ARAH-PEMILIK.md), [kriteria tahap 7](TAHAP-DESAIN.md), [temuan CP44](CP44.md) dan [aksi yang terekam](performance/g45/motion/cp44/aksi.tsv). Prioritaskan sisa pemeriksaan fisik dan kasus yang belum terbukti. Gunakan data contoh yang sama dan pertahankan batas fitur. Catat izin perangkat, tipe perangkat, ukuran teks, bahasa, tema dan versi APK yang diuji.

Setelah setiap tahap, perbarui posisi di sini, LANJUT, MOTION23, TAHAP-DESAIN dan catatan checkpoint. Pisahkan hash aplikasi, hasil host, pemeriksaan fisik dan status remote. Hindari menyimpan percakapan mentah, gambar pribadi, data pengguna, kunci dan token akun di repo publik.
