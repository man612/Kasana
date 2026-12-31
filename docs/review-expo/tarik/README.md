# LAJUR · Dari dompet ke catatan

**Draf lokal untuk penilaian Yasman** · React Native Expo · kode `8a947660297527d2b27ef1404feec66b06206a39` · basis Git `61fe0dc9f60dae4af64fc653d827e0da8c1fd55e`. Belum disetujui, dikirim, didorong ke remote, atau dirilis.

[Galeri](index.html) · [Video 320 × 640](320.mp4) · [Video 393 × 852](393.mp4) · [Inventaris dan SHA-256](inventaris.csv)

Semua media di folder ini berasal dari versi aplikasi yang sama, di Chromium dengan sentuhan yang disimulasikan, akun sintetis dan server lokal terisolasi. Viewport dalam piksel CSS pada DPR 1. Tidak ada zoom atau perubahan skala font. Galeri dan penampil pesan dapat menyesuaikan lebar. Video mempertahankan waktu rekaman dan memakai H.264. Kanvas kedua 394 × 852 untuk lebar genap. Bagian masuk dipangkas. Gerak pada mesin Cloud bisa tersendat.

## Hasil yang dapat diulang

Buka buku berisi dua rekening dan transaksi sintetis. Di video 320, tarik pendek lalu lepas (sekitar detik 3–4), tarik melewati ambang (6), buka dan tutup Analisis (9–12). Nyalakan privasi (14), geser dan angkat Mandiri Gold (18–19). Kembali ke BCA Utama, gulir, ketuk lalu seret pada tren (23–28), ubah irisan dan buka bulan (28–30). Isi dan periksa (36–38), ubah isian, periksa lagi, simpan (43), muat ulang dan baca kategori (48–49). Video 393 juga menguji tombol Analisis, dan berhenti di draf kedua untuk menghindari pembukuan ulang.

| Ukuran di Chromium | Draf Saku yang ditolak | Revisi ini |
|---|---:|---:|
| Koordinat atas teks Kopi susu, 320 | 643,2 | 358,5 |
| Koordinat atas teks Kopi susu, 393 | 689,5 | 686,0 |
| Tinggi Dompet tanpa header, 320 | 218,7 | 223 |
| Tinggi Dompet tanpa header, 393 | 238,5 | 235 |
| Tinggi baris Jadwalkan yang dapat diketuk di garis tengah, 320 | 30 dari 52 | 52 dari 52 |
| Tinggi serupa pada 393 | 52 dari 52 | 52 dari 52 |

Pembanding adalah catatan pengukuran tampilan kerja sebelum koreksi tarikan. Gambar lama tidak masuk paket. Pada 320, Dompet sendiri bertambah 4,3 piksel. Kenaikan transaksi terutama datang dari urutan baru. Konsekuensinya, ringkasan dan tren perlu digulir pada layar pendek. Buku dengan tata letak yang sudah disimpan tetap mengikuti pilihan pemilik. Transaksi terbaru lintas bulan. Pemilih bulan mengatur bagian arus dan kategori.

- **Saku.** Tarikan pendek 22 px kembali. Tarikan 52 px mengubah posisi kaki dari y 172 ke 155 pada 320 dan dari 175 ke 158 pada 393. Titik tengah jalur SVG turun nilainya dari 34 ke 17. Dudukan kepala berpindah 17 px. Wajah tetap bisa bernapas dan miring. Di sampel diam, parsial, batal, siap lepas dan tutup, batas kiri kepala selalu di kanan area uang. Gerakan berakhir di bawah 40 atau menyamping 60 ke atas membatalkan pembukaan. [Geometri](../../../apps/mobile/src/pocket-motion.ts) · [Lipatan](../../../apps/mobile/src/fold.tsx) · [Oyen](../../../apps/mobile/src/mascot.tsx).
- **Kontrol.** Pada 320, Analisis 115 × 48, privasi 48 × 48, angkat kartu 96 × 78, Ubah isian 93 × 56 dan Simpan 187 × 56. Koordinat berasal dari kotak tata letak. Untuk jadwal, ukur juga elemen yang menerima klik di setiap piksel vertikal pada sumbu tengah. [Struk](../../../apps/mobile/src/forms.tsx) · [Kartu](../../../apps/mobile/src/balance-pocket.tsx).
- **Data.** Kasus uji mengurangi BCA Utama dari Rp6.713.500 ke Rp6.681.000. Mandiri tetap Rp734.500. Saldo gabungan Rp7.448.000 menjadi Rp7.415.500. Pengeluaran Desember Rp347.000 menjadi Rp379.500. Makan & minum Rp188.500 menjadi Rp221.000, atau 54% ke 58% setelah pembulatan. Bandingkan [awal](320charts.png), [setelah muat ulang](320reload.png) dan [kategori](320changed.png).
- **Tipografi dan warna.** Plus Jakarta Sans, saldo 25/28, teks isi 15, aksi 14, metadata mulai 13. Kontras sRGB dari warna solid di kode, putih pada biru saldo 5,40∶1 dan pada tombol 4,62∶1. Teks sekunder pada grafit terang 8,14∶1. Di panel #1D1D1D, biru grafik 4,41∶1, mint 9,01∶1, amber 9,48∶1 dan koral 5,58∶1. Biru grafik dibatasi sebagai bentuk. Antaririsan memakai celah gelap. Nilai dan nama kategori tersedia lewat pilihan. Hasil ini tidak mengukur seluruh piksel transisi dan transparansi. [Token](../../../apps/mobile/src/ui.tsx) · [Diagram](../../../apps/mobile/src/ledger-edge.tsx).

## Keputusan terhadap referensi

Dibandingkan dengan gambar yang dikirim dalam percakapan. [Synqvo](https://dribbble.com/shots/27745177) dan [Bato](https://dribbble.com/shots/27604844) memberi pola bidang saldo luas dan lapisan rekening. LAJUR memakai biru terkendali di atas dan arang netral di bawah, tanpa menambah tombol transaksi kedua. [Meowny](https://meowny.app) memberi inspirasi posisi karakter pada batas dua bidang. [Bencho](https://bencho.dev/blocks) memberi contoh kontras putih untuk aksi dan irisan berwarna. [Transitions](https://transitions.dev/community.html) memberi pembanding batang rounded, penanda aktif dan menu tonal. Grafik LAJUR mengikuti nilai positif dan negatif dari transaksi. Dua ringkasan pada 320 berukuran 144 × 144, dapat dilebarkan. Pilihan di Monveo menghubungkan warna irisan dengan bar. Pada LAJUR, kecocokan itu dapat diperiksa di [Analisis](320up.png). Penilaian dibatasi pada gambar dan materi yang tersedia, tanpa akses langsung ke disk F.

## Batas pembuktian

Uji tambahan di Chromium dan ekspor bundle pengembangan Android tanpa bytecode. Belum menjalankan perangkat atau emulator Android. TalkBack, Back sistem, area status fisik, keyboard Android, sensasi getar, waktu frame dan kenyamanan satu tangan masih terbuka. Tidak ada klaim 120 fps. Tidak ada instalasi, perubahan layanan, aset bank, data pengguna, publikasi atau push. [Regresi interaksi](../../../apps/mobile/tests/web.mjs) · [Tes susunan dan tarikan](../../../apps/mobile/tests/widgets.test.mjs).

## Verifikasi dan status berkas

- **Terbaru** · 39 PNG, dua MP4 dan inventaris di folder ini. Jalankan dari root dengan server uji lokal yang terisolasi. Lulus `npm -w apps/mobile run typecheck`, `npm -w apps/mobile run lint`, `npm -w apps/mobile test` (50 lulus), `npm -w apps/mobile run test:flow`, `CHROMIUM_PATH=/usr/bin/chromium npm -w apps/mobile run test:web` dan `git diff --check`. Ekspor Expo Android pengembangan tanpa bytecode berhasil.
- **Dalam proses** · pengukuran sebelum perbaikan terakhir dan rekaman sementara tidak dimasukkan ke paket. Modal 393 diperiksa ulang agar bagian tubuh Oyen ikut hilang di latar belakang.
- **Lama** · arsip Orbit berada di direktori sejajar `../orbit/`. Draf Saku yang ditolak hanya menjadi pembanding angka. Keduanya tidak termasuk galeri ini.
- **Batas tampilan** · saat Oyen disembunyikan, bidang biru di kanan saldo menjadi kosong. Kalender pendek memakai tanggal kronologis dengan nama hari per sel. Tanggal terpilih putih, hari ini bercincin, sel hari ini terukur 52,8 × 52 px. Tombol pilihan dan pengaturan skala sistem masih perlu dikonfirmasi pada perangkat asli.
