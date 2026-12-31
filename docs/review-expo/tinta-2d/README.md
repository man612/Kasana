# Oyen 2D · draf lokal 1 Januari 2027 WIB

[Galeri](index.html) · [Inventaris dan hash](inventaris.csv) · [Video 320](320.mp4) · [Video 393](393.mp4)

Versi awal tinjauan ini `5756ac983`. Rekaman dan urutan gerak diambil pada `9640d65b0`. Setelah mengembalikan poros ekor kostum dan merapikan cabang ikon saat privasi aktif, delapan foto Dasbor, privasi, Catat dan Periksa diambil ulang di `cd417b651`. Semua bukti di sini adalah Expo Web dalam Chromium dengan sentuhan simulasi, data buatan dan server uji terisolasi. Viewport 320 × 640 atau 393 × 852 piksel CSS, DPR 1, tanpa zoom atau perubahan skala huruf. Pemutar dapat mengecilkan gambar. Enkode H.264 menambah satu kolom untuk video lebar 393. Berkas dengan akhiran july merekam pemilihan batang pertama, apa pun bulan awal yang ditampilkan.

## Yang berubah

| Permukaan | Sebelumnya | Sekarang |
|---|---|---|
| Dasbor | Potret berbulu dan cakar terpisah | Satu ilustrasi sampai ke cakar. Tatapan mengikuti tarikan, privasi membuat mata terpejam. |
| Dompet | Tepi kulit gelap setinggi 15 dp | Saku biru berjahit turun saat kartu terangkat. Aset bank, rasio dan mekanisme pemilihan sama. Tinggi blok bertambah 6 dp di 320 dan 10 dp di 393. |
| Jurnal, daftar terbaru, pemilih kategori | Simbol garis pada lingkaran berwarna atau ikon tag berulang | Ilustrasi kategori yang sama pada tema Warna. Kategori asing mendapat buku catatan. Ikon kontrol tetap Lucide. |
| Catat dan Periksa | Cakar terpisah. DRAF berdesakan dengan jenis transaksi. | Mata mengarah ke input, cakar ikut bidang nominal. DRAF dan ikon struk berada di samping waktu. Ubah isian 92,7 × 56 dan Simpan 187,3 × 56 pada 320. |

Rujukan Meowny dari slide input dan pemilih kontak memberi contoh ekspresi yang mengikuti tugas dan karakter yang menumpu di tepi panel. LAJUR memakai Oyen orisinal di samping kolom rupiah native agar angka panjang punya ruang. [Bencho](https://bencho.dev/blocks) dan [Transitions](https://transitions.dev/community.html) menjadi pembanding untuk arang, kontrol putih, dan pembeda pilihan dengan bidang aktif serta centang. Dasar grafik, empat tab dan urutan transaksi Kotlin tetap sama. Arah ini masih menunggu penilaian Yasman.

## Bukti yang dapat diperiksa

- Video 320 sekitar detik 2–6 menunjukkan tarikan pendek yang batal dan tarikan penuh yang membuka Analisis. Perpindahan wadah cakar 17 piksel CSS, kembali tepat ke posisi awal. Pemeriksaan terpisah dengan prefers-reduced-motion menunjukkan 0 piksel sekaligus tetap membuka Analisis.
- Sekitar detik 9–14 terlihat privasi dan pergantian kartu. Privasi nominal masih memperlihatkan judul serta tanggal transaksi. Sekitar 16–21 terlihat pemilihan dan sapuan batang grafik dari posisi 1 ke 6.
- Sekitar detik 24–38 mencakup input, kategori, periksa, ubah, simpan dan muat ulang. Setelah Rp32.500, saldo gabungan Rp7.448.000 menjadi Rp7.415.500, BCA Rp6.713.500 menjadi Rp6.681.000. Makan & minum Rp188.500 menjadi Rp221.000. Video 393 sampai draf, tanpa menyimpan.
- Buku kosong, Oyen disembunyikan dan kolom 12 digit diperiksa terpisah pada 320. Baris paling bawah di layar awal dapat terlihat sebagian di belakang dock dan perlu digulir. Editor serta gaya khusus masih menggunakan ilustrasi lama.
- Typecheck, lint, 51 tes Node, test:flow dan test:web lulus. Suite web dan alur dijalankan pada tahap pengembangan, lalu pemeriksaan fokus empat layar pada kedua lebar, typecheck, lint, tes Node dan ekspor Android dev diulangi setelah perapian terakhir. Belum diuji pada emulator atau HP Android, termasuk TalkBack, Back, IME, frame time, panas dan RAM.

## Aset dan biaya

Empat WebP statis lokal berjumlah 167.842 byte. Satu salinan RGBA per berkas membutuhkan 2.371.648 byte secara matematis. Angka ini tidak mencakup cache, salinan GPU, kepadatan layar, gambar lain, ukuran paket aplikasi maupun keseluruhan penggunaan RAM. Reanimated memilih satu dari empat pose lengkap dan menangani gerak pendek. Tidak ada mesin 3D, pemutar video, atau paket baru untuk ilustrasi ini.

PNG sumber dibuat dengan ImageGen untuk LAJUR. [Skrip FFmpeg](sumber/ekspor.sh) membuat WebP yang sama ketika dijalankan dengan folder keluaran kosong. PNG besar disimpan di dokumentasi, hanya WebP diimpor aplikasi. Lihat [ink.tsx](../../../apps/mobile/src/ink.tsx), [mascot.tsx](../../../apps/mobile/src/mascot.tsx), [fold.tsx](../../../apps/mobile/src/fold.tsx), [balance-pocket.tsx](../../../apps/mobile/src/balance-pocket.tsx) dan [tes aset](../../../apps/mobile/tests/ink.test.mjs).
