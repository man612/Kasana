# Lajur. · Lembar keputusan visual

Riset untuk pemilik · 29 Desember 2026 WIB · Belum mengubah desain

## Siapa mengerjakan apa

- Tim integrasi sedang menghubungkan aturan yang tersebar sambil menjaga tampilan lama. Gunakan hasil akhir dan commit tim tersebut sebagai titik awal penilaian berikutnya. Perbandingan 215 gambar yang disebut dalam screenshot adalah laporan sementara dari tim itu.
- Riset ini menyusun pilihan visual dan pertanyaan pengujian. Tidak ada perubahan pada Kasana, Lajur Motion, setelan Android, skill atau plugin. Buka Riset-Lajur.html untuk simulasi dan daftar rujukan. Halaman ini bisa dibuka offline dengan JavaScript aktif.
- pemilik memilih berdasarkan layar yang bisa digunakan. Keputusan boleh mempertahankan versi sekarang. Di aplikasi baru, ambil pola yang lolos di lebih dari satu konteks. Nama merek, data keuangan, dan kebijakan akses tetap milik produk.

## Prioritas saya

1. Mulai dari Jurnal yang berisi banyak baris. Pertahankan SansSerif sistem, digit tabular dan warna yang sudah ada. Coba minimum 64 dp lalu 60 dan 68 dp. Dalam ruang daftar 600 dp tanpa header atau pembatas, batas teoritisnya 9, 10 dan 8 baris utuh. Manfaat nyata bergantung pada isi yang membungkus.
2. Pindah ke baris rekening dengan nama panjang dan saldo besar. Jika nama terjepit, ukur ulang dan susun nominal di bawah nama. Jika lebar penuh tetap tidak cukup, uji tampilan rincian yang dapat membaca nilai lengkap dan sediakan satu representasi aksesibel. Jangan menyamarkan nilai dengan tiga titik atau pembulatan.
3. Coba kolom pencarian sebelum dan sesudah fokus. Periksa tinggi, leading icon, clear, error, IME, urutan fokus dan tepi saat fokus. Sentuhan batal tidak boleh memicu tindakan.
4. Setelah struktur terbukti, baru bandingkan font bila font bawaan memiliki kekurangan spesifik. Gunakan teks sama, bobot optis sebanding, satu perubahan per sesi. Inter hanya kandidat.
5. Motion masuk terakhir untuk penilaian visual. Respons tekan, batal dan aksi yang benar tetap wajib sejak awal. Hilangkan gerak yang tidak menjelaskan sebab, posisi atau status.

## Percobaan 10 menit tanpa data pribadi

Gunakan label A dan B, sembunyikan nama gaya. Selang-seling urutan pilihan agar hasil tidak selalu condong ke versi pertama. Hindari menghafal posisi transaksi dengan daftar sintetis yang nilainya setara tingkat kesulitannya. Pilihan satu orang merekam selera pemilik, belum mewakili semua pengguna.

| Tugas | Batas kelulusan |
| --- | --- |
| Temukan belanja Rp245.000 dan bandingkan dengan Rp254.000 | Tidak ada salah baca atau salah pilih |
| Bedakan transfer internal, uang keluar dan refund | Tanda dan teks bermakna tanpa warna |
| Buka rekening dengan nama dua baris dan saldo negatif | Nilai, tanda, judul dan aksi terjangkau |
| Buka lalu batalkan pilihan di Jurnal | Tidak masuk detail atau melakukan aksi ganda |
| Fokuskan pencarian, ketik, hapus dan tutup keyboard | Isi, fokus dan tombol tetap konsisten |
| Sembunyikan nominal ketika bergerak | Nilai hilang dari tampilan dan semantik, termasuk frame transisi |

### Catat satu baris setiap pasangan

| Revisi & skenario | Perangkat, lebar, font, tema | Variabel A/B | Salah baca, salah tap | Waktu & kenyamanan | Pilih & alasan | Bukti |
| --- | --- | --- | --- | --- | --- | --- |
| Belum diuji | — | — | — | — | — | — |

Hentikan kandidat yang mengubah nilai uang, mengungkap informasi privat, menyebabkan salah aksi, atau kehilangan akses. Jika sama-sama lolos, prioritaskan keterbacaan, kemudahan menyelesaikan tugas, lalu karakter visual. Simpan alasan dan contoh yang ditolak agar AI berikutnya tidak mengulang eksperimen yang sama.

## Alat yang realistis

- Saat ini cukup ADB, Design Lab, tes Compose dan Robolectric yang sudah tersedia di proyek atau PC. Bandingkan kedua hasil di mesin dengan konfigurasi tetap. Jangan menambah alat duplikat sebelum menyamakan daftar alat dengan tim integrasi.
- Jika diperlukan sesudah integrasi, pertimbangkan Android CLI dan panduan resmi testing-setup, adaptive, jetpack-compose-performance satu per satu. Pastikan versi dan lingkup agen. Lajur-ui-impact dan lajur-motion-engineering dilaporkan dipakai tim sebelah. Ketersediaan di akun lain tidak berarti aktif di sini.
- Tunda Figma MCP sampai ada sumber desain Figma yang benar-benar dipakai. Tunda Context7 sampai pencarian dokumentasi lintas versi berulang. Tunda perpindahan library hingga ada kekurangan yang dapat ditunjukkan dalam uji.
- Tidak perlu mencolok ulang Moto selama ADB tetap menunjukkan satu perangkat authorized. Cek preferensi 0,85 untuk huruf dan 0,5× untuk animator bersama sampel standar di emulator. Jangan mengubah setelan harian hanya untuk membuat screenshot terlihat bagus.

## Untuk dibagikan ke tim integrasi

Teruskan pemusatan tanpa mengubah visual. Saat selesai, sertakan SHA acuan dan akhir, konfigurasi render, bagian yang belum terhubung, hasil pembandingan terakhir, serta pengecualian yang memang disengaja. Konfirmasikan apakah latar dan garis fokus TextEntry mengikuti radius yang sama, apakah Label masih melakukan remap ukuran, dan apakah ada jalur nominal yang memakai ellipsis. Itu pertanyaan verifikasi dari snapshot berbeda, bukan permintaan untuk langsung mengubah tampilan.

## Lingkup dan metode

Kasana 51eab03f4, Lajur Motion f9fc698. Daftar keluarga diambil dari docs/design-system/components.md, skenario diturunkan dari ID dan suffix. Analogi Motion adalah kurasi untuk perbandingan saja. Inventaris menggunakan pencarian teks sederhana pada source Kotlin setelah menghapus komentar. Angka dapat memasukkan definisi, geometri lokal dan string. Tidak ada kesimpulan cakupan berdasarkan jumlah literal.

Kontras solid menggunakan luminans relatif sRGB sesuai WCAG, dua tema, tujuh jenis tinta pada lima permukaan, tiga selectionInk pada aksen dan satu actionText pada text per tema. Simulasi opacity menggunakan pencampuran kanal sRGB 8-bit yang dibulatkan kemudian dihitung luminansnya. Minta verifikasi render aktual untuk kasus transparan. Rujukan eksternal dan batas tiap rekomendasi ada di sumber.md.
