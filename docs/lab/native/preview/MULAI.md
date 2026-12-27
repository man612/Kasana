# Lanjutkan Lajur. di Moto G45

**Posisi terakhir adalah CP42 lokal, tahap 5 dari 7 selesai di host. Berikutnya tahap 6, investasi dan bebas finansial.** Gunakan branch [lajur/motion-g45](https://github.com/man612/Kasana/tree/lajur/motion-g45). Bila GitHub masih di CP40, pulihkan CP41 dan CP42 dari bundle dalam arsip CP42 dahulu. Gunakan data contoh. Repo ini menyimpan kode, catatan keputusan, hasil pengujian dan alat. Sesi masuk, izin konektor, cache SDK dan instalasi plugin harus tersedia di lingkungan masing-masing.

## Pesan pembuka untuk percakapan baru

> Lanjutkan Lajur. Android native Jetpack Compose untuk Moto G45 dalam bahasa Indonesia. Buka https://github.com/man612/Kasana di branch lajur/motion-g45. Baca docs/lab/native/preview/MULAI.md dan ikuti urutan bacanya. Verifikasi posisi terakhir sebelum mengubah kode. Jika sudah di CP42, lanjutkan tahap 6 dari 7 sampai implementasi, uji, bukti visual, dokumentasi, commit lokal dan APK contoh offline baru yang bisa diunduh. Pertahankan empat halaman depan dan Tambah transaksi. Utamakan pengguna awam, teks normal 100%, konsistensi pilihan dan animasi yang berhenti ketika diam. Hindari mengulang tahap yang sudah selesai. Jangan push atau merilis versi baru tanpa arahan.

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

Untuk CP42, periksa juga `git log --oneline 7a401f471..HEAD` dan keberadaan [catatan CP42](CP42.md). Bila cabang hanya memuat CP40 dan panduan di `7a401f471`, ikuti petunjuk pemulihan di arsip CP42. Commit aplikasi CP42 adalah `f3c826358`. Cocokkan catatan pengujian dan dokumentasi sesudahnya.

Rentang CP28–40 memuat 49 commit setelah CP28 sampai bukti CP40. APK contoh dibuat dari `9e80e9ddd`, tes di `d9c7c8222`, dokumentasi di `88050670e`. Commit panduan ini menyusul. Bila ada commit yang lebih baru, periksa perubahannya dan ikuti status terbaru. Catatan “GitHub masih CP28” dalam arsip checkpoint menjelaskan kondisi ketika pengujian dilakukan. Periksa workflow cabang sebelum publikasi. Jangan menyamakan push cabang dengan merge, instalasi atau rilis.

## Urutan baca sebelum mengerjakan

1. [AGENTS utama](../../../../AGENTS.md), [AGENTS Android](../../../../apps/android/AGENTS.md), [LANJUT](LANJUT.md), [MOTION23](MOTION23.md) dan [sistem desain](../../../design-system/README.md).
2. [Arahan dan koreksi pemilik](ARAH-PEMILIK.md), [rencana tujuh tahap](TAHAP-DESAIN.md), [CP40](CP40.md), [CP41](CP41.md), [CP42](CP42.md), [alat, skill, uji dan pengukuran token](ALAT-DAN-UJI.md). Buka [MOTION20](MOTION20.md) untuk latar proyek dan reproduksi.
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

Galeri memakai data contoh dan render komputer. Inventaris mencakup menu dan aksi. Jumlah entri tidak membuktikan semua tindakan sudah diuji. Penerimaan pemilik dan pengukuran GPU, 120 Hz, panas, TalkBack serta keyboard pada G45 masih terbuka. Pada 360 dp, kalender Jurnal CP40 memiliki sel 44 × 48 dp. Kalender penundaan CP41 lebih sempit. Cek ketepatan sentuhan kiri dan kanan.

## Mulai tahap 6

Ambil bukti awal CP42 sebelum mengubah kode. Ikuti nilai portofolio hingga unit, transaksi, sumber dan tanggal harga. Uji impor, harga hilang, pembelian dan penjualan. Tinjau Atur di kalkulator, bedakan modal serta setoran dari hasil perkiraan. Pada Bebas finansial periksa biaya hidup bulanan, dana kini, target, kekurangan, asumsi dan waktu. Uji skenario, batal, reset dan Kembali. Periksa [arahan pemilik](ARAH-PEMILIK.md) dan [kriteria tahap 6](TAHAP-DESAIN.md). Tahap 7 membahas pengaturan serta pemeriksaan akhir.

Setelah setiap tahap, perbarui posisi di sini, LANJUT, MOTION23, TAHAP-DESAIN dan catatan checkpoint. Pisahkan hash aplikasi, hasil host, pemeriksaan fisik dan status remote. Hindari menyimpan percakapan mentah, gambar pribadi, data pengguna, kunci dan token akun di repo publik.
