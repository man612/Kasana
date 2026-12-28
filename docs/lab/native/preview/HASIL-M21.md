# Motion 21 · Lajur. Android

26 Desember 2026 WIB · [Arahan pemilik M21-A–E](MOTION21.md) · [Audit sumber](AUDIT-M21.tsv) · [Branch G45](https://github.com/man612/Kasana/tree/lajur/motion-g45)

## Periksa di aplikasi

1. **Dasbor → saldo rekening → Tren.** Saldo akhir paling besar. Di bawahnya ada selisih bertanda, lalu saldo awal di kanan setelah jarak 20 dp. Ketuk untuk memeriksa grafik harian di Tren. Geser dan tarik kartu seperti sebelumnya. Nota, widget, urutan buka dan tekstur tetap mengikuti aplikasi native.
2. **Menu → Tampilan → Bilah navigasi.** Pilih Kaca atau Air. Contoh bilah dan tambah di bawah pilihan memakai material yang sama dengan kontrol utama. Contoh tidak menjalankan transaksi. Tutup panel, geser indikator, batalkan, ganti tab dan tekan tambah. Saat jalur grafis tidak mendukung efek, kedua pilihan tampil solid dan pilihan tersimpan.
3. **Tampilan → Warna kartu & modal.** Buku baru dan preferensi tanpa nilai memakai Pekat dan Kaca. Grafit, Arang, Baja, Klasik, aksen dan pilihan tema eksplisit dipertahankan. Grafit yang tidak ditulis oleh serializer lama tidak dapat dibedakan dari preferensi kosong. Mode sistem tetap tersedia.
4. **Tambah → tanggal, jenis dan template.** Judul dimulai dari teks, tutup di kanan. Panah polos, bidang pilihan dan ikon datar, fokus serta validasi tetap terlihat. Coba juga filter Jurnal dan pencarian menu dua kolom.
5. **Akun → sembunyikan saldo → Dasbor.** Pastikan nama rekening tetap ada dan nominal tersensor, termasuk sesudah menggulir serta membuka dan menutup Tampilan.

## Batas teknis dan keputusan

**Contract change.** Dasar `28fc85239`, tag `checkpoint/m21-cp0`. CP1–4 menandai tahapan komponen, dompet, preferensi dan optik. Tahapan itu belum dapat dibangun sendiri karena potongan editor metadata ikut terhapus di CP1. Gunakan CP5 atau lebih baru untuk kode lengkap. CP5 `2b58532f7` memulihkan editor, menambahkan indikator fokus dan tes. Untuk membandingkan versi gunakan worktree terpisah pada tag, tanpa menimpa buku atau riwayat branch.

- `ds.card` (populated, passive, narrow), `ds.lajur-icon-button` (pressed, cancel-scroll, selected, disabled, focus), `ds.overlay` (open-sequence, drag-cancel, dirty-guard, exit), `ds.kind-track` (retarget, narrow, busy). Goresan ikon, jahitan, perforasi, pemisah dan peringatan tetap dipertahankan. Header modal punya lapisan sendiri.
- `ds.balance-folio` (populated, empty, negative, privacy). Pemeriksa kontrak mengikuti M21-C. Ia mewajibkan saldo akhir, saldo awal, akses Tren dan grafik interaktif di `BalanceInspector`, serta menolak grafik dan gestur khususnya di dompet. Tidak ada perubahan ID, daftar skenario, kunci warna atau rumus saldo.
- `ds.dock` (backdrop-over-content, scrub, cancel, fallback), `ds.floating-control` (backdrop-over-content, privacy, fallback). Sumber lokal hanya memuat geometri permukaan yang tampak. Nominal dan teks buku tidak ikut direkam. Kaca memakai blur 3 dp yang dicache dan tint tema. Hanya Air yang membuat `DockWater`, pengamat dampak dan arus gulir. Mode ringan, solid, terhubung, tanpa sumber atau tanpa akselerasi yang didukung menggunakan bidang solid. Tanpa gerak, animasi respons tambahan berhenti. Daftar skenario ini adalah cakupan tinjauan, bukan persetujuan setiap interaksi.

## Pemeriksaan berikutnya di Moto G45

Profilkan Kaca dan Air secara terpisah pada buku contoh, dengan skala gerak, suhu dan refresh rate yang dicatat. Ulangi buka, gulir, kembali serta tutup dari empat tab, direktori, Tampilan, tambah, tanggal, filter dan Tren. Sertakan ketuk ganda, seret batal, privasi, gerak terbatas, peralihan cepat dan waktu diam. Ikuti [panduan G45](../../../../scripts/lab/native-preview/g45/README.md) untuk `measure-menus.py`, `measure-touch.py taps` dan `measure-touch.py actions`. Bedakan rasio memenuhi tenggat dan interval presentasi 7,7–9 ms. Belum ada CSV fisik M21, validasi blur dan kontras GPU, atau persetujuan visual pemilik.

## APK Profile contoh

Kode produksi `2b58532f725fe61ff825ed1029a34da4858c3931`, ditambah instrumentasi sementara [sesuai prosedur G45](MOTION20.md). CP6 `267d183d0` membedakan uji Air dan Kaca serta mendaftarkan SHA APK pada alat pengukuran. Nama launcher `Lajur. G45 120`, paket `id.lajur.lab.profile.g45`, versionCode 1. Satu APK dan kunci privat tetap di luar Git. Kunci sekali pakai berbeda dari Motion 20. Gunakan lingkungan uji terisolasi yang kosong. Jangan hapus instalasi atau data lama untuk mengatasi konflik sertifikat.

- SHA-256 APK `9a2ccbe0c9139187e60bd3053fe99019f185bd4bf82d34192c14d55c86f94d50`
- SHA-256 sertifikat `5a45377589c09a5173b48990f49af50f24b8762185f6610d11e654701eb87727`
- Verifikasi v2 dan v3, zipalign 16 KiB, dua pustaka ELF 64-bit, R8 (1.894 kelas lab berganti nama), manifest G45 dan Debug pembanding. Pemeriksaan manifest memakai fungsi `check-profile-apk.py` dengan nama paket G45 untuk sampel ini. Tidak ada izin internet, pencadangan atau debugging. Profil shell hanya untuk Profile.

## Bukti host dan batas cakupan

- Pembanding `28fc85239` lulus 350 tes. Audit penuh `--panels` pertama M21 di CP5 menemukan satu tes yang masih mengasumsikan Air saat instalasi baru. Pada CP6 `267d183d001e60a3a1ac971f087c6ea8c3b48feb`, [354 tes](performance/g45/motion/host-M21.txt) lulus tanpa skip. Pada tombol tambah, tes membandingkan frame Kaca yang diam dan Air yang masih bergerak, lalu memastikan Air berhenti dan area tekan tidak berpindah.
- [Peta navigasi](performance/g45/motion/routes-M21.tsv) mencakup 4 tab, 31 fitur, dan 9 laporan. Dari [178 panel](performance/g45/motion/panels-M21.tsv), 148 dicapai dalam skenario dan 30 melalui kondisi sintetis langsung. Kunjungan sebelum penggambaran tidak membuktikan seluruh aksi di panel.
- [23 tes terpisah](performance/g45/motion/local-M21.txt) lulus di CP6, termasuk preferensi JSON lama, lima permukaan × dua gaya setelah penyimpanan dan buka ulang, geometri dock, kontras dan kontrak. Sebagian juga masuk audit penuh. Jalur server langsung tidak diuji. Jalur terhubung diperiksa melalui logika fallback dan simulasi.
- [Selisih terhadap Motion 20](performance/g45/motion/views-M21.tsv) di luar urutan animasi mencakup 564 nama yang sama. Ada 4 identik, 67 dalam ambang dan 493 untuk ditinjau, termasuk perbedaan warna Pekat pada panel. Empat render baru, tidak ada yang hilang. Tinjauan visual meliputi 28 pasang acuan, dua pratinjau navigasi, dan 95 cuplikan CP5 dengan beda rata-rata di atas 9 atau sedikitnya 20 sel berubah. Ini tidak menjamin keterbacaan setiap piksel.
- Audit CP6 terhadap acuan Motion 20 menandai 26 dari 28 tampilan. Setelah [tinjauan acuan](../../../../scripts/lab/native-preview/cloud/README.md), fungsi `audit.verify` pada CP7 `07f611eba` memeriksa kembali XML, rute dan hasil render lengkap CP6. Seluruh 28 tampilan memenuhi acuan yang ditinjau. Dimensi, ambang dan dua acuan terang tetap seperti sebelumnya. Pemeriksaan alat mencakup 7 tes cloud, 10 tes pacing dan pemeriksaan simulasi menu serta sentuhan. Pemeriksa desain mencakup 209 file, 61 keluarga dan 8 tes.
- Identitas publik, batas Compose, tautan dokumentasi dan pemeriksaan diff lulus. Oxfmt lulus untuk panduan preview dan acuan cloud. Tiga berkas sistem desain mempertahankan tata tabel yang tidak diterima oxfmt, juga pada `28fc85239`. Pemeriksa kontrak membaca format tabel itu. Lint dan typecheck npm tidak berjalan karena `oxlint` dan `tsc` tidak terpasang. Arsip lokal `packages/backend/vendor-public/sequelize-typescript-2.1.6+lajur.public.1.tgz` yang dirujuk lockfile tidak tersedia. PowerShell tidak tersedia.
- [GitHub Actions 51886488147](https://github.com/man612/Kasana/actions/runs/51886488147) lulus di `07f611eba1e485f7259fc84cd3b004fcad3f80f8`. Sebanyak 54 tes terpilih dan 28 acuan lulus. Emulator API 30 memeriksa seleksi serta perubahan isi di luar dock pada Dasbor → Akun → Jurnal → Analisis → Dasbor. [Pacing statis](https://github.com/man612/Kasana/actions/runs/51886488057) juga lulus. Gunakan `checkpoint/m21-cp8` untuk serah terima beserta bukti. Tidak ada perubahan aplikasi sejak CP5, pemasangan HP, merge ke main, atau rilis publik.
