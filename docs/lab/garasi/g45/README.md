# Uji Garasi di Moto G45

Build 50 mengikuti `design/garasi-compose-motion` di `4f4ab0de9`. Basis Android CP47 adalah `lajur/motion-g45` di `6834ac59b` dan acuan `design/garasi-motion` di `ede4fe1f1`. Paket uji bernama `id.lajur.lab.profile.g45.garasi50` dengan kode versi 50. Sertifikat uji sekali pakai hanya untuk pemasangan lokal. Aplikasi ini memiliki penyimpanan sendiri. Gunakan data rekaan.

## Mencoba di perangkat

1. Pasang APK dan pilih **Jelajahi data contoh**.
2. Buka **Menu**, cari **Garasi**, lalu pilih hasilnya.
3. Ketuk **Muat foto contoh** dan pilih berkas **Katalog-Garasi.zip** utuh. Pengimpor mencocokkan nama, ukuran, dan SHA-256 semua 39 gambar sebelum menerima katalog. Foto produk tetap di luar APK sesuai panduan hak pakai di DESIGN.md. Aset publik ini disimpan di direktori privat aplikasi tanpa pencadangan. Foto pribadi dan pilihan warna hanya bertahan selama sesi buku.
4. Geser panggung. Buka Motor kampus dan geser foto untuk mengitari Fazzio atau ketuk **360°**. Putaran memakai 36 sudut tetap. Geser di luar foto untuk berpindah kendaraan. Ketuk judul atau tombol lapisan untuk kembali.
5. Pada Motor harian, putar skala 12 bulan ke depan lalu pilih Grafik. Nilai proyeksi Desember 2027 dari buku contoh adalah Rp13.800.000. Kembali ke hari ini. Ubah nilai menjadi Rp18.000.000 lalu simpan. Total Rp238.700.000 dan kas tidak berubah. Urungkan untuk mengembalikan Rp237.950.000.
6. Ketuk jumlah kendaraan dan pilih Motor harian serta Motor kampus. Periksa subtotal Rp36.000.000. Uji pencarian, sakelar grafik, privasi dan pembatalan. Kosongkan filter untuk kembali ke semua kendaraan.
7. Pilih **Tambah kendaraan**. Isi merek dan model, perluas **Rincian tambahan**, pilih tanggal dan metode. Uji kalkulasi serta perubahan tanggal yang tidak valid. Ketuk nilai di ringkasan untuk meninjau perubahan atau gunakan tombol simpan.
8. Edit identitas lewat profil. Ubah metode lewat tombol **Ubah kendaraan** di detail. Bandingkan harga beli dan riwayat sesudah perubahan. Uji hapus pada kendaraan contoh yang diizinkan, lalu tekan **Urungkan**.

## Katalog lokal

Jika ZIP sesuai registri sudah tersedia, gunakan langsung melalui pemilih berkas Android. Untuk menyiapkannya sendiri dengan akses yang sesuai, jalankan dari akar repositori. Perintah pertama memerlukan Python dengan pustaka `requests`. Hapus opsi unduhan jika 39 berkas PNG sudah ada di `docs/lab/garasi/.local/`.

```sh
python3 -B docs/lab/garasi/native_catalog.py --fetch-references
```

Salin `docs/lab/garasi/.local/Katalog-Garasi.zip` ke perangkat uji. Skrip ini hanya membuat katalog lokal dan memeriksa hash registri. Bila salah satu aset hilang atau berubah, ZIP sebelumnya tetap utuh. Hak distribusi pihak ketiga belum diverifikasi.

## Sumber dan reproduksi

Dari akar repositori dengan toolchain Android proyek, jalankan `bash docs/lab/garasi/g45/build.sh`. Build memakai Gradle labProfile, R8, zipalign 16 KiB dan apksigner. Kunci dihapus setelah penandatanganan. Hasil build baru dengan kunci lain tidak bisa dipasang sebagai pembaruan paket yang sama.

Resource sudah disertakan. Jika perlu menyiapkan ulang, `native_assets.py` mengonversi font dan vektor dari sumber studi dan mengemas katalog lokal yang sudah diverifikasi. `native_materials.py` memakai Chromium lokal melalui Playwright untuk merender cahaya studio dan mask huruf dari CSS pada skala 2×. Saat runtime Kotlin merender data, kontrol, foto dan transisi. Tidak ada HTML, JavaScript atau WebView yang diperlukan untuk halaman ini.

## Cakupan bukti

[Video dan panduan gerak](../compose/MOTION.md) memetakan interaksi yang sudah diuji pada host. Tarik judul riwayat, palet, formulir tambah atau editor nilai. Lepas lebih awal untuk melihat panel kembali. Ulangi pada mode ringan untuk memeriksa tindakan tanpa pergeseran.

- [Integrasi native](../compose/NATIVE.md) mencakup Inventory, VehicleDetail, VehicleOverride, VehicleCreate, VehicleEdit dan VehicleDelete. Uji menu, panggung, gulir, koreksi, pembatalan dan kembali.
- `ds.motion-click` meliputi pressed, cancel-scroll dan reduced-motion. `ds.amount-input` meliputi rapid-input, long-amount, cursor dan privacy. `ds.remember-digit-roll` meliputi retarget, sign, format dan privacy. `ds.fitted-rolling-money` meliputi long, retarget, negative dan privacy. Ini daftar kontrak terkait, bukan klaim bahwa setiap skenario sudah diukur pada perangkat.
- Uji host di apps/android memakai `:app:testLabDebugUnitTest` dengan GarageMotionTest, GarageTest, GarageIntegratedTest, VehicleNativeTest, GeneralPrefsTest, LabRenderTest.vehicleInventoryAndValuationUseNativeLedger dan dua uji kendaraan RouteInteractionTest. Variabel lingkungan GARAGE_CATALOG menunjuk ke ZIP utuh. GARAGE_FRAMES=1 mengaktifkan rekaman berurutan pada langkah jam uji 32 ms. Gunakan aset contoh saja.
- Render host API 35 memakai kanvas perangkat lunak. Blur Android, bayangan, inset sistem, respons jari dan laju bingkai perlu verifikasi fisik. Belum ada hasil pengukuran CSV G45 baru, persetujuan visual akhir, atau rilis.

## Zoom komponen

Acuan sebelum revisi adalah `d79d5be10` pada `local/g45-garasi`. Bandingkan HTML dan render pada 390 × 844, skala 3×, dengan katalog yang sama dan ukuran font bawaan. Ambil sembilan layar dari `apps/android` dengan perintah berikut. Gunakan jalur absolut ke katalog contoh yang telah diverifikasi.

```sh
GARAGE_ZOOM=1 GARAGE_CATALOG=/path/to/Katalog-Garasi.zip ./gradlew :app:testLabDebugUnitTest --tests id.lajur.lab.GarageTest.materialZoom --rerun-tasks
```

Uji ini menggunakan PixelCopy pada host API 35 untuk menyertakan efek lapisan dan menyimpan `app/build/previews/zoom-*.png` terpisah dari seri kanvas perangkat lunak. Buka Garasi, tambah dan tutup, masuk ke detail, telusuri Riwayat, profil, foto serta metode, lalu pilih warna, batalkan dan buka koreksi. Untuk gulir daftar dan kembali, jalankan juga `manualAndSearch` dan `swipeAndReturn`. Periksa `ds.motion-icon-click/direction`, `ds.motion-icon-click/cancel`, `ds.motion-icon-click/disabled` dan `ds.motion-click/pressed` secara terpisah di perangkat. Cuplikan diam menguji tampilan akhir. Efek saat disentuh dan kelancaran G45 tetap memerlukan uji fisik.
