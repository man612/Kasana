# Penghubung UI Lajur.

Pekerjaan lokal di Kasana pada branch lab/aturan-komponen. Patch lengkap dihitung dari commit 031368d9c1a4fb8b7222e44ef091de394b168ebe dan sudah diperiksa dengan git apply --check terhadap commit tersebut. Patch menyertakan penyatuan eksperimen awal dan koreksi untuk menyamakan kembali tampilan dengan acuan. Perubahan sudah ada di workspace. Jangan terapkan ulang di sana.

## Hasil

- 61 keluarga resmi lolos audit statis. Ada 46 keluarga yang masuk melalui slot visual dan 15 melalui jalur khusus seperti tema, aksi, input, efek atau animasi. Audit tambahan mencakup 18 hubungan antarfungsi.
- Ada 129 pemanggilan LajurSlot di 66 berkas. Satu adapter uji dapat mengganti tombol umum dan Garasi sekaligus. Pengaturan ukuran bidang juga diuji di dua editor. Tombol di luar lingkup percobaan tetap memakai tampilan asli.
- 390 pemanggilan Arrangement.spacedBy dengan angka tetap telah dialihkan ke jarak pusat. Indeks baru mencakup 250 berkas Kotlin. Rujukan sintaksis mencakup contoh uji dan fungsi dengan nama sama. Jumlah tersebut tidak mengukur berapa layar yang dilihat pengguna.
- 215 gambar uji dan 276 bingkai urutan Garasi dari renderer host memiliki SHA-256 yang sama persis dengan acuan. Gambar mencakup kondisi statis dan titik tengah 57 demo animasi. Hasil ini terbatas pada skenario uji. Kecepatan perangkat fisik tidak diukur.
- 45 tes Android Lab terpilih termasuk pengambilan urutan frame dan 65 tes host modul KMP lulus. Satu tes pemasangan katalog foto, catalogProgress, dilewati karena paket Katalog-Garasi.zip tidak tersedia. Sebanyak 16 tes Python untuk pemeriksaan desain juga lulus.
- Tidak ada instalasi HP, publikasi, build iOS, atau perubahan library UI pihak ketiga. Konten transaksi, urutan khusus fitur, validasi serta integrasi perangkat tetap dimiliki fitur. Komponen yang memerlukan data tambahan tetap butuh adapter ketika library dipilih.

## Isi paket

Lajur-UI.patch memuat perubahan proyek. UI-CONNECTIONS.md menjelaskan titik integrasi. keluarga.csv mencatat jalur setiap pemilik. Folder aktual memuat indeks kerja terbaru, terpisah dari peta awal. tes.csv dan gambar.csv memuat bukti uji. Salinan skill lokal disertakan di folder .agents. Kode Kotlin adalah sumber kebenaran. Tidak ada APK, rahasia atau data pribadi dalam paket.
