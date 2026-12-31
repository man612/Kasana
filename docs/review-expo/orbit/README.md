# LAJUR · Dari saldo ke arus uang

**Draf lokal untuk dinilai** pada aplikasi `6496c397077803b9ac620fe71abf0b9a82e86491`, cabang `design/transaksi-grafit`. Pembanding aplikasi `d8811a92c`. Semua bukti yang dipaketkan berasal dari revisi baru, termasuk layar yang perilakunya hanya diperiksa ulang.

[Buka galeri](index.html) · [Inventaris dan status arsip](inventaris.csv) · [Gerak Dasbor](LAJUR-Orbit-Dasbor-393.mp4) · [Gerak Catat](LAJUR-Orbit-Transaksi-320.mp4) · [Analisis dan tanggal](LAJUR-Orbit-Analisis-320.mp4)

Chromium, React Native Expo Web, server terisolasi, akun sintetis. Nama berkas berakhiran 320 menunjukkan viewport 320 × 640 CSS px. Akhiran 393 menunjukkan 393 × 852. Skala aplikasi dan peramban 1×, huruf bawaan. Tidak ada tes zoom atau perubahan skala huruf. Viewer menyesuaikan ruang yang tersedia. MP4 Dasbor disandikan pada 392 × 852 dengan menghilangkan satu kolom tepi untuk video, tanpa peregangan. Video lain 320 × 640.

## Lima hal yang diubah

| Prioritas | Dampak pada draf sebelumnya | Implementasi dan cara memeriksa |
|---|---|---|
| 1. Saldo dan rekening | Bidang biru penuh dari header ke dompet membuat angka gabungan menempel pada kontrol aplikasi. Saldo rekening di kanan membutuhkan pencarian kedua. | Header arang, satu garis baca kiri untuk dua saldo, kartu di kanan. Tinggi widget turun dari 185 menjadi 180 pada 320 dan 204 menjadi 185 pada 393. Angka utama 28 → 25 dan 32 → 28. Di [detik 0–12](LAJUR-Orbit-Dasbor-393.mp4#t=0,12) angkat dan geser kartu. Jumlah gabungan serta posisi grafik tetap. [Dompet](../../../apps/mobile/src/balance-pocket.tsx) · [Lipatan](../../../apps/mobile/src/fold.tsx) |
| 2. Membaca defisit | Tren selebar 144 di layar 320 menyembunyikan nama bulan sampai dipilih. Empat bidang kecil bersaing. | [Arus](../../../apps/mobile/src/cash-flow.tsx) tampil selebar 296 atau 353. Ketuk Agustus untuk melihat −Rp310.000 di bawah nol lalu geser ke Desember untuk +Rp853.000. [Detik 18–36](LAJUR-Orbit-Dasbor-393.mp4#t=18,36). Penunjuk mengubah nilai Bersih dan perbandingan. Pemilih bulan mengubah periode laporan, Masuk, Keluar dan kategori. |
| 3. Menelusuri kategori | Hanya satu nama di bawah cincin memaksa pengguna menebak irisan lain. | [Cincin](../../../apps/mobile/src/ledger-edge.tsx) menautkan sampai tiga nilai dan bar terhadap total. Ketuk [baris Belanja](sorot-320.png) atau irisan. Penanda panah, bobot teks dan pusat cincin berpindah ke 27%. Ketuk baris aktif untuk membuka analisis. Baris Belanja terukur 156 × 52 di 320 dan 197 × 52 di 393. |
| 4. Memastikan uang keluar dari sumber yang tepat | Warna dan gelombang saldo terulang pada draf pengeluaran. Nominal yang akan dibayar terlihat seperti saldo lain. | [Catat](catat-320.png) dan [Periksa](periksa-320.png) memakai kepala struk putih hangat, nominal tinta gelap dan kaki grafit. Periksa menunjukkan DRAF, rekening, pembayaran, nilai awal serta sesudah. Ubah isian 92,7 × 56 dan Simpan 187,3 × 56 di 320. [Detik 12–30](LAJUR-Orbit-Transaksi-320.mp4#t=12,30) · [Formulir](../../../apps/mobile/src/forms.tsx) |
| 5. Daftar dan cakupan waktu | Judul, tombol, baris dan ikon panah berulang memiliki bobot visual hampir sama. Bulan di atas dapat disangka memfilter daftar. | [Daftar](terbaru-393.png) sekarang lebih terang dari kepala panel. Baris utuh dapat ditekan. Ikon kategori persegi bersudut bulat, nilai rata kanan. Label Semua waktu tetap eksplisit. [Detik 37–46](LAJUR-Orbit-Dasbor-393.mp4#t=37,46) · [Daftar dan perutean](../../../apps/mobile/src/views.tsx). Widget tunai sekarang mengutamakan rekening tunai pertama yang disertakan dalam statistik. Bila tidak ada, Akun tetap terbuka dengan rekening pertama. |

## Dua susunan dari kode yang sama

| Ukuran | Penuh | Ringkas |
|---|---|---|
| 320 × 640 | [Buka](dasbor-320.png) · grafik sentuh 288 × 110 | [Buka](ringkas-320.png) · dua kotak 144 × 144 |
| 393 × 852 | [Buka](dasbor-393.png) · grafik sentuh 345 × 110 | [Buka](ringkas-393.png) · dua kotak 172,5 × 172,5 |

**Rekomendasi awal untuk buku server adalah Penuh.** Pada kedua ukuran, enam nama bulan dan tiga kategori mudah dibandingkan. Di 320 perlu gulir untuk melihat rincian kategori. Awal baris transaksi pertama bergeser dari y=627 ke 833 pada 320 dan dari 666,5 ke 838 pada 393. Ringkas mengutamakan akses ke transaksi dan hanya memberi penunjuk untuk bulan aktif. Pada versi Ringkas, grafik adalah satu penggeser yang menerima gestur dan aksi tambah atau kurang. Setiap batang kecil tidak memiliki target 48 tersendiri.

[Pengaturan widget](../../../apps/mobile/src/widgets.ts) mempertahankan pilihan yang tersimpan. Untuk berpindah, buka Pengaturan → Susun widget Dasbor, ubah lebar Tren enam bulan dan Analisis pengeluaran, lalu Simpan susunan. Susunan awal mengembalikan keseluruhan urutan bawaan jika disimpan. Buku offline hanya mendapat widget yang didukung.

## Dasar desain

- [Bencho](https://bencho.dev/blocks) dan [Transitions](https://transitions.dev/community.html) memberi contoh panel arang, pilihan yang bergerak dan satu kontrol putih tegas. [Meowny](https://meowny.app) menginspirasi pertemuan karakter dan permukaan, serta biru dan putih pada tombol. Bidang biru berhenti di batas dompet.
- Gambar [Synqvo](https://dribbble.com/shots/27745177-Personal-Finance-App-Investment-Wealth-Dashboard) dan [Bato](https://dribbble.com/shots/27604844) memberi contoh lapisan saldo dan kelompok daftar. Gambar [Monveo](https://www.threads.com/@monveo.app) menunjukkan hubungan warna irisan dan bar. Pembanding visual berasal dari lampiran dan catatan riset. Direktori F di Windows tidak tersedia di Cloud. Informasi SAVVR dan Worthful dari catatan pengguna adalah pembanding sekunder.
- Kotlin `29a65798c` tetap menjadi acuan mekanisme navigasi, urutan Catat dan saku. [Navigasi](../../../apps/mobile/src/navigation.tsx), [aset](../../../apps/mobile/src/issuer-art.tsx) dan pilihan gaya Oyen dipertahankan. Pilihan kartu Dasbor tidak menetapkan rekening pembayaran. Dalam video, BCA dipilih lagi di Catat. Periksa sumber sebelum simpan.
- Plus Jakarta Sans terpasang, satu keluarga untuk semua tingkat. Tanpa paket baru. Penunjuk bergerak 250 ms, batang 400 ms, sorotan irisan 250 ms, kartu diangkat dengan pegas 410 ms dan turun 360 ms. Angka langsung memakai nilai bulan terpilih. Reduksi gerak mematikan interpolasi ini. Durasi konfigurasi tidak mengukur kecepatan render perangkat.

## Bukti dan batas

Pasangan warna yang terdapat pada PNG diperiksa menggunakan luminans relatif sRGB. Rasio putih pada biru dompet 5,90:1, putih pada aksi biru 4,62:1, angka gelap pada kepala struk 17,16:1, metadata di grafit 8,14:1. Batang biru pada penanda gelap 3,35:1, koral pada arang 5,58:1. Terhadap arang, irisan biru 4,41:1, mint 9,01:1, amber 9,48:1. Mint dan amber memiliki luminans berdekatan. Celah, nama, posisi bar, persentase dan pilihan aktif membantu membedakan keduanya. Ini pemeriksaan pasangan warna, bukan sertifikasi semua kombinasi.

- [Sebelum mencatat](bca-320.png) → [simpan Rp32.500](simpan-320.png) → [kategori dan jurnal](jurnal-320.png) → [masuk ulang](pulih-320.png). Total Rp7.448.000 → Rp7.415.500. BCA Rp6.713.500 → Rp6.681.000. Makan & minum Rp188.500 → Rp221.000, dari 54% menjadi 58%. Grafik dan jumlah berasal dari transaksi sintetis.
- Lulus typecheck, lint, 48 tes unit, alur API dan [regresi web](../../../apps/mobile/tests/web.mjs). Cek tambahan mencakup privasi nominal, tanpa rekening, satu rekening, urutan dan lebar widget, nama panjang, isian 12 digit, gerak dikurangi dan kegagalan 422 simulasi. Ketukan ganda menghasilkan satu permintaan dan satu antrean. Privasi nominal tetap memperlihatkan judul dan tanggal transaksi.
- [Hari ini](hari-ini-320.png), [pilihan lain](tanggal-320.png) dan [tanggal jadwal nonaktif](nonaktif-320.png). Tiap tanggal menyebut hari. Rekaman Analisis dan tanggal menguji ulang layar yang sudah ada.
- Ekspor JavaScript Android pengembangan berhasil. Belum ada uji APK, emulator atau HP, TalkBack, Back sistem, keyboard nyata, sentuhan tepi, keterbacaan tiga detik dengan pengguna, baterai atau laju bingkai. Belum ada prototipe rig 3D baru. Tidak ada pengujian zoom.
