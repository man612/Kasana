# Lajur • Uji interaksi mode gelap

APK Android ini memakai varian `labDebug`, paket `id.lajur.lab.preview` dan data contoh 6 rekening dengan 572 transaksi. Tidak ada izin internet. Data pada layar uji bersifat sintetis.

## Cara mencoba

1. **Dasbor** — Geser tumpukan kartu. Ketuk kartu terdepan lalu pilih **Perbesar**, atau langsung tekan lama. Geser kartu yang terbuka ke samping dan atas/bawah untuk memutarnya. Ketuk untuk membalik. Gunakan panah untuk berpindah rekening tanpa mengubah urutan kartu. Geser jari di sepanjang grafik emas untuk melihat saldo harian.
2. **Navigasi** — Tahan lalu seret indikator ke tab lain. Tujuan baru aktif setelah jari dilepas. Coba juga berpindah tab sebelum animasi sebelumnya selesai.
3. **Akun** — Ketuk **Komposisi saldo** untuk membaca porsi rekening bersaldo positif. Coba tombol **Urutkan** lalu ikon kartu di sampingnya untuk melihat tumpukan. Gulir ke bagian grup dan aset lain.
4. **Jurnal** — Pilih jenis transaksi, amati perubahan grafik dan daftar, lalu ketuk ringkasan arus kas. Periksa apakah konteks periode dan filter tetap terbaca.
5. **Analisis** — Bandingkan batang hijau di atas dan merah di bawah garis nol. Pilih bulan untuk memeriksa nilai masuk dan keluar.
6. **Tambah transaksi** — Coba tab Keluar, Masuk dan Transfer. Ketik nominal lalu ketuk × untuk melihat konfirmasi draf. Tidak perlu menyimpan transaksi.

## Keputusan desain dan referensi

- Bentuk pilihan di navigasi mengikuti gerak jari, memberi umpan balik saat ditekan, lalu kembali tenang. Lapisan kaca tetap membedakan kontrol dari informasi yang sedang dibaca. Rujukan Apple [Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/) dan [desain antarmuka](https://developer.apple.com/videos/play/wwdc2025/356/).
- Tampilan utama Akun, Jurnal, dan Analisis masing-masing menjawab pertanyaan tentang porsi saldo, pergerakan kas, dan perbandingan per bulan. Angka tetap tersedia di luar grafik. Rujukan Apple [desain grafik](https://developer.apple.com/videos/play/wwdc2022/110342/) dan [interaksi grafik](https://developer.apple.com/videos/play/wwdc2022/110340/).
- Gerakan kartu, perpindahan pilihan dan angka dikaitkan dengan aksi pengguna. Lapisan gambar memisahkan gerak dari pembaruan isi. Rujukan Android [gestur](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/drag-swipe-fling), [animasi](https://developer.android.com/develop/ui/compose/animation/quick-guide), [grafis Compose](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers) dan [dialog](https://developer.android.com/develop/ui/compose/components/dialog).
- Status pilihan dan konsekuensi tindakan dibuat eksplisit di filter dan konfirmasi. Rujukan Nielsen Norman Group [Visibility of System Status](https://www.nngroup.com/articles/visibility-system-status/).

## Batas pengujian

Pengujian Compose menggunakan Robolectric. Rekaman memakai waktu simulasi pada layar 390 × 844 dp. Efek pembiasan dengan shader memerlukan akselerasi perangkat keras Android 13 atau lebih baru. Tampilan yang direkam menggunakan jalur grafis perangkat lunak. Kelancaran 120 fps dan latensi sentuhan tetap memerlukan pengukuran pada HP. Saat animasi sistem dimatikan, pilihan dan perpindahan mengikuti pengaturan itu.
