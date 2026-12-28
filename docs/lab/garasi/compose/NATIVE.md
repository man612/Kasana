# Lajur. · Garasi Astra 50

Basis Android `6834ac59b`, integrasi dari `design/garasi-compose-motion` di `4f4ab0de9`. Ruang lingkupnya adalah varian Android lab dengan buku lokal dan data contoh. Belum ada bukti performa perangkat atau persetujuan visual akhir.

## Membaca implementasi

[Living Ledger](../../../design-system/README.md) tetap memegang kontrak dan 61 keluarga. [Indeks Garasi](components.json) menghubungkan varian ke kontrak itu. Baca `native` untuk simbol aplikasi, `examples[].scope` untuk membedakan papan studi, dan `defaults` untuk aturan lintas komponen. `pdfPage` merujuk urutan halaman [referensi asli](Garasi-Pill.pdf), sedangkan `board` mengikuti ID Boards.kt. Nama state menunjukkan kondisi yang harus ditinjau, bukan hasil tes. Jalankan `python3 -B docs/lab/garasi/compose/check_native.py` dari root.

| Kebutuhan                       | Pemilik state atau aturan                                | Batas                                                                                                                                      |
| ------------------------------- | -------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------ |
| Warna, kontras, tipografi       | Style, GarageLabel, GarageAmount, GarageControls         | Jakarta untuk label, Inter untuk rupiah. Pakai locale buku. Jangan ubah palet global.                                                      |
| Grid, ruang, bidang             | LajurSpacing, SoftCorner, garageSheet, garageInset       | Grid 4 dp, tepi 16–20 dp, sasaran minimal 48 dp. Jari-jari mengikuti peran. Rim hanya di tepi, garis 1 dp sesudah baris pertama.           |
| Pencahayaan dan tekstur         | GarageMaterials, GarageSky, GarageReflection             | Cache path dan brush. Jangan mengambil sampel teks finansial sebagai sumber kaca.                                                          |
| Gestur, elevasi, ikon           | Press, GarageRound, GaragePull, GarageTransfer           | Gunakan glyph Lucide kemasan. Tekan dan batal lewat interaction source, geser hanya pada area yang ditentukan.                             |
| Tombol, aksi melayang, navigasi | GarageAction, GarageRound, GaragePage                    | Tombol teks solid, merah hanya untuk hapus atau buang. Ikon mengambang memakai wajah kecil dengan area tekan lebih besar.                  |
| Daftar, pencarian, filter       | GarageList, GarageSelection                              | Semua baris memakai ID stabil. Pencarian daftar tidak mengubah total studio. Pilihan jamak yang diterapkan mengubah subtotal dan panggung. |
| Kartu aset dan statistik        | GarageThumb, GarageStudio, GarageDetail, GarageAmount    | Pertahankan rasio foto serta angka tepat. Kartu eksperimen berhalo tetap di studi.                                                         |
| Waktu dan nilai                 | GarageTimeline, VehicleChart, GarageEditor, SharedEditor | Gunakan anchor domain. Angka baru berlaku langsung. Grafik rata saat privat. Tombol dan penggaris mengubah draf yang sama.                 |
| Status foto dan impor           | GarageList, GarageMedia                                  | Hanya berkas lokal. Tampilkan proses atau kesalahan ZIP. Ikon jenis atau pelat identitas menggantikan foto.                                |
| Bukti interaktif                | Design Lab → Garasi Astra, GarageIntegratedTest          | State galeri terisolasi. Uji penulisan data hanya melalui Garasi dan model.                                                                |

## Dua pola formulir

| Tujuan                                        | Komponen Kotlin dan acuan                                                     | Cara memakainya                                                                                                                                                                |
| --------------------------------------------- | ----------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Mengedit identitas dari profil                | `GarageIdentity` dan `GarageInput`, halaman 6, papan 21                       | Lembar 55 dp. Foto 81 dp dan nama pada baris pertama. Merek dan model pada satu bidang. Tahun dan jarak berdampingan dengan sela 12 dp, ditumpuk saat huruf membesar.          |
| Membuat aset atau mengubah metode dari detail | `GarageVehicleForm`, `GarageFormHeader`, `GarageFormCard`, halaman 7–8 dan 22 | Judul 27 sp dan subjudul. Kartu 44 dp dengan inset 17 dp, garis fokus sepanjang baris. Dropdown dan kalender membuka ruang di dalam kartu. Simpan berada di luar konten gulir. |

Keduanya memakai draf yang sama dan memanggil `LabModel.applyVehicle` setelah validasi. Rincian tambahan tetap berada di formulir aset. Harga beli dan tanggal beli dibutuhkan saat membuat kendaraan. Isian nilai saat ini boleh kosong untuk menggunakan estimasi. Saat mengedit, harga awal tetap terlihat dan koreksi dilakukan melalui editor nilai agar jejak penilaian tetap lengkap.

Untuk membuat isian baru di modul Android lab, gunakan fungsi di `GarageIdentity.kt` dan `GarageControls.kt`. Contoh berikut ditempatkan di dalam fungsi Compose. Pemilik layar memegang state, validasi dan callback penyimpanan.

```kotlin
GarageInput(
    label = s("Odometer", "Mileage"),
    value = distance,
    hint = s("Opsional", "Optional"),
    tag = "vehicle-mileage",
    issue = mileageIssue,
    unit = "km",
    number = true,
    last = true
) { distance = it.filter(Char::isDigit).take(8) }

GarageFormCard {
    GarageLine(s("Harga beli", "Purchase price"), price, "Rp0", "vehicle-price",
        money = true, issue = priceIssue, onInvalid = rejectPrice) { price = it }
    GarageMenuRow(s("Metode nilai", "Valuation method"),
        s.vehiclePreset(preset), "vehicle-preset", expanded) { expanded = !expanded }
    MotionVisibility(expanded, follow = true) {
        Column(Modifier.padding(top = 8.dp).garagePanel(35).padding(7.dp)) {
            GaragePresets(type, preset) { preset = it; expanded = false }
        }
    }
}
```

Pertahankan gaya bidang terpisah untuk identitas dan baris ringkas untuk kartu aset. Hindari menyalin state, warna atau contoh berkas di `compose/src` ke pemanggil baru. Gunakan `GarageIdentity` langsung untuk lembar profil. `IdentitySheet` di studi hanya menyediakan data contoh dan pemetaan ID uji ke lembar tersebut.

## Perjalanan pengguna

- Ketuk jumlah kendaraan. Cari nama, pelat, model, tahun, atau jenis. Pilih beberapa baris, periksa jumlahnya, lalu terapkan. Kosongkan pilihan untuk menampilkan seluruh kendaraan. Menutup panel membatalkan pilihan yang belum diterapkan. Sakelar grafik dan penyamaran berlaku segera. Grafik adalah preferensi sesi Garasi.
- Ketuk **Tambah kendaraan**. Isikan merek dan model, misalnya `Land Rover / Defender`. Tanpa garis miring, kata pertama adalah merek. **Rincian tambahan** memisahkan kedua kolom dan menampilkan varian, pelat serta odometer tanpa berpindah halaman. Buku kosong menampilkan rincian sejak awal.
- Pilih jenis dari lima pintasan atau buka **Rincian tambahan → Jenis kendaraan** untuk mencari seluruh jenis domain. Metode tersedia mengikuti `VehicleType.presets()`. Memilih ulang jenis yang sama mempertahankan persentase. Jenis baru memakai preset yang didukung. Kalender memakai tanggal buku sebagai batas atas dan menerima ISO sejak 1900.
- Mengetuk nominal ringkasan yang valid membuka konfirmasi opsional. Tombol simpan langsung menggunakan validasi dan callback yang sama. Foto sesi disimpan setelah perubahan diterima. Harga dan tanggal beli hanya dapat diatur saat pembuatan. Edit mempertahankan riwayat. Ubah nilai berjalan dari **Sesuaikan nilai**. Harga beli positif, nilai koreksi boleh nol. Nilai dan kas mengikuti `Ledger.changeVehicle`.
- Konfirmasi penghapusan memeriksa `canDeleteVehicle`. Urungkan pada daftar hanya berlaku untuk revisi buku sesudah penghapusan dan mengembalikan foto serta warna sesi. Jika asalnya grup, navigasi lama kembali ke grup. Jangan menggunakan salinan ledger untuk menimpa revisi yang sudah berubah.
- Buka **Menu → Garasi** untuk menguji buku. Gunakan [petunjuk APK dan katalog](../g45/README.md). Foto produsen berada di luar APK dan Git. Galeri komponen terbatas pada lingkungan Design Lab aplikasi.

## Motion dan verifikasi

Gunakan [animasi berbasis nilai](https://developer.android.com/develop/ui/compose/animation/value-based) untuk target yang bisa berbalik, [drag dan fling](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/drag-swipe-fling) untuk kepemilikan gestur dan [penundaan pembacaan state](https://developer.android.com/develop/ui/compose/performance/bestpractices) untuk posisi lapisan. Ikuti [panduan animasi](https://developer.android.com/develop/ui/compose/animation/quick-guide) saat memilih perubahan layout atau draw. Tidak diperlukan mesin animasi tambahan.

Tombol memakai PressDuration 120 ms dan spring saat dilepas. Pill mengikuti ChoiceDuration 420 ms. Centang mengikuti choiceSpec. Perubahan label memakai garageChange tanpa menyimpan nominal keluar. Pegas panel memakai redaman 0,88 dan kekakuan 220. Animasi sistem nol dan lightweight berasal dari LocalReducedMotion. Jangan menunda penulisan buku, membuka akses ke panel di balik dialog, atau mengganti golden tanpa peninjauan.

Dari root, simpan sembilan hasil PixelCopy build 49 di direktori tersendiri. Perintah berikut memakai Android SDK, JDK, FFmpeg, Poppler, Pillow dan ReportLab. Berkas keluaran terpisah dari referensi.

```sh
export GARAGE_CATALOG=/path/to/Katalog-Garasi.zip
export GARAGE_BEFORE=/path/to/49
bash docs/lab/garasi/compose/native.sh
```

Periksa 320, 360 dengan skala 1,5×, 390 dan 430 dp. Lakukan uji fisik untuk IME, TalkBack, gestur sistem, blur, cahaya dan jeda frame 60/120 Hz. Bandingkan CSV sesuai [pencegahan G45](../../native/preview/performance/g45/pacing/PENCEGAHAN.md). Rekaman host memakai waktu uji, bukan waktu render aktual.
