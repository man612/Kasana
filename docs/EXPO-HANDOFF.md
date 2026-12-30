# Lajur. • 30 Desember 2026

Branch lokal `product/expo-indonesia`. HEAD kode produk `e4848dfc6b1dc5a25caaca531825fee6f47f0946`. Gunakan `git rev-parse HEAD` untuk revisi termasuk catatan ini. [Cara menjalankan dan menguji](EXPO.md).

## Asal dan modifikasi

- Basis main terverifikasi `86d901d39f03668ab4f02100f0aa4dfbcd6d1d56`. Riwayat Compose tetap di arsip lokal. Dari 25 jalur backend yang berbeda terhadap lab/aturan-komponen `29a65798c`, adaptasi terarah meliputi validasi saldo dan versi sebelum pencatatan, penguncian, idempotensi, bukti dua sisi transfer, penerima pembayaran dan tes terkait.
- Lajur. memodifikasi MoneyMatter di bawah AGPL-3.0-only. Pertahankan atribusi dan lisensi di root. Tag stabil yang ditemukan v0.37.2 `4088c6fed2`, ujung upstream diperiksa sampai `1a4ad1b075`. Indeks transfer, statistik dan tren mengacu pada `50ddeecb15`, `3e383a12ff`, `a287a93db8`. Pembulatan histori investasi mengacu pada `151bed905e` dan acuan tanggal rekomendasi refund pada `eafb2fbcfc`. Tidak ada merge upstream. Pengecualian grup refund dari statistik mengadaptasi 7ab3a6dc53.
- Aplikasi Expo dan API `6ce3ac261` memakai Better Auth, SecureStore, React Query, Uniwind dan Reanimated. Beranda, rekening, jurnal, pencarian, pengeluaran, pemasukan, transfer, pengembalian dan rencana berbagi token serta komponen. Anggaran bulanan, Garasi dan portofolio baru mendukung pembuatan serta daftar di versi terhubung.
- Buku SQLite `b27525d8a` khusus data sintetis di HP. Pengetatan IDR dan build uji `14f2a8dcf` membatasi konektor bank, kurs, impor aplikasi asing dan akses MCP. Mesin kurs internal dipertahankan.
- Revisi `fca42ae7e` menambahkan kalender interaktif, proyeksi, konfirmasi satu jadwal, koreksi nominal dan catatan transaksi biasa serta analisis pengeluaran per kategori. Perintah konfirmasi meninjau versi baris dan saldo, lalu memperbarui jadwal yang sama. Buku SQLite memakai tabel revisi tambahan tanpa mereset rekening. Transfer dan transaksi terkait refund dibatasi saat mengedit. Rentang tanggal kategori dapat menerima batas UTC presisi untuk WIB, WITA dan WIT.

- Di `d44677800`, antrean menyimpan hingga 24 perintah per profil dan server. Di native, SecureStore menyimpan isi sebelum indeks. Pengiriman ulang memverifikasi pengguna, versi, saldo dan bukti dengan ID lama. Pembatalan transfer memesan ID di server sebelum memutuskan apakah kedua sisi sudah tercatat. Web menyimpan antrean hanya di memori.
- Di `c544b7c90`, pengecualian transaksi memengaruhi ringkasan, rincian kategori serta aktivitas anggaran. Saldo tetap utuh. Sinkronisasi kurs asing tidak dijadwalkan. Di `4bca7c7e9`, pilih rekening lalu Riwayat saldo untuk melihat perubahan harian berdasarkan zona. Di `e4848dfc6`, Rencana → Pinjaman → Bayar pokok mencatat kedua sisi dan memeriksa batas utang.

## Verifikasi

PostgreSQL 16 dan Redis 7 terisolasi. Database baru menjalankan 181 migrasi. Pengulangan startup tidak menambah migrasi. Uji API Better Auth dengan pengguna sintetis memeriksa saldo Rp500.000 menjadi Rp487.500 saat pengeluaran Rp12.500 dikirim bersamaan memakai ID sama. Transfer Rp20.000 menghasilkan Rp467.500 dan Rp21.000 setelah masuk ulang. Refund menghasilkan Rp480.000. Saldo basi, akses pengguna lain dan mata uang USD ditolak.

Pengujian SQLite memakai Node dengan berkas yang dibuka ulang. Pengujian UI memakai Expo web Chromium 393 × 852. Bundel dev Android dan iOS berhasil diekspor. APK development client ARM64 id.lajur.mobile.dev berhasil dibangun. Tidak ada build native iOS di Linux.

Pemeriksaan revisi sebelumnya meliputi typecheck workspace dan 309 tes unit backend. Lima puluh kasus parser MS Money dilewati karena sampel opsional tidak tersedia. CI GitHub belum dijalankan untuk branch ini.

Pemeriksaan mencakup lint dengan peringatan, sembilan tes mobile, 145 tes integrasi backend serta alur API dan layar Expo web. Pada tiap zona, tiga transaksi di sekitar awal dan akhir Januari 2025 memastikan hanya Rp20 dalam rentang, baik di ringkasan maupun rincian kategori. Chromium menguji pemilihan tanggal 15 bulan berikutnya, konfirmasi Rp10.000, koreksi menjadi Rp8.000 serta pemuatan ulang. Pengeluaran bersih Rp20.500 dan saldo Rp479.500 sesuai. Uji lanjutan mengecualikan Rp8.000, memutus respons setelah penyimpanan server, lalu mengirim ulang dua transaksi. Saldo Rp478.000 dan perubahan harian −Rp22.000 sesuai. Pembayaran Rp15.000 menyisakan Rp85.000 dan saldo sumber Rp463.000 setelah muat ulang. Uji API serentak membuktikan satu pembayaran, pembayaran berlebih ditolak.

## Perangkat dan kelanjutan

Yasman mengonfirmasi bahwa versi kode 2 tampil pada HP. Bridge Windows mengonfirmasi pembaruan dan peluncuran Activity kode 3 ARM64 untuk paket id.lajur.lab.preview dengan SHA-256 `6b6f2c5817d9ef045f95cc7431db85ae519e979a8ead3df1d3c9e3cfb6d7feea`. Hash cocok dengan APK hasil build lokal. Bridge tidak mengembalikan commit dan tidak menyediakan verifikasi layar versi 3.

Peluncur Windows untuk uji online melalui browser HP tersedia dari scripts/mobile-windows.mjs. Pembuatan berkas, kunci publik dan pengaturan port SSH diperiksa di Linux. Belum diuji di Windows atau melalui login native pada HP.

Windows menerima hanya paket pengujian lama id.lajur.lab.preview yang debuggable, tanpa jaringan dan menggunakan sertifikat uji yang sama. Kode Expo memakai slot tersebut melalui konfigurasi terpisah. HTTP dan backup dinonaktifkan. Jangan hapus data atau mengganti izin bridge. ADB dari Cloud hanya menjangkau emulator sintetis API 30, tanpa KVM. APK pengembangan arm64 dan x86_64 berhasil dipasang di emulator. Instalasi belum membuktikan login native atau Fast Refresh.

- Konfirmasi interaksi di HP dengan saldo sintetis dan buka ulang. Untuk menguji login native dan Fast Refresh gunakan jalur privat yang diotorisasi ke Metro dan backend seperti di panduan. Jangan menaruh kredensial di URL.
- Buku SQLite khusus pengujian tidak disalin ke akun server. Mode terhubung memerlukan autentikasi saat baru dibuka. Uji ulang pemulihan antrean native setelah proses dimatikan, termasuk konflik saldo.
- Lanjutkan rekonsiliasi P0 untuk zona waktu pada seluruh agregasi backend, saldo historis lintas aset, keamanan dan pengukuran query. Jurnal dan rentang bulan mobile sudah memakai WIB, WITA atau WIT. Perluas pengelolaan aset, investasi kustom, pinjaman dan pembayaran berulang, ulasan impor atau AI serta analitik. Uji iOS native dari Mac.
