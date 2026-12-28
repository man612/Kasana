# Lajur. Android · Rencana tujuh tahap

**[CP47 · Pilot Investasi](CP47.md)** mencakup [galeri perbandingan](galeri/CP47.pdf), APK Profile G45, kode dan bukti pengujian host pada `52b347ff7`. Coba lewat Jelajahi data contoh → Menu → Investasi → Saham Indonesia. Pengukuran di Moto G45 dan penilaian pemilik masih terbuka. Tahan perluasan desain ke fitur lain sampai pilot ditinjau.

**[CP46 · UX Architecture Reset](CP46.md)** berlaku setelah CP45. Mandat revisi final membolehkan perbaikan pada semua menu, dengan prioritas Akun dan Aktivitas/Jurnal. Gunakan tangkapan layar untuk menilai kemunduran. Pertahankan Living Ledger, palet, kaca, privasi dan integritas keuangan. Minta persetujuan desain hanya untuk perubahan arah fundamental. Catatan penguncian visual lama adalah riwayat.

**Implementasi tahap 1–7 mencapai [CP44](CP44.md). [CP45](CP45.md) menindaklanjuti koreksi garis kaca navigasi. Verifikasi di Moto G45 dan penerimaan pemilik masih terbuka.** Dasar kerja adalah CP34 lokal pada cabang `lajur/motion-g45`. Penomoran tahap menyatakan urutan kerja. CP menandai versi kecil yang bisa diperiksa. Target satu turn per tahap. Beberapa CP dalam satu tahap merupakan urutan kerja internal. Lihat [catatan CP35](CP35.md) dan [hasil CP36–38](CP38.md).

## Yang dipertahankan

- Gunakan empat halaman depan dan Tambah transaksi sebagai contoh ritme, posisi judul, ruang kosong dan hierarki. Pertahankan komposisi Dasbor dan hero Akun. Bandingkan tangkapan sebelum dan sesudah setiap perubahan bersama.
- Lanjutkan hasil CP24–28 dan CP29–34. Periksa ulang masalah pada versi berjalan sebelum memperbaikinya. Contohnya, sakelar aksen, warna dompet, pilihan Analisis, pemisahan pemilih rekening dan perbaikan Tren sudah punya implementasi.
- Fokus pada urutan keputusan pengguna. Dalam sekali pandang pengguna perlu tahu apa yang dilihat, angka itu untuk kapan, apa yang dipilih, apa akibat menekan tombol dan bagaimana kembali. Hindari dua tombol untuk akibat yang sama.
- Pertahankan aturan buku, transfer, pembulatan, koreksi, privasi, akses, ekspor, dan pemisahan data contoh. Gunakan komponen pada sistem desain aktif. Perubahan kontrak visual tetap mengikuti keputusan pemilik.

## 1 · Dasar tampilan dan interaksi — implementasi CP35–38, menunggu verifikasi perangkat

| Versi                         | Yang dikerjakan                                                                                                                                                                                                                                                                                   | Syarat pemeriksaan                                                                                                                                                                                   |
| ----------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| CP35 · Peta dan laboratorium  | Petakan pemakaian komponen. Siapkan enam contoh interaktif dari kode aplikasi. Pisahkan pengaturan contoh dari kalibrasi.                                                                                                                                                                         | Pindah tema, besar teks, gerak, pilih dan batal, salah nominal, sembunyikan, konfirmasi, pulihkan, jelajahi grafik. Buku tetap sama. Catat hasil perangkat terpisah.                                 |
| CP36 · Kaca dan keterbacaan   | Bandingkan bilah pasif di atas hitam, transaksi dan ikon terang. Telusuri sumber warna abu-abu di tepi atas dan bawah, pantulan diam, bayangan, urutan lapis dan pemotongan. Cek Kaca, Air, Solid. Samakan pemilih bulan header dengan dua ikon di sebelahnya. Bandingkan mode kartu dan Urutkan. | Pada ponsel, ikon pasif terbaca dan latar terlihat, pilihan aktif jelas, tak ada pita ganda. Nominal terlindungi. Uji gelap, terang, mode ringan, jarak, judul panjang, skala huruf dan kontras.     |
| CP37 · Arti kontrol dan panel | Bedakan tombol, tab, filter, pilihan tunggal, centang jamak, sakelar, penyingkap rincian dan pemilih. Panah bulan pada dialog mengikuti pemilih tanggal. Gunakan gaya Filter Jurnal untuk Cari, Pilih, Ekspor dan × penghapus isian. Pisahkan × penutup panel.                                    | Satu tindakan utama per langkah. Tak ada tombol menutup baris, konfirmasi ganda, daftar bersarang atau isian hilang saat batal. Cek fokus papan ketik, label pembaca layar dan area sentuh.          |
| CP38 · Gerak dan performa     | Bandingkan diam, tekan, batal geser, pindah cepat, perubahan isi, buka ulang, privasi dan kurangi gerak. Rekam jalur G45 yang sama dengan pembanding.                                                                                                                                             | Angka yang sama tetap diam. Gerak mengikuti sentuhan dan berhenti setelah selesai. Periksa distribusi waktu bingkai, tersendat dan suhu per jalur. Simpan bukti perangkat atau tandai belum terukur. |

**Cara memilih pola.** Bila hasil langsung berubah, tampilkan filter dan jumlah hasil. Saat memilih satu nilai dari beberapa nilai pendek, gunakan pilihan tunggal. Untuk banyak nilai independen, pakai centang dan sebut jumlah pilihan. Sakelar mengubah kondisi langsung. Panah ke bawah membuka informasi singkat. Panah ke kanan membawa ke langkah dengan judul dan Kembali. Untuk daftar panjang, pencarian atau penyuntingan, ganti isi panel dengan langkah tersendiri. Kembali dan Batal mengembalikan draf. Label tombol akhir menyebut objek atau dampak.

## 2 · Akun dan dompet — implementasi CP39, menunggu verifikasi perangkat

1. Dari daftar atau kartu, buka detail akun. Tampilkan saldo, periode, tindakan transaksi, riwayat dan Kelola menurut prioritas. Pastikan gulir vertikal tidak mengembangkan komposisi saldo. Uji tekan, geser sengaja, gerak diagonal dan batal.
2. Di Ubah akun, periksa nama, jenis, saldo awal, logo, warna, motif, grup, arsip dan hapus. Pisahkan pencarian bank atau dompet dari pemilihan desain. Perlihatkan beda Otomatis dan pilihan manual, misalnya DANA. Periksa satu motif, jumlah ganjil dan banyak hasil.
3. Uji batal dari pencarian, kembali ke nama yang belum disimpan, ganti logo, batalkan keseluruhan serta simpan sekali. Periksa perubahan dalam daftar dan kartu. Pastikan warna dompet dan tekstur tetap terbaca saat nominal disembunyikan.

**Selesai bila** pilihan lama tak berubah saat batal, DANA otomatis tidak terlihat seperti dua pilihan aktif, dan pengguna dapat membuka riwayat serta mengubah akun tanpa tersesat.

## 3 · Jurnal dan transaksi — implementasi [CP40](CP40.md), menunggu verifikasi perangkat

1. Periksa ringkasan periode, indikator bulat, area sentuh, filter, cari, pilihan tersimpan, ekspor dan mode Pilih. Tunjukkan periode, cakupan hasil dan cara kembali ke semua transaksi.
2. Telusuri setiap tindakan detail pemasukan, pengeluaran, transfer, pengembalian, pecahan, grup, lampiran dan tautan. Pisahkan membaca bukti, mencatat, mengubah dan menghapus. Jelaskan konsekuensi terhadap pasangan transfer.
3. Uji pilih banyak → total per rekening → perubahan tag, akun, kategori atau tanggal → pratinjau → batal atau terapkan. Tunjukkan pengecualian, jumlah terdampak dan alasan yang tidak bisa diubah. Pertahankan pilihan saat kembali. Cek Tambah transaksi sebagai pembanding, termasuk nominal tanpa blok warna.

**Selesai bila** total terfilter sesuai rincian, pilihan jamak tetap ada saat mundur, dan satu persetujuan menghasilkan satu perubahan yang diharapkan.

## 4 · Jadwal, anggaran dan rencana — implementasi [CP41](CP41.md), menunggu verifikasi perangkat

1. Mulai dari apa yang jatuh tempo, tanggal, sumber uang dan jumlah. Bedakan rencana, sudah dibayar, dicocokkan, dilewati, ditunda dan dihentikan. Pisahkan tindakan kejadian ini dari perubahan seluruh jadwal.
2. Telusuri pengulangan harian sampai tahunan, akhir bulan pendek, tanggal lewat, nilai belum pasti, tagihan rutin, utang dan cicilan. Coba cocokkan catatan yang sudah ada tanpa mencatat dua kali.
3. Untuk saldo negatif setelah rencana, tampilkan rekening, tanggal pertama kekurangan, besar kekurangan dan penyebab. Buka rincian dengan satu langkah. Uji simulasi perubahan tanggal atau nominal sebelum menyimpan. Periksa anggaran, pelacak, tujuan dan aturan kategori atau tag.

**Selesai bila** prediksi terpisah dari uang yang sudah berpindah, tanggal konsisten dengan agenda dan pengguna tahu cara menutup kekurangan.

## 5 · Analisis dan laporan — implementasi [CP42](CP42.md), menunggu verifikasi perangkat

1. Pertahankan halaman depan. Uji perpindahan tampilan ringkasan, periode, arti indikator, keadaan tanpa data dan riwayat pilihan. Periksa jalur Pengeluaran dari proporsi ke nominal kategori, perubahan dibanding periode lalu dan transaksi.
2. Di Arus kas, mulai dengan masuk, keluar dan selisih bersih. Pisahkan periode, ukuran, pengelompokan dan filter. Tampilkan pilihan aktif, reset dan angka dasar. Periksa pengembalian dan transfer agar pembaca tidak menghitung dua kali.
3. Di Tren saldo, periksa geser titik, langkah sebelumnya dan berikutnya, terendah, tertinggi serta pilihan harian. Cocokkan tanggal, saldo, selisih dan daftar transaksi. Uji apakah satu tombol Lihat transaksi cukup jelas dan tidak muncul lagi di tengah daftar. Bedakan aktual dan perkiraan.
4. Telusuri semua laporan dan ekspor dari direktori, termasuk perubahan periode dan kembali dari jurnal. Uji satu titik, rentang datar, angka negatif, celah tanggal dan angka panjang.

**Selesai bila** setiap grafik memiliki arti, satuan, waktu, angka yang bisa dibaca tanpa menyeret jari dan jalur ke asal data bila tersedia.

## 6 · Investasi dan bebas finansial — implementasi [CP43](CP43.md), menunggu verifikasi perangkat

1. Ikuti aset dari ringkasan portofolio ke rincian saham, jumlah unit, modal, nilai terkini, perubahan, harga terakhir, pembelian dan penjualan. Tandai sumber harga dan tanggal. Uji impor kosong, duplikat dan harga hilang.
2. Di kalkulator, pisahkan modal awal, setoran, jangka waktu, imbal hasil dan asumsi tambahan. Jelaskan isi Atur dengan satuan. Bandingkan total disetor dengan estimasi pertumbuhan di tahun yang dipilih. Coba nol, rugi, nominal besar, reset dan batal.
3. Di Bebas finansial, dahulukan biaya hidup, dana kini, target, kekurangan dan estimasi waktu. Jelaskan skenario Hemat, Reguler dan Leluasa dengan angka bulanan. Jelaskan risiko perubahan asumsi dan target yang tidak tercapai. Tandai simulasi sebagai estimasi.
4. Pastikan buku contoh mencakup aset, harga, transaksi, pendapatan, cicilan dan skenario yang saling cocok. Pertahankan pengujian kosong dengan buku terpisah. Jangan memasukkan contoh ke buku pribadi.

**Selesai bila** pengguna bisa menjawab berapa modalnya, berapa hasil perkiraan, apa asumsi terbesar dan apakah ada uang sungguhan yang berpindah.

## 7 · Pengaturan, menu lain dan pemeriksaan akhir — [hasil CP44](CP44.md)

1. Ikuti seluruh direktori hingga detail terakhir. Termasuk tampilan, bahasa, aksesibilitas, privasi, keamanan, perangkat, akses buku, data, impor, ekspor, sampah, pemulihan transaksi, kendaraan, kategori, tag, penerima, templat, bantuan dan fitur terbatas yang masih aktif.
2. Periksa perubahan tema, warna aksen Pengeluaran dan Tagihan rutin, warna kulit dompet beserta tekstur, persistensi pilihan, dan pembatalan. Pisahkan tindakan berisiko serta jelaskan dampak dan langkah pemulihan yang tersedia.
3. Cocokkan kembali seluruh 369 entri historis dengan rute aktif dan semua aksi baru. Untuk setiap entri catat titik masuk, aksi, hasil, jalan kembali, bukti dan batasnya. Perlakukan fitur yang sudah dikeluarkan sesuai kebijakan repositori.
4. Jalankan rangkaian regresi akhir dan uji perangkat. Bandingkan titik awal dan akhir pada kumpulan data yang sama. Pisahkan temuan belum ditangani, keterbatasan pengujian, keputusan pemilik dan hasil yang sudah diverifikasi.

**Selesai bila** setiap entri memiliki status berbukti dan semua masalah yang memblokir penggunaan atau integritas buku sudah diselesaikan.

## Cara menutup setiap pekerjaan kecil

- Catat versi sumber, rute dan masalah konkret. Periksa kondisi berisi, kosong, memuat, gagal, belum valid, nonaktif, menyimpan, berhasil, batal, tersembunyi dan dibuka kembali sesuai relevansi.
- Utamakan ukuran teks 100% pada 360 dan 390 dp, Indonesia dan Inggris, gelap dan terang. Periksa 320 dp atau huruf 150% seperlunya untuk risiko keterbacaan, nominal dan kontrol tertutup. Uji ketukan, fokus, gulir, papan ketik, Kembali Android, pembaca layar dan gerak minimal. Sasaran sentuh minimal 48 dp. Periksa interaksi bertumpuk secara visual dan melalui batas elemen.
- Periksa bahwa data dan filter sesudah tindakan sesuai maksud. Catat lokasi komponen, perubahan bersama dan halaman yang perlu diuji ulang. Simpan hasil gagal yang belum terselesaikan.
- Serahkan APK uji terpisah, bukti layar, hasil tes, batas verifikasi, sumber dan langkah berikutnya. Hasil komputer, hasil Moto G45 dan persetujuan pemilik dicatat terpisah. Jangan menganggap satu angka cakupan menjamin mutu visual.
