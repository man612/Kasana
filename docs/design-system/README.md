# Lajur. Android · kontrak desain aktif

Gunakan [palet](palette.md), [perilaku komponen](components.md) dan [implementasi Compose](../../apps/android/app/src/lab/kotlin/id/lajur/lab) bersama. Arah aktif mempertahankan grafit, hierarki saldo, bahasa visual kantong, kontrol fungsional berkaca dan gerak yang mengikuti interaksi. Status kandidat. Penilaian visual pemilik dan pengukuran perangkat tetap terbuka.

## Urutan keputusan

1. Koreksi terakhir pemilik mengendalikan batas pekerjaan. Pertahankan integritas finansial, privasi, aksesibilitas dan identitas produk.
2. Kontrak ini menetapkan perilaku Android yang diinginkan. Kotlin menentukan implementasi aktual. Jika berbeda, catat selisih dan perbaiki pemanggil. Jangan mengubah referensi untuk membenarkan regresi.
3. [Roadmap](../lab/native/DELIVERY-ROADMAP-20261222.md) mengatur cakupan dan urutan fitur. [Riwayat desain](../lab/native/DESIGN-CONTRACT.md) menyimpan alasan serta eksperimen lama. Warna, angka waktu dan status eksperimen lama tidak mengesampingkan kontrak ini.
4. Contoh di Design Lab harus memakai simbol yang sama. Gunakan data sintetis dan state sementara. Render host membuktikan tata letak pada konfigurasi itu saja. Simpan bukti persetujuan baru dengan revisi, skenario dan perangkat. Jangan memberi label disetujui pada hasil generate atau render yang belum ditinjau.

## Peta kode

Seluruh direktori berikut berada di paket Kotlin `id.lajur.lab`. Batas dibuat per tanggung jawab di source set yang ada agar tipe, nama kelas yang dilindungi R8 dan kontrak uji tetap kompatibel.

| Lokasi | Kepemilikan |
| --- | --- |
| designsystem/theme, DisplayPreferences.kt | Peran warna, ukuran, aksen, bahasa dan angka |
| designsystem/components, Foundation.kt | Aksi, ikon interaktif, konfirmasi, field, formulir, teks, kartu |
| designsystem/material, GlassMaterial.kt | Matriks peran, cache rim, pengambilan sumber dan shader |
| designsystem/motion, Motion.kt | Jam bersama, respons tekan, durasi dan pegas |
| ui/financial, BookPresentation.kt | Nominal, tanda kategori, akun, transaksi, bukti |
| ui/charts, ui/dashboard | Grafik, eksplorasi periode, saldo dan aktivitas |
| ui/navigation, Dock.kt | Toolbar, periode, judul panel, empat tujuan dan tambah |
| designlab | Pengaturan sementara dan contoh komponen |
| Workspace.kt, Overlay.kt | Penyusunan tujuan utama dan siklus hidup panel |
| Session.kt, MainActivity.kt | Sumber keadaan dan batas akses aktual |

## Material dan gerak

- Konten keuangan dan tombol teks solid. Gunakan 4/8/12/16/24 dp untuk ritme, radius kartu 24, field 16 dan tombol 18 dp. Target sentuh minimal 48 dp meskipun wajah ikon 42 dp. Warna pilihan tetap terpisah dari arti pemasukan dan pengeluaran.
- Saat buku lokal biasa dibuka, Session mengirim preferensi optik aktif ke shell. Mode solid, ringan, rahasia dan buku terhubung memutus sampling. Sumber memerlukan API 33+ dan akselerasi hardware. Status sumber di Design Lab hanya menyatakan ketersediaan sumber.
- Rekam konten sekali. Sumber dilepas di subtree yang direkam. Dock dan tombol tambah memakai blur 11 dp, tutup 9 dp. Kepala panel mengambil pita paling banyak 84 dp dan kembali ke alas solid pada 72 dp. Pertahankan fallback bila shader gagal. Tombol ikon di dalam konten memakai rim lokal tanpa membaca kembali induk. Satu ikon tidak boleh membuat satu rekaman layar.
- Respons tekan 115 ms, lepas dengan pegas, pilihan 315 ms, ekspansi 375 ms, tujuan masuk 445 ms, panel 520/310 ms, grafik utama 560 ms. Nilai khusus berada di Motion.kt. ReleaseDuration merupakan acuan waktu, bukan janji durasi pegas. Editor bersama mengatur gerak digit 245/360 ms untuk input/tampilan.
- Ikuti urutan permukaan, judul, ikon, nilai, detail dan aksi. Fase tumpang tindih, batas kelompok 5 dan slot anak 12. State baru dapat membalik gerak. Jangan menahan aksi atau menampilkan angka perantara. Reduced motion langsung menampilkan hasil. Tidak ada jam permanen saat diam.
- Posisi jari mengendalikan drag. Dekat tepi daftar, gerakkan hanya item terlihat melalui layer grafis. Hormati elemen yang tetap perlu dibaca, fokus, IME dan area akhir di atas dock. Hindari blur per baris, alokasi bitmap dan gambar isi keuangan lama saat keluar.

## Sembilan komposisi

| Permukaan | Isi utama dan batas |
| --- | --- |
| Dasbor | Saldo dan perubahan bulan, tren asli, pasangan pengeluaran dan tagihan, aktivitas per hari. Ilustrasi mengikuti data. |
| Akun | Komposisi aset dan kewajiban, daftar atau tumpukan. Tampilkan logo proporsional, saldonya dapat dirahasiakan. |
| Detail akun | Saldo, gerakan dan riwayat hanya untuk akun aktif. Kembali ke konteks asal. |
| Jurnal | Daftar adalah fokus. Ringkasan ringkas, pencarian melebar saat fokus, filter lanjutan dalam panel, tanggal dan bukti mudah dijangkau. |
| Tambah/edit | Nominal prioritas, sumber dan tujuan jelas, opsi tambahan bertahap, simpan tetap terjangkau. |
| Detail transaksi | Identitas, nominal dan status, refund dan tindakan sesuai hak. Konfirmasi perubahan destruktif. |
| Analisis | Periode dan data menjadi dasar grafik. Pilihan titik dan drill-down harus sama dengan angka tertulis. |
| Perencanaan | Realisasi dan target terlihat ketika ada data. Alokasi dan perpindahan bulan eksplisit. |
| Menu/pengaturan | Pencarian dan kelompok fungsi, status yang jujur, contoh desain terisolasi dari buku. |

## Verifikasi proporsional

Jalankan `python3 -B scripts/design-system/check.py` dan `python3 -B scripts/design-system/test_check.py` dari root. Pemeriksa teks mendeteksi pola umum, koneksi antarfile dan perubahan peran warna. Ia tidak memahami seluruh sintaks Kotlin. Gunakan uji host terfokus untuk perubahan komponen. Hindari pengulangan otomatis setelah kesalahan kompilasi. Tetap gunakan jalur penerimaan penuh untuk kandidat yang diizinkan secara terpisah.

Saat uji perangkat diizinkan, bandingkan gulir Jurnal berisi data, perubahan nominal, sheet dan swipe pada data identik. Bandingkan efek aktif dan solid. Catat mode layar, tenggat frame terlewat serta P95/P99. Pada 120 Hz satu interval sekitar 8,33 ms. Hormati pengaturan OS. Jangan simpulkan performa fisik dari screenshot.

## Rujukan arsitektur

- [Now in Android](https://github.com/android/nowinandroid) memisahkan komponen generik dan UI berbasis data.
- [Showkase](https://github.com/airbnb/Showkase) memberi contoh katalog komponen Compose asli.
- [Compose Lints](https://github.com/slackhq/compose-lints) menunjukkan cara menerapkan aturan yang berulang.
- [Haze](https://github.com/chrisbanes/haze) dan [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass/issues/54) membedakan sumber dan pembaca efek. Pertahankan implementasi internal tanpa dependensi baru.
