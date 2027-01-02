# LAJUR · Flutter Indonesia

**[Daftar migrasi per menu dan widget](../../docs/FLUTTER-PARITAS.md)** mencatat bukti lokal, simulasi, batas fitur dan kriteria pengujian yang tersisa.

Cabang migrasi terpisah `product/flutter-indonesia`. Android memakai ID uji `id.lajur.lab.lajur`. iOS masih memerlukan Mac. Gunakan data sintetis saja. Penyimpanan lokal memakai SQLCipher di sandbox perangkat. Belum ada cadangan atau impor Expo. Pengiriman ke server uji memerlukan persetujuan. Privasi menyamarkan angka pada layar.

## Menjalankan

Gunakan Flutter stable 3.50.4 dan Dart 3.14.4. Dari direktori ini jalankan `flutter pub get`, `flutter analyze`, `flutter test` dan `flutter run` pada perangkat uji. Android memerlukan JDK 17, SDK 36 dan NDK Flutter. Untuk pemeriksaan APK lokal gunakan `flutter build apk --debug --target-platform android-arm64`. Jangan unggah kunci atau APK.

Mulai dengan Tambah rekening, isi saldo awal dan pilih satu dari sembilan gambar asli. Gunakan + untuk memeriksa draf sebelum disimpan. Saat memilih tanggal lampau, saldo sesudahnya adalah saldo buku saat ini setelah posting. Grafik memuat enam bulan terakhir, jurnal mencakup seluruh riwayat. Data contoh terpisah di test dan katalog tool/studio.dart.

### APK uji dari GitHub Actions

Setelah perubahan Flutter di cabang `product/flutter-indonesia` lolos pemeriksaan pada push, buka [LAJUR Flutter Indonesia](https://github.com/man612/Kasana/actions/workflows/flutter-indonesia.yml) dan pilih proses untuk commit yang diinginkan. Unduh artefak `LAJUR-arm64-debug-…` dalam tujuh hari. Ekstrak arsip lalu jalankan `sha256sum -c *.apk.sha256` di folder hasil ekstraksi.

Paket ini untuk uji ARM64 dengan data rekaan. Kunci debug runner dapat berbeda di setiap proses dan dari kunci lokal. Jika tanda tangan berbeda, Android menolak pembaruan di atas instalasi lama. Gunakan perangkat atau emulator uji terpisah agar data lama tetap aman. APK dan kunci tidak disimpan di Git.

## Struktur dan alasan

- lib/book.dart mengelola uang rupiah bulat, waktu UTC dan proyeksi WIB/WITA/WIT. Satu entri transfer mendebit dan mengkredit dua rekening berbeda. Indeks rekening lokal tetap. Gunakan ikon pensil di Mutasi untuk mengganti nama dan kartu. Saldo awal dan relasi transaksi dipertahankan.
- lib/data/ledger.dart menyimpan buku dengan Drift dan SQLite di isolate. lib/controller.dart mengurutkan operasi melalui Riverpod. Perubahan finansial baru dikirim ke tampilan sesudah penulisan diterima. Seluruh tab membaca snapshot yang sama. Widget jurnal lokal dibangun sesuai area terlihat. Saat dibuka, SQLite membaca hingga 400 baris per kueri dalam satu transaksi, berurutan berdasarkan waktu dan rowid. Snapshot akhir masih memuat seluruh buku.
- lib/design.dart mengatur token, angka, ikon, ukuran sentuh dan gerak bersama. lib/main.dart merakit halaman. lib/wallet.dart memisahkan respons pegas kartu dari perpindahan halaman. lib/entry.dart memuat Catat, Periksa dan kalender. lib/reports.dart memakai bulan yang sama untuk batang, cincin dan daftar.
- Aset Pipit dari studi di apps/flutter_studio menggunakan WebP dan timeline klip. Renderer Rive dan Blender tidak dibawa ke aplikasi ini. Kaca terbatas pada dock. Privasi, kontras tinggi dan reduced motion memakai permukaan solid.

Modifikasi LAJUR berasal dari proyek MoneyMatter. AGPL-3.0-only sesuai LICENSE dan pemberitahuan repositori. Font Inter mengikuti assets/OFL.txt. Pertahankan atribusi dan hak pemilik masing-masing merek kartu.

## Buku lokal dan analisis

- [Pembukaan buku](lib/data/protected.dart) mensyaratkan SQLCipher 4. Kunci acak per instalasi disimpan di Flutter Secure Storage. Aplikasi menolak membuka file terenkripsi bila kunci tidak tersedia. Menghapus penyimpanan aman bisa membuat buku tidak dapat dibuka lagi. Jangan uji dengan data nyata.
- Sebelum Drift membaca buku lama, proses awal mengekspor SQLite versi 1 atau 2 ke file terenkripsi sementara. Salinan dibuka ulang, lalu integritas, jumlah baris, versi dan kunci asing diperiksa sebelum penggantian file pada direktori yang sama. Tidak ada klaim penghapusan fisik jejak data lama. [Tes host](test/protected_test.dart) memakai brankas memori. Lisensi [SQLCipher](assets/licenses/SQLCipher.txt) dan [OpenSSL](assets/licenses/OpenSSL.txt) menyertai build.
- **Analisis** menampilkan perbandingan pemasukan dan pengeluaran dengan bulan sebelumnya menurut rekening, kategori atau pembayaran. Transfer internal dikeluarkan. **Simulasi investasi** menghitung setoran akhir bulan dan target biaya hidup. Angka simulasi tidak ditulis ke buku. [Uji perhitungan](test/insights_test.dart).
- Di **Perbandingan arus kas**, **Ubah rentang** memakai dua tanggal inklusif dalam zona buku. Pembanding adalah rentang sebelumnya dengan jumlah hari yang sama. **Ekspor CSV** menyalin total per kelompok dan rentang ke papan klip setelah konfirmasi.

### Portofolio investasi

- Buat rekening uji dan tampilkan nominal. Buka **Analisis → Portofolio investasi**. Catat pembelian, lalu ketuk aset untuk menjual sebagian unit, memperbarui harga atau memasukkan dividen dan kupon. Harga diisi manual. Pencatatan ini tidak mengubah saldo atau jurnal, tidak dikirim ke broker dan belum disinkronkan dengan buku server.
- Biaya beli menambah modal. Saat menjual, aplikasi melepas bagian modal sesuai proporsi unit terjual, dengan pembulatan ke rupiah terdekat. Penjualan terakhir menyerap seluruh sisa modal. Laba total menjumlahkan laba terbuka, laba penjualan setelah biaya dan hasil bersih.
- **Impor CSV** menerima 1–100 baris sekaligus, dipisah titik koma. Gunakan tanggal YYYY-MM-DD berurutan per aset sampai hari ini, maksimal enam desimal untuk unit dan rupiah utuh tanpa pemisah ribuan. Kolom rupiah berisi harga per unit atau hasil bruto. Harga dan Hasil memakai unit nol. Periksa perubahan sebelum menyimpan. Jika satu baris gagal, seluruh impor dibatalkan.
- Di riwayat, hanya catatan aktif terakhir setiap aset yang bisa dibatalkan. Referensinya tetap terpakai. **Ekspor CSV** menyalin semua baris aktif ke papan klip. Teks ini bisa terlihat oleh aplikasi lain. Gunakan [data sintetis dan panduan uji](../../docs/review-flutter-indonesia/investasi/README.md).
- [Skema 5](lib/data/investment_store.dart) menambahkan riwayat aset ke SQLCipher. Migrasi satu arah. Hindari memasang APK lama setelah buku diperbarui. [Uji perhitungan dan penyimpanan](test/investments_test.dart) serta [uji tampilan](test/portfolio_widget_test.dart) mencakup migrasi, buka ulang dan lebar 320 serta 393 dp.

- Untuk membandingkan kedua buku, buka **Buku server → Rencana, aset dan pengaturan → Portofolio**, pilih portofolio IDR, lalu **Rekonsiliasi posisi**. Pemeriksaan baca-saja membandingkan unit, modal, harga dan nilai menurut kode aset. Pilih posisi untuk melihat rincian kedua sisi.

### Rencana lokal

Buat rekening percobaan dan tampilkan nominal. Ketuk **ikon kalender** di sebelah ikon mata. [Rencana](lib/planner.dart) menyimpan data di buku lokal dan tidak membutuhkan login. Titik kuning menunjukkan ada periode yang perlu dikonfirmasi.

- **Jadwal** menerima pengeluaran, pemasukan dan transfer sekali atau berulang setiap minggu, dua minggu, bulan, tiga bulan, enam bulan atau tahun. Pilih tanggal pertama mulai hari ini termasuk sampai sepuluh tahun ke depan. Setiap periode dihitung dari tanggal asal, misalnya 31 Januari → 29 Februari → 31 Maret 2028. Tanggal jatuh tempo mengikuti hari kalender di zona buku.
- Saat jatuh tempo, pilih **Catat periode ini** dan periksa nominal aktual sebelum menyimpan. Pencatatan memakai waktu konfirmasi. Satu transaksi SQLite mencatat jurnal dan menutup periode. **Lewati periode** menutup satu periode tanpa mutasi. **Hentikan jadwal** mengakhiri seluruh jadwal tanpa menghapus riwayat. Detail menampilkan 24 periode terakhir. Tidak ada debit otomatis atau notifikasi sistem.
- **Anggaran** mencakup lima bulan terakhir, bulan berjalan dan dua belas bulan mendatang. Atur tiga batas pengeluaran atau salin dari bulan sebelumnya setelah meninjau penggantian. Batas total dasbor tetap terpisah. Proyeksi hanya menghitung jadwal aktif yang belum dicatat atau dilewati dan jatuh tempo pada bulan terpilih. Transfer internal dikecualikan. Tidak ada pengurangan saldo oleh proyeksi.
- **Target** menggabungkan persentase saldo positif beberapa rekening. Pembulatan ke bawah dilakukan per rekening. Total porsi lintas target dibatasi 100% per rekening. Dana tidak dikunci atau dipindahkan. Untuk mengubah atau melepas porsi, buka **Lihat porsi**.

### Jurnal lokal

- Ketuk transaksi untuk meninjau koreksi atau memindahkan ke sampah. Koreksi mempertahankan UUID dan menunjukkan saldo baru rekening yang terlibat. Dari **Jurnal → ⋯ → Sampah lokal**, pilih transaksi lalu konfirmasi pemulihan. Transfer dan kedua saldonya dipulihkan sekaligus. Tidak ada penghapusan permanen. Detail menampilkan sampai 30 perubahan lokal terakhir. Transaksi yang terkait jadwal atau sudah masuk proses penyalinan ke server dikunci dari tindakan lokal ini.
- Gunakan pencarian untuk memilih kategori, metode, periode, rekening atau urutan. **Jurnal → ⋯** merangkum hasil dan menawarkan ekspor CSV ke papan klip setelah konfirmasi. Catatan dinonaktifkan secara bawaan. Nama rekening dan nominal ikut disalin. Papan klip dapat dibaca aplikasi lain.
- [Skema 4](lib/data/planning_store.dart) menambahkan jadwal, hasil periode, target, porsi, sampah dan riwayat. Tautan lama tetap ada. Migrasi satu arah. Jangan memasang APK lama pada buku yang sudah diperbarui. [Uji SQLCipher](test/planning_test.dart) menggunakan brankas sintetis. [Uji tampilan](test/planner_widget_test.dart) mencakup 320 dan 393 dp.

## Pertimbangan pustaka

Cuplikan pub.dev pada 1 Januari 2027 waktu lingkungan uji. Kolom unduhan adalah downloadCount30Days dari API publik saat pemeriksaan. Angka ini berubah, mencakup unduhan otomatis dan tidak mengukur pengguna unik atau pertumbuhan.

| Paket                                                                               | Unduhan 30 hari | Pertimbangan                                                                                                                                                                                                               |
| ----------------------------------------------------------------------------------- | --------------: | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| [Flutter Riverpod](https://pub.dev/api/packages/flutter_riverpod/score)             |       5.261.109 | Notifier dengan override untuk menguji pemasok data serta jam. Pembanding [flutter_bloc](https://pub.dev/api/packages/flutter_bloc/score) 2.633.211 dan [provider](https://pub.dev/api/packages/provider/score) 2.127.230. |
| [Drift](https://pub.dev/api/packages/drift/score)                                   |       2.391.321 | Transaksi, migrasi serta isolate bawaan. [sqflite](https://pub.dev/api/packages/sqflite/score) lebih banyak diunduh, 5.014.723.                                                                                            |
| [Dio](https://pub.dev/api/packages/dio/score)                                       |       6.217.174 | Batas waktu dan kebijakan pengalihan eksplisit untuk rute terautentikasi.                                                                                                                                                  |
| [Flutter Secure Storage](https://pub.dev/api/packages/flutter_secure_storage/score) |       7.902.759 | Tempat sesi dan antrean terpisah dari data lokal. Plugin perangkat belum diuji.                                                                                                                                            |
| [Liquid Glass Widgets](https://pub.dev/api/packages/liquid_glass_widgets/score)     |         225.313 | Efek eksperimental di satu lapis dock. Biaya GPU belum diukur.                                                                                                                                                             |

Ikuti [arsitektur Flutter](https://docs.flutter.dev/app-architecture/guide) untuk membatasi dependensi antarlapis. Tab menggunakan PageController agar geometri dan konflik gestur dapat dibandingkan dengan Kotlin. Belum ada kebutuhan deep link di buku lokal. Detail kajian ada di [riset migrasi](../../docs/riset-flutter/README.md).

## Design Studio

Buka **Atur dasbor → Design Studio**. Sesuaikan sudut, jarak, aksen putih atau biru dan waktu gerak. Pratinjau mengikuti rekening lokal dan mengunci privasi bila saldo sedang disamarkan. Coba formulir dan struk tanpa menyimpan transaksi. Terapkan desain menyimpan satu kode di preferensi Drift. Gunakan tampilan bawaan untuk kembali. Sakelar privasi dan pengurangan gerak di Studio hanya untuk pratinjau. Pengaturan aksesibilitas sistem tetap didahulukan.

Katalog browser menggunakan rekening sintetis dan komponen dari [components.dart](lib/components.dart). Jalankan `flutter run -d chrome -t tool/studio.dart` atau bangun dengan `flutter build web -t tool/studio.dart --no-web-resources-cdn --no-wasm-dry-run`. Sajikan direktori build/web melalui server HTTP lokal. Gunakan **Salin JSON** di katalog dan **Muat JSON** di aplikasi untuk mencoba preset. Skema LAJUR versi 1 hanya berisi radius, padding, motionMs dan accent selain nomor versi. Rentang valid 8–32 dp, 10–20 dp, 180–540 ms dan white atau blue. Tidak ada pemuatan kode atau URL dari preset.

Mix 2.5.0 mengatur permukaan, Naked UI 2.0.0-rc.4 menangani interaksi rekening, Remix 1.0.0-rc.7 menangani tombol, Motor 2.0.0 dan Motor Widgets 0.1.0+1 menggerakkan kapsul dan sentuhan. Flutter Animate memberi efek muncul pada struk. Widgetbook hanya untuk pengembangan. Versi kandidat rilis dikunci. Biarkan mode ini opsional sampai pengujian Moto. Tidak ada Mix Winds, Mix Protocol atau migrasi aset.

## Buku server sintetis

Secara bawaan tombol server tidak muncul dan aplikasi tetap lokal. Untuk pengujian, tetapkan origin HTTPS tepercaya tanpa path atau garis miring akhir melalui `flutter run --dart-define=LAJUR_API_ORIGIN=https://host-uji.example`. Ganti host contoh dengan server uji yang mengizinkan origin tersebut di Better Auth dan CORS. Jangan jalankan pengirim Expo untuk buku yang sama. Pilih **Atur dasbor → Buku server**, daftar atau masuk dengan akun sintetis. Mata uang awal IDR. Tutup layar untuk kembali ke SQLite. Gunakan Keluar untuk mencabut sesi. Perangkat menyimpan cookie dan antrean terpisah per origin, pengguna dan buku IDR di Secure Storage.

- Jurnal server memiliki filter rekening, bulan, catatan dan nominal. Ekspor satu halaman (hingga 30 baris) atau semua mutasi buatan Anda pada rekening IDR aktif yang cocok dengan filter. Catatan opsional. Jurnal lokal, portofolio lokal dan perbandingan arus kas juga dapat disimpan melalui pemilih dokumen Android atau disalin ke papan klip.
- **Catat di server → Impor mutasi** menerima hingga 20 mutasi, lewat tempelan atau berkas UTF-8 Android. Format teks memakai `R01;2026-12-31 10:15;-3000;Kopi`. Untuk CSV atau TSV, pilih pemisah dan petakan kolom referensi, tanggal, rupiah dan catatan. Tanggal tanpa jam berlaku pukul 00:00 zona buku. Periksa mutasi dan saldo akhir sebelum menyimpan.
- **Periksa mutasi → Riwayat impor Flutter** menampilkan kelompok dari bukti impor lama dan baru. Buka kelompok untuk memeriksa arus bersih serta rincian mutasi yang masih tercatat di rekening asal.
- **Penerima** menampilkan arus bersih dan transaksi terkait di rekening IDR aktif. Tinjau nama saat menambah atau melepas alias.
- **Aturan kategori → Susun aturan** mengatur prioritas aturan berbasis kata. Tinjau urutan sebelum menyimpan.
- Kelompok utuh yang memenuhi syarat dapat dipindahkan ke Sampah setelah memeriksa jumlah mutasi dan saldo setelahnya. Pulihkan mutasi dari menu Sampah.
- Perintah transaksi masuk antrean sebelum pengiriman. Gunakan Coba lagi dengan UUID tetap atau Minta pembatalan untuk memeriksa hasil di server. Perintah yang sudah dicatat tetap ada di jurnal. Perubahan saldo mengikuti pembacaan server. Pembuatan entitas, pembayaran tagihan dan pemulihan sampah memakai endpoint tersendiri tanpa antrean. Muat ulang jika koneksi terputus sebelum mencoba lagi.
- **Rencana, aset dan pengaturan** memuat tagihan, pinjaman, kendaraan, target, portofolio, kekayaan bersih, kategori, tag, anggaran dan sampah. Lihat [batas tiap alur](../../docs/FLUTTER-PARITAS.md). Salinan transaksi memerlukan izin terpisah. Belum ada impor data Expo.

### Pulihkan akses

Untuk mengganti kata sandi saat masuk, buka **Rekening dan akses → Ubah kata sandi**. Simpan dengan kata sandi saat ini. Perangkat ini memulihkan sesi yang baru dan perangkat lain perlu masuk ulang. Antrean buku tetap dapat diperiksa.

Di **Buku server → Lupa sandi atau perlu verifikasi?**, gunakan email akun uji. Jika server mengaktifkan email, pilih kirim ulang verifikasi dan buka tautan verifikasi di browser, atau minta tautan pemulihan. Untuk mengganti sandi, salin tautan pemulihan asli dari email, lalu tempel di aplikasi. Jaga kerahasiaannya karena papan klip dapat dibaca aplikasi lain. Pilih sandi baru minimal 8 karakter dan maksimal 72 bita. Masuk ulang setelah perubahan.

Flutter hanya menerima format tautan Better Auth dari origin HTTPS yang dikonfigurasi dengan tujuan kembali ke /reset-password di origin yang sama. Token dikirim melalui isi POST. Aplikasi tidak membuka URL tempelan dan tidak menyimpan token. [Uji API](tool/recovery_test.dart) dijalankan dari root memakai `bash apps/flutter/tool/recovery.sh` setelah API sintetis lokal aktif. Port 8092 dipakai sementara dengan kotak masuk simulasi. Tanpa kunci pengiriman atau layanan email eksternal.

### Selaraskan batas kategori

Di Buku server → Rencana, aset dan pengaturan → Anggaran kategori, pilih rencana dan periode lalu **Selaraskan batas**. Pasangkan dulu semua rekening rencana di Salin otomatis. Gunakan rencana kategori IDR satu bulan kalender penuh dengan zona buku lokal. Baris yang ditinjau berisi kategori bawaan yang cocok pada semua pasangan. **Tambah gabungan** membuat satu baris dari beberapa kategori dan memakai awal periode yang dipilih.

Pilih **Ke server** atau **Ke perangkat**. Periksa total kategori yang cocok dan nilai sebelumnya. Hanya batas positif yang berbeda untuk bulan tersebut yang disalin setelah persetujuan. Untuk baris gabungan, **Ke server** menyalin jumlah setelah semua kategori tersebut memiliki batas lokal positif. **Ke perangkat** menawarkan baris satu kategori. Jika data berubah, buka kembali periode untuk memeriksa ulang. Penyuntingan manual satu baris tetap tersedia.

### Pinjaman dan cicilan

**Analisis → Simulasi pinjaman** tersedia di buku lokal saat nominal terlihat. Isi sisa pokok, bunga tahunan (0 sampai 99,9999%), cicilan bulanan dan tambahan opsional. [Kalkulator](lib/data/loan_projection.dart) menghitung bunga dari sisa pokok sebelum pembayaran di akhir bulan. Bunga dibulatkan ke rupiah terdekat tiap bulan, setengah rupiah ke atas. Geser bulan untuk memeriksa pembagian cicilan hingga pembayaran terakhir. Jika pembayaran tidak menutup bunga atau pokok masih tersisa setelah 1.200 bulan, aplikasi memberi peringatan. Simulasi tidak mencakup biaya lain, tidak menghubungi server dan hilang ketika ditutup. [Uji simulasi](test/loan_simulation_test.dart).

Di **Buku server → Rencana, aset dan pengaturan → Pinjaman**, buka pinjaman pribadi IDR milik sendiri untuk melihat kemajuan, proyeksi dan saldo penutupan tiap hari perubahan pokok (UTC). **Atur cicilan bulanan** menyimpan rencana tanpa memotong saldo. Kosongkan untuk menghapusnya. Proyeksi server membulatkan ke sen sebelum ditampilkan dalam rupiah sehingga hasil bisa sedikit berbeda dari simulasi lokal.

- **Catat cicilan** meminta total dan bagian bunga sesuai rincian pembayaran uji. Contoh Rp21.000 dengan bunga Rp1.000 mengurangi pokok Rp20.000. Periksa kategori bunga, saldo rekening dan sisa pokok sebelum menyimpan. Tidak ada pengiriman uang.
- [Antrean](lib/data/loans.dart) memakai UUID yang sama saat mencoba lagi. [Server](../../packages/backend/src/services/transactions/reviewed-command.ts) mencatat pasangan transfer pokok dan pengeluaran bunga dalam satu transaksi basis data. Jika bunga kosong atau nol, hanya pasangan transfer yang dibuat. Rencana usang dan pembayaran pokok berlebih ditolak.
- [Uji API](tool/loans_test.dart) mencakup permintaan bersamaan, pembatalan sebelum pencatatan, pemulihan antrean, kegagalan kategori dan pelunasan. Termasuk pembatalan dan pemulihan pelunasan setelah tersimpan.
- **Kelola cicilan** tetap tersedia sesudah lunas. Pilih **Batalkan cicilan** atau **Pulihkan cicilan**, lalu tinjau rekening, pokok, bunga dan dampak saldo. Kembali tidak mengubah catatan. Pembatalan hanya memindahkan transaksi ke sampah, tanpa memindahkan uang. [Bukti layar dan uji](../../docs/review-flutter-indonesia/cicilan/README.md).
- Gunakan server dari revisi yang sama. [Pencarian bukti asal](../../packages/backend/src/services/transactions/reviewed-installments.ts) mencocokkan semua ID, versi dan pemilik. Hanya cicilan dengan bukti lengkap, rekening aktif dan masa pemulihan yang masih berlaku dapat dipulihkan. Bunga terkait dikunci dari perubahan tersendiri lewat jurnal Flutter. Pembayaran lama tanpa bukti tidak dipasangkan otomatis.

### Tagihan berulang

Di **Buku server → Rencana, aset dan pengaturan → Tagihan**, pilih **Tambah** untuk membuat jadwal mingguan, dua mingguan, bulanan, tiga bulanan, enam bulanan atau tahunan. Jadwal mengikuti tanggal dari server. Buka tagihan untuk melihat jatuh tempo, rekening dan nominal. **Riwayat periode** memuat enam periode per halaman. Untuk tanggal, pilih hari dari daftar yang memuat nama hari dan tanggal, gulir ke bawah atau gunakan **Ketik tanggal**. Garis biru menandai hari ini sesuai zona waktu buku. Pilihan berwarna putih dengan tanda centang.

- **Bayar** mencatat pengeluaran IDR di rekening server setelah konfirmasi. Tidak ada uang yang dikirim ke penyedia layanan. **Lewati** memajukan satu periode tanpa mendebit saldo. **Hentikan** menonaktifkan jadwal.
- Isi **Jumlah periode** untuk jadwal terbatas. Bayar dan Lewati masing-masing menghabiskan satu periode. Hentikan dan aktifkan lagi sebelum selesai untuk melanjutkan dari periode yang sama. Setelah jatah habis, lihat riwayat.
- **Ubah jadwal** meninjau nama, nominal IDR, frekuensi dan jatuh tempo berikutnya untuk jadwal manual aktif. Perubahan berlaku mulai periode terbuka dan memakai bukti perintah server.
- Pada jadwal IDR yang memenuhi syarat, pilih **Aktifkan catat otomatis** dan tinjau nominal, rekening serta jatuh tempo. Periode pertama harus setelah hari ini dalam zona buku. Server akan membukukan pengeluaran saat jatuh tempo. Pilih **Matikan catat otomatis** untuk kembali ke konfirmasi manual. Kedua tindakan bisa diperiksa lewat bukti antrean.
- Sebelum Bayar atau Lewati dikirim, aplikasi menyimpan [pengingat pemeriksaan](lib/data/bills.dart) di Secure Storage sesuai server, pengguna dan buku. Respons yang sesuai menghapus pengingat. Jika hasil belum pasti, buka nominal lalu pilih **Periksa hasil tagihan**. Pemeriksaan membaca periode semula serta transaksi terkait untuk pembayaran, tanpa mengirim ulang.
- Jika bukti belum cocok, pilih **Kembali** agar pengingat tetap ada, lalu periksa jurnal dan riwayat. **Tutup pengingat** mengizinkan tindakan tagihan berikutnya. Menutup pengingat tidak mengubah saldo atau membatalkan permintaan. Pembuatan dan perubahan status memakai antrean perintah terpisah yang dijelaskan di bawah.
- **Buat jadwal**, **Hentikan** dan **Aktifkan lagi** menyimpan perintah sebelum menghubungi server. Setelah koneksi putus, buka nominal lalu **Periksa bukti**. Jika perlu, **Kirim ulang** memakai ID perintah semula. Pembatalan hanya dapat menghentikan perintah yang belum diterima. Periksa kembali daftar untuk melihat status saat ini. Bukti lama tidak mengubah status baru.
- Penghentian berlaku di LAJUR dan tidak membatalkan layanan di penyedia. Pengaktifan kembali melanjutkan periode terbuka yang sama. Tersedia untuk jadwal pengeluaran manual IDR milik sendiri dengan rekening aktif, tanpa tanggal akhir, pencocokan otomatis, pencatatan otomatis atau surel. Untuk jadwal nonaktif lainnya, buka riwayat.
- [Bukti layar dan uji](../../docs/review-flutter-indonesia/jadwal/README.md) memakai respons simulasi dan API lokal terpisah. Gunakan backend dari revisi yang sama. Dua perintah baru dengan ID berbeda tetap dianggap dua jadwal, sekalipun nama dan nominalnya sama.

### Ringkasan server

Di **Rencana, aset dan pengaturan → Kekayaan bersih**, pilih **Ubah rentang** untuk laporan bulanan sampai 24 bulan. **Lihat pendorong** memakai tanggal yang sama dan merinci arus kas bersih serta hasil investasi dari perubahan harga, dividen, biaya dan pajak. Angka hasil per portofolio mengikuti API server. Perhatikan peringatan harga atau kurs bila laporan memakai perkiraan.

Di **Rekonsiliasi → Ekspor ringkasan CSV**, periksa rentang, zona dan jumlah periode. Simpan berkas di Android atau salin ke papan klip. CSV memakai nominal, sisa perubahan dan penanda perkiraan dari laporan yang ditampilkan.

**Kontribusi investasi** membaca setoran dan penarikan portofolio dari buku server. Ubah rentang sampai 24 bulan, lalu buka periode untuk melihat sisa pemasukan dan rincian portofolio pada zona buku.

Buka nominal lalu pilih **Ringkasan server**. Laporan dibaca saat dibuka, tanpa menambahkan saldo server ke saldo perangkat. Kekayaan bersih mengikuti penjumlahan aset dan kewajiban bertanda pada laporan enam bulan. Warna dan angka menunjukkan arah nilai, sedangkan panjang batang menunjukkan besarnya. Acuan harga yang tidak lengkap ditandai.

Rekening tunai mencakup rekening aktif milik sendiri yang masuk statistik. Tersedia hingga lima rencana pribadi selain transfer dari halaman pertama dan lima tagihan aktif terjadwal. Rencana dan tagihan tidak ditambahkan ke saldo. Tutup dan buka kembali untuk memperbarui angka.

### Pemulihan saat jaringan terganggu

Jika pemulihan sesi gagal karena jaringan, pilih **Coba pulihkan sesi**. Saat masuk, membuka nominal, memuat ulang atau kembali ke layar Buku server dengan perintah tertunda, aplikasi memeriksa bukti jika layar aktif dan nominal terbuka. **Periksa bukti** hanya membaca status. Jika belum ada bukti, perintah tetap di perangkat. **Kirim ulang** meminta pengiriman dengan kunci yang sama. Permintaan pembatalan yang belum tuntas memerlukan **Lanjutkan pembatalan**.

Untuk tagihan, pemeriksaan mencocokkan periode dan, jika dibayar, transaksi pengeluaran. Buka **Periksa hasil tagihan** untuk meninjau bukti terbaru dan menutup pengingat sendiri. Tidak ada pembayaran ulang otomatis. [Skenario dan tangkapan baru](../../docs/review-flutter-indonesia/pemulihan/README.md).

Jika satu perintah yang disetujui belum memiliki bukti, pilih **Coba otomatis hingga 3 kali**. Aplikasi menjadwalkan percobaan setelah 3, 8 dan 20 detik secara berurutan selama halaman tetap aktif. Hanya kegagalan jaringan atau HTTP 408, 503 dan 504 yang melanjutkan jadwal. Setiap percobaan memeriksa bukti dahulu dan hanya mengirim bila server menjawab 404 untuk bukti tersebut. Kunci perintah tetap sama. Jadwal berhenti pada konflik, pembatalan, keluar, privasi aktif atau ketika aplikasi ditinggalkan. **Hentikan percobaan** membatalkan jadwal berikutnya. Perintah yang sudah dikirim tetap perlu diperiksa di server.

### Kelola buku server

Di **Rencana, aset dan pengaturan**, [menu tambahan](lib/organizer.dart) meminta konfirmasi sebelum menyimpan. Perubahan ini tidak memakai antrean transaksi. Setelah gangguan jaringan, muat ulang dan periksa hasil sebelum mengulangi.

- Tambah penerima atau ubah namanya dari 200 penerima pertama. Buat platform dan catat modal investasi privat IDR pada hari ini. Modal dicatat tanpa debit rekening.
- Buka **Investasi privat** untuk melihat nilai tercatat, biaya perolehan, distribusi, laba atau rugi dan riwayat peristiwa. Layar menandai estimasi jika belum ada valuasi. Riwayat dan ringkasan mengikuti pembacaan server yang sama.
- Dari detail investasi aktif, tinjau pencatatan modal awal di luar kas atau masukkan valuasi IDR tanpa arus kas. Pemeriksaan bukti dan pembatalan tersedia bila respons terputus.
- Buat pelacak berbatas rupiah, buka lagi dan tambahkan transaksi. Periksa pemasukan dan pengeluaran dari server. Kelompok memerlukan minimal dua transaksi. Keduanya menawarkan transaksi pribadi selain transfer pada halaman pertama jurnal tanpa filter.
- Buat aturan kategori menurut kata di catatan pengeluaran. Pratinjau menampilkan hingga lima contoh. Buka kembali aturan untuk mengaktifkan atau menonaktifkannya. Aturan hanya berlaku pada [transaksi yang memenuhi syarat](../../packages/backend/src/services/transaction-automations/eligibility.ts). Entri manual dikecualikan. LAJUR tidak menerapkan aturan ke riwayat.
- **Periksa mutasi** menampilkan kandidat transfer dengan selisih nominal, transaksi tertunda, riwayat rekonsiliasi dan kelompok impor dari API server. Daftar dibatasi 30 hasil per tampilan. Tidak ada penggabungan otomatis atau perubahan saldo.

### Salin otomatis dari server

Pada varian Buku server, buka **Salin otomatis**. Pilih pasangan rekening dan periksa saldo lokal sebelum memberi izin. Pengaturan ini mati secara default, termasuk setelah migrasi SQLCipher v5 ke v6. Batasnya adalah waktu pencatatan di server setelah izin, termasuk transaksi baru bertanggal lampau. Saldo awal tidak disalin.

Izin mencakup transaksi pribadi biasa dengan kategori server yang dipetakan pada saat persetujuan. Buku memperbarui saldo lokal saat membuka atau memuat ulang halaman server yang terlihat, termasuk saat kembali dari privasi. Status tertunda perlu diperiksa kembali. Izin masuk saja tidak mengunggah, mengganti atau menghapus catatan. Matikan per rekening lewat menu yang sama atau **Matikan salinan otomatis** di pengaturan perangkat saat luring. [Bukti dan batas](../../docs/review-flutter-indonesia/masuk/README.md).

### Tinjau transaksi mirip

Dalam Buku server pilih **Periksa transaksi mirip** untuk catatan searah dengan nilai dan hari lokal yang sama di rekening pasangan. Bandingkan waktu, metode, kategori dan catatan. Pilih kandidat untuk mempertahankan saldo atau **Ini transaksi berbeda** untuk menghitung dampak penambahan. Kembali dari konfirmasi mengembalikan pilihan tanpa menyimpan. Penautan mengunci catatan terhadap penghapusan mandiri. Koreksi nominal dan catatan dilakukan terpisah lewat Buku server.

[SQLCipher v7](lib/data/incoming_store.dart) mempertahankan ID yang tertahan selama izin berlaku, termasuk saat salah satu kandidat berubah atau sudah tertaut. Buku yang disamarkan menyembunyikan isi dan menjeda pemeriksaan. [Layar, rekaman dan pengujian](../../docs/review-flutter-indonesia/cocok/README.md).

### Kirim satu transaksi saat terhubung

1. Pada varian server, pasangkan rekening melalui **Salin otomatis** dan tunggu pemuatan berhasil. Izin ini juga mengaktifkan penyalinan masuk. Bila hanya ingin mengirim, gunakan jalur manual di bawah. Buku setempat tetap dapat dipakai tanpa sesi.
2. Kembali ke tab lokal. Catat pengeluaran atau pemasukan baru di rekening dan kategori yang cocok. Di **Periksa transaksi**, ketuk **Kirim ke server?** untuk melihat pengguna, nama rekening dan kategori tujuan, catatan serta saldo acuan server yang memperhitungkan persetujuan sebelumnya. **Izinkan satu transaksi** berlaku untuk draf ini saja. Ketuk **Akan dikirim** untuk membatalkan. **Ubah isian** menghapus pilihan. **Simpan** mencatat transaksi dan izin sekaligus di SQLCipher v9.
3. Buka atau muat ulang **Buku server** dengan nominal terlihat. Pemrosesan otomatis mengambil hingga tiga catatan secara berurutan selama sesi aktif. Periksa **Pengiriman lokal** bila tertahan. Perubahan saldo, nama rekening atau kategori tujuan, serta kemungkinan duplikat menunda pengiriman. Entri tertahan menghambat antrean di belakangnya. Batalkan izin dan periksa kedua jurnal sebelum mengirim manual. Saldo acuan berikutnya tidak disesuaikan diam-diam.
4. Mengubah, membuang catatan lokal atau mencabut izin rekening membatalkan izin kirim yang belum diproses. Setelah perintah disiapkan, catatan dikunci sampai ada bukti server. Periksa bukti atau minta pembatalan menggunakan antrean yang ada. Bila data tujuan berbeda, aplikasi menyembunyikan pilihan kirim ulang. Tidak ada pengiriman latar saat aplikasi ditutup. [Bukti dua sesi, layar dan batas](../../docs/review-flutter-indonesia/kirim/README.md).

Gunakan **aplikasi dan API dari revisi yang sama**. [Periksa perubahan](../../docs/review-flutter-indonesia/tujuan/README.md) membedakan izin tertahan sebelum pengiriman dari perintah yang memerlukan bukti. Server memeriksa nama rekening dan kategori serta kunci kategori di dalam transaksi database. Izin yang masih menunggu di versi 8 ditahan karena tidak menyertakan nama kategori saat pengguna memberi izin. Untuk perintah lama yang sudah disiapkan, periksa bukti dahulu. Jika tidak ada bukti, minta pembatalan dan pastikan hasilnya sebelum melakukan pengiriman manual. Jangan menghapus data aplikasi untuk mengatasi antrean.

### Bila saldo sama tetapi pengiriman ditahan

Dalam alur **Kirim saat terhubung?**, server memeriksa mutasi yang sudah dibukukan dengan rekening, nominal, arah dan hari kalender yang sama. Kaki transfer, penyesuaian saldo dan mutasi penulis lain pada rekening milik sendiri ikut menahan pengiriman tanpa masuk ke daftar salinan pribadi. Setelah izin, server mencocokkan ID dan versi transaksi dengan daftar yang sudah tertaut. Transaksi serupa yang dibuat sebelum atau tepat saat izin diberikan juga menahan pengiriman. Riwayat lama tetap di server. Hari mengikuti zona buku lokal saat pemeriksaan. Jika ada perubahan yang belum ditinjau, buka **Periksa bukti**. Tanpa bukti, pilih **Minta pembatalan** dan periksa hasilnya. Menutup konfirmasi dengan Kembali tidak mengirim permintaan pembatalan.

Setelah pembatalan, periksa jurnal server secara manual untuk catatan sebelum izin. Catatan tersebut tidak muncul di daftar transaksi mirip hasil salin otomatis. Jika catatan memang sama, jangan kirim ulang. Jika ada dua pembelian berbeda, periksa keduanya sebelum mencatat secara manual.

Untuk catatan sesudah izin, tunggu pemeriksaan masuk lalu bandingkan transaksi mirip. Tautkan hanya jika kedua catatan mewakili transaksi yang sama. Untuk pembelian sah kedua, pastikan catatan sebelumnya sudah ditautkan dan periksa jurnal sebelum mengirim manual. [Skenario saldo tetap](../../docs/review-flutter-indonesia/serentak/README.md) mencakup batas hari Indonesia dan pengiriman ganda dengan UUID sama. Perintah lama yang belum memakai pembandingan ini, antrean hasil pemulihan dari SQLCipher tanpa bukti status terakhir, serta konflik server memerlukan pemeriksaan atau pembatalan sebelum melanjutkan. Gunakan aplikasi dan API dari revisi yang sama.

### Salin transaksi setelah diperiksa

1. Buka **Kirim dari buku lokal**, pilih transaksi dan petakan rekening server secara eksplisit. Untuk transfer pilih dua rekening berbeda. Periksa tanggal, kategori dan saldo lalu tekan **Kirim transaksi**. Saldo awal tidak dikirim. UUID percobaan disimpan di SQLite, antrean menunggu bukti sebelum transaksi keluar dari daftar.
2. Di jurnal server, buka pemasukan atau pengeluaran pribadi → **Salin ke buku lokal**. Pilih rekening dan kategori lokal. Setelah konfirmasi, aplikasi membaca ulang transaksi, memeriksa saldo lokal lalu menyimpan catatan dan tautan ID secara atomik. Transfer dari server, pembayaran terpisah, transaksi terencana atau tertunda, serta rekening orang lain tidak dilayani melalui alur ini.
3. [Tautan](lib/data/bridge.dart) berlaku untuk satu origin, pengguna dan buku. Penyalinan mengaitkan buku lokal ke akun tersebut. Jangan pakai buku lokal bersama orang lain. Salinan tetap tersedia lokal setelah keluar. Penghapusan di satu buku tidak menghapus transaksi di buku lain. Catatan yang sudah dimasukkan secara terpisah sebelumnya tidak bisa dikenali sebagai duplikat dari nominal saja.
4. Saat membuka Buku server, menampilkan nominal, memuat ulang atau kembali dari aplikasi lain, [pemeriksaan lintas periode](../../docs/review-flutter-indonesia/salinan/README.md) membandingkan nominal dan catatan salinan tertaut dalam kelompok hingga 50 ID. Pemeriksaan berjalan saat layar aktif, nominal terbuka dan antrean kosong. Filter serta halaman jurnal tidak membatasi pemeriksaan. Jika pemeriksaan gagal, gunakan **Cek ulang salinan**.
5. Ketuk **salinan berbeda** lalu pilih transaksi. Alternatifnya, buka **Periksa koreksi → Periksa salinan lokal** di jurnal. Periksa nilai lama, nilai server dan dampaknya pada saldo sebelum **Terapkan koreksi lokal**. Aplikasi membaca ulang versi server dan memeriksa saldo, isi lokal serta tautan. Jurnal dan riwayat diperbarui bersama. Riwayat menyimpan hingga sepuluh nilai sebelumnya di layar. Salinan terbatas tidak dihapus otomatis.
6. Skema 3 mempertahankan tautan lama tanpa menebak asalnya. Koreksi dibatasi pada transaksi pribadi sederhana dari rekening yang terverifikasi sejak tautan dibuat. Tanggal, metode, kategori dan rekening lokal tetap. Muat ulang setelah perubahan lain. Pemeriksaan ini tidak mengunci server selama penulisan di perangkat.

### Rekening dan akses

- Dari **Buku server → Rekening dan akses**, ubah nama rekening, arsipkan, aktifkan kembali, atur perhitungan saldo atau kelola anggota. Pengirim memilih akses baca atau tulis untuk transaksi milik penerima. Tinjau alamat dengan saksama karena server dapat mengirim email setelah konfirmasi.
- Terima atau tolak undangan rekening, batalkan undangan terkirim dan cabut akses. **Dibagikan kepada saya** memuat pratinjau saldo dan hingga 30 transaksi. Saldo rekening orang lain terpisah dari total pribadi. Akun rumah tangga dan penulisan transaksi pada rekening bersama dari Flutter belum tersedia.
- **Sesi aktif** menampilkan tanggal aktivitas. Akhiri sesi lain mempertahankan sesi saat ini. Uji [salin buku dan pencabutan](tool/bridge_test.dart) memakai dua pengguna sintetis pada server lokal dengan pengiriman email dinonaktifkan.

### Uji integrasi terisolasi

Setelah API uji siap, jalankan `bash tool/recovery.sh` dari `apps/flutter` untuk memeriksa pemulihan dengan HTTPS dan email simulasi. Tetapkan `LAJUR_TEST_BROWSER=/usr/bin/chromium` bila ingin memeriksa tautan verifikasi di Chromium melalui Playwright proyek.

Dari root dengan dependensi npm terpasang dan Docker siap, jalankan `bash scripts/mobile-dev.sh`. Setelah API lokal siap, jalankan `flutter test --concurrency=2 test tool/server_test.dart tool/bridge_test.dart tool/organizer_test.dart tool/bills_test.dart tool/loans_test.dart` dari apps/flutter. Adaptor khusus tes mengarahkan permintaan sintetis ke 127.0.0.1:8090 dengan origin pengembangan, memeriksa pengalihan dinonaktifkan dan menggunakan memori untuk brankas. Tes ini tidak menguji TLS, Android Keystore atau pematian proses OS. Uji tanpa server tetap menggunakan `flutter test`.

Jalankan `bash tool/evidence.sh /tmp/lajur-bukti-baru` untuk membuat ulang [bukti](../../docs/review-flutter-indonesia/README.md) dari tes dengan data sintetis. Gunakan direktori baru.

## Koreksi tagihan tanpa mengubah saldo

Di **Buku server → Rencana, aset dan pengaturan → Tagihan**, pilih tagihan manual aktif. Gunakan **Bayar** untuk membuat pengeluaran baru atau **Tautkan pengeluaran** jika sudah dicatat. Periksa waktu, rekening dan saldo sebelum menautkan. Dari **Riwayat periode**, pilih **Buka ulang periode** untuk memperbaiki status terakhir. Pengeluaran lama tetap ada, termasuk pengeluaran dari tombol Bayar. Setelah konflik, periksa bukti dan minta pembatalan bila belum tercatat. [Bukti, kondisi dan batas](../../docs/review-flutter-indonesia/periode/README.md).

Alur ini mendukung cicilan terbatas. Buka ulang periode terakhir dari **Riwayat periode** untuk mengaktifkan kembali cicilan yang sudah selesai dan menautkan kembali pengeluaran yang sesuai.

Untuk cicilan manual aktif, **Ubah jadwal → Jumlah periode total** meninjau periode yang sudah terpakai dan sisa baru. Sisakan setidaknya satu periode untuk jadwal yang terbuka.

Untuk merekam ulang di host, jalankan dari apps/flutter dengan dependensi terkunci dan direktori keluaran kosong di luar repo.

```sh
RECEIPT_OUT=/tmp/lajur-periode PERIOD_MOTION=1 flutter test --no-pub test/server_widget_test.dart --plain-name 'Koreksi periode'
ffmpeg -framerate 25 -i /tmp/lajur-periode/320-frame-%03d.png -c:v libx264 -pix_fmt yuv420p -crf 15 -movflags +faststart /tmp/lajur-periode/320-tautkan.mp4
```

## Zona buku dan hari jatuh tempo

Di **Buku server**, ketuk zona di samping saldo. Jam di setiap baris menunjukkan waktu saat panel dibuka. Pilih WIB, WITA atau WIT, periksa perubahan lalu simpan. Semua sesi akun memakai pengaturan yang sama setelah memuat ulang. Buku di perangkat tetap mengikuti pengaturan lokal. Tombol disembunyikan ketika nominal disamarkan atau ada operasi tertunda yang perlu diperiksa.

Gunakan API dari revisi yang sama. Flutter mengirim zona yang terakhir dibaca dan pilihan baru melalui `PATCH /user/settings/timezone`. Jika sesi lain sudah mengubahnya, aplikasi memuat ulang pilihan terkini. Bila respons hilang, periksa pilihan yang tersimpan sebelum mencoba lagi. Kontrak Expo tetap tersedia. Bulan transaksi di dekat tengah malam bisa berubah saat berganti zona. Saldo, waktu asli transaksi serta tanggal kalender tagihan tetap.

Label tagihan terbuka mengikuti pergantian hari dan dihitung ulang saat aplikasi aktif kembali. Tanggal jatuh tempo lokal mengaktifkan Catat dan Lewati di detail jadwal. Untuk jadwal manual, pergantian hari tidak mencatat pembayaran. Pekerjaan server mengikuti zona pemilik (bawaan WIB). Pencatatan otomatis hanya berlaku pada jadwal dengan autoRecord aktif. Waktu transaksi adalah tengah malam setempat pada tanggal jatuh tempo. Server memeriksa setiap jam dan memproses pengingat setiap dua jam. Tidak ada jaminan pengiriman tepat tengah malam.

Lihat [bukti dan batas](../../docs/review-flutter-indonesia/zona/README.md). Untuk mereproduksi tampilan di host dari `apps/flutter` jalankan

```sh
mkdir -p /tmp/lajur-zona
RECEIPT_OUT=/tmp/lajur-zona ZONE_MOTION=1 flutter test --no-pub test/book_day_test.dart
ffmpeg -framerate 25 -i /tmp/lajur-zona/320-frame-%03d.png -c:v libx264 -pix_fmt yuv420p -crf 15 -movflags +faststart /tmp/lajur-zona/320-zona.mp4
```

Untuk seluruh integrasi setelah server uji terisolasi siap, jalankan `flutter test --no-pub --concurrency=1 tool/*_test.dart`. [Kasus zona](tool/server_zone_test.dart) memerlukan dua akun sintetis yang dibuat oleh tes.

## Tautkan pokok pinjaman dari jurnal

Di Buku server buka **Rencana, aset dan pengaturan → Pinjaman → pilih pinjaman → Tautkan pokok lama**. Pilih pengeluaran yang hanya berisi pokok. Periksa sisa utang dan saldo sumber sebelum menyimpan. Bunga yang sudah dicatat terpisah tetap menjadi pengeluaran. Jangan tautkan total yang masih mencakup bunga atau biaya. Untuk membatalkan pengelompokan, buka **Kelola cicilan → Lepas tautan**. Pengeluaran asli tetap di jurnal.

Untuk satu pengeluaran yang sudah mencakup pokok dan bunga, pilih **Pisahkan pokok dan bunga**. Masukkan bunga sesuai bukti pembayaran dan periksa kategorinya. Pokok dihitung dari total dikurangi bunga. Periksa sisa pinjaman dan saldo rekening sebelum menyetujui. Setelah tautan dilepas, pokok dan bunga tetap dua pengeluaran terpisah. Lewati pembayaran yang mencakup biaya lain.

Flutter dan API harus berasal dari revisi yang sama. Perintah `linkPrincipal` dan `unlinkPrincipal` menggunakan bukti antrean yang sama dengan koreksi cicilan. Pencatatan cicilan baru dengan bunga tetap lewat **Catat cicilan**. Lihat [bukti, perhitungan dan batas](../../docs/review-flutter-indonesia/pokok/README.md).

Untuk mereproduksi dari `apps/flutter` dengan server uji terisolasi pada port 8090 jalankan

```sh
flutter test --no-pub tool/principal_test.dart
mkdir -p /tmp/lajur-pokok
RECEIPT_OUT=/tmp/lajur-pokok flutter test --no-pub --dart-define=PRINCIPAL_MOTION=true test/loans_test.dart
ffmpeg -framerate 25 -i /tmp/lajur-pokok/320-frame-%03d.png -c:v libx264 -pix_fmt yuv420p -crf 15 -movflags +faststart /tmp/lajur-pokok/320-pokok.mp4
```
