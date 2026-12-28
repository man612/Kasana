# Gerak Garasi di Jetpack Compose

[Video Garasi](Garasi-Motion.mp4) · [Kontrol pilihan](Garasi-Pill.mp4) · [Galeri](Garasi-Pill.pdf) · [Sumber Android](../../../../apps/android/app/src/lab/kotlin/id/lajur/lab/Garage.kt)

Untuk build 50, ikuti [panduan native](NATIVE.md) dan `GarageIntegratedTest.frames`. Periksa perubahan cakupan studio, pilihan jamak, jenis, tanggal, metode dan pembatalan pada langkah jam 32 ms.

## Arsip video acuan

Sumber Android yang diuji berada pada `design/garasi-compose-motion`, commit `105fc341a9a768ba81053c8ec5c3dfe874d4b1a9`. Basis G45 adalah `6834ac59b`. Pada video utama, jam Compose maju 32 ms per gambar. Durasi 21,376 detik untuk 668 gambar sintetis. Rentang di bawah dibulatkan.

## Interaksi aplikasi

| Detik     | Bagian dan sumber                            | Perilaku yang diperiksa                                                                                                                                               |
| --------- | -------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 0–3,4     | Panggung · GarageStudio.kt                   | Geser memindahkan kendaraan. Titik aktif melebar dari 5 ke 21 dp. Pegas meneruskan kecepatan lepas. Geser vertikal memberi jalan ke gulir.                            |
| 3,4–4,6   | Pill · GarageSurface.kt dan Garage.kt        | Indikator grafit bergerak 420 ms di atas alas hitam. Harga masuk dengan jeda 12 ms antarbaris hingga 70 ms. Baris dan pemisah tetap diam.                             |
| 4,6–5,6   | Masuk detail · GarageTransfer dan GarageHero | Foto berpindah dari batas asli ke panggung. Judul, langit dan indikator kendaraan menyusul.                                                                           |
| 5,6–7,9   | Palet · GarageDetail.kt                      | Lingkar pilihan memantul sebentar. Label dan pencahayaan mengikuti warna yang dipilih. Batal memulihkan warna awal.                                                   |
| 7,9–10,9  | Skala waktu dan grafik · GarageDetail.kt     | Skala mengikuti jari. Pilihan bulan, proyeksi, batang grafik dan aksi kembali ke hari ini mengikuti status terakhir.                                                  |
| 10,9–14,2 | Koreksi · GarageEditor.kt                    | Foto naik, panel masuk, tombol angka merespons tekanan. Digit berubah tanpa menampilkan nominal perantara. Simpan mengubah nilai aset. Urungkan memulihkan buku awal. |
| 14,2–17   | Riwayat dan profil · GarageModal.kt          | Judul dan pegangan bisa ditarik. Latar meredup sesuai jarak. Pembatalan mengembalikan panel sebelum berpindah ke profil.                                              |
| 17–21,4   | Fazzio dan kembali · GarageDetail.kt         | Perpindahan unit, putaran 36 sudut katalog dan transisi ke studio. Mode ringan melangkah tiga sudut sekali ketuk.                                                     |

Fokus pencarian, hasil berfilter, status impor, bantuan, form tambah dan kesalahan input punya respons terpisah di Garage.kt dan GarageAdd.kt. Form lengkap, edit dan hapus tetap memakai alur Lajur yang sudah ada. Dialog tanggal sistem, pemilih berkas, keyboard dan bilah sistem mengikuti Android.

## Galeri komponen

[Studi interaksi](Garasi-Komponen.mp4) memakai 389 gambar dengan langkah jam 32 ms. Di bagian akhir, nyalakan Samarkan nilai lalu pilih Hapus. Popup harus menampilkan enam titik dan tidak membawa nominal ke pohon semantik. Tindakan hapus dan Urungkan pada studi ini hanya mengubah data contoh.

Enam uji tambahan di [ReviewTest.kt](src/ReviewTest.kt) mencakup tampilan, sasaran sentuh, perubahan pilihan dan mode ringan (finishes, finishesZoom, render), validasi input dan status aksi (identity), alur formulir serta pemulihan pilihan (library), juga sentuhan dan privasi popup (componentMotion).

## Aturan implementasi

- Gunakan [Motion.kt](../../../../apps/android/app/src/lab/kotlin/id/lajur/lab/Motion.kt) dan [keluarga komponen](../../../design-system/components.md) sebelum membuat gerak lokal. Gerak Garasi tidak memerlukan dependensi baru.
- Simpan status pilihan dan data segera. Gunakan `garageChange` hanya untuk menggeser atau memudarkan label terkini. Perubahan fokus menggunakan garis dari tengah. Nilai lama tidak boleh terlihat setelah angka disamarkan.
- [GarageMotion.kt](../../../../apps/android/app/src/lab/kotlin/id/lajur/lab/GarageMotion.kt) membatasi gestur vertikal pada judul. Tarik lebih dari 52 dp sesudah ambang deteksi sentuh untuk menutup, atau 64 dp pada koreksi. Lepas lebih awal atau batalkan untuk kembali. Sentuh ulang menghentikan pegas sebelumnya. Saat perlu konfirmasi perubahan, posisi editor dipulihkan.
- Gerak kembali memakai redaman 0,88 dan kekakuan 220. Jarak dibaca pada lapisan grafis agar seluruh isi panel tidak ditata ulang pada setiap bingkai. Lapisan keluar menahan sentuhan dan melepas semantik. Hindari menyimpan salinan data lama hanya untuk transisi.
- Mode ringan atau skala animasi sistem nol mempertahankan pilihan, label, tombol tutup dan gestur. Efek yang menghias gerakan dilewati. Pertahankan alas pill #090C10 pada opasitas 55%, pilihan #393D44 dan permukaan modal #141517. Hindari cahaya tambahan pada pill dan sakelar.

## Cakupan pengujian

Android API 35 pada host, dengan buku sintetis dan katalog terverifikasi. Ada 19 kasus lulus tanpa dilewati dalam pengujian Garasi dan kendaraan. Rincian ada di [GarageTest.kt](../../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/GarageTest.kt).

| Uji                                                                | Yang dapat disimpulkan                                                                                                                                                                                                          |
| ------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| GarageMotionTest (2)                                               | Arah, pembalikan, posisi pegas pada langkah simulasi 60 dan 120 Hz serta validasi rupiah.                                                                                                                                       |
| GarageTest (11)                                                    | Tarik, batal, posisi kembali, tutup dan pembatalan warna di empat panel. Mode ringan diuji pada riwayat. Termasuk 320, 360, 390 dan 430 dp, alur tambah, pencarian, privasi, impor, koreksi, sembilan tangkapan 3× dan rekaman. |
| VehicleNativeTest (3), RouteInteractionTest (2), LabRenderTest (1) | Integritas buku, tanggal, nilai historis, aktivasi lewat inventaris, dan kas yang tetap.                                                                                                                                        |

Pemetaan ke kontrak desain berikut memberi daftar pemeriksaan lanjutan. Cakupan tiap cerita pada perangkat masih perlu dinilai.

| Keluarga                | Cerita                                    |
| ----------------------- | ----------------------------------------- |
| ds.motion-click         | pressed, cancel-scroll, reduced-motion    |
| ds.motion-icon-click    | direction, cancel, disabled               |
| ds.motion-visibility    | expand, reverse, reduced-motion           |
| ds.small-toggle         | toggle, retarget, disabled                |
| ds.amount-input         | rapid-input, long-amount, cursor, privacy |
| ds.remember-digit-roll  | retarget, sign, format, privacy           |
| ds.fitted-rolling-money | long, retarget, negative, privacy         |

Untuk menilai Moto G45, buka Garasi dari Menu, gulir daftar, pindah detail, tarik dan batalkan panel, lalu kembali. Ulangi saat animasi sistem mati, saat nominal disamarkan, dengan font besar serta pada 60 dan 120 Hz bila tersedia. Periksa apakah fokus TalkBack tunggal dan tombol bawah tetap terjangkau saat IME tampil. Bandingkan CSV Profile dengan acuan G45. Belum ada CSV baru, penilaian blur perangkat atau persetujuan visual akhir.

## Dasar teknis

- [Panduan animasi Compose](https://developer.android.com/develop/ui/compose/animation/quick-guide) menjelaskan pemilihan animasi ukuran, posisi dan warna sesuai dampaknya pada tata letak.
- [Animasi berbasis nilai](https://developer.android.com/develop/ui/compose/animation/value-based) mendasari pergantian sasaran saat gerak masih berlangsung dan pembacaan animasi melalui graphicsLayer.
- [AnimatedVisibility dan modifier](https://developer.android.com/develop/ui/compose/animation/composables-modifiers) menjelaskan masa hidup elemen sampai animasi keluar selesai dan alasan akses interaksi harus diputus sejak penutupan.
- [Pengujian animasi](https://developer.android.com/develop/ui/compose/animation/testing) menjadi dasar pengambilan bingkai dengan jam uji terkendali.
