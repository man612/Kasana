# Lajur. • Living Ledger di pen.dev

Rancangan 02, data fiktif per 14 Juli 2026. Kontrak lab/aturan-komponen berbasis 031368d9c. Acuan visual Kasana `51eab03f4922eae711220a1545d975bf68b80681`. Buka Lajur.pen dengan aplikasi pen.dev versi terkini. Pertahankan folder images di sebelahnya. Jangan unggah aset kartu ke galeri publik. Aset BCA dan Mandiri disalin dari res/drawable-nodpi proyek untuk studi internal.

## Cara membaca

1. **Alur utama** memuat empat tab berukuran 390 × 844. Tombol + berdiri sendiri. Atur widget lewat ikon Dasbor, buka Menu dari kanan atas. Di Akun, + pada toolbar berarti tambah akun. + di sebelah navigasi bawah selalu mencatat transaksi sesuai buku aktif.
2. **Dari angka ke bukti** memperlihatkan Analisis → Makan → empat baris Jurnal → Kopi sore. Kembali dari bukti harus memulihkan daftar, posisi, periode dan filter. Kembali dari daftar memulihkan pilihan grafik. Layar 08 menunjukkan jalur lain dari kartu BCA.
3. **Input dan keadaan lain** memperlihatkan Tambah transaksi, Transfer, Anggaran, Menu, pencarian tanpa hasil, rekening mode terang, privasi dan filter. Menu hanya cuplikan. Pertahankan semua rute yang ada di aplikasi.
4. **Sistem dan komponen** memuat aturan ukuran dan komponen induk. Ubah komponen Baris transaksi untuk membandingkan kepadatan baris di semua pemakaian. Ubah variabel accent lewat sumbu Aksen. Mode Gelap dan Terang mempertahankan nilai asli. Usulan Netral memakai teks utama sebagai aksen sehingga putih di mode gelap. Biru, Ungu dan Hijau mengikuti palet proyek. Warna kartu dan kategori tidak ikut berganti.
5. **Indeks 61 keluarga** memuat semua keluarga di register proyek. Buka Komponen.csv untuk nama Kotlin, batas interaksi dan skenario. Tiap skenario dibaca sebagai ID keluarga diikuti garis miring dan nama skenario. Contohnya ds.wallet-deck/cancel.

6. **Sambungan Kasana** memetakan UiSpacing, UiMetrics, UiMotion dan LajurUi sesuai patch. Halaman 05 menunjukkan jalur tiap keluarga. Baca Audit-sambungan.md untuk detail.

## Keputusan yang harus bertahan sampai Compose

| Area | Perilaku yang dipertahankan atau diusulkan | Bukti yang dibutuhkan sebelum integrasi |
|---|---|---|
| Dasbor | BalanceFolio, dua widget, RecentActivity. Cuplikan tanpa subtotal harian. Nominal tetap solid dan grafik berakhir pada hari terakhir yang punya observasi. | Tekan pengeluaran, pertahankan bulan. Periksa tanpa widget, saldo negatif, kosong, privasi dan tanggal mendatang. |
| Akun | Pertahankan WalletDeck asli, rasio aset, DeckToggle, urutan, daftar dan akses rekening arsip. Geser 64 dp atau 20 dp disertai laju setidaknya 950 dp/s. Halaman berputar di ujung. | Geser singkat batal. Balik arah, gulir vertikal, ketuk rekening dan sembunyikan data di tengah gerakan. Jangan pindahkan uang lewat gestur. |
| Jurnal | JournalHeader, JournalQuery dan JournalFilter tetap memegang cakupan. Angka kanan, tanggal mengelompokkan, pencarian menetap, ringkasan bisa dibuka. | Bedakan belum ada data, pencarian kosong, akses terbatas, memuat dan gagal. Pulihkan kursor, filter dan posisi. Mode pilih harus mencegah pembukaan detail. |
| Analisis | Usulan pengeluaran per tanggal sebanding, peringkat dan akses semua laporan. Pertahankan CashFlow dan ReportKind. Teruskan kriteria periode, jenis, kategori, akun dan porsi ke openJournal. | Cocokkan hasil sampai ID sumber. Pisahkan transfer dan koreksi. Uji refund, split, periode kosong dan bulan parsial. Persentase per kategori dibulatkan sendiri. |
| Catat | Pertahankan urutan EntrySheet dan AmountInput. Jenis, nominal, waktu, rekening dan kategori atau tujuan, pembayaran, catatan, rincian, aksi. Keyboard tidak menutupi Simpan. | Draf dan fokus pulih saat kembali dari pemilih. Uji nominal tidak valid, akun sama, split, lampiran, biaya, penjadwalan, draf kotor, simpan ganda, gagal dan urungkan. |
| Visual | Sans Android, di Pen diwakili Roboto. Angka utuh dan tabular. Grid 4 dp, tepi 16, sela 12, bagian 24, radius kartu 24, panel 32, sentuh 48, baris 64. Badan panel solid. Uji sorot hanya di kontrol, jauh dari teks. | Ubah ke satu kolom saat sempit. Tanda dan nominal harus terbaca. Kurangi gerak sesuai sistem. Ukur frame perangkat secara terpisah. |

## Contoh hitung

Saldo awal Rp10.865.000 + gaji Rp5.000.000 − tujuh pengeluaran Rp3.435.000 = Rp12.430.000. Saldo akhir BCA Rp8.250.000 dan Mandiri Rp4.180.000. Saldo awal tidak dihitung sebagai pemasukan. Tren menempatkan gaji pada 2 Juli, katering 4 Juli, pasar 8 Juli, hunian 12 Juli, belanja 13 Juli dan tiga pengeluaran pada 14 Juli. Perbandingan memakai tanggal 1–14 setiap bulan. Juni Rp3.750.000 menjadi Juli Rp3.435.000, turun 8,4%.

Makan = Rp35.000 + Rp115.000 + Rp335.000 + Rp500.000 = Rp985.000. Sisa anggaran Rp515.000. Tagihan 16 Juli dan contoh draf transfer belum masuk total.

## Batas

File desain statis memakai [format pen.dev 2.28](https://docs.pen.dev/for-developers/the-pen-format). Komponen dan variabel bisa diedit. Ukuran dan posisi contoh disusun tetap. Belum ada prototipe klik, sambungan otomatis ke Kotlin, atau bukti runtime untuk layar ini. Semua 61 keluarga dipetakan, 14 komponen induk visual dibuat di Pen, termasuk empat variasi navigasi. Contoh pratinjau dirender lokal dari dokumen yang sama. Ikon Lucide dan Roboto hanya untuk rancangan. Sumber aturan di docs/design-system dan apps/android/app/src/lab/kotlin/id/lajur/lab proyek Kasana. Belum ada perubahan Lajur utama.

Ekspor menggunakan CLI resmi pen.dev 0.3.26 di Windows. Folder ekspor-pen berisi hasil ekspor asli. Folder pratinjau memuat render pembanding lokal per layar.
