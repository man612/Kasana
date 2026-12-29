# Lajur Studio 0.5 · Susunan dan komponen

Rancangan kerja untuk Kasana. Tangkapan contoh di paket rilis berasal dari Compose dengan data fiktif. Ukuran berikut adalah acuan saat tema bawaan aktif. Nilai yang terhubung mengikuti pengaturan host.

## Keputusan per layar

| Layar | Pertanyaan utama | Urutan baca dan aksi | Perilaku yang wajib dipertahankan |
|---|---|---|---|
| Dasbor | Uangku masih berapa dan apa yang segera jatuh tempo? | Saldo dan tren, pengeluaran dan tagihan, transaksi terakhir | Geser tren untuk tanggal. Ketuk pengeluaran ke Analisis. Tagihan mendatang belum mengurangi saldo. |
| Akun | Uang ini ada di rekening mana? | Kartu dan saldo, arus masuk dan keluar, target, riwayat | Geser kiri atau kanan untuk akun. Ketuk muka kartu untuk koleksi. Pertahankan pilihan kartu Kasana saat integrasi. |
| Jurnal | Mana transaksi yang kucari? | Rekening, pencarian, periode dan jenis, jumlah dan neto, kelompok tanggal | Nama dan jumlah tetap paling jelas. Tampilkan rekening dan waktu sebagai konteks. Pertahankan filter ketika detail ditutup. |
| Analisis | Berubah berapa dan karena apa? | Rekening, metrik, grafik dan selisih, kategori, transaksi penyusun | Bandingkan rentang tanggal yang sama. Pilih kategori untuk menelusuri ke Jurnal. Kembali memulihkan periode. Sertakan label dan nilai di luar grafik. |
| Tambah | Berapa nominalnya dan dari mana? | Jenis, nominal, waktu, rekening, isian kontekstual, catatan, simpan | Transfer mengganti kategori dengan rekening tujuan. Utamakan susunan editor produksi, keyboard, validasi dan draf Kasana. |

## Aturan dasar

- Gunakan jarak 4 dp untuk keterangan, 8 dp untuk elemen yang berkaitan, 12 dp antaritem, 16 dp tepi layar, 24 dp antarbagian. Ambil nilai dari UiSpacing. Sasaran sentuh minimal 48 dp. Radius dasar kartu 24 dp, input 16 dp, tombol 18 dp. Baris standar 64 dp.
- Gunakan Plus Jakarta Sans atau font sistem. Acuan ukuran dan tinggi baris dalam sp adalah 36/44 untuk saldo, 20/27 judul, 17/24 subjudul, 15/21 nama, 14/20 isi dan nilai, 13/18 keterangan dan 12/16 label kecil. Nominal utama boleh menyesuaikan ruang yang tersedia.
- Aksen awal putih pada hitam. Pertahankan tanda + atau − sebagai pembeda arus uang. Gunakan kaca dan sorot secara selektif di area dompet. Formulir dan data padat memakai permukaan solid. Ilustrasi berada di kartu target.
- Empat destinasi tetap di navigasi. Tombol + membuka editor terpisah. Profil Halus, Luwes, Ekspresif dan Minim berasal dari MotionStyle. Hormati pengaturan kurangi gerak.

## Batas pemasangan

| Jalur | Komponen | Langkah di Kasana |
|---|---|---|
| Melalui StudioAdapter | StudioAction, StudioCard, StudioSegments, StudioForm | Aktifkan WithLajurStudio pada lingkup uji. Pertahankan fallback untuk tombol tanpa label dan kartu khusus. |
| Panggil dari fitur | BalanceFolio, InsightTile, WalletDeck, GoalCard, ActivityLine, CategoryLine, CapsuleChart, StudioDock | Pasok data, gambar dan callback dari aplikasi. Bandingkan dengan interaksi asli sebelum menggantinya. |
| Masih khusus demo | DashboardState, Records, QuickEntry dan panel | Pakai sebagai acuan alur saja. Navigasi, data, pencarian, validasi dan penyimpanan tetap milik Kasana. |

## Uji penerimaan berikutnya

1. Uji Jurnal dengan transaksi lintas tanggal, hasil kosong, nominal panjang, transaksi terjadwal, kembalinya posisi gulir setelah membuka detail dan kombinasi filter.
2. Cocokkan setiap jumlah Analisis dengan baris Jurnal yang menyusunnya. Uji batas bulan, pengembalian dana, transfer internal dan pembanding tanpa data.
3. Bandingkan Tambah dan Akun dengan versi produksi. Periksa penutupan keyboard, pembatalan, fokus, pilihan kartu, mode privat dan gestur vertikal ketika jari mulai di area dompet.
4. Periksa TalkBack, tema terang dan gelap, skala teks, mode hemat gerak, serta performa pada perangkat. Perluas penggunaan hanya setelah pengujian pada branch penghubung.
