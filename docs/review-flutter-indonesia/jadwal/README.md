# Tagihan · jadwal dan pemulihan koneksi

[Buka kode layar](../../../apps/flutter/lib/bills.dart) · [Tes widget](../../../apps/flutter/test/schedule_test.dart) · [Tes API](../../../apps/flutter/tool/bills_test.dart) · [Validasi server](../../../packages/backend/src/services/subscriptions/reviewed-schedule.ts)

## Bukti Flutter di host

| Viewport | Tanggal | Periksa jadwal | Respons hilang | Aktif | Nonaktif |
| --- | --- | --- | --- | --- | --- |
| 320 × 640 dp | [Pilih](320-tanggal.png) | [Buat](320-buat.png) | [Tertunda](320-tertunda.png) | [Detail](320-aktif.png) | [Aktifkan lagi](320-nonaktif.png) |
| 393 × 852 dp | [Pilih](393-tanggal.png) | [Buat](393-buat.png) | [Tertunda](393-tertunda.png) | [Detail](393-aktif.png) | [Aktifkan lagi](393-nonaktif.png) |

Sepuluh tangkapan baru dari tes widget dengan respons simulasi, tema dasar LAJUR, Inter, DPR 1. Tanpa zoom dan tanpa perubahan skala teks. Viewer mungkin menyesuaikan tampilan. Uji Android fisik, TalkBack dan kinerja animasi belum dilakukan.

1. Masuk ke **Buku server → Rencana, aset dan pengaturan → Tagihan → Tambah**. Pilih tanggal di bulan berjalan. Garis biru menandai hari ini di zona buku, bidang putih dan centang menandai tanggal pilihan. Nama hari tersedia sebelum dipilih. Tombol tanggal setinggi 48 dp. Daftar bisa digulir hingga tanggal terakhir.
2. Kembali ke input manual. Tanggal 29 Februari 2027 ditolak. Tanggal 29 Februari 2028 diterima. Di **Periksa jadwal**, nama, Rp25.000, rekening, tanggal dan frekuensi dikelompokkan sebelum konfirmasi.
3. Simulasikan respons hilang. Saat nominal disamarkan, panel tersembunyi dan pemeriksaan berhenti. Membuka nominal memeriksa bukti satu kali tanpa mengirim ulang. **Kembali** dari konfirmasi Hentikan tidak mengubah status. Hentikan lalu aktifkan kembali jadwal yang sama.

Untuk membuat ulang, dari apps/flutter pilih folder baru dan jalankan perintah berikut. Tanggal pada kalender mengikuti jam host dan zona WIB yang dipakai di tes.

```sh
export RECEIPT_OUT="$(mktemp -d)"
flutter test --no-pub test/schedule_test.dart
```

## Uji HTTP terpisah

Pengguna sintetis di server lokal terisolasi dengan PostgreSQL dan Redis. Server menyimpan jadwal dan periode pertama bersama bukti perintah. Tidak ada perubahan skema. Gunakan aplikasi dan server dari revisi yang sama.

- Pengiriman bersamaan dengan UUID identik menghasilkan satu pasangan ID jadwal dan periode. Dua perintah baru dengan UUID berbeda boleh memiliki nama dan nominal sama. Bukti historis mengakui penerimaan perintah, status terkini dibaca dari daftar.
- Putuskan respons setelah pembuatan, buka ulang sesi dan baca bukti. Setelah menghentikan jadwal, ulangi pemeriksaan setelah buka ulang. Tolak akses aktor lain, perubahan isi UUID lama, perintah lama setelah periode bergeser dan penghentian lama setelah diaktifkan lagi.
- Pembatalan sebelum pengiriman mencegah penulisan terlambat. Permintaan pembatalan yang tiba setelah penghentian mengembalikan hasil terdahulu. Saldo tetap Rp80.000 dan jurnal kosong selama perubahan jadwal.
- Jadwal lama tanpa rekening bisa dihentikan tanpa memilih rekening pengganti. Pengaktifan kembali hanya tersedia untuk langganan pengeluaran manual IDR yang memenuhi syarat. Riwayat tetap dapat dibuka.
- Uji terpisah mencakup enam frekuensi, bukti Bayar dan Lewati, dan satu pengeluaran setelah respons hilang. Pengaitan transaksi lama dan pembalikan periode belum tersedia di Flutter.
- Jika klien lain menghapus jadwal ketika Hentikan masih tertunda, ketiadaan bukti saat dibaca tidak menghapus antrean. **Minta pembatalan** memeriksa ID perintah dan jadwal milik aktor tersebut. Uji mencakup perintah yang sudah diterima maupun yang belum terkirim. ID jadwal yang keliru tidak bisa dipakai untuk mengambil bukti. Respons hapus HTTP 200 yang hanya berisi status sukses diterima khusus untuk DELETE.

## Pemeriksaan paket Android

Kedua varian memakai Flutter profile ARM64, ID aplikasi yang sama dan basis data perangkat yang sama. Jangan memasangnya menimpa data utama. Pengujian perangkat harus memakai profil Android uji terpisah. Kode dan tes tersimpan di Git, APK disediakan terpisah.

- Varian lokal menyembunyikan Buku server. SHA-256 `8e981c769995c99c7173b1cd18e5b6f0aaf0061aa42f3bf7e18cd92182b4ced6`.
- Varian uji Buku server memakai `https://127.0.0.1:8443`. Alamat itu menunjuk ke perangkat Android sendiri. APK tidak menyediakan server. Untuk transaksi diperlukan API uji terisolasi yang dapat dijangkau lewat alamat tersebut, sertifikat HTTPS tepercaya yang cocok dan origin yang diizinkan di Better Auth serta CORS. Pemeriksaan sertifikat tetap aktif. Jangan masukkan data asli.

Dari apps/flutter, buat varian kedua dengan perintah berikut.

```sh
flutter build apk --profile --split-per-abi --target-platform android-arm64 --no-pub \
  --dart-define=LAJUR_API_ORIGIN=https://127.0.0.1:8443
```

SHA-256 varian uji Buku server `b156fc7c915b8b1c68e318fc7af46edb606469ecfb945b022c750013835b7ed4`. Kedua APK lolos verifikasi tanda tangan v2, pemeriksaan arsip dan isi pustaka arm64-v8a termasuk SQLCipher. Pada pemeriksaan statis libapp.so, alamat loopback, createBill, stopBill, resumeBill, Kelola cicilan dan jalur /transactions/reviewed hanya muncul pada varian Buku server. Belum ada bukti menjalankan APK di perangkat.
