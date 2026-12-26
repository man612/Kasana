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

Kode aplikasi dan pengujian `cc65002e4b8a5ef0d6c594c13bab3845ecc34472`, ditambah instrumentasi sementara ProfileSweep sesuai [jalur G45](../../../../scripts/lab/native-preview/g45/README.md). Varian labProfile sample, versionCode 1, R8 aktif, sertifikat sementara. Nama launcher **Lajur. M22 G45**, paket `id.lajur.lab.profile.g45.m22`. Paket baru memakai penyimpanan terpisah. Build ini tidak memperbarui M21. Simpan data pribadi di luar APK contoh.

- SHA-256 APK `46c7855fa9d40f083a74de12ef70a2d13b04e454250b7717667c9fc2a57beea2`
- SHA-256 sertifikat `012f682dcc1a093fba3047338d6aa51fae05936d0b6bbc6af37ead6dbdf6c62f`
- Ukuran 5.203.079 byte. Tanda tangan v2/v3, ZIP, zipalign dan dua pustaka ELF 16 KiB lulus. Manifest sama dengan Profile G45 sebelumnya kecuali identitas paket dan nama launcher. Tanpa izin internet.
