# Lajur Android · Kaca, kartu dan nota

## Dari referensi ke interaksi

- Di video Worthful pertama, rentang 2,16–2,43 detik memperlihatkan zona kabur yang menyusuri nominal dari kiri ke kanan. Awalan mata uang bertahan. Lajur menggerakkan kelompok digit yang berubah dan menggambar beberapa sampel posisi saat kecepatannya tinggi. Nilai aksesibilitas langsung mengikuti nominal sebenarnya. Efek gerak hanya menggambar glif terkini.
- Di video kedua, sekitar 0,88–1,15 detik, daftar negara tumbuh dari area pemilih lalu isinya menetap. Di Lajur, menu melebar dari kanan atas, panel formulir tumbuh dari tepi bawah dan konfirmasi terbuka dari tengah. Saat berpindah panel, kolom dan ikon muncul bertahap. Posisi asal mengikuti jenis panel.
- Screenshot Worthful menunjukkan tepi lensa menggeser tulisan di belakangnya. Lajur memakai pembiasan AGSL di toolbar atas, navigasi dan tombol tambah, dengan sorotan aktif monokrom. Komponen di dalam daftar memakai tepi tipis agar tidak merekam permukaannya sendiri. Konfirmasi memakai satu permukaan kaca dengan ikon sesuai tindakan. Mode privat, mode ringan dan perangkat tanpa dukungan memakai permukaan solid.

## Cara mencoba

1. **Dompet** — Tahan dan geser grafik biru muda untuk melihat saldo dan tanggal pada titik yang disentuh. Geser kartu perlahan dan balik arah sebelum melepasnya.
2. **Kartu** — Tekan lama kartu depan. Putar dengan menyeret menyamping atau diagonal, lalu ketuk untuk membalik. Panah menelusuri kartu. Di Akun, buka mode tumpukan dan tarik kartu depan untuk melihat kartu lainnya ikut meregang.
3. **Akun** — Ketuk kipas kartu untuk membuka komposisi. Gambar menunjukkan sebagian rekening. Garis berwarna dan rincian memakai semua saldo positif, sedangkan angka utama mencakup kewajiban.
4. **Jurnal** — Tumpukan nota dipakai di sini karena setiap filter mengubah kumpulan transaksi yang diringkas. Pilih Masuk atau Keluar, lalu ketuk nilai pada nota untuk melihat rincian. Tanggal, jam dan rekening dipisah dari judul transaksi.
5. **Analisis** — Ketuk bulan untuk menyorot kedua seri pada skala bersama, lalu ketuk nominal masuk atau keluar untuk membuka transaksi terkait.
6. **Transaksi** — Tekan +, ganti jenis, isi angka, lalu ketuk ×. Coba kembali ke pengisian melalui konfirmasi. Pada detail rekening, penyesuaian saldo sekarang ada di baris tersendiri.

## Rujukan

- [Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/) dan [Get to know the new design system](https://developer.apple.com/videos/play/wwdc2025/356/) membahas pembiasan, hirarki, dan pengelompokan kontrol.
- [Explore SwiftUI animation](https://developer.apple.com/videos/play/wwdc2023/10156/) dan [Customize animations](https://developer.android.com/develop/ui/compose/animation/customize) membahas kecepatan saat gerakan diubah sebelum selesai.
- [Design app experiences with charts](https://developer.apple.com/videos/play/wwdc2022/110342/) membahas perbandingan nilai dan jalur ke detail.
- [Using AGSL](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl) dan [Graphics modifiers](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers) menjadi acuan pemisahan konten dan lapisan optik di Android.

## Lingkup penilaian

Basis kode aplikasi `51eab03f4922eae711220a1545d975bf68b80681` ditambah perubahan lokal. Data sintetis. Pengujian perangkat lunak tidak mengukur latensi sentuh, ketepatan optik GPU di HP, atau laju bingkai fisik.

| Keluarga | Skenario desain terkait |
| --- | --- |
| ds.dock | backdrop-over-content, scrub, cancel, fallback |
| ds.lensed-glass | edge-refraction, contrast, fallback |
| ds.confirmation | enter, reverse, busy, large-type |
| ds.fitted-rolling-money | long, retarget, negative, privacy |
| ds.trend | flat, scrub, partial, privacy |
| ds.cash-flow | period, transfer-exclusion, drill-down |

## Pengujian

- Pada putaran pertama, 347 dari 352 kasus Android lulus. Lima yang gagal diperbaiki dan diuji kembali bersama dua pengujian interaksi tambahan. Ketujuh kasus lulus. Seluruh 352 kasus tidak dijalankan ulang dalam satu putaran setelah perbaikan.
- Lima perbaikan meliputi batas toolbar, kartu terpilih saat privasi diubah, kartu terpilih saat mode ringan berubah, ringkasan Jurnal 320 dp dan pemilihan minggu ketika pencarian aktif. Grafik kecil disembunyikan pada layar di bawah 360 dp atau saat mencari. Rincian tetap bisa dibuka.
- Delapan pengujian kontrak desain lulus. Pemeriksaan SHA-256, identitas paket, tanda tangan debug, izin dan data sintetis lulus.
- Video merupakan rekaman pengujian Compose dengan waktu simulasi yang diekspor pada 60 fps. Angka ini hanya berlaku untuk berkas video. Permukaan kaca perangkat keras tidak direkam oleh jalur perangkat lunak. Android berhasil membuat shader dan merekam RenderEffect di RenderNode pada lingkungan uji. Pemeriksaan piksel hasil pembiasan di GPU perangkat fisik masih terbuka.
