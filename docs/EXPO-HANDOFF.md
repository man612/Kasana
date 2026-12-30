# Lajur. • 30 Desember 2026

Branch lokal `product/expo-indonesia`. HEAD kode produk `313e49291d99b192419cc60a171482dfca214e66`. Gunakan `git rev-parse HEAD` untuk revisi termasuk catatan ini. [Cara menjalankan dan menguji](EXPO.md).

## Asal dan modifikasi

- Basis main terverifikasi `86d901d39f03668ab4f02100f0aa4dfbcd6d1d56`. Riwayat Compose tetap di arsip lokal. Dari 25 jalur backend yang berbeda terhadap lab/aturan-komponen `29a65798c`, adaptasi terarah meliputi validasi saldo dan versi sebelum pencatatan, penguncian, idempotensi, bukti dua sisi transfer, penerima pembayaran dan tes terkait.
- Lajur. memodifikasi MoneyMatter di bawah AGPL-3.0-only. Pertahankan atribusi dan lisensi di root. Tag stabil yang ditemukan v0.37.2 `4088c6fed2`, ujung upstream diperiksa sampai `1a4ad1b075`. Indeks transfer, statistik dan tren mengacu pada `50ddeecb15`, `3e383a12ff`, `a287a93db8`. Pembulatan histori investasi mengacu pada `151bed905e` dan acuan tanggal rekomendasi refund pada `eafb2fbcfc`. Tidak ada merge upstream. Skema transaksi Lajur belum memiliki penanda pengecualian per transaksi.
- Aplikasi Expo dan API `6ce3ac261` memakai Better Auth, SecureStore, React Query, Uniwind dan Reanimated. Beranda, rekening, jurnal, pencarian, pengeluaran, pemasukan, transfer, pengembalian dan rencana berbagi token serta komponen. Kalender berupa daftar jadwal dengan proyeksi. Anggaran bulanan, Garasi, pinjaman dan portofolio baru mendukung pembuatan serta daftar di versi terhubung.
- Buku SQLite `b27525d8a` khusus data sintetis di HP. Pengetatan IDR dan build uji `14f2a8dcf` membatasi konektor bank, kurs, impor aplikasi asing dan akses MCP. Mesin kurs internal dipertahankan.

## Verifikasi

PostgreSQL 16 dan Redis 7 terisolasi. Database baru menjalankan 180 migrasi. Pengulangan startup tidak menambah migrasi. Uji API Better Auth dengan pengguna sintetis memeriksa saldo Rp500.000 menjadi Rp487.500 saat pengeluaran Rp12.500 dikirim bersamaan memakai ID sama. Transfer Rp20.000 menghasilkan Rp467.500 dan Rp21.000 setelah masuk ulang. Refund menghasilkan Rp480.000. Saldo basi, akses pengguna lain dan mata uang USD ditolak.

Pengujian SQLite memakai Node dengan berkas yang dibuka ulang. Pengujian UI memakai Expo web Chromium 393 × 852. Bundel dev Android dan iOS berhasil diekspor. APK development client ARM64 id.lajur.mobile.dev berhasil dibangun. Tidak ada build native iOS di Linux.

Pemeriksaan lokal yang berhasil meliputi typecheck workspace, lint dengan peringatan, empat pengujian mobile, 309 tes unit backend dan 101 tes integrasi backend. Lima puluh kasus parser MS Money dilewati karena sampel opsional tidak tersedia. CI GitHub belum dijalankan untuk branch ini.

## Perangkat dan kelanjutan

Bridge Windows mengonfirmasi pemasangan dan peluncuran paket id.lajur.lab.preview versi kode 2, ARM64, SHA-256 `521b760e2c4854df47df171b46c251f3d52e23606da4f43f1a7669e164b570a1`. Hash cocok dengan APK yang diperiksa. Build dari sumber lokal yang dicatat di atas. Bridge tidak melaporkan commit. Peluncuran Activity tidak memverifikasi render React Native atau interaksi pengguna. Belum ada uji langsung login native di HP.

Windows menerima hanya paket pengujian lama id.lajur.lab.preview yang debuggable, tanpa jaringan dan menggunakan sertifikat uji yang sama. Kode Expo memakai slot tersebut melalui konfigurasi terpisah. HTTP dan backup dinonaktifkan. Jangan hapus data atau mengganti izin bridge. Tidak ada akses ADB langsung dari Cloud, logcat, tampilan layar atau emulator dengan KVM.

- Konfirmasi interaksi di HP dengan saldo sintetis dan buka ulang. Untuk menguji login native dan Fast Refresh gunakan jalur privat yang diotorisasi ke Metro dan backend seperti di panduan. Jangan menaruh kredensial di URL.
- Mode terhubung mempertahankan satu perintah yang belum mendapat konfirmasi di SecureStore. Pengulangan memakai ID yang sama. Buku SQLite khusus pengujian tidak disalin ke akun server. Antrean sinkronisasi lintas sesi untuk banyak transaksi masih perlu dikerjakan dan diuji terhadap konflik saldo.
- Lanjutkan rekonsiliasi P0 untuk zona waktu pada seluruh agregasi backend, pengecualian per transaksi, saldo historis, keamanan dan pengukuran query. Jurnal dan rentang bulan mobile sudah memakai WIB, WITA atau WIT. Perluas pengelolaan aset, investasi kustom, pinjaman dan pembayaran berulang, ulasan impor atau AI serta analitik. Uji iOS native dari Mac.
