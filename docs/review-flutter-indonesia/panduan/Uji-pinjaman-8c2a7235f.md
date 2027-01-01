# LAJUR Flutter · Uji pinjaman di Moto G45

Status perangkat masih **belum diuji**. Contoh ini untuk APK debug ARM64 dengan ID paket `id.lajur.lab.lajur`, revisi [8c2a7235f](https://github.com/man612/Kasana/commit/8c2a7235f293caddac6691526207b3b02f83e68b). Gunakan buku percobaan dan data rekaan. Jangan hapus data aplikasi lama.

## Simulasi tanpa login

1. Buka **Analisis**. Ketika nominal disembunyikan, tombol simulasi seharusnya ikut tersembunyi. Buka nominal lewat ikon mata lalu gulir ke **Simulasi pinjaman**.
2. Ketik sisa pokok `100000`, bunga per tahun `12` dan cicilan bulanan `21000`. Biarkan tambahan kosong. Hasil yang diharapkan adalah **5 bulan**, bunga Rp2.980 dan total Rp102.980.
3. Isi tambahan per bulan `30000`. Hasil berubah menjadi **2 bulan**, bunga Rp1.500 dan total Rp101.500. Hemat bunga Rp1.480.
4. Geser pemilih bulan. Pastikan keyboard bisa ditutup dan semua angka terbaca.

| Bulan |  Dibayar |    Pokok |   Bunga |     Sisa |
| ----- | -------: | -------: | ------: | -------: |
| 1     | Rp51.000 | Rp50.000 | Rp1.000 | Rp50.000 |
| 2     | Rp50.500 | Rp50.000 |   Rp500 |      Rp0 |

5. Kosongkan tambahan dan ubah cicilan ke `1000`. Seharusnya muncul peringatan bahwa cicilan belum melebihi bunga bulan pertama.
6. Tekan Kembali lalu buka simulasi lagi. Semua kolom seharusnya kosong. Saldo dan jurnal harus tetap sama, termasuk setelah aplikasi dibuka ulang.

Bunga dihitung dari sisa pokok setiap bulan dan dibulatkan ke rupiah terdekat. Biaya tambahan belum dihitung. Ini perkiraan, bukan tagihan dari bank.

## Batas APK

APK ini hanya membuka buku lokal. Pencatatan cicilan di buku server membutuhkan build dengan origin HTTPS uji tepercaya. [Petunjuk pengujian server](https://github.com/man612/Kasana/blob/8c2a7235f293caddac6691526207b3b02f83e68b/apps/flutter/README.md#pinjaman-dan-cicilan).
