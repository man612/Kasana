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
