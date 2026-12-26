# Motion 22 · Dompet dan kaca Lajur.

[Branch G45](https://github.com/man612/Kasana/tree/lajur/motion-g45) · [Keputusan](../../../design-system/decisions.md) · [Bukti sebelumnya](HASIL-M21.md)

## Cek di aplikasi

1. **Dasbor.** Badan kulit mendapat tambahan 8 dp di atas dan bawah. Tiga sela naik dari 4 ke 6 dp. Total bertambah 22 dp saat isi sama. Saldo akhir, selisih, saldo awal dan jahitan tetap terlihat. Geser kartu, batalkan, angkat, buka rekening dan kembali. Ketuk angkanya untuk masuk Tren.
2. **Bulan dan panah.** Panah periode memiliki bidang 34 dp dan sasaran sentuh 48 dp. Cek bulan pertama dan terakhir. Panah di dalam baris tetap mengikuti aksi baris. Panah memakai lingkaran sederhana tanpa lensa.
3. **Ikon dan popup.** Tekan dan tahan ikon pengaturan widget, lalu batalkan. Buka tambah, tanggal dan templat. Perhatikan pantulan toolbar, tombol tutup dan bagian atas lembar. Isi formulir tetap solid. Judul tetap tanpa ornamen kiri. Uji seret batal dan peringatan draf.
4. **Tampilan → Bilah navigasi.** Kaca menjadi pilihan awal pada buku baru. Gulir baris berwarna di bawah bilah dan tombol tambah. Kaca memakai blur lokal 3 dp dan kilau tetap. Ganti ke Air untuk memeriksa respons cair, lalu kembali ke Kaca. Cek seret, batal, perpindahan empat tab, pengurangan gerak dan waktu diam.
5. **Privasi dan keterbacaan.** Cek nominal tersembunyi, tema gelap dan terang, teks besar dan layar sempit. Kaca hanya memakai sumber lokal aman pada perangkat yang mendukungnya. Ringan, solid dan sesi terhubung menonaktifkan optik. Tampilan Pekat adalah pilihan warna permukaan yang terpisah.

## Kontrak dan cakupan

- `ds.balance-folio` (populated, empty, negative, privacy) dan `ds.book-period-rail` (month-step, boundary, picker).
- `ds.lajur-icon-button` (pressed, cancel-scroll, selected, disabled, focus), `ds.overlay` (open-sequence, drag-cancel, dirty-guard, exit) dan `ds.sheet-face` (header-backdrop, body-solid, fallback).
- `ds.dock` (backdrop-over-content, scrub, cancel, fallback) dan `ds.floating-control` (backdrop-over-content, privacy, fallback).

Sumber optik hanya menerima geometri permukaan dan pantulan warna. Tidak ada tangkapan teks, logo, bitmap buku atau nominal. Ikon di dalam daftar memakai kilau lokal tanpa blur per baris. Pita optik popup dibatasi 84 dp dan menjadi solid di 72 dp. Mode Kaca tidak menjalankan simulasi Air.

Belum ada CSV fisik M22. Ulangi buka, gulir, kembali dan tutup pada empat tab, tambah, kalender, direktori, Tampilan, filter dan Tren. Pisahkan hasil Kaca dan Air. Catat suhu, skala animasi, refresh rate, tenggat frame dan proporsi interval presentasi 7,7–9 ms sesuai [panduan G45](../../../../scripts/lab/native-preview/g45/README.md). Target 120 FPS, efek GPU, kontras saat gulir dan persetujuan visual masih perlu pengujian di HP.

## APK contoh G45

Kode aplikasi dan pengujian `b5c5de6a14705cdd9676bf3dfc213629205d4660`, ditambah instrumentasi sementara ProfileSweep sesuai [jalur G45](../../../../scripts/lab/native-preview/g45/README.md). Varian labProfile sample, versionCode 1, R8 aktif, sertifikat sementara. Nama launcher **Lajur. M22b G45**, paket `id.lajur.lab.profile.g45.m22b`. Paket baru memakai penyimpanan terpisah. Gunakan M22b untuk uji perangkat. M22 awal menutupi ikon mata saat saldo disembunyikan. M22b menjaga alpha alas biru dan mempertahankan kilau lokal. Varian ini dapat berdampingan dengan M21 dan M22. Simpan data pribadi di luar APK contoh.

- SHA-256 APK `22d54b7341ff4812c63c867f3ce2735e7d0f30261ab5e3dbc6ebdb7fec81bcf9`
- SHA-256 sertifikat `39ce68467661922345b73d187834dd8f199495e739cf78f13d9f5750ba6da286`
- Ukuran 5.203.079 byte. Tanda tangan v2/v3, ZIP, zipalign dan dua pustaka ELF 16 KiB lulus. Manifest sama dengan Profile G45 sebelumnya kecuali identitas paket dan nama launcher. Tanpa izin internet.

## Jejak pengujian

- `checkpoint/m22-cp0` menunjuk M21 lengkap `455ea8d06`. CP1 menambah tinggi kantong dan memulihkan kaca. CP2 mencatat keputusan. CP3 mengidentifikasi APK awal. CP4 memperbaiki kontras ikon mata. Gunakan worktree terpisah untuk membandingkan revisi.
- Pada CP4, 54 tes host terarah dan [23 tes tambahan](performance/g45/motion/local-M22.txt) lulus. Ada irisan cakupan. Perbandingan 39 PNG terarah CP1 dan CP4 menghasilkan satu perubahan pada daftar akun privat. Ikon mata kembali terbaca dengan nominal tetap tertutup.
- Tinjauan M21 ke CP4 menemukan tujuh perubahan acuan. Enam tampilan Dasbor mencakup tema terang, gelap, 320 dp, teks besar, mode privat dan tab utama. Panel setelah dompet bergeser mengikuti tambahan tinggi. Pada Jurnal 320 dp, alas panah dan kilau ikon berubah. CP5 `bce774241` menyimpan tujuh acuan teknis setelah peninjauan. Dimensi gambar, ambang perbandingan dan 21 acuan lain tetap.
- [GitHub Actions](https://github.com/man612/Kasana/actions/runs/51891959164) pada CP5 memverifikasi 28 tampilan dan navigasi emulator API 30 dari Dasbor ke Akun, Jurnal, Analisis lalu kembali ke Dasbor. Pembacaan awal Dasbor berhasil pada percobaan kedua. [Pemeriksaan pacing](https://github.com/man612/Kasana/actions/runs/51891959165) juga lulus. Emulator API 30 menguji jalur tanpa blur GPU.
- [Audit lengkap CP4](performance/g45/motion/host-M22.txt) dengan `audit.py --panels` meluluskan 354 tes tanpa kasus hilang atau dilewati. [Peta rute](performance/g45/motion/routes-M22.tsv) memuat 4 tab, 31 fitur dan 9 laporan. Seluruh [178 panel](performance/g45/motion/panels-M22.tsv) mencapai pre-draw, 148 melalui skenario dan 30 melalui fixture. Cakupan ini belum memvalidasi setiap aksi. Tujuh perbedaan acuan sama dengan audit terarah. Pemeriksaan ulang hasil lengkap memakai acuan CP5 lulus 28 dari 28 tanpa perubahan kode aplikasi atau pemeriksa.
- [Perbandingan dengan M21](performance/g45/motion/views-M22.tsv) meliputi 568 tampilan statis. Ada 25 identik, 396 dalam ambang dan 147 ditandai untuk tinjauan. Tinjauan gambar mini menunjukkan pergeseran isi setelah dompet, termasuk di belakang panel, serta perubahan ikon, panah dan bilah. Tidak ada nama gambar hilang atau baru. Urutan 625 frame gerak disimpan terpisah dalam keluaran audit lokal. Angka ini tidak mengukur kelancaran perangkat.
- Pemeriksa desain, pacing, alat audit, batas komponen, identitas publik dan tautan lulus. `npm run lint` dan `npm run typecheck` belum berjalan sampai selesai karena `oxlint` dan `tsc` tidak tersedia. Tes PowerShell memerlukan `pwsh` yang juga belum tersedia.
- CP6 mencatat sidik APK M22b untuk alat ukur. `checkpoint/m22-cp7` memuat laporan lengkap. Tidak ada perubahan rute, kunci palet atau ambang pengujian.
