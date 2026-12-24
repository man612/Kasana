# Menjaga kelancaran saat menambah fitur Android

[Hasil lengkap](Profile-120.md) · [Alat pengukuran](../../../../../../../scripts/lab/native-preview/g45/README.md) · [Kontrak gerak](../../../../../../design-system/motion.md)

Lihat [perubahan gerak dan pengujian Motion 3](../motion/README.md) untuk build terbaru. Jadikan versi C acuan sementara untuk pembukaan menu dan versi B untuk urutan sentuh lengkap. Pertahankan durasi, kurva, efek kaca, resolusi gambar, warna, ukuran target dan gestur. Target desain tetap minimal 99% frame memenuhi tenggat di jalur utama. Pada 120 Hz satu interval sekitar 8,33 ms. Proporsi interval 7,7–9 ms berbeda dari rasio memenuhi tenggat. Keduanya perlu dicatat.

| Acuan sintetis | Interval dekat 120 FPS | Frame lewat tenggat |
| --- | ---: | ---: |
| B, 24 perpindahan tab dengan ketukan | 984/1.035 | 55/1.155 |
| B, 16 geseran | 1.390/1.460 | 58/1.540 |
| C, 44 pembukaan otomatis | 1.680/1.826 | 114/1.870 |
| C, 44 pemulihan Dasbor | 742/904 | 136/952 |

Menu, Venture, kembali ke Dasbor serta frame pertama Akun dan Jurnal tetap perlu perhatian. Tidak ada bukti FPS yang cukup untuk Panduan, Notifikasi atau Semua pengaturan. Gunakan waktu hingga tampilan pertama untuk tindakan yang terlalu singkat.

## Sebelum menggabungkan perubahan

1. Petakan menu baru, cara masuk dan kembali, termasuk pintasan, akses beta dan mode privat. Gunakan jalur komponen bersama. Pertahankan daftar lazy, kunci item stabil dan contentType. Ukur tinggi intrinsik hanya jika baris perlu menyamakan tinggi antarkolom.
2. Jangan hitung saldo, indeks pencarian, pengurutan, decode gambar, kompilasi shader atau I/O pada setiap frame. Persiapkan kerja berat di luar jalur gambar, sesuai revisi dan pembatalan. Simpan hanya aset kemasan di cache tekstur terbatas. Jangan simpan snapshot nominal atau tampilan keuangan keluar.
3. Gunakan jam gerak bersama dan baca progres pada tahap gambar atau layer. Hindari blur atau timer per baris. Lensa memakai sumber saudara yang aman. Pertahankan penghemat daya, preferensi refresh jendela, gerak terbatas serta perlindungan saat privasi aktif.
4. Bandingkan render terang dan gelap, layar sempit, teks besar, tekan lalu batal, perpindahan cepat, scroll, kembali dan kondisi kosong. Tambahkan tes pada fitur yang berubah. Jangan menimpa acuan agar tes lulus.
5. Jalankan pemeriksaan di bawah. Untuk klaim kinerja, simpan bukti Profile perangkat pada skenario yang terpengaruh. Jika belum diuji, tulis cakupan yang belum terukur. Tidak perlu mengulang seluruh riset ketika mengerjakan tugas lain.

## Perubahan kontrol dan gestur

Saat menyunting layar, uji ketukan yang berubah arah sebelum gerak sebelumnya selesai. Untuk pilihan independen, periksa status aktif dan nonaktif. Untuk pilihan tunggal, cocokkan posisi penanda dengan teks pada skala huruf besar. Pertahankan arah guliran dan posisi daftar ketika berpindah antara Jurnal dan Aktivitas. Ketika menyembunyikan saldo, periksa semantik selama transisi dan saat interaksi dibatalkan.

Untuk perubahan dompet atau formulir, jalankan [uji sentuh G45](../../../../../../../scripts/lab/native-preview/g45/README.md) dalam mode `actions`. Bandingkan tarikan, penyusunan ulang, perubahan privasi dan perpindahan jenis transaksi secara terpisah. CSV acuan awal belum memiliki jalur ini. Catat VSync dan waktu presentasi agar pergantian mode layar tidak terbaca sebagai frame aplikasi yang hilang.

Pemeriksa statis kini menandai pemanggilan langsung seperti `.clickable` dan `.selectable` di luar jalur khusus area penutup dan dok. Pemeriksa hanya mendeteksi pola tertentu. Tinjau pula pengendali pointer, gestur bersarang, fokus keyboard dan pembatalan.

## Pemeriksaan lokal dan CI

Dari root repo dengan Python 3.11 atau lebih baru, jalankan pemeriksaan tanpa HP.

```sh
python3 -B scripts/design-system/check.py
python3 -B scripts/lab/native-preview/g45/test-check-pacing.py
python3 -B scripts/lab/native-preview/g45/check-pacing.py
```

Workflow android-pacing.yml menjalankan pemeriksaan offline pada push dan PR yang menyentuh jalur terkait. Ia memeriksa integritas CSV acuan, beberapa pola kode penting dan perubahan daftar FeatureRoute serta ReportKind. Ia memberi peringatan untuk tujuan beta baru. Ini pemeriksaan teks terbatas. Refaktor yang setara perlu memperbarui pemeriksaan dan tesnya. Tanpa CSV kandidat, hasil hanya mencakup pemeriksaan offline. Tidak ada pemasangan aplikasi atau perubahan pengaturan HP oleh CI.

Untuk menguji CSV baru, gunakan metode dan skenario yang sebanding. Pisahkan opsi jika hanya satu metode yang diukur.

```sh
python3 -B scripts/lab/native-preview/g45/check-pacing.py --menu hasil-menu.csv --taps hasil-sentuh.csv
```

Opsi kedua untuk CI adalah menaruh CSV sintetis yang sedang ditinjau dalam subfolder `candidates/` di sebelah dokumen ini dengan akhiran `-menu.csv` atau `-taps.csv`. Arsipkan di luar subfolder tersebut seusai tinjauan. Jangan simpan data nyata. Catat SHA sumber dan APK, mode Profile R8, layar, skala gerak, dataset, status termal, metode serta apakah proses baru. Alat tidak bisa memastikan asal CSV dari isinya.

- Kiriman menu harus mencakup pembukaan dan pemulihan setiap tujuan baru. Pertahankan urutan dan identitas tujuan acuan. Untuk menambah rute, periksa filter beta, tujuan aktual dan penanda penutupan di ProfileSweep. Pengukur arsip dibatasi pada dua APK dan 100 skenario. Untuk build baru, verifikasi dan daftarkan SHA secara eksplisit, sesuaikan jumlah penanda dan tesnya bila cakupan berubah. Setiap tujuan baru lazimnya menambah dua baris. Uji alur turunan atau panel baru yang tidak terdaftar secara terpisah.
- Ambang berikut adalah sinyal investigasi awal yang dipilih untuk proyek ini. Per kelompok lama, tandai penurunan proporsi interval dekat 120 FPS minimal 3 poin persentase, atau kenaikan rasio terlambat maupun di atas 50 ms minimal 2 poin. Jumlahkan pembilang dan penyebut per kelompok.
- Per skenario, tandai penurunan minimal 15 poin pada interval, kenaikan 10 poin keterlambatan atau frame di atas 50 ms, lonjakan puncak UI minimal 25 ms, atau sisa sampel interval di bawah 70% acuan. Untuk tujuan baru, tandai lebih dari 1% frame terlambat. CSV tidak lengkap, duplikat dan penyebut nol memerlukan pemeriksaan.
- Saat ada peringatan, ulangi bagian terkait pada kondisi sebanding, pisahkan pembukaan pertama dari pengulangan dan lihat frame pertama serta trace jika tersedia. Satu lintasan belum membuktikan sebab. Jangan mengorbankan animasi untuk membuat angka terlihat baik.
