# Garasi · Latar dan permukaan formulir

Studi Kotlin pada basis Garasi 50 (`654f9d5a0`). Status **kandidat visual** untuk `ds.card` dalam keadaan `passive` dan `populated`. Kode berada di source set pengujian. Referensi tetap [halaman 7–8](Garasi-Pill.pdf). Layar aplikasi, palet utama, modal, foto studio dan gerak tidak berubah.

## Satu arah cahaya

Latar membentang di belakang judul, kartu dan area tombol. Pusat cahaya berada sedikit di luar bagian atas layar, dekat sisi kanan. Tepi atas kartu menerima sebagian cahaya yang sama. Bagian bawah makin redup agar isi dan tombol lebih mudah dibaca. Pakai satu latar per layar. Hindari mengulang sorot pada setiap baris.

| Kandidat | Latar                                                               | Permukaan isian                                       |
| -------- | ------------------------------------------------------------------- | ----------------------------------------------------- |
| Original | Acuan Garasi 50                                                     | GarageFormCard asli                                   |
| Graphite | Pantulan netral lembut, tanpa motif di latar                        | Anyaman tipis di atas, tepi bawah redup               |
| Studio   | Cahaya dingin di kanan atas dan tiga lengkung tipis dari luar layar | Sedikit pantulan biru pada sisi yang menghadap cahaya |
| Ringan   | Warna tinta rata                                                    | Bidang modal solid, tanpa anyaman atau garis cahaya   |

Gunakan **Graphite** sebagai calon dasar form padat dan **Studio** sebagai alternatif untuk konteks kendaraan. Jangan mengubah warna nilai, fokus, kesalahan atau pilihan untuk mengikuti warna cahaya. Hindari garis lengkung pada baris data, bingkai bercahaya pada pilihan, bayangan tiap kolom, animasi hias berulang dan pengambilan sampel dari teks nominal. Panel utama tetap solid dengan dasar `#141517`. Tombol utama tetap putih.

## Penerapan di galeri

[GarageFinish.kt](src/GarageFinish.kt) memisahkan bidang layar dari perlakuan kartu. Terapkan `garageGround` sebelum padding di induk dan teruskan pilihan yang sama ke [VehicleFormExample](src/DarkLibrary.kt). `GarageStudyCard` hanya mengatur permukaan. Konten, urutan, nilai dan aksi form tetap sama saat membandingkan kedua kandidat.

```kotlin
Box(Modifier.fillMaxSize().garageGround(finish, lightweight)) {
    VehicleFormExample("form", photo, finish, lightweight)
}
```

Semua sorot bersifat statis. Brush dan geometri disiapkan melalui `drawWithCache` pada ukuran tujuan. Tidak ada blur tambahan, loop animasi, tekstur bitmap baru, pembacaan foto atau input sensor. Mode ringan melewati sorot dan tekstur. Belum ada data biaya GPU pada perangkat.

## Alternatif susunan · Tiga langkah

[VehicleJourney](src/VehicleJourney.kt) memakai formulir terisi agar perubahan nilai dan alur koreksi bisa ditinjau. Alternatif ini mengganti komposisi papan 18 hanya pada pengujian khusus. Pembanding sebelumnya tetap dapat dirender. Angka, nama, dan tanggal buku 15 Desember 2026 adalah contoh.

1. **Identitas**. Satu foto di atas bidang penuh. Sorot ungu dan biru mengikuti lengkung di belakang kendaraan. Nama mendapat lebar penuh. Bidang berpasangan mengelompokkan merek dan model, tahun dan odometer, lalu varian dan pelat. Bidang ditumpuk ketika teks diperbesar. Ketuk jenis aktif untuk melihat pilihan. Foto Fazzio hanya muncul untuk kombinasi merek, model dan jenis yang cocok. Tombol putar mengganti sudut foto asli.
2. **Nilai**. Harga beli dan tanggal membentuk acuan. Grafik menampilkan nilai selama masa kepemilikan dengan fungsi domain `vehicleValue`. Pilihan manual membuka kolom tersendiri dan membandingkan dua nilai yang diisi pengguna. Kalender mengambil alih ruang grafik selama pemilihan tanggal. Aksi kembali mempertahankan draf.
3. **Tinjau**. Periksa nilai saat ini, perubahan sejak pembelian serta dampak pada kas. Masing-masing tautan Ubah menuju langkah terkait. Simpan memanggil callback dengan satu `JourneyDraft`.

Batas studi meliputi lima pintasan jenis, sebagian metode yang tidak memerlukan persentase khusus, dan sudut foto contoh. Versi ini belum menangani unggah foto, transaksi buku, penyimpanan lintas sesi, atau konfirmasi keluar. Jangan mengganti rute Garasi 50 dengan contoh ini. Untuk integrasi, pindahkan presentasi ke pemilik draf yang ada setelah tinjauan desain. Pertahankan seluruh jenis, aturan metode, privasi, pembatalan, dan validasi domain di aplikasi.

## Reproduksi

Dari root dengan SDK Android dan [katalog lokal terverifikasi](../g45/README.md), jalankan perintah berikut.

```sh
export LAJUR_ROOT="$PWD"
export GARAGE_CATALOG="$PWD/docs/lab/garasi/.local/Katalog-Garasi.zip"
export GARAGE_COMPOSE_SRC="$PWD/docs/lab/garasi/compose"
cd apps/android
export REVIEW="$PWD/app/build/garasi-review"
./gradlew -I "$GARAGE_COMPOSE_SRC/review.gradle" :app:testLabDebugUnitTest \
  --tests '*ReviewTest.materialDirection' --tests '*ReviewTest.componentMotion' \
  --tests '*ReviewTest.vehicleJourney*'
```

Periksa `$REVIEW/material/` dan `$REVIEW/journey/` di ukuran 390 × 844 dp dan pada pembesaran 3×. Bandingkan judul, tekstur, sudut atas, isian dan area simpan untuk setiap kandidat. Foto berasal dari katalog lokal. Uji interaksi acuan tetap terpisah. Tangkapan host belum membuktikan tampilan di layar fisik, area bilah sistem, atau performa saat menggulir.
