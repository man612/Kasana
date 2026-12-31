# Kenapa gerak dompet masih terasa terpisah

Catatan sesudah meninjau kode `8a9476602`. Analisis ini tidak mengubah build, paket media, dependensi, atau keputusan pemilik.

## Yang terlihat di LAJUR

Di [rekaman 320 × 640](320.mp4), detik 5–10, Oyen menarik saku, label berganti menjadi Lepaskan, lalu tampil laporan. Saat menahan jari, isi laporan sama sekali belum terlihat. Pengguna baru mengetahui hasilnya sesudah melepas. Begitu laporan muncul, bentuk saku dan titik yang ditarik hilang. Keberhasilan tes perpindahan 17 px hanya menjawab keselarasan kaki dan tepi saku.

- [Fold](../../../apps/mobile/src/fold.tsx) dan [Oyen](../../../apps/mobile/src/mascot.tsx) membagi progres tarikan. Di akhir gestur, progres kembali ke nol dan [Dasbor](../../../apps/mobile/src/views.tsx) menerima perintah buka. Ia hanya menerima keadaan terbuka atau tertutup.
- [Sheet](../../../apps/mobile/src/ui.tsx) membuat animasi masuk melalui opacity dan offset awal 64. Penutupan di web langsung selesai. Android memakai lintasan keluar 1100. Kode mencatat kendala terdahulu dengan perubahan tinggi layout di web. Bukti Chromium tidak menunjukkan animasi keluar Android.
- Di detik 36–38, nominal penting tetap ada di Catat dan Periksa, tetapi bidang nominal berpindah secara mendadak. Mengukur tinggi konten sebelum dan sesudah perubahan akan memungkinkan panel mengikuti isi. Footer dan batas keyboard perlu diukur terpisah.

## Jejak library

[Tujuh adaptasi Kinetik](../../../apps/mobile/src/kinetik.ts) meliputi Dock Bar, Wallet Stack, Flip Ledger, Glide Radio, Month Bars, Segment Bar dan Status Button. Ini adaptasi lokal dari bagian tertentu. [Tab Akun](../../../apps/mobile/src/app/index.tsx) merender [WalletStack](../../../apps/mobile/src/wallet.tsx) dengan fanCard. [Dompet Dasbor](../../../apps/mobile/src/balance-pocket.tsx) memakai transformasinya sendiri. [Dock](../../../apps/mobile/src/navigation.tsx) memakai dockFocus saat seret. [FlipLedger](../../../apps/mobile/src/kinetik-ledger.tsx) ada di jalur perbandingan arus. Jumlah komponen tidak menunjukkan seberapa banyak animasi muncul dalam satu tugas.

## Pembanding yang diperiksa

Sampel frame dari tiga video resmi Reacticx, sumber yang tampil di dokumentasi, dan satu gambar blok. Tidak menjalankan demo native di perangkat.

| Rujukan | Pengamatan | Keputusan yang diusulkan |
|---|---|---|
| [Tray](https://reacticx.com/components/tray) | Panel pembayaran menyusut saat status berubah. onContentLayout mengukur tinggi, lalu sheetHeight bergerak ke tinggi baru dengan spring. | Paling relevan untuk Catat → Periksa. Jaga bagian bawah yang memuat aksi tetap terjangkau saat badan panel berubah. |
| [Morph FAB](https://reacticx.com/components/morph-fab) | Satu tombol memanjang dan membentuk kelompok aksi, lalu kembali ke titik asal. | Pertahankan satu ketukan + langsung ke Catat sesuai Kotlin. Ambil kesinambungan antara pemicu dan panel tanpa menu perantara. |
| [Gooey Search Tabs](https://reacticx.com/components/gooey-search-tabs) | Bidang pilihan menyatu dengan pencarian dan kembali di lokasi yang sama. | Pencarian di Jurnal lebih cocok untuk pola ini. Empat tab utama tetap. |
| [Billing v1](https://reacticx.com/blocks/billing-v1) | Halaman berjudul Subscriptions. Gambar memperlihatkan satu total, kontrol periode, lalu baris langganan. | Pertahankan satu pusat perhatian per permukaan. Tampilan tagihan paling relevan. Gerak blok ini belum diverifikasi. |

## Urutan koreksi yang disarankan

1. Pertahankan saldo gabungan sebagai fokus. Satukan pemilih rekening dengan nama dan kartu aktif. Indikator kartu berikutnya perlu terlihat dari bentuk tumpukan bahkan sebelum disentuh. Kurangi persaingan tombol putih. Tombol Analisis harus tetap tersedia ketika Oyen dimatikan.
2. Saat menarik, tampilkan bagian atas Analisis mengikuti jari melalui progres yang sama. Saat dibatalkan, kembalikan semua lapisan serentak. Saat berhasil, lanjutkan dari posisi lepas. Cegah nilai muncul dalam privasi sejak frame pertama. Sediakan keadaan akhir instan untuk reduced motion.
3. Untuk Catat → Periksa, pertahankan posisi nominal relatif terhadap kepala panel dan ukur tinggi isi yang baru. Periksa transisi balik, keyboard, 320 × 640, dan kasus nama panjang. Jangan mengubah rekening sumber karena pengguna sekadar menggeser kartu.

Kriteria penilaian berikutnya adalah apakah tanpa membaca petunjuk, pengguna bisa menebak hasil tarikan sebelum melepas, membatalkannya, dan tetap mengenali angka serta rekening yang sama. Ini belum dibuktikan lewat uji pengguna.
