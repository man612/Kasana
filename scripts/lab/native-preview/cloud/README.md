# Audit Android di cloud

Jalankan `/workspace/.lajur-android/lajur-audit` di workspace Kasana yang sudah disiapkan. Perintah ini hanya memakai host dan cache Gradle. Tidak memerlukan perangkat, emulator, koneksi Windows, akun aplikasi, kunci atau data pengguna.

Untuk checkout lain, gunakan JDK 17, JDK 21 di `JAVA_HOME_21_X64`, Node sesuai `.nvmrc`, SDK Android 35/36, build-tools 35.0.0, Python 3.10+ dan Pillow 9.1+. Dari root jalankan perintah berikut. Gunakan `--online` hanya untuk dependensi Gradle yang belum tersimpan.

```sh
python3 -B scripts/lab/native-preview/cloud/test_audit.py
python3 -B scripts/lab/native-preview/cloud/audit.py
```

## Membaca hasil

- Pemeriksaan desain dan pacing dijalankan sebelum Compose. Init script `preview-only.gradle` melarang tugas pemasang. Tiap proses mendapat direktori baru di `apps/android/app/build/cloud-audit/`. Baca alamatnya dari baris `Run`. Hasil lama tidak bisa meluluskan pemeriksaan baru.
- `source.txt` memuat SHA dan tanda perubahan lokal. `tests/` berisi XML Gradle. Tes yang absen, gagal atau dilewati menggagalkan audit. Jika Gradle gagal, baca kasus yang gagal terlebih dahulu. Perbaiki sumbernya dan jalankan ulang. Tidak ada pengulangan otomatis yang menyembunyikan kegagalan.
- `routes.tsv` berasal dari enum aplikasi saat tes, mencakup tab, fitur, laporan dan panel. Fitur dan laporan harus bisa dicari dan dibuka, memiliki tujuan yang sesuai dan bisa ditutup jika berupa panel. Audit juga memeriksa tab dan benturan aksi yang terlihat pada panel. `opened` berarti dibuka lewat uji direktori. `inventory` hanya menandai panel terdaftar, tanpa klaim pengujian interaksi detailnya. Gunakan data contoh lokal.
- `review.txt` merangkum perbedaan visual setelah Gradle lulus. Buka hanya render terkait di `renders/` dan bandingkan dengan checkout acuan dalam lingkungan yang setara. Untuk perubahan yang disengaja, pisahkan tinjauan acuan dari perbaikan fitur. Jangan otomatis memperbarui referensi atau melonggarkan ambang agar lulus.
- `visual.json` mencatat ukuran dan rata-rata RGB 16 × 32 area dari 28 tampilan sintetis. Acuan awal Motion 18 berasal dari `a83ed1f6c`. Audit menandai ukuran berubah, rata-rata selisih kanal di atas 2,5 dari 255, atau sedikitnya lima area dengan perubahan kanal sedikitnya 24. Perbedaan kecil di dalam satu area bisa luput. Pemeriksaan semantik, gerak, kontras dan tumpang tindih tetap diperlukan. Referensi awal ini belum menyatakan persetujuan visual.

## GitHub Actions

[Workflow](../../../../.github/workflows/android-cloud-audit.yml) dibatasi ke repo publik ini, branch `lajur/motion-g45`, satu job standar Ubuntu, maksimal 25 menit. Gunakan penanda `[cloud-audit]` pada pesan commit terakhir ketika membutuhkan uji emulator. Setelah workflow masuk branch default, pemicu manual juga dapat memilih branch ini. Push biasa tidak menjalankan emulator. Jangan mengirim commit kosong hanya untuk mengulang tes. Periksa pemakaian dan kegagalan lebih dulu.

Setelah host lulus, runner membangun Debug sementara dan menjalankan emulator baru API 30. Skrip hanya menerima emulator GitHub yang ditentukan. UI Automator membuka data contoh, memeriksa tab aktif dan membandingkan isi layar di luar dock. Tidak ada unggahan APK, tangkapan layar atau rekaman. Hasil ini tidak mengukur latensi sentuhan, kualitas GPU atau 120 FPS Moto G45. Gunakan [prosedur perangkat](../g45/README.md) untuk pengukuran fisik terpisah.

Untuk [Motion 23](../../../../docs/lab/native/preview/MOTION23.md), sertakan `[cloud-audit] [optics]` pada commit pengujian. Sesudah navigasi API 30, AVD baru API 35 menjalankan sampel yang sama. `optics.py` memeriksa jejak gambar Debug dari proses sampel untuk rail, indikator, tambah, ikon toolbar, tutup dan header. Skrip membandingkan piksel interior dock di memori sebelum dan sesudah gulir. Hanya jumlah piksel berubah dan nama peran yang dicatat untuk optik. KVM diperiksa kembali sebelum AVD kedua. ANGLE dengan SwiftShader menguji jalur Android dengan akselerasi canvas. Kualitas visual dan waktu GPU Adreno tetap memerlukan perangkat.

## Pilihan alat

Compose UI Testing, Robolectric native graphics, pemeriksaan kontrak desain dan analisis frame sudah ada. Audit menambah perbandingan visual ringan dan pengujian AVD tanpa dependensi aplikasi baru. Roborazzi dapat dipertimbangkan jika butuh pembandingan piksel lebih rinci, Detekt untuk analisis Kotlin tambahan, Maestro untuk alur lintas aplikasi dan Macrobenchmark untuk metrik build teroptimasi di perangkat khusus. Keempatnya belum dipasang atau divalidasi kompatibilitasnya.

## Audit semua panel

Tambahkan `--panels` untuk menjalankan ketiga kelas render lengkap beserta tes kontrak. Perintah di workspace ini adalah `/workspace/.lajur-android/lajur-audit --panels`. Tanpa pintasan, gunakan `python3 -B scripts/lab/native-preview/cloud/audit.py --panels` setelah mengaktifkan lingkungan Android. Jalankan audit ini untuk perubahan lintas menu atau sebelum checkpoint besar. Audit biasa lebih cepat untuk perbaikan terarah.

- `visits.tsv` mencatat nama enum panel dan tes pada saat Android menyiapkan frame. Rekaman hanya aktif pada proses uji sintetis. Tidak ada kode pencatatan dalam aplikasi.
- `panels.tsv` mencocokkan rekaman dengan hasil XML yang lulus. Status `scenario` berarti setidaknya satu skenario uji mencapai panel. Status `fixture` berarti panel hanya dirender langsung dalam kondisi sintetis yang disiapkan, seperti dialog penghapusan atau jalur cadangan tanpa tautan aktif. Status `missing` menggagalkan audit lengkap. Lihat `routes.tsv` untuk peta menu direktori dan laporan.
- Satu kunjungan tidak membuktikan seluruh interaksi pada suatu panel. Untuk perubahan spesifik, uji juga jalur masuk, batal, simpan, data kosong, ukuran sempit dan pengurangan gerak yang relevan. File render tetap di direktori lokal pengujian.

Tinjauan visual Motion 19 mengubah satu acuan saja, `schedule-planning-id-390`, setelah membandingkan versi lama dan baru. Baris keterangan rentang setinggi 48 dp kini disembunyikan saat pilihan rentang sudah terlihat dan hasil tersedia tanpa kata kunci. Tombol cari sekunder dan tombol jadwalkan tetap terpisah. Posisi nota pertama dan tautan perencanaan tetap sama saat kembali dari Tujuan. Untuk 25 tampilan lainnya dan ambang perbandingan, acuan Motion 18 tetap berlaku.

### Tinjauan Motion 20

Perbandingan berpasangan terhadap Motion 19 memakai 15 tampilan yang ditandai pada host `43c058b92`. Empat tampilan Akun memperlihatkan bibir kantong dan jumlah rekening, tiga Analisis memisahkan dua aksi arus kas dan lima Dasbor menandai pengeluaran dan tagihan. Tiga tampilan lain mencakup editor, filter dan jadwal. Teks besar, mode privat, lebar 320 dp, serta mode terang dan gelap termasuk dalam tinjauan. Angka tersembunyi tetap disamarkan dan daftar rekening tetap ada. Sebelas acuan lain tetap dari versi sebelumnya. Toleransi dan dimensi tidak berubah. Ini acuan regresi teknis untuk data sintetis. Persetujuan visual pemilik dan pengukuran perangkat dilacak terpisah.

Dua acuan baru dari tes direktori pada `3175373a1` merekam menu satu kolom 320 dp dan menu dua kolom 390 dp. Tinjauan mencakup urutan tujuan, jumlah per kelompok, kolom pencarian, keterangan akses dan label panjang. Total acuan menjadi 28.

### Membandingkan dua hasil lengkap

Untuk meninjau lebih dari acuan tetap, jalankan perintah ini dari akar repo. Kedua variabel menunjuk ke direktori hasil audit dengan subfolder `renders/`. Pakai mode, versi SDK, data contoh dan ukuran yang sama.

```sh
python3 -B scripts/lab/native-preview/cloud/compare_views.py "$BEFORE" "$AFTER" > /tmp/lajur-views.tsv
```

Ringkasan tampil di terminal. Kode keluar 1 menandai perbedaan untuk ditinjau. `added` dan `missing` menandai berkas baru atau hilang. `inspect` berarti format atau ukuran perlu diperiksa. `review` melewati ambang area atau dimensi. `within` tetap dapat memuat perubahan kecil. `identical` berarti isi berkas identik. Opsi `--frames` menyertakan cuplikan urutan animasi. Perbandingan ini tidak mengubah acuan dan tidak menggantikan pengujian interaksi atau waktu frame.

### Tinjauan Motion 21

Perbandingan berpasangan dari `28fc85239` ke `2b58532f7` mencakup 28 tampilan. Dua acuan terang Akun dan Analisis tetap. Perubahan 26 acuan mengikuti M21-A–E, tanpa mengubah dimensi atau ambang. Pekat mengubah bidang pada tema gelap. Dompet lebih pendek setelah grafik berpindah sepenuhnya ke Tren. Ikon kategori dan tanda pilihan tetap ada, termasuk di direktori dua kolom dan satu kolom. Tinjauan juga mencakup judul dan nominal panjang, fokus editor, jadwal, filter, nota dan tiga tampilan privat. Angka tersensor dan nama rekening tetap terlihat. Audit awal menemukan satu tes gerak yang mengasumsikan Air sebagai default. CP6 menguji Kaca dan Air secara terpisah dengan kode aplikasi yang sama. Lihat [hasil dan batas pengujian](../../../../docs/lab/native/preview/HASIL-M21.md).

### Tinjauan Motion 23

CP6 dirender ulang di worktree bersih. 54 tes dan 28 acuan lulus. Pada CP10, 55 tes lulus dengan tujuh perbedaan terhadap acuan. Perbandingan langsung 43 pasang gambar host juga mencakup tampilan di luar acuan. Delapan pasang melampaui ambang dan ada satu gambar tambahan direktori 320 dp dengan teks 200%. Acuan lama dan hasil render ulang CP6 sendiri dapat berbeda dalam toleransi.

Tujuh acuan diperbarui setelah memeriksa PNG berpasangan. Pada editor berisi, editor panjang 320 dp dan transfer, header, tombol tutup dan pil periode memakai hasil software baru. Nominal, judul dua baris, pilihan dan status transfer nonaktif tetap terbaca. Pada kategori massal dan direktori 320 dp, pita dan tombol tutup kembali opak tanpa kilau buatan. Pada dasbor besar dan jurnal 320 dp, periksa bidang dock, indikator dan keselarasan ikon. Dompet, nota dan pilihan aktif tetap terlihat. Tiga radius 28, 36, 44 dp dan pratinjau Air juga diperiksa terpisah. Tidak ada perubahan dimensi, pembanding, ambang, 21 acuan lain atau palet. Bukti host ini tidak menilai lensa perangkat.

## Ringkasan perbandingan audit panel

Jalankan dari root setelah audit `--panels` selesai. Gunakan direktori hasil yang dicetak oleh audit. Perintah pertama menunjukkan area yang hanya menerima aksi tutup atau belum menerima input. Perintah kedua hanya menampilkan perubahan kelompok antardua audit beserta SHA dan jumlah tes.

```sh
python3 -B scripts/lab/native-preview/cloud/brief.py "$AFTER"
python3 -B scripts/lab/native-preview/cloud/brief.py "$AFTER" --before "$BEFORE"
```

`close-only` berarti semua klik, sentuhan dan penggantian teks yang terekam di area tersebut memakai tag `close`. `other-input` berarti ada setidaknya satu input lain. Angka ini tidak membuktikan semua aksi berhasil. Lihat `actions.tsv` dan XML tes untuk menelusuri satu kasus. Ringkasan tidak menjalankan ulang tes, mengubah acuan, atau menggantikan pemeriksaan visual dan perangkat.
