# Tagihan · Menautkan pengeluaran dan membuka ulang periode

2 Januari 2027 WIB · Flutter dan API uji Indonesia · Data sintetis

## Perubahan

Dulu, **Bayar** mencatat pengeluaran baru. Jika pembayaran sudah ada di jurnal, pengeluaran bisa terhitung dua kali. Sekarang pilih **Tautkan pengeluaran** di detail tagihan untuk menandai periode lunas dengan catatan yang sudah ada. Rekening dan nominal harus sama. Pilih sendiri berdasarkan catatan, tanggal dan jam buku. Jika dua catatan tampak sama, periksa jurnal dulu. LAJUR tidak memilih otomatis.

**Riwayat periode → Buka ulang periode** mengembalikan periode terakhir menjadi belum dibayar. Jadwal kosong sesudahnya diganti dan akan dibuat lagi saat periode selesai. Jika periode sudah dibayar, pengeluaran tetap di jurnal, termasuk hasil tombol Bayar. Tidak ada pengembalian uang. Gunakan Tautkan pengeluaran untuk mencocokkan kembali.

## Tampilan baru

[Uji widget](../../../apps/flutter/test/server_widget_test.dart) pada Flutter host dengan Inter dan Lucide, respons API simulasi. Satu piksel per dp, tanpa zoom atau perubahan skala huruf. Penampil berkas dapat menyesuaikan ukuran tampil. Nilai contoh antarmuka Rp2.000 untuk Internet dari Tunai, saldo Rp50.000 tetap, zona WIT. Nominal uji integrasi di bawah menggunakan skenario terpisah.

| Tahap | 320 × 640 dp | 393 × 852 dp |
|---|---|---|
| Pengeluaran yang cocok | [Pilih](320-pilih.png) | [Pilih](393-pilih.png) |
| Konfirmasi tanpa debit | [Tautkan](320-tautkan.png) | [Tautkan](393-tautkan.png) |
| Konfirmasi buka ulang | [Periksa](320-buka.png) | [Periksa](393-buka.png) |

[Video penautan 320 × 640 dp](320-tautkan.mp4) memperlihatkan pemilihan, konfirmasi dan jurnal sesudahnya. 105 bingkai widget diambil tiap 40 ms waktu uji. Durasi 4,2 detik. Video tidak mengukur kelancaran Android. Uji menutup konfirmasi buka ulang lewat Back sebelum mencoba lagi dan memastikan tidak ada perintah saat kembali.

## Pemeriksaan data

[Uji HTTP](../../../apps/flutter/tool/bills_test.dart) menggunakan dua sesi pemilik dan satu pengguna lain, API lokal, PostgreSQL dan Redis terisolasi. Saldo di bawah berasal dari pembacaan ulang server.

| Langkah | Hasil |
|---|---|
| Saldo awal Rp80.000, buat pengeluaran Rp25.000 | Saldo Rp55.000 dan satu baris |
| Versi transaksi salah, pemilik lain, pembatalan sebelum kirim | Ditolak dan jurnal tetap |
| Tautkan Januari, buang respons sukses dan pulihkan sesi dari brankas uji | Bukti ditemukan. Periode berikut 29 Februari 2028. Pengulangan UUID mengembalikan ID yang sama |
| Sesi kedua mencoba memakai baris yang sudah dipakai | Konflik. Baris tidak ditawarkan lagi |
| Usulan pengganti salah, lalu dua permintaan buka ulang identik | Usulan salah ditolak. Kedua permintaan sah mendapat bukti sama. Jurnal sama dengan sebelum penautan, saldo Rp55.000 |
| Kirim pilihan lama setelah buka ulang | Versi lama untuk penautan, bayar dan lewati ditolak meskipun tanggal kembali sama |
| Lewati lalu buka ulang, bayar dengan transaksi baru, buka ulang lagi | Dua pengeluaran tetap di jurnal. Saldo tetap Rp30.000 setelah buka ulang |
| Dua sesi sekaligus mencoba menautkan satu baris ke dua tagihan | Satu berhasil, satu konflik. Jurnal dan saldo Rp30.000 tetap |
| API lama menautkan pengeluaran yang tersisa | Flutter tidak lagi menawarkan kedua baris. Saldo Rp30.000 tetap |

[Uji antrean](../../../apps/flutter/test/reviewed_test.dart) menolak bukti dengan ID tagihan, periode atau transaksi yang salah. Setelah konflik, pengiriman ulang ditahan. Pemeriksaan bukti dan pembatalan tersedia. [Server](../../../packages/backend/src/services/subscriptions/reviewed-period.ts) mengunci rekening, transaksi dan jadwal. Penggantian hanya berlaku untuk penerus kosong dengan ID, versi dan tanggal yang diperiksa. Tidak ada perubahan skema. Jalankan Flutter dan API dari revisi yang sama.

## Batas

Berlaku untuk tagihan pengeluaran IDR manual aktif dengan rekening milik sendiri, tanpa batas kejadian, tanggal akhir, aturan pencocokan, email atau pencatatan otomatis. Pengeluaran biasa saja. Transaksi di sampah, cicilan, refund terkait dan pembayaran terpecah di luar cakupan. Satu halaman kandidat memeriksa hingga 30 baris, lalu menyaring yang memenuhi syarat. Periode lebih lama, jadwal yang sudah berubah serta penerus dengan catatan atau riwayat notifikasi tidak dihapus. Versi periode pada Bayar dan Lewati dikirim klien baru bila tersedia. Klien web lama tetap memakai kontraknya sendiri. Status lewat jatuh tempo masih mengikuti batas tanggal UTC layanan lama.

Belum diuji pada Moto G45, TalkBack, penghentian proses oleh Android, penyimpanan kunci fisik, TLS di HP atau iOS. Tidak ada rilis.

## Hasil verifikasi tahap ini

Analisis Flutter, pemeriksaan format Dart, typecheck backend, oxlint dan oxfmt untuk sembilan berkas TypeScript lulus. Sebanyak 104 tes Flutter host dan 12 kasus integrasi API lulus. Inventaris statis cocok dengan 96 ID rute web dan 11 ID widget Expo. Lihat [matriks fungsi](../../FLUTTER-PARITAS.md).

Kedua APK profile berisi libsqlcipher4.so dan migrasi v9, khusus arm64-v8a. Tanda tangan v2 dan integritas ZIP diperiksa. Varian server memuat alamat https://127.0.0.1:8443 dan memerlukan API uji HTTPS tepercaya yang bisa dijangkau dari perangkat. Varian lokal tidak memuat alamat itu. ID paket sama, gunakan profil uji Android terpisah. Biner disimpan di luar Git.

| Varian | SHA-256 |
|---|---|
| Lokal | `b2ef7f9f5ed46b03642d0197f518e121416407641834dbc687075fd7b0bb9cf9` |
| Server | `ad009414d32a2c8903bce773a51aef8ba33efd6ebb7da6d3feda12de672fbd41` |
