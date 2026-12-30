# LAJUR · Bahan kritik desain Android

**Revisi yang direkam** [66d50d59e](https://github.com/man612/Kasana/tree/66d50d59e5673594e7a08965702dc229c83f249c). 31 Desember 2026 WIB. Semua layar masih draf. [Prompt pembuka](../PROMPT-DESAIN.md) · [Keputusan Yasman](../../DESIGN.md) · [Riset dan sumber](../EXPO-RISET-VISUAL.md) · [Handoff teknis](../EXPO-HANDOFF.md).

Sebelum membaca pendapat saya, buka dua layar di bawah, [rekaman interaksi](interaksi.mp4) dan [gambar layar sempit](layar/sempit.png). Apa yang pertama kamu lihat? Berapa uang yang benar-benar ada di rekening yang sedang dipilih? Bagaimana kamu tahu?

| Putih, bawaan sementara          | Biru, pilihan di Pengaturan    |
| -------------------------------- | ------------------------------ |
| ![Dasbor putih](layar/putih.png) | ![Dasbor biru](layar/biru.png) |

Bukti berasal dari komponen Expo di Chromium dengan data sintetis. Pada kedua gambar ini nama di kartu adalah Saku. Rp2.237.500 adalah gabungan saldo yang dihitung dalam statistik. Saldo Saku baru terlihat setelah kartu diangkat. Urutan dari API dan isi transaksi berbeda di beberapa sesi pengujian. Gambar menggunakan gerak dikurangi. Video menggunakan gerak aktif. Rekaman tidak membuktikan kelancaran di Android.

## Kritik Yasman, diringkas menurut urutan

1. Aplikasi terasa polos dan generik. Eksplorasi pustaka, skill dan referensi harus menghasilkan interaksi yang bisa dipakai. Banyaknya tautan tidak membuktikan kualitas.
2. Dahulukan susunan, alur, animasi dan warna. Karakter modular tetap penting, pematangannya belakangan. Jangan kehilangan mekanisme Kotlin yang disukai.
3. Pelajari cahaya, kaca, siluet panel dan kedalaman pada contoh. Hindari menyalin persis. Pemandangan hasil generasi pada hero dan penggantinya berupa gradasi dekoratif sama-sama meleset. Aset buatan sendiri tetap diinginkan bila menjadi bagian objek yang berguna.
4. Kurangi kesan huruf diperbesar. Gunakan variasi skala bento, angka dan huruf pada objek, susunan miring, titik seperti Nothing dan paralaks dengan tujuan jelas. Hindari kotak yang hanya dipotong sedikit.
5. Dasbor perlu dompet modern yang bisa digunakan dan sistem widget yang sudah dirintis. Jangan memaksakan satu susunan. Jangan biarkan kartu kiri, kanan atau atas terpotong. Latar harus mencapai area bilah status Android.
6. Karakter visual yang diminta adalah premium, dominan hitam, menyenangkan, hidup, cahaya opsional dan warna terbatas. Tolak kesan glamor, pucat, lampu neon futuristis dan banyak warna yang bersaing. Kritik terakhir menolak jingga. Coba putih atau biru. Kedua varian di atas menunggu penilaian pemilik.

## Kritik saya terhadap pekerjaan saya sendiri

| Prioritas | Bukti dan kelemahan                                                                                                                                                                                                                                                                                                                          | Eksperimen dan ukuran keberhasilan                                                                                                                                                                                                      |
| --------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1         | [Kartu tertutup](layar/putih.png) memisahkan nama rekening dari label saldo gabungan hanya dengan bibir dompet. Pengguna bisa mengira total itu milik Saku. Saat [diangkat](layar/angkat.png), teks rekening muncul lagi di kantong. Kartu samping tampak sebagai bidang anonim.                                                             | Uji penempatan saldo rekening di permukaan kartu dan total di kantong. Minta orang menyebut kedua angka, lalu pindah kartu dan tunjuk angka yang tetap. Periksa juga satu rekening, nama panjang dan privasi.                           |
| 2         | [Layar kecil](layar/sempit.png) hampir habis untuk dompet dan dua grafik. Rel menutupi sebagian area berikutnya pada posisi awal. [Pada layar biasa](layar/putih.png), tulisan yang lewat di sela rel dan tombol tambah masih terlihat.                                                                                                      | Uji hierarki lebih ringkas untuk layar pendek. Ukur berapa langkah ke transaksi terakhir, pastikan baris terbawah bisa digulir melewati rel. Jangan menggeser posisi rel yang sudah diputuskan.                                         |
| 3         | [Setengah lingkaran](layar/putih.png) lebih menonjol daripada uang masuk dan keluar. Nama kategori dan angka belum eksplisit menyatakan bahwa itu porsi terbesar. [Titik tren](layar/biru.png) belum memiliki penanda bulan visual. [Grafik balik](layar/desember.png) dalam monokrom mengandalkan terang gelap untuk membedakan dua batang. | Bandingkan dengan penamaan kategori yang langsung menyebut hubungan bagian dan total. Coba penanda awal dan akhir, serta beda pola batang. Uji apakah orang bisa menunjuk bulan defisit dan memahami penyebut persentase tanpa diajari. |
| 4         | [Editor](layar/susun.png) masih mengulang nama di pratinjau dan kontrol, dengan banyak panah. [Sesudah diubah](layar/hasil.png), setiap widget lebar penuh memakan banyak tinggi. Belum ada seret langsung.                                                                                                                                  | Uji manipulasi di pratinjau dengan tombol aksesibel sebagai jalur setara. Pertahankan batal dan simpan. Periksa jumlah langkah saat dompet dipindah dari awal ke akhir, termasuk saat 11 widget aktif.                                  |
| 5         | [Akun](layar/akun.png) memakai motif depan yang sama untuk tiap rekening. Pergantian materi dan label saat kartu bertukar sisi masih terlihat. Gerak pada [isian](layar/isian.png) dan [tinjauan](layar/periksa.png) perlu diuji bersama keyboard. Oyen tetap menjadi satu-satunya warna kuat pada mode putih.                               | Nilai apakah identitas tiap rekening dapat dikenali tanpa menambah banyak warna. Tinjau gerak secara lambat lalu ukuran nyata. Hindari memberi makna bank atau penerbit yang tidak ada. Pastikan Oyen tidak mengambil fokus angka.      |

Saya terlalu lama mengubah permukaan dan warna sebelum mengecek hierarki dan batas objek saat bergerak. Saya sempat menganggap riset komponen sudah cukup menjawab persoalan desain. Beberapa putaran menghasilkan ornamen yang tidak menjelaskan data. Perbaikan geometri, aksesibilitas dan tes tidak memberi saya dasar untuk menyatakan pemilik sudah puas.

## Percobaan lama untuk pembanding

Ini hasil render LAJUR yang sudah ditinggalkan. Nama file arsip menunjukkan urutan kerja lama. Acuan terbaru ada di folder [layar](layar/).

| Bentuk lama                                          | Apa yang meleset                                                                        |
| ---------------------------------------------------- | --------------------------------------------------------------------------------------- |
| [Danau dan senja](arsip/album.png)                   | Ilustrasi mengambil tempat dompet. Sisa aset pada layar masuk perlu ditinjau terpisah.  |
| [Gelombang dan panel](arsip/glass.png)               | Cahaya dan lekukan tidak menjelaskan tindakan atau nilai.                               |
| [Bento warna-warni](arsip/bento.png)                 | Saldo besar dan blok warna berebut perhatian.                                           |
| [Kobalt](arsip/metal.png)                            | Material dan cahaya terlalu futuristis. Kartu melampaui batas.                          |
| [Jingga sebelum geometri diperbaiki](arsip/warm.png) | Kartu kiri dan kanan terpotong. Pengujian diam melewatkan masalah ketika kartu diseret. |
| [Jingga setelah perbaikan](arsip/latest.png)         | Kartu sudah lebih utuh. Aksen masih ditolak.                                            |

## Rute inspeksi

- [Pengaturan](layar/pengaturan.png) → Aksen Dasbor dan [cahaya mati](layar/tanpa-cahaya.png). Periksa juga [privasi](layar/privasi.png) dan [privasi tanpa dompet](layar/tanpa-dompet.png).
- [Angkat](layar/angkat.png) → [geser](layar/geser.png) → [Akun](layar/akun.png). Pilihan kartu tidak mengganti rekening sumber transaksi.
- [Susun](layar/susun.png) → [lebarkan](layar/lebar.png) → [simpan](layar/hasil.png) → [kekayaan bersih](layar/kekayaan.png).
- [Analisis](layar/analisis.png) → [Transportasi 34%](layar/sorot.png). Bandingkan [Juli](layar/juli.png), [Desember](layar/desember.png) dan [enam bulan pada layar sempit](layar/sempit-tren.png).
- [Isian](layar/isian.png) → [periksa](layar/periksa.png). Periksa juga [nominal panjang](layar/nominal.png), [jurnal](layar/jurnal.png) dan [detail](layar/detail.png).

## Batas bukti dan implementasi

- Komponen utama berada di `apps/mobile/src`. Mulai dari `ui.tsx`, `app/index.tsx`, `views.tsx`, `balance-pocket.tsx`, `deck.ts`, `wallet.tsx`, `widgets.ts`, `widget-editor.tsx`, `navigation.tsx`, `forms.tsx`, `ledger-edge.tsx` dan `cash-flow.tsx`. Lihat adaptasi MIT di `kinetik.ts` dan `kinetik-ledger.tsx`. Aset Blender dibuat dengan `apps/mobile/tools/folio.py`.
- Ada 11 widget pada buku server dan 7 pada buku perangkat. Sepuluh ID cocok dengan katalog Kotlin dan satu khusus tren. Delapan ID Kotlin yang belum tersedia adalah spending-pace, tag-analysis, category-spending-tracker, taxes, credit-utilization, trackers, goals dan fire-progress. Susunan berlaku per buku pada perangkat. Aksen dan cahaya berlaku per perangkat. Web uji hanya memakai memori. Warna kucing, studio, status kesalahan, dan sebagian kontrol sistem tidak mengikuti aksen Dasbor. Sakelar di Chromium tetap berwarna hijau pada [layar Pengaturan](layar/pengaturan.png). Periksa juga kontras dan pilihan warna pada Android.
- Tanpa KVM, layanan sistem emulator gagal saat instalasi. Posisi bilah status, takik, keyboard, Back, haptik, TalkBack, penyimpanan sesudah proses ditutup, biaya blur dan target 120 Hz belum terbukti pada Moto G45. Pengujian geometri hanya mencakup batas jendela aplikasi.
- Referensi pemilik dari percakapan dicatat sebagai arahan. Gambar desain pihak lain, APK privat, data riil dan rahasia tidak disalin. Meowny ditinjau lewat unggahan dan materi publik. Sebagian situs tidak tersedia penuh. Panduan Impeccable digunakan dari materi yang dapat dibaca. Jangan menganggap semua pustaka dipasang atau semua APK pernah dijalankan.
