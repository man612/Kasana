# Lajur. • 2 Januari 2027 WIB

Pintasan Yasman **`lanjut lajur paling baru`** memakai prosedur di [AGENTS.md](../AGENTS.md). Baca bagian ini, lalu milestone paling baru untuk mengetahui hasil terakhir dan langkah berikutnya. Checkpoint yang berlaku adalah HEAD GitHub cabang `product/flutter-indonesia`.

## Flutter · periode pelacak pengeluaran manual

Di **Pelacak pengeluaran**, tanggal mulai dan selesai bisa diisi saat membuat pelacak atau ditinjau kembali melalui **Atur periode**. Tanggal mengikuti zona buku dan mencakup seluruh hari terakhir. Pilihan mutasi pribadi memakai rentang yang tersimpan. Ringkasan tetap menampilkan mutasi yang sudah tertaut.

Analisis, uji widget 320 dan 393 dp, API sintetis, typecheck dan lint lulus. Uji WIT membedakan transaksi pada 14.59.59,999 dan 15.00 UTC, memeriksa pengulangan perubahan, penolakan tinjauan sesi lain dan penolakan akses pihak lain. Berikutnya, tampilkan rincian arus menurut periode pelacak. Saran berbasis AI tetap ditunda.

## Flutter · batas total periode antar buku

Di **Anggaran kategori → pilih periode → Batas total periode**, tetapkan plafon rupiah bulanan di server atau salin plafon antara server dan perangkat dengan tinjauan. Penyelarasan memerlukan zona sama dan pasangan seluruh rekening perangkat ke rekening anggaran. Nilai nol berarti tanpa batas. Batas kategori tersimpan tersendiri.

Migrasi, analisis, uji Flutter 320 dan 393 dp, dua skenario API sintetis, typecheck dan lint lulus. Uji mencakup penolakan pasangan tidak lengkap, konflik dua sesi, salin ke kedua arah, pengosongan plafon dan pengulangan permintaan. Batas kategori dan saldo tetap sama. Berikutnya, lanjutkan periode pelacak pengeluaran non-AI.

## Flutter · inventaris barang

Di **Rencana, aset dan pengaturan → Inventaris barang**, catat nama, harga beli IDR dan tanggal beli. Rincian menampilkan nilai tercatat serta riwayat penyesuaian menurut zona buku. Tinjauan memerinci nilai sebelumnya, nilai baru dan selisih. Inventaris menyimpan nilai hingga sen dan menerima nilai nol. Pengaitan ke laporan kekayaan masih terbuka.

Migrasi, analisis Flutter, uji widget 320 dan 393 dp, typecheck dan lint modul lulus. Uji sintetis memeriksa tanggal kalender setelah pembuatan, pengulangan UUID, konflik sesi kedua, penolakan pengguna lain, nilai awal Rp125.000,75, nilai Rp98.000,25 dan saldo kas tetap Rp35.000. Uji widget memulihkan perubahan setelah respons 503 dengan UUID yang sama. Berikutnya, lanjutkan kontrak batas total lintas buku.

[CI riwayat pembagian target](https://github.com/man612/Kasana/actions/runs/53335573152) meluluskan build ARM64 dan tanda tangan debug. Cloud menolak unduhan artefak sehingga pemeriksaan checksum unduhan masih terbuka.

## Flutter · riwayat perubahan pembagian target

**Target tabungan → Riwayat pembagian** menampilkan waktu dalam zona buku dan perubahan persentase per rekening. Nama rekening disimpan saat perubahan disetujui. Riwayat dimulai dari penyuntingan Flutter yang ditinjau dan ditulis dalam transaksi yang sama dengan pembagiannya. Halaman lanjutan membaca perubahan yang lebih lama.

Migrasi berhasil pada PostgreSQL sintetis. Uji API memeriksa satu catatan setelah permintaan diulang, rincian sebelum dan sesudah, pemisahan pemilik dan batas halaman. Enam uji Flutter 320 dan 393 dp, analisis, typecheck dan lint backend lulus. Berikutnya, lanjutkan inventaris barang di luar katalog kendaraan.

## Flutter · ubah pembagian target tabungan

Di rincian target aktif atau dijeda yang memakai persentase, **Ubah pembagian** meninjau bagian sebelum dan sesudah pada tiap rekening yang berubah. Server memeriksa versi target, pembagian sebelumnya, pemilik rekening dan jatah tersedia dalam satu transaksi. Permintaan ulang dengan hasil pembagian yang sudah cocok mengembalikan keadaan tersimpan.

Analisis, enam uji widget 320 dan 393 dp, API sintetis, typecheck serta lint backend lulus. Uji dua sesi memeriksa perubahan 25% → 30,25%, konflik penulisan lama, pengulangan dengan versi hasil yang sama, penolakan akses pengguna lain dan saldo buku tetap Rp603. Berikutnya, catat riwayat peristiwa perubahan pembagian.

## Flutter · buat target tabungan dari beberapa rekening

Di **Target tabungan → Tambah**, pilih pembagian dengan mengisi persentase pada rekening IDR yang diinginkan. Formulir menampilkan jatah setelah menghitung target aktif dan dijeda, menerima hingga dua desimal, lalu meninjau setiap bagian sebelum simpan. Server memeriksa batas 100% per rekening secara atomik. Rincian target menampilkan pembagian saat ini di samping riwayat saldo.

Analisis dan empat uji widget 320 serta 393 dp lulus. Uji API sintetis memeriksa alokasi dua rekening, penolakan jatah melebihi kapasitas sebesar 0,01%, riwayat saldo dan pemisahan pemilik. Berikutnya, tambahkan perubahan pembagian dengan versi yang ditinjau. Riwayat peristiwa perubahan pembagian masih terbuka.

## Flutter · bandingkan saldo rekening antar buku

Di **Rekening dan akses → Bandingkan saldo antar buku**, pilih satu rekening perangkat dan satu rekening biasa IDR milik sendiri di server. Ringkasan menampilkan selisih saldo tercatat dan memerinci bagian dari saldo awal serta mutasi bersih. Rekening server dibaca ulang saat dipilih. Perbandingan bersifat baca-saja.

Uji widget 320 dan 393 dp memeriksa selisih Rp1.000 dari saldo awal Rp4.000,25 dan mutasi bersih −Rp3.000,25. Rekening yang diarsipkan setelah daftar dimuat ditolak. API sintetis memeriksa saldo awal Rp50.000, saldo tercatat Rp48.750 dan penolakan akses pengguna lain. Semua 156 uji Flutter host lulus untuk revisi perbandingan saldo. Berikutnya, lanjutkan pembagian target tabungan server ke beberapa rekening.

## Flutter · perpanjang cicilan yang sudah selesai

Di **Tagihan → Riwayat periode → Tambah periode**, tentukan periode tambahan dan tinjau total baru, sisa, rekening dan tanggal jatuh tempo berikutnya. Server melanjutkan frekuensi serta patokan tanggal yang sudah tersimpan. Setelah persetujuan, satu periode baru dibuka. Riwayat pembayaran dan jurnal tetap utuh.

Uji API sintetis memeriksa tanggal tinjauan yang tidak cocok, penulisan dari dua sesi, pengulangan UUID, dua periode historis dan saldo tetap Rp48.000. Uji widget 320 dan 393 dp mencakup batal dan konfirmasi. Analisis Flutter, typecheck dan lint backend lulus. Berikutnya, lanjutkan rekonsiliasi saldo rekening antar buku dan sisa fungsi di matriks.

## Flutter · ubah jumlah periode cicilan aktif

Di **Tagihan → Ubah jadwal**, cicilan manual aktif dapat mengubah jumlah periode total. Tinjauan menampilkan jumlah yang sudah terpakai dan sisa setelah perubahan. Periode yang dibayar atau dilewati sama-sama terpakai. Server memeriksa hitungan dan versi yang ditinjau serta mempertahankan periode yang masih terbuka. Jumlah baru harus menyisakan setidaknya satu periode. Perpanjangan cicilan yang sudah selesai menjadi tahap berikutnya.

Lima skenario API sintetis, uji widget 320 dan 393 dp, analisis, typecheck, serta lint lulus. Uji menolak hitungan terpakai yang kedaluwarsa dan batas yang menutup periode aktif, menerima perubahan 2 → 3 → 2, dan memeriksa saldo serta identitas periode.

## Flutter · koreksi periode cicilan terbatas

Di **Tagihan**, pengeluaran yang sudah tercatat dapat ditautkan ke cicilan manual, termasuk periode terakhir. **Riwayat periode → Buka ulang periode** memperbaiki periode terakhir yang dibayar atau dilewati. Cicilan yang sudah selesai kembali aktif pada periode yang sama. Pengeluaran yang sudah tercatat tetap di jurnal dan bisa ditautkan kembali. Jumlah periode tetap mengikuti batas saat ini.

Analisis, 48 uji widget server, lima skenario API sintetis, typecheck backend, dan lint berkas terkait lulus. Uji dua sesi memeriksa tinjauan kedaluwarsa dan pengulangan UUID. Membuka ulang dan menautkan kembali periode terakhir mempertahankan dua entri jurnal dan saldo Rp48.000. Tinjauan 320 dan 393 dp menampilkan pengaktifan kembali sebelum konfirmasi. Berikutnya, tambahkan perubahan jumlah periode dengan pemeriksaan riwayat yang sudah terpakai.

[CI inventaris](https://github.com/man612/Kasana/actions/runs/53303591757) menandai build ARM64 dan verifikasi tanda tangan debug lulus. Cloud menolak unduhan arsip dari penyimpanan artefak, sehingga pemeriksaan checksum unduhan masih terbuka.

## Jeda Yasman · serah terima inventaris

Yasman meminta menyimpan hasil di GitHub dan menghentikan sesi ini agar AI lain bisa melanjutkan. Kode terakhir [fcf1c091](https://github.com/man612/Kasana/commit/fcf1c09125c0220188783f762554d3903b25d879) sudah diverifikasi di cabang Flutter. [CI untuk commit itu](https://github.com/man612/Kasana/actions/runs/53303591757) masih berjalan saat serah terima. Penerus memeriksa hasil CI dan APK lalu melanjutkan koreksi jadwal kompleks sesuai matriks. Samakan HEAD lokal dengan GitHub terlebih dahulu.

## Flutter · nilai inventaris kendaraan

Lanjutan dari [e680159e](https://github.com/man612/Kasana/commit/e680159e63b136561b5fbe30d493309bab86ea8f). **Rencana, aset dan pengaturan → Kendaraan** menampilkan nilai tercatat, harga dan tanggal beli, odometer, serta riwayat penyesuaian di zona buku. Formulir mendukung kendaraan bermotor, sepeda, perahu dan alat berat. Tinjauan perubahan nilai membandingkan nilai saat ini, nilai baru dan selisih. Server memeriksa versi dan nilai sebelum mencatat penyesuaian di jurnal kendaraan. Nominal di buku, jurnal dan ekspor menyimpan presisi sen.

[Tinjauan 320 dp](review-flutter-indonesia/inventaris/320-tinjau-nilai.png) dan [393 dp](review-flutter-indonesia/inventaris/393-tinjau-nilai.png). [Riwayat 320 dp](review-flutter-indonesia/inventaris/320-riwayat-nilai.png) dan [393 dp](review-flutter-indonesia/inventaris/393-riwayat-nilai.png). Pengisian nilai baru memakai rupiah utuh dan tanggal saat simpan. Riwayat menampilkan penyesuaian tercatat dari maksimal 30 baris transfer kendaraan terbaru.

Analisis, 150 tes Flutter host, typecheck, lint backend terkait dan 6 skenario API sintetis lulus. Uji API memeriksa presisi selisih Rp500,75, buku kas tetap Rp50.000, konflik tinjauan setelah perubahan dari sesi kedua dan isolasi pemilik. Uji widget memeriksa batal, simpan, riwayat dan pembaruan odometer ke 0 km.

Berikutnya, lanjutkan koreksi jadwal kompleks. Inventaris barang di luar katalog kendaraan masih memerlukan kontrak penyimpanan. Tunda uji HP sesuai mandat fase fungsi.

## Flutter · riwayat kemajuan target tabungan

Lanjutan dari [64a9497d](https://github.com/man612/Kasana/commit/64a9497d10e319146d8b3c3787f4cd8412c9027c). Di **Rencana, aset dan pengaturan → Target tabungan**, pilih target IDR untuk membuka saldo teralokasi saat ini, sisa target dan perubahan antarsaldo akhir bulan sampai sen. Riwayat memakai tanggal laporan server serta pembagian rekening yang berlaku sekarang. Periode sebelum semua rekening punya data dan bulan berjalan dikecualikan. Lembar riwayat bersifat baca-saja.

Uji sintetis mencocokkan alokasi dua rekening, penurunan Rp25,25, saldo terkini Rp225,75 dan penolakan akses pengguna lain. [320 dp](review-flutter-indonesia/target/320-riwayat-target.png) dan [393 dp](review-flutter-indonesia/target/393-riwayat-target.png) mencakup rincian, riwayat kosong dan Back.

Kode [5dad98cce](https://github.com/man612/Kasana/commit/5dad98cce24c5414b662cfafa246a53e11f00e0a) lulus analisis, 148 tes host dan 5 skenario API sintetis. [CI](https://github.com/man612/Kasana/actions/runs/53301339304) meluluskan build web, build APK ARM64 dan verifikasi tanda tangan debug. Digest arsip dan checksum [APK uji](https://github.com/man612/Kasana/actions/runs/53301339304/artifacts/18466847834) cocok. APK memuat SQLCipher ARM64. SHA-256 APK `b660bfc6e2f02d4196bcf8c2ff5b39bdd6ebd239dbf34da0492dbdd7e2c052b6`.

Berikutnya, lanjutkan inventaris umum dan perubahan nilai yang tercatat di matriks, lalu koreksi jadwal kompleks. Formulir Flutter untuk target server masih memakai satu rekening. Riwayat perubahan pembagian rekening target masih terbuka.

## Flutter · selaraskan batas anggaran gabungan

Lanjutan dari [a952dc852](https://github.com/man612/Kasana/commit/a952dc852df941610693cf14309eb688c2e3e5e7). **Anggaran kategori → Tambah gabungan** meninjau anggota dan periode efektif sebelum membuat baris server. **Selaraskan batas → Ke server** menjumlahkan batas lokal positif untuk kategori yang dipasangkan di semua rekening rencana. Pengiriman gabungan memakai nama dan keanggotaan baris yang ditinjau. **Ke perangkat** menawarkan penyalinan untuk baris satu kategori.

Dua skenario API sintetis lulus. Uji menolak anggota yang berbeda, perubahan komposisi batas lokal dengan total sama, dan penulisan dari tinjauan lama setelah perubahan sesi kedua. Batas Rp33.000 dan Rp24.000 menghasilkan Rp57.000 di server dengan saldo Rp100.000. Kedua uji widget [320 dp](review-flutter-indonesia/anggaran/320-batas-gabungan.png) dan [393 dp](review-flutter-indonesia/anggaran/393-batas-gabungan.png) mencakup penciptaan, arah penyalinan dan tinjauan. Analisis Flutter, typecheck dan lint backend terkait lulus.

Kode fitur [22d23f82d](https://github.com/man612/Kasana/commit/22d23f82d5f9b2cd84e2757fd93c0700eebef66c) lulus analisis dan 146 tes Flutter host. [CI](https://github.com/man612/Kasana/actions/runs/53299589593) meluluskan build web, build APK ARM64, dan verifikasi tanda tangan debug. Digest arsip dan checksum [APK uji](https://github.com/man612/Kasana/actions/runs/53299589593/artifacts/18467201146) cocok. APK memuat SQLCipher ARM64. SHA-256 APK `5ba8d6f022da633b0a8db6b8b6899dde79ae5562a923f7f1ab7edbfa505bbe80`.

Berikutnya, lanjutkan fungsi pada matriks. Batas total lintas buku perlu kontrak tersendiri karena server saat ini menyimpan batas per kategori. Penyempurnaan riwayat target, inventaris dan koreksi jadwal kompleks masih terbuka.

## Jeda Yasman · mandat sesi penerus

Yasman meminta menutup sesi setelah tahap pengurutan aturan kategori teruji, tersimpan dan terverifikasi di GitHub. Saat Yasman memakai **`lanjut lajur paling baru`**, aktifkan Codex Goals pada thread penerus dan jalankan prosedur [AGENTS.md](../AGENTS.md). Gunakan HEAD remote terbaru, periksa [CI cabang Flutter](https://github.com/man612/Kasana/actions/workflows/flutter-indonesia.yml?query=branch%3Aproduct%2Fflutter-indonesia), lalu lanjutkan penyelarasan antar buku dan sisa fungsi yang relevan pada matriks. Kerjakan rombak UI/UX setelah fase fungsi mengikuti [DESIGN.md](../DESIGN.md). Penyempurnaan riwayat target, inventaris umum, perluasan anggaran dan koreksi jadwal kompleks masih terbuka.

Pertahankan cakupan tetap di bawah. Uji HP dan seluruh fitur AI ditunda. Gunakan data sintetis dan Rp0. Commit serta push setiap milestone teruji, cocokkan SHA lokal dengan GitHub, dan catat hasil serta langkah berikutnya di bagian atas handoff.

## Arahan Yasman · selesaikan fungsi sebelum rombak UI/UX

Kesampingkan pengujian HP pada tahap ini. Lanjutkan pemeriksaan host, API sintetis dan CI dengan Flutter sebagai jalur utama. Prioritaskan koreksi jadwal, rekonsiliasi transaksi, penyelarasan antar buku dan fungsi wajib lain pada [matriks paritas](FLUTTER-PARITAS.md) sebelum perombakan UI/UX. Riwayat validasi Moto G45 tetap tercatat di bawah untuk tahap selanjutnya.

**Cakupan tetap produk.** LAJUR khusus Indonesia, IDR sebagai satu-satunya mata uang pengguna, dan zona buku WIB/WITA/WIT. Integrasi bank luar negeri dan pilihan mata uang lain di luar cakupan. Tunda seluruh fitur dan otomasi berbasis AI sampai Yasman meminta kembali. Otomasi berbasis aturan tetap bisa dilanjutkan. Keputusan ini juga tercatat di [AGENTS](../AGENTS.md), [produk](../PRODUCT.md) dan [matriks paritas](FLUTTER-PARITAS.md). Gunakan bagian ini sebagai mandat terbaru.

## Flutter · pengurutan aturan kategori non-AI

Lanjutan dari [0028f4d80](https://github.com/man612/Kasana/commit/0028f4d806b14cff215a01201d881ea5b5061ba2). **Aturan kategori → Susun aturan** menyediakan naik dan turun, tinjauan, batal dan simpan. Server memeriksa urutan awal di bawah kunci baris. Jika urutan tujuan sudah tersimpan, permintaan ulang mengembalikan hasil yang sama. Urutan yang disimpan dari sesi lain memerlukan tinjauan baru.

Analisis Flutter, 42 uji widget server, satu skenario API sintetis, typecheck, lint dan pemeriksaan matriks lulus. Uji 320 dan 393 dp memeriksa batal dan simpan. API menolak urutan lama dengan HTTP 409, memulihkan hasil permintaan ulang dan memisahkan akses antar pengguna.

## Flutter · rincian penerima dan alias

Lanjutan dari [f4a39b064](https://github.com/man612/Kasana/commit/f4a39b0647cfb3deeec9f5373a24ee36061a8734). **Rencana, aset dan pengaturan → Penerima** menampilkan arus bersih, jumlah mutasi, dan hingga 30 transaksi terkait dari rekening IDR aktif. Tambah dan lepas alias lewat tinjauan. Nama utama dikelola lewat Ganti nama. Pengelolaan ini memakai API penerima yang sudah ada.

Uji API sintetis memeriksa alias duplikat dari sesi kedua, isolasi pemilik, transaksi yang sudah tertaut setelah alias dilepas, dan arus keluar Rp1.000. Analisis Flutter dan 40 uji widget server lulus, termasuk rincian transaksi serta tinjauan tambah dan lepas alias di 320 dan 393 dp.

## Flutter · rekonsiliasi catatan mirip di jurnal IDR

Lanjutan dari [f319ea0e3](https://github.com/man612/Kasana/commit/f319ea0e35aedf3b4c2b09174d0b5e79c7af1a8a). Dari detail mutasi server, buka **Bandingkan catatan serupa**. Pencarian dibatasi ke rekening, arah, nominal dan hari buku yang sama. Pilih catatan yang dipertahankan, tinjau saldo akhir, lalu pindahkan catatan lainnya ke Sampah. Server memeriksa versi kedua mutasi dan saldo yang disetujui.

Empat skenario API sintetis dan 47 uji Flutter lulus. Uji WIT memisahkan mutasi sebelum tengah malam dan arah pemasukan yang sama nominal. Sesi kedua mengubah catatan yang dipertahankan saat saldo Rp44.000, sehingga versi lama ditolak. Konfirmasi baru menghasilkan Rp47.000 dan pengulangan UUID mengembalikan bukti awal. [Tinjauan 320 dp](review-flutter-indonesia/rekonsiliasi-jurnal/320-bandingkan-duplikat.png) dan [393 dp](review-flutter-indonesia/rekonsiliasi-jurnal/393-bandingkan-duplikat.png).

## Flutter · penyuntingan jadwal manual

Lanjutan dari [ed3554fc0](https://github.com/man612/Kasana/commit/ed3554fc03ecd23235e818f455ad5693e83600c5). **Tagihan → Ubah jadwal** meninjau nama, nominal IDR, frekuensi dan jatuh tempo pada jadwal manual yang aktif. Perubahan mempertahankan identitas periode terbuka, riwayat periode selesai dan batas jumlah pembayaran. Jatuh tempo baru harus berada sesudah periode yang sudah selesai. Tagihan otomatis dapat disunting setelah pencatatan otomatis dimatikan.

Lima skenario API dan 45 uji Flutter lulus. Dua sesi memeriksa versi lama, pengulangan UUID, pemulihan bukti, tanggal periode yang sudah terpakai, perubahan frekuensi mingguan dan dua pembayaran. Saldo Rp80.000 tetap saat edit lalu turun menjadi Rp63.000 dan Rp48.000 saat pembayaran dikonfirmasi. [Tinjauan 320 dp](review-flutter-indonesia/ubah-jadwal/320-ubah-jadwal.png) dan [393 dp](review-flutter-indonesia/ubah-jadwal/393-ubah-jadwal.png). Analisis Flutter, typecheck, lint berkas terkait dan pemeriksaan inventaris lulus.

## Flutter · pindahkan kelompok impor ke Sampah

Lanjutan dari [eef16a26d](https://github.com/man612/Kasana/commit/eef16a26d0129675b7b7546c90dd7a78f9079dca). Riwayat impor Flutter menawarkan pemindahan kelompok utuh dari satu rekening IDR aktif ke Sampah. Tinjau jumlah mutasi dan perubahan saldo sebelum menyimpan. Kelompok parsial dan peristiwa yang terkait transfer, refund atau pembayaran tidak menawarkan tindakan kelompok. Mutasi dapat dipulihkan melalui Sampah.

Tiga skenario API sintetis, 43 uji Flutter dan [CI Android](https://github.com/man612/Kasana/actions/runs/53295950391) lulus. API menolak perubahan versi oleh sesi kedua meski saldo sama. Pengulangan UUID mengembalikan bukti awal. Saldo berkurang Rp17 saat 17 mutasi masuk dipindahkan dan bertambah Rp1 saat satu mutasi dipulihkan. [Tinjauan 320 dp](review-flutter-indonesia/riwayat-impor/320-periksa-impor.png) dan [393 dp](review-flutter-indonesia/riwayat-impor/393-periksa-impor.png) memeriksa batal, saldo setelahnya dan konfirmasi.

## Flutter · kontribusi investasi tercatat

Lanjutan dari [6a0c7505c](https://github.com/man612/Kasana/commit/6a0c7505ca906e991e9dff73f6b8a514032c6d0c). **Rencana, aset dan pengaturan → Kontribusi investasi** menampilkan setoran dikurangi penarikan portofolio server IDR. Pilih rentang sampai 24 bulan lalu buka periode untuk melihat rincian portofolio dan sisa pemasukan. Perpindahan antarportofolio dan hasil pasar dikecualikan sesuai kontrak laporan. Pendorong kekayaan dan kontribusi kini memakai zona pilihan yang sama saat mengelompokkan pemasukan dan pengeluaran pengguna.

Empat skenario API sintetis, 27 uji unit backend, 34 uji widget server dan [CI Android](https://github.com/man612/Kasana/actions/runs/53295200333) lulus. Uji API mencocokkan setoran Rp1.250,75, penarikan Rp250,25, mutasi sebelum dan sesudah tengah malam WIT, refund lintas hari dan isolasi pemilik. [Draf tampilan 320 dan 393 dp](../DESIGN.md#draf-flutter--kontribusi-investasi-tercatat).

## Flutter · ekspor rekonsiliasi kekayaan

Lanjutan dari [d916567df](https://github.com/man612/Kasana/commit/d916567df7a9bffacb6e268556f0895ff1e59815). **Kekayaan bersih → Rekonsiliasi → Ekspor ringkasan CSV** meninjau rentang, zona buku dan jumlah periode sebelum memilih berkas Android atau papan klip. CSV berasal dari angka laporan yang sedang ditampilkan. Semua kolom nominal memakai dua desimal, termasuk hasil negatif, mutasi privat dan sisa perubahan. Penanda harga dan kurs perkiraan ikut tercatat. Ekspor berisi ringkasan per periode.

Analisis Flutter, 38 uji widget laporan dan buku server, serta [CI Android](https://github.com/man612/Kasana/actions/runs/53294544319) lulus. Uji 320 dan 393 dp memeriksa isi CSV sesuai rentang WIT, saldo awal dan akhir hingga sen, mutasi privat bertanda dan batal dari penyedia dokumen simulasi. [Tinjauan ekspor 320 dp](review-flutter-indonesia/ekspor-kekayaan/320-ekspor-kekayaan.png) dan [393 dp](review-flutter-indonesia/ekspor-kekayaan/393-ekspor-kekayaan.png).

## Flutter · riwayat impor mutasi

Lanjutan dari [74f3c6c33](https://github.com/man612/Kasana/commit/74f3c6c33d2a42c3bffb5f99d1c1b10cf09f4f5d). **Rencana, aset dan pengaturan → Periksa mutasi → Riwayat impor Flutter** membaca bukti kelompok impor lama dan baru. Tiap kelompok menampilkan rekening asal, tanggal dalam zona buku, jumlah baris yang masih tersedia dan arus bersihnya. Rincian mempertahankan sen. Mutasi yang dipindah rekening, masuk Sampah atau dihapus dikecualikan. Kelompok tanpa mutasi yang tersedia tidak tampil. Riwayat dari format impor lain tetap bisa dibuka di menu yang sama.

Tiga skenario API sintetis dan 136 uji Flutter lulus, termasuk 32 uji widget server. Skenario impor mencakup tiga kelompok, impor duplikat yang gagal atomik, saldo, pemilik lain menerima 404 dan jumlah tersisa setelah Sampah. [Draf tampilan](../DESIGN.md#draf-flutter--riwayat-impor-mutasi) diuji pada 320 dan 393 dp. Analisis, typecheck, lint berkas terkait dan pemeriksaan inventaris lulus. [CI dan build Android d916567df lulus](https://github.com/man612/Kasana/actions/runs/53293913528).

[CI 74f3c6c33](https://github.com/man612/Kasana/actions/runs/53273521704) mengompilasi dan memverifikasi tanda tangan APK ARM64 debug, serta melampirkan [artefak](https://github.com/man612/Kasana/actions/runs/53273521704/artifacts/18456571035). Unduhan dari penyimpanan artefak ditolak HTTP 403 di Cloud, sehingga checksum berkas belum dicek ulang pada sesi ini. Windows Yasman berstatus offline saat dicek. Moto G45 dan iOS masih terbuka.

## Flutter · rekonsiliasi posisi portofolio

Lanjutan dari [79d710b4f](https://github.com/man612/Kasana/commit/79d710b4fc56b17ddca637dd235de110d5c51b9c). **Rencana, aset dan pengaturan → Portofolio → pilih portofolio → Rekonsiliasi posisi** membandingkan posisi terbuka di buku lokal dengan posisi harga manual di portofolio server IDR terpilih. Kode aset menentukan pasangan. Ringkasan menampilkan selisih nilai, jumlah posisi berbeda, dan aset yang hanya ada di satu buku. Rincian menampilkan unit, modal dan harga pada tiap sisi. Perbandingan ini baca-saja.

Uji API sintetis mencakup 1,5 unit pada harga Rp1.001 yang dibulatkan sekali menjadi Rp1.502, akses ke portofolio pemilik lain, serta pemisahan sesi. Uji widget [320 dp](review-flutter-indonesia/rekonsiliasi-portofolio/320-posisi.png) dan [393 dp](review-flutter-indonesia/rekonsiliasi-portofolio/393-posisi.png) memeriksa selisih, posisi sepihak, pengecualian aset terjual habis dan rincian nominal. ADB Windows kembali menghasilkan daftar perangkat kosong.

## Flutter · perbandingan arus kas server

Lanjutan dari [06e39b176](https://github.com/man612/Kasana/commit/06e39b176c119e48f82f5056aad425dc2259e230). **Rencana, aset dan pengaturan → Perbandingan arus kas** memuat periode terpilih dan periode sebelumnya dengan jumlah hari yang sama. Angka, kategori dan CSV bersumber dari satu laporan arus kas server, untuk rekening IDR aktif milik pengguna pada zona buku. Transfer dan rencana dikecualikan. Pengembalian pengeluaran mengurangi pengeluaran pada periode transaksi asal sesuai mesin laporan server.

Uji API sintetis mencocokkan batas tengah malam WIT, pengembalian lintas tanggal, transfer dan pemisahan sesi. Uji widget mencakup rentang kustom dan ekspor CSV pada [320 dp](review-flutter-indonesia/arus-kas-server/320-arus-kas.png) dan [393 dp](review-flutter-indonesia/arus-kas-server/393-arus-kas.png). Pemeriksaan ADB Windows kembali menghasilkan daftar perangkat kosong.

Bukti kode aplikasi [97290a787](https://github.com/man612/Kasana/commit/97290a7876f9ce5c7576e686aa3681eff0ae3ddb). Analisis, 132 tes Flutter lokal dan tiga skenario API sintetis lulus. [CI](https://github.com/man612/Kasana/actions/runs/53272061747) meluluskan build web, kompilasi APK ARM64 dan verifikasi tanda tangan debug. Arsip dan [APK uji](https://github.com/man612/Kasana/actions/runs/53272061747/artifacts/18454349896) cocok dengan checksum. Pustaka SQLCipher ARM64 ada di dalam APK. SHA-256 APK `d72a04069b6332116acf193184510ce5fe58583eefdbd5da32d5b5dc6373f6f7`. Daftar ADB Windows masih kosong sesudah CI.

## Flutter · checkpoint CI dan APK terverifikasi

Kode aplikasi dan API pada [cc9af9654](https://github.com/man612/Kasana/commit/cc9af96542f3ae3eb3d5388f726592bbf9729c62). [CI](https://github.com/man612/Kasana/actions/runs/53270286823) lulus untuk analisis, tes Flutter, Studio web, kompilasi ARM64 dan verifikasi tanda tangan debug. [APK uji](https://github.com/man612/Kasana/actions/runs/53270286823/artifacts/18455255423) diunduh. Digest arsip cocok dengan GitHub, SHA-256 APK cocok dengan manifest, dan pustaka SQLCipher ARM64 ada di dalamnya. SHA-256 APK `209e7c134f7646423841e92b1295a94571949a9c170586b9a142a0185fe3dea7`.

Pemeriksaan host mencakup 130 tes Flutter dan 16 skenario API sintetis, termasuk bukti perintah, dua sesi, WIT dan regresi tagihan serta pinjaman. Hasil 320 dan 393 dp ada di [draf desain](../DESIGN.md#draf-flutter--tinjauan-investasi-dan-csv).

Komputer Windows Yasman online. Dua pemeriksaan ADB menghasilkan daftar perangkat kosong. Uji Moto G45 menunggu sambungan dan iOS menunggu Mac. Status paritas per menu dan format yang menunggu keputusan ada di [matriks](FLUTTER-PARITAS.md). Catatan ini diterbitkan sebagai commit dokumentasi sesudah revisi APK.

## Flutter · draf tinjauan dan pemilih dokumen

Lanjutan dari [c9c8eb4da](https://github.com/man612/Kasana/commit/c9c8eb4daf8f03530f39fc6fbc30299aca5897c0). Nominal investasi, saldo setelah impor dan cakupan ekspor kini menjadi fokus tinjauan. [Draf dan tangkapan 320 serta 393 dp](../DESIGN.md#draf-flutter--tinjauan-investasi-dan-csv) mengikuti grafit, angka tabular dan aksen yang sudah digunakan. Gestur dan susunan tambah transaksi Kotlin tetap menjadi acuan.

Impor Android bisa mengambil CSV, TSV atau teks UTF-8 dari pemilih dokumen. Berkas dibaca untuk tinjauan lokal tanpa menyimpan salinannya. Pilihan tempel tetap tersedia. Uji widget simulasi mencakup batal, pemetaan, nominal dan simpan ke pemilih dokumen pada 320 serta 393 dp.

**Perangkat**. Moto G45 belum tersambung ke Cloud. Uji simpan CSV, HTTPS lewat browser, Keystore, TalkBack, Back, keyboard, pemulihan setelah penghentian aplikasi dan kelancaran gestur masih perlu perangkat. Pengujian HTTPS menggunakan origin sintetis yang dikonfigurasi saat build. iOS menunggu Mac.

## Flutter · rekonsiliasi laporan kekayaan

Lanjutan dari [7bd67f34d](https://github.com/man612/Kasana/commit/7bd67f34d537ffa2da5b583aa71d1270c75fae30). **Kekayaan bersih → Rekonsiliasi** membandingkan kekayaan awal dan akhir bulan dengan arus kas nyata, hasil portofolio, valuasi dan mutasi privat tertaut, serta perubahan kendaraan dan kewajiban. Satu snapshot server dipakai pada zona buku. Sisa perubahan tampil eksplisit untuk nilai yang belum terurai.

Uji API sintetis mencocokkan mutasi privat WIT Rp13.750 dan kekayaan akhir dengan laporan histori, serta menguji persamaan rekonsiliasi. Uji widget 320 dan 393 dp mencakup rentang kustom, nominal hingga sen dan perubahan privat positif maupun negatif.

## Flutter · cakupan ekspor CSV

Lanjutan dari [29f2cd7cb](https://github.com/man612/Kasana/commit/29f2cd7cb74235cb2f3afafa6e5b4e37ed14e59b). Jurnal server menawarkan ekspor halaman dan semua hasil filter. Ekspor lintas halaman membaca satu snapshot untuk mutasi buatan pengguna pada rekening IDR aktif, termasuk tiap sisi pembayaran yang tercatat. Catatan opsional. Portofolio lokal dan perbandingan arus kas juga menawarkan simpan berkas Android dan papan klip.

Uji API sintetis mengekspor 34 mutasi melalui filter yang hanya memuat 30 di halaman pertama. Uji widget memeriksa cuplikan, presisi, pengabaian catatan, batal dan konfirmasi pemilih dokumen simulasi. Penulisan ke penyedia dokumen Moto G45 masih terbuka.

## Flutter · pemetaan impor CSV IDR

Lanjutan dari [45606ccd7](https://github.com/man612/Kasana/commit/45606ccd701725976404e60ce54de884ca667efe). **Catat di server → Impor mutasi** menerima teks bertanda dan tempelan CSV koma, titik koma atau TSV. Petakan kolom referensi, tanggal, rupiah dan catatan. Tanggal tanpa jam memakai tengah malam zona buku. Pratinjau menampilkan kategori, perubahan dan saldo akhir sebelum konfirmasi. Batas kelompok tetap 20 mutasi. Empat format yang dinonaktifkan menunggu keputusan cakupan.

Uji API sintetis mencocokkan kutipan CSV, tengah malam lokal serta rollback seluruh kelompok saat referensi berulang. Uji widget 320 dan 393 dp memeriksa pemetaan dan konfirmasi.

## Flutter · rekonsiliasi arus investasi privat

Dimulai dari [checkpoint af47474ef](https://github.com/man612/Kasana/commit/af47474efee2b51ffa6c5c16f2b74267b6737d60). [CI checkpoint](https://github.com/man612/Kasana/actions/runs/53264556044) lulus. Arsip APK ARM64 cocok dengan digest GitHub, checksum APK cocok, dan pustaka SQLCipher ARM64 ada di APK.

**Investasi privat → Catat arus investasi** mencakup distribusi, biaya, tambahan dan pengembalian modal, serta divestasi. Pilih mutasi IDR dengan arah, nominal bersih dan tanggal zona buku yang sama, atau catat di luar buku kas. Tautan dapat ditambahkan ke peristiwa lama yang belum tertaut atau dilepas jika terdiri dari satu mutasi. Saat dilepas, klasifikasi semula pulih dan peristiwa tetap ada di luar buku kas. Arus investasi dan tautan tidak mendebit atau mengkredit ulang rekening.

Uji API sintetis memeriksa saldo Rp111.750 setelah distribusi dan biaya, WIT, konflik dua sesi, UUID berulang, pembatalan, pemulihan bukti, biaya perolehan dan kepemilikan. Uji widget 320 dan 393 dp memeriksa tinjauan sebelum menyimpan biaya tertaut. Pencocokan Flutter memakai satu mutasi dengan rupiah bulat. Riwayat pecahan dan tautan ganda dari server tetap terbaca. Moto G45 belum tersambung dan iOS menunggu Mac.

## Mandat Yasman pada checkpoint af47474ef

Yasman meminta penuntasan tahap investasi yang sedang berjalan, penyimpanan seluruh pekerjaan di repo, lalu berhenti. **Migrasi Flutter dan desain LAJUR masih terbuka.** Lanjutkan setelah Yasman meminta. Saat itu aktifkan Codex Goals di thread penerus dan mulai dari HEAD terbaru `man612/Kasana` pada `product/flutter-indonesia`. Ambil HEAD remote, cocokkan SHA GitHub dan baca [AGENTS](../AGENTS.md), [matriks paritas](FLUTTER-PARITAS.md), [README Flutter](../apps/flutter/README.md), [produk](../PRODUCT.md) dan [keputusan desain Yasman](../DESIGN.md). Bagian tertanggal ini menggantikan daftar prioritas serah terima lama di bawah.

1. Verifikasi [CI HEAD](https://github.com/man612/Kasana/actions/workflows/flutter-indonesia.yml?query=branch%3Aproduct%2Fflutter-indonesia) dan APK. Lanjutkan paritas dari matriks, mulai dari rekonsiliasi investasi privat dengan jurnal, distribusi dan biaya, lalu impor yang didukung, cakupan ekspor dan rekonsiliasi laporan. Format impor yang dinonaktifkan di beta IDR menunggu keputusan cakupan dan contoh sintetis. Uji lintas sesi, pembatalan, batas rupiah, tanggal Indonesia dan bukti setelah respons hilang. Gunakan `bash scripts/mobile-dev.sh` untuk API sintetis. Bukti pengujian lama ada di milestone di bawah dan di matriks.
2. Lanjutkan **desain Flutter** mengikuti [draf dan koreksi Yasman](../DESIGN.md) serta [bukti layar 320 dan 393 dp](review-flutter-indonesia/README.md). Pertahankan posisi dan gestur rel Kotlin, tombol tambah mandiri serta urutan lembar transaksi. Terapkan hierarki nominal, grafit, aksen putih atau biru dan warna data secukupnya. Mulai dengan penyempurnaan alur input dan tinjauan investasi serta ekspor, lalu lanjut halaman lain. Pertahankan aset asli, privasi nominal dan pengurangan gerak. Status visual menunggu persetujuan Yasman.
3. Validasi di Moto G45 saat tersedia. Prioritaskan simpan berkas CSV ke penyedia dokumen, autentikasi HTTPS lewat browser, Keystore, TalkBack, keyboard, Back, area sistem, pemulihan setelah proses dihentikan dan kelancaran gestur. Host tidak punya ADB atau KVM. iOS menunggu Mac. Catat status perangkat terpisah dari CI dan uji host.
4. Flutter utama. Biaya Rp0, log pendek dan data sintetis saja. Tanpa uji zoom atau skala font, pengiriman email nyata, perubahan data pengguna, merge `main`, maupun rilis. Commit dan push setiap milestone yang lulus, bandingkan `git rev-parse HEAD` dengan `git ls-remote origin refs/heads/product/flutter-indonesia`, lalu perbarui handoff. Kerjakan tahap yang bisa diuji sambil menunggu perangkat atau keputusan pemilik.

## Flutter · pencatatan investasi awal dan valuasi privat

Lanjutan dari [9e9928eb6](https://github.com/man612/Kasana/commit/9e9928eb6b40c2f281c513936cd9f7d2376b0636). **Investasi privat** menawarkan pencatatan modal awal di luar buku kas dan pembaruan valuasi IDR tanpa arus kas. Keduanya memakai konfirmasi, versi riwayat dan bukti perintah. Valuasi baru menerima rupiah bulat, termasuk nol. Nilai pecahan yang sudah ada tetap tampil dengan presisi aslinya. Pencatatan peristiwa yang tertaut ke jurnal, distribusi, divestasi dan biaya masih terbuka.

[Uji API sintetis](../apps/flutter/tool/organizer_test.dart) memeriksa pengulangan UUID, konflik dua sesi, bukti setelah respons hilang, pembatalan, akses pemilik lain dan saldo kas Rp96.000. Lima skenario API termasuk regresi tagihan dan 32 uji widget serta antrean lulus, termasuk lebar 320 dan 393 dp. Analisis Flutter, typecheck dan lint perubahan backend lulus.

## Flutter · simpan jurnal CSV ke berkas Android

Lanjutan dari [8cc4c34ac](https://github.com/man612/Kasana/commit/8cc4c34acf74c46339f4267276df766edaebda06). Ekspor jurnal lokal dan halaman server menawarkan **Simpan berkas CSV** lewat pemilih dokumen Android. Papan klip tetap tersedia sebagai pilihan. Catatan disertakan atas pilihan pengguna. Sistem Android menentukan lokasi dan nama akhir dokumen.

Uji host memakai data sintetis untuk memeriksa konfirmasi, pilihan catatan, lingkup halaman server dan hasil batal. [CI kompilasi Android lulus](https://github.com/man612/Kasana/actions/runs/53263579124). Penulisan ke penyedia dokumen di Moto G45 masih perlu uji perangkat.

## Flutter · valuasi dan riwayat investasi privat

Lanjutan dari [7e9463164](https://github.com/man612/Kasana/commit/7e9463164e144d449f712df0bb095e095d092b10). **Investasi privat** menampilkan nilai tercatat, biaya perolehan, distribusi, laba atau rugi, serta riwayat peristiwa IDR. API mengirim riwayat dan metrik dari pembacaan yang sama. Saat valuasi belum tersedia, layar memberi label pada estimasi biaya perolehan dikurangi distribusi.

API sintetis memeriksa biaya Rp1.000,25, valuasi Rp150.000,125, distribusi Rp15.000, saldo rekening serta penolakan akses pengguna lain. Uji widget 320 dan 393 dp memeriksa presisi dan label peristiwa. Input valuasi dan peristiwa di Flutter masih terbuka.

Typecheck backend menemukan penyempitan tipe perintah jadwal yang belum tepat. Pemeriksaan tipe lulus sesudah perbaikan, bersama empat uji API tagihan, uji API investasi, analisis Flutter dan lint berkas terkait.

## Flutter · perbandingan arus kas lokal dan CSV

Lanjutan dari [7462621d7](https://github.com/man612/Kasana/commit/7462621d7c1b0305e7699ad758dfa21493d6152d). [CI pendorong kekayaan lulus](https://github.com/man612/Kasana/actions/runs/53220165566). Di **Analisis → Perbandingan arus kas**, tanggal pilihan dibandingkan dengan rentang sebelumnya yang sama panjang. Kelompok rekening, kategori dan pembayaran tetap tersedia. Hasil bisa disalin ke papan klip sebagai CSV setelah konfirmasi.

Uji widget 320 dan 393 dp mencakup batas tengah malam WIT dan tahun, transfer, rentang terbalik, batal, kutipan CSV dan kembali ke bulan. Ekspor berupa ringkasan agregat. Penyimpanan ke berkas dan uji perangkat masih terbuka.

## Flutter · rentang dan pendorong kekayaan

Lanjutan dari [eb80604f3](https://github.com/man612/Kasana/commit/eb80604f3cc607a6a3fa0e17d27fd207f79ac9fa). [CI checkpoint lulus](https://github.com/man612/Kasana/actions/runs/53218426825). **Kekayaan bersih** kini menerima rentang laporan sampai 24 bulan kalender. **Lihat pendorong** memuat arus bersih, perubahan harga, dividen, biaya dan hasil per portofolio dari API yang sudah ada. Tanggal mengikuti periode laporan server. Nominal pecahan dipertahankan sampai dua desimal. Peringatan harga dan kurs ditampilkan secara terpisah.

Uji API sintetis mencocokkan arus bersih Rp18.000, mengabaikan transfer serta transaksi sesudah tanggal akhir, dan memeriksa isolasi saat akun berganti. Uji widget 320 dan 393 dp memeriksa pergantian rentang dan sumber nominal. Analisis Flutter lulus. Pengujian ini berjalan di host, tanpa perangkat Moto G45.

## Flutter · pilihan batas yang disalin dan audit paritas

Lanjutan dari [56d69ca55](https://github.com/man612/Kasana/commit/56d69ca5551be8c630a2f89d5a25b3e9c4f321f0). **Selaraskan batas** menawarkan pilihan per kategori di setiap arah. Pratinjau menampilkan hasil pada tujuan sebelum konfirmasi. Uji API memeriksa satu kategori per arah, batas usang dan kepemilikan. Uji widget 320 dan 393 dp memeriksa pilihan, ikon, nominal rata kanan dan batal. Dua pengeluaran manual yang dikonfirmasi terpisah tetap punya dua ID meskipun nominal dan waktunya sama.

120 uji Flutter host, 21 uji API sintetis dan 125 uji unit backend lulus. Kasus pemulihan dengan email simulasi dijalankan terpisah lewat HTTPS dan Chromium. Analisis Flutter, typecheck backend, lint, inventaris dan pemeriksaan diff lulus.

- **Anggaran** Pasangan yang terverifikasi tetap berbasis kategori tunggal, rekening dan bulan dalam zona yang sama. Batas total lokal belum punya padanan langsung di kontrak rencana server. Baris gabungan dan penghapusan batas memerlukan aturan pemetaan serta konfirmasi tersendiri.
- **Investasi, laporan dan data** Portofolio lokal dan buku investasi server masih terpisah. Valuasi serta peristiwa investasi privat, rincian pendorong kekayaan bersih, rentang laporan khusus, ekspor berkas dan pengelolaan impor lanjut masih terbuka. Inventaris dan cakupan teruji ada di [matriks](FLUTTER-PARITAS.md).
- **Keamanan** Audit dependensi produksi npm di cabang ini melaporkan 3 tinggi (`css-select`, `domutils`, `ws`) dan 9 sedang. Temuan itu berasal dari pohon npm, terpisah dari paket Dart. Akses rincian Dependabot ditolak HTTP 403 oleh konektor. HTTPS dan tautan email diuji di host. TalkBack, Keystore, pemulihan setelah proses Android dimatikan, serta performa Moto G45 menunggu perangkat. iOS menunggu Mac.

## Flutter · kata sandi dan HTTPS lokal

Lanjutan dari [a54d9f959](https://github.com/man612/Kasana/commit/a54d9f9591fb32b9c3191f1173aeba1efd6b695b). Perbaikan validasi jadwal itu menolak cicilan tanpa jumlah periode yang sah. Tiga uji jadwal lulus sesudah regresi CI `590f5138d`.

- **Rekening dan akses → Ubah kata sandi** memakai Better Auth. Sesi lain dicabut, perangkat ini menyimpan cookie baru sesudah identitas terverifikasi, dan antrean tetap terkait akun yang sama. Dua uji HTTP dan satu uji widget 320 dp lulus.
- [Pemulihan](../apps/flutter/tool/recovery.sh) lulus dua kasus dengan HTTPS loopback, sertifikat uji, kotak masuk simulasi dan Chromium. Browser membuka tautan verifikasi, lalu kedua sesi bisa masuk sebelum pemulihan. Percobaan ulang tautan, sandi lama dan sesi lama ditolak. API uji menerima pengalihan ke `/` tanpa frontend. Validasi HTTPS, email dan brankas di Moto masih terbuka.

## Flutter · jadwal terbatas dan catat otomatis

Lanjutan dari [96cbcf14e](https://github.com/man612/Kasana/commit/96cbcf14ed1663f84c97076abd0067a35ac04e6f). Jadwal manual IDR dapat dibatasi jumlah periodenya. Berhenti dan lanjut mempertahankan periode yang sama. Bayar dan Lewati menghabiskan jatah. Selesai setelah periode terakhir.

Catat otomatis memerlukan tinjauan dan periode mendatang dalam zona buku. Perubahan versi, rekening atau zona saat tinjauan menahan aktivasi. Menyalakan dan mematikan pengaturan memakai bukti server. Empat uji API dan dua uji widget 320 dan 393 dp lulus. Contoh Rp80.000 tetap saat perubahan pengaturan, lalu menjadi Rp55.000 sesudah Bayar dan tetap saat Lewati. Jadwal terus menggunakan pencatat server yang teruji pada iterasi zona. Pengujian ini belum menjalankan Android atau pengiriman nyata.

## Flutter · peristiwa pinjaman

Lanjutan dari [ac03d2c43](https://github.com/man612/Kasana/commit/ac03d2c43e45c2bb3643872e0b12b69a5efa0fab). Di Pinjaman, buka **Peristiwa pinjaman** untuk riwayat perubahan, pelunasan dan catatan. Simpan catatan setelah meninjau pinjaman dan teks. Catatan memakai bukti antrean dan penguncian yang sama dengan catatan dari web. Saldo tidak berubah.

[Uji API](../apps/flutter/tool/loans_test.dart) membuktikan dua catatan dari dua sesi, satu pengulangan UUID, akses pengguna lain ditolak dan bukti pulih setelah buka ulang. Saldo kas Rp99.000 dan sisa pinjaman Rp0 tetap sama. Enam uji host pinjaman lulus termasuk 320 dan 393 dp. Sisa biaya lain pada cicilan lama, kontrol jadwal, audit paritas dan uji perangkat ada di [matriks](FLUTTER-PARITAS.md).

## Flutter · konflik pengiriman dan cicilan impor

Lanjutan dari [d73a6491a](https://github.com/man612/Kasana/commit/d73a6491a9f629f38b975dbdd08ba2db63f3be8a) di `product/flutter-indonesia`. Codex Goals aktif. [CI checkpoint lulus](https://github.com/man612/Kasana/actions/runs/53214785450).

- [Pengiriman](../apps/flutter/tool/simultaneous_test.dart) di tiga zona menolak penyesuaian saldo dan belanja penulis lain meskipun saldo akhir tetap Rp88.000. Keduanya tidak masuk daftar pribadi. Mengaku sudah menautkan ID tetap ditolak, tanpa bukti pencatatan atau mutasi tambahan.
- [Cicilan impor](../apps/flutter/tool/principal_test.dart) menolak pemisahan yang ditinjau sebelum suntingan sesi lain. Pemisahan dan pelepasan mempertahankan kas Rp98.000. Impor ulang referensi asli ditolak. Enam kasus pengiriman, satu kasus pokok dan satu regresi cicilan lulus lewat API lokal sintetis. Dua uji pemulihan akun lulus dengan email nonaktif atau simulasi lokal.
- Lanjutkan peristiwa pinjaman, kontrol jadwal, audit paritas dan validasi perangkat. Biaya Rp0. Moto G45, HTTPS perangkat, pemeriksaan browser fisik dan iOS masih terbuka.

## Jeda atas permintaan Yasman · mandat untuk AI akun berikutnya

**Sesi ini berhenti setelah push. LAJUR Flutter belum tuntas.** Saat Yasman meminta lanjut di akun berikutnya, aktifkan Codex Goals di thread baru untuk menuntaskan migrasi sesuai matriks dan memverifikasi hasil. Gunakan HEAD terbaru `man612/Kasana` cabang `product/flutter-indonesia`. Jangan kembali ke SHA lama. Verifikasi dengan `git ls-remote origin refs/heads/product/flutter-indonesia` dan bandingkan dengan `git rev-parse HEAD`. Commit yang memuat bagian ini adalah titik serah terima setelah [f8e612128](https://github.com/man612/Kasana/commit/f8e61212834c56487f0bc91194ce9b9300fee6ea).

Baca [AGENTS](../AGENTS.md), bagian terbaru berkas ini, [matriks](FLUTTER-PARITAS.md), [README Flutter](../apps/flutter/README.md), [produk](../PRODUCT.md) dan [desain](../DESIGN.md). Flutter tetap utama. Pertahankan pekerjaan dan aset sebelumnya. Biaya Rp0, hanya data sintetis, jangan sentuh data pengguna, main, merge atau rilis. Hemat token, log pendek, tanpa uji zoom atau skala font. Uji keamanan, rupiah dan konflik lintas sesi. Commit dan push setiap tahap teruji ke cabang yang sama, verifikasi SHA remote dan perbarui handoff.

### Sudah dikerjakan sejak 0ed7e90c0

- `ea7a7482c` menahan kiriman ganda termasuk kaki transfer. `552973128` menambahkan [pratinjau anggaran](../DESIGN.md) dan salin batas dua arah. `1abb534a0` memulihkan akses melalui tautan asal tepercaya. [CI gabungan lulus](https://github.com/man612/Kasana/actions/runs/53213429824).
- `f8e612128` menyelaraskan status, pengingat dan pencatatan tagihan dengan zona pemilik. 26 uji integrasi backend, 24 unit dan 3 HTTP Flutter lulus. Lihat rincian di bawah.
- Commit serah terima menambah [pemisahan pokok dan bunga](review-flutter-indonesia/pokok/README.md) dari satu pengeluaran lama. Bunga eksplisit, tanpa debit kedua. Lepas tautan mempertahankan dua pengeluaran terpisah. [Skenario pelunasan, konflik dua sesi, izin dan bukti](../apps/flutter/tool/principal_test.dart) serta [regresi cicilan](../apps/flutter/tool/loans_test.dart) lulus di API sintetis. Dua uji widget 320 dan 393 dp, analisis Flutter, typecheck dan lint backend terkait lulus. Belum diuji pada HP. Periksa [CI HEAD](https://github.com/man612/Kasana/actions/workflows/flutter-indonesia.yml?query=branch%3Aproduct%2Fflutter-indonesia) sebelum mengklaim build terbaru.

### Lanjutkan dari sini

1. Periksa CI HEAD dan status Git. Jalankan API sintetis dengan `bash scripts/mobile-dev.sh`. Dari apps/flutter jalankan pengujian yang relevan dengan `flutter test --no-pub --concurrency=1 tool/principal_test.dart tool/loans_test.dart` bila mengubah alur tersebut. Uji email terpisah lewat `bash tool/recovery.sh`. Jangan mengirim email atau notifikasi nyata.
2. Tambah kasus API penyesuaian saldo dan transaksi penulis lain di [uji duplikat](../apps/flutter/tool/simultaneous_test.dart). Periksa konflik pemisahan cicilan dengan suntingan dan sumber impor terkait. Lanjutkan peristiwa pinjaman, kontrol jadwal kompleks dan cakupan penyelarasan berdasarkan matriks. Audit kembali sisa autentikasi, keamanan, anggaran, investasi, laporan dan pengelolaan data. Jangan menyimpulkan kelengkapan dari jumlah rute.
3. Terapkan arahan visual Yasman bertahap. Utamakan nominal utama, grafit, kontrol kapsul, warna data terbatas, rincian rata kanan dan gerakan yang bisa dikurangi. Pertahankan alur, ikon serta kartu asli. Verifikasi HTTPS, email dan browser, TalkBack, Keystore, pemulihan antrean setelah proses dimatikan dan performa animasi di Moto G45 bila perangkat tersedia. iOS menunggu Mac.

## Arsip · batas hari tagihan server

Lanjut dari [1abb534a0](https://github.com/man612/Kasana/commit/1abb534a0efbab731e6166efc3f9c1e77db3bcdf) di product/flutter-indonesia. Yasman telah mengizinkan lanjut. Goals aktif di sesi ini. Flutter utama, Rp0, data sintetis, tanpa rilis atau perubahan main.

- [Zona buku](review-flutter-indonesia/zona/README.md) untuk pembuatan, pembukaan ulang, penerusan periode, penandaan terlambat, pengingat dan catat otomatis. Validasi pengaturan, tanggal dan jadwal di bawah kunci sebelum transaksi. Tidak mengaktifkan catat otomatis pada jadwal manual.
- Dua suite integrasi PostgreSQL dan Redis terpisah lulus 25 kasus ditambah 1 uji konflik zona atau jadwal nonaktif. 24 uji unit tanggal dan pembukaan ulang, 3 skenario HTTP Flutter di [bills_test](../apps/flutter/tool/bills_test.dart), typecheck dan lint terkait lulus. Pengujian fungsi terjadwal memakai waktu simulasi. Email dan notifikasi eksternal tidak dikirim.
- CI anggaran dibatalkan saat revisi baru masuk. Periksa CI commit terkini. Lanjutkan cicilan lama campuran pokok dan bunga, pengujian mutasi dari penulis lain dan penyesuaian, kontrol jadwal kompleks, HTTPS, Moto, Keystore, TalkBack dan penghentian proses. iOS menunggu Mac.

## Flutter · pemulihan akses

Lanjut dari [552973128](https://github.com/man612/Kasana/commit/55297312817ddcdd0ee7f6fcbae588267796ebd9) di product/flutter-indonesia. Yasman telah mengizinkan lanjut. Goals aktif di sesi ini. Flutter utama, Rp0, data sintetis, tanpa rilis atau perubahan main.

- [Akses](../apps/flutter/lib/recovery.dart) memeriksa layanan email sebelum permintaan, mendukung kirim ulang verifikasi, membedakan pendaftaran tanpa sesi dan menerima tautan pemulihan asli dari origin aplikasi. Verifikasi lewat browser. Tanpa penyimpanan token atau login otomatis di Flutter.
- [Uji host](../apps/flutter/test/recovery_test.dart) lulus 3/3 termasuk 320 dan 393 dp, alamat asing dan parameter ganda. Analisis Flutter bersih. [Uji API](../apps/flutter/tool/recovery.sh) lulus 2/2 dengan email nonaktif lalu simulasi lokal. Kedua sesi dicabut, token sekali pakai dan sandi lama ditolak. Perlu uji HTTPS nyata, klien email dan verifikasi via browser.
- Berikutnya cicilan lama campuran pokok dan bunga, penjadwalan lintas zona, kasus tambahan mutasi ganda dan validasi perangkat Moto termasuk Keystore, TalkBack dan penghentian proses. iOS menunggu Mac.

## Flutter · batas kategori dua arah

Lanjut di product/flutter-indonesia setelah [ea7a7482c](https://github.com/man612/Kasana/commit/ea7a7482cc7678af7b4df7bff9861de31167bf10) dengan [CI lulus](https://github.com/man612/Kasana/actions/runs/53211987569). Yasman telah mengizinkan lanjut. Goals aktif di sesi ini. Flutter utama, Rp0, data sintetis, tanpa rilis atau perubahan main.

- [Pratinjau](../apps/flutter/lib/budget_review.dart) dan [API](../packages/backend/src/services/budget-plans/review-limits.ts) untuk satu bulan kalender IDR. Salin batas positif setelah konfirmasi. Periksa rekening, kategori, zona dan nilai lama. Tulis secara atomik per tujuan. Batas total, penghapusan, baris gabungan dan sinkron otomatis anggaran di luar tahap ini.
- [Uji lokal](../apps/flutter/tool/budget_sync_test.dart) lulus dengan dua sesi dan pemilik lain, konflik satu baris membatalkan semua perubahan, saldo kedua buku tetap Rp100.000. Typecheck dan lint backend terkait lulus. Dua uji widget arah, batal dan konfirmasi lulus. Lihat [tampilan](../DESIGN.md).
- Berikutnya pemulihan akses sesuai konfigurasi server, cicilan pokok dan bunga, penjadwalan lintas zona dan uji duplikat tambahan. HTTPS nyata, perangkat Moto, Keystore, TalkBack dan penghentian proses belum terverifikasi.

## Flutter · pengiriman dan mutasi di luar daftar pribadi

Yasman meminta lanjut dari [0ed7e90c0](https://github.com/man612/Kasana/commit/0ed7e90c095e19a8f8c9085c507f7f995fa0dd66) di product/flutter-indonesia. Goals aktif di sesi ini. Flutter utama. Data uji sintetis, Rp0, tanpa rilis atau perubahan main.

- [Penjagaan server](../packages/backend/src/services/transactions/incoming.ts) membandingkan mutasi aktual di rekening pemilik, termasuk transfer, penyesuaian dan mutasi penulis lain. Ketiganya tidak bisa diklaim sebagai tautan pribadi. Tidak ada perluasan data yang dikirim ke aplikasi.
- [Dua sesi](../apps/flutter/tool/simultaneous_test.dart) lulus 6/6 di API lokal. Dua transfer berlawanan mempertahankan saldo Rp88.000. POST serupa ditolak dengan dan tanpa klaim ID kaki transfer di WIB, WITA dan WIT. Typecheck dan lint backend terkait lulus. Belum ada skenario HTTP tersendiri untuk penyesuaian dan penulis lain.
- Berikutnya cocokkan anggaran kategori per bulan dengan pemeriksaan konflik lintas sesi. Arahan visual pemilik mencakup satu nominal utama, kontrol kapsul, bar pembagian dan rincian rata kanan.

## Arsip · jeda sebelum izin lanjut

**Jangan meneruskan otomatis.** Yasman meminta jeda demi kuota, penyimpanan ke GitHub dan serah terima. Migrasi masih berlangsung. Goals di sesi lain tidak otomatis diwariskan. Jika Yasman meminta lanjut, gunakan instruksi terbarunya.

- Repo `man612/Kasana`, cabang `product/flutter-indonesia`. Basis sebelum checkpoint ini [f615a0f5e](https://github.com/man612/Kasana/commit/f615a0f5ec8ac8e3f2c32afba82f4a97a0ae79d5), [Actions](https://github.com/man612/Kasana/actions/runs/53210978301). Ambil SHA aktual melalui `git rev-parse HEAD`, `git status -sb` dan `git ls-remote origin refs/heads/product/flutter-indonesia`. Jangan reset atau timpa kerja pihak lain. Flutter di [apps/flutter](../apps/flutter/README.md), API di packages/backend. Pertahankan Expo. Biaya Rp0, data sintetis, satu penulis Git, commit hanya file terkait dan verifikasi SHA remote. Tanpa merge main, rilis atau pengiriman data pengguna.
- **Hemat token.** Baca bagian ini, baris fitur terkait di [matriks](FLUTTER-PARITAS.md), lalu fungsi dan tes yang diperlukan. Pakai pencarian terarah, simpan log di luar repo dan tampilkan hanya ringkasan atau kesalahan. Hindari mencetak seluruh arsip, gambar berulang, rahasia atau log mentah. Jangan tes zoom atau skala font. Sampaikan progres singkat, gabungkan tes yang relevan, jangan melewati uji keselamatan uang.
- Empat tab, alur tambah dan aset kartu asli tetap. Dasar arang netral bertingkat, kontrol putih-biru, aksen data terbatas, tanpa glow atau bingkai tiap panel. Target sentuh 48 dp. Periksa lebar 320 dan 393 dp jika ada perubahan UI. Bedakan bukti host dan HP. [Zona dan tagihan](review-flutter-indonesia/zona/README.md) serta [cicilan pokok](review-flutter-indonesia/pokok/README.md) memuat gambar, video, versi pengujian dan batas. APK, sesi dan kunci tidak masuk Git.
- Tahap terakhir mengubah [penjagaan kirim otomatis](../packages/backend/src/services/transactions/incoming.ts) serta [uji tiga zona](../apps/flutter/tool/simultaneous_test.dart). Untuk transaksi biasa yang sama rekening, arah, jumlah dan hari buku, catatan server sebelum atau tepat saat izin ikut menahan POST. Daftar masuk tetap sesudah izin. Tidak ada impor riwayat lama atau penggabungan otomatis. Setelah konflik periksa bukti, batalkan jika belum tersimpan dan bandingkan jurnal manual. Dua pembelian sah yang serupa dapat ikut tertahan. Aplikasi Flutter yang dikemas tidak berubah sejak f615a0f5e.
- Hasil lokal saat jeda, 112 tes host pada f615a0f5e, 17 skenario HTTP setelah perubahan terakhir, termasuk penolakan tautan lama dan penerimaan transaksi hari berikutnya di tiga zona. Analisis Flutter, typecheck backend, format dan lint terkait lulus. Inventaris statis 96 ID rute web dan 11 widget Expo. Periksa status CI pada SHA terbaru secara terpisah.
- **Bila diminta lanjut** prioritaskan pemeriksaan duplikasi di luar transaksi biasa, lalu penyelarasan anggaran. [Batas lokal](../apps/flutter/lib/planning.dart) perlu pemetaan kategori dan bulan terverifikasi ke [periode server](../apps/flutter/lib/resources.dart), tanpa menimpa alokasi dari sesi lain. Sisa utama mencakup pemulihan akun, cicilan lama campuran pokok dan bunga, pekerjaan terjadwal UTC, uji HTTPS, penghentian proses Android, TalkBack dan Moto G45. iOS menunggu Mac. Periksa juga peringatan Dependabot pada cabang default sebelum klaim siap rilis. Jangan menyimpulkan persentase dari jumlah rute.
- Reproduksi di `apps/flutter` dengan dependensi repo, Flutter 3.50.4 dan API lokal terisolasi di 127.0.0.1 port 8090, email dan notifikasi nonaktif. Gunakan `flutter analyze --no-pub`, `flutter test --no-pub`, `flutter test --no-pub --concurrency=1 tool/*_test.dart`. Dari root periksa `python3 apps/flutter/tool/check_parity.py`, typecheck backend dan format/lint berkas terkait. Jangan gunakan database pengguna.

## Arsip · Flutter, tautkan pokok lama dan lepas tanpa mengubah kas

Lanjutan [32e9227ed](https://github.com/man612/Kasana/commit/32e9227ed7e9a579b3b25f93d91c518222162208) di `product/flutter-indonesia`. [Perhitungan, layar dan gerak](review-flutter-indonesia/pokok/README.md) · [Matriks](FLUTTER-PARITAS.md) · [CI tahap sebelumnya lulus](https://github.com/man612/Kasana/actions/runs/53208248249).

- Pasangkan Flutter dan API dari revisi yang sama. [Tautkan pokok lama](../apps/flutter/lib/loans.dart) memakai pengeluaran khusus pokok dari jurnal pemilik. Bila bunga sudah terpisah, catatan bunganya tetap. Jangan tautkan total campuran. **Kelola cicilan → Lepas tautan** mengembalikan jenis pengeluaran tanpa pengembalian uang. Cicilan baru tetap mendukung pokok dan bunga bersama.
- [Perintah server](../packages/backend/src/services/transactions/reviewed-principal.ts) memakai saldo dan versi baris terkunci, nama, tanggal acuan UTC dan bukti asal. Pengeluaran sumber tidak didebit dua kali. Pelepasan hanya berlaku untuk hasil penautan ini. Perintah pembatalan cicilan baru ditolak untuk pengeluaran tertaut. Tidak ada perubahan skema database.
- Analisis Flutter, format Dart, typecheck backend, lint dan format empat berkas TypeScript lulus. 112 tes host dan 14 kasus HTTP terisolasi lulus. Uji tambahan membuka ulang sesi setelah commit dan memulihkan bukti tanpa POST ulang. Layar Flutter host 320 dan 393 dp tanpa zoom. Moto G45, TalkBack, HTTPS di perangkat dan iOS belum teruji.
- Berikutnya, uji pencatatan ganda sebelum persetujuan. [Pemindaian masuk](../packages/backend/src/services/transactions/incoming.ts) membatasi createdAt sesudah izin. [Pengiriman otomatis](../apps/flutter/lib/data/outgoing.dart) membandingkan transaksi tertaut hasil pemindaian. Uji transaksi sebelum izin dengan nominal sama dan saldo tidak berubah, lakukan pemeriksaan di server tanpa mengimpor riwayat atau menggabungkan transaksi atas dasar kemiripan saja. Lanjutkan juga anggaran, akses akun dan sisa matriks. Jangan aktifkan pengiriman notifikasi, gabungkan ke main atau rilis.

## Arsip · Flutter, zona akun dan tanggal tagihan

Lanjutan [d59611eeb](https://github.com/man612/Kasana/commit/d59611eeb003f1c390834aca038eb9d1ad1d8ab4) di `product/flutter-indonesia`. [Bukti layar, video dan pengujian](review-flutter-indonesia/zona/README.md) · [Matriks](FLUTTER-PARITAS.md) · [CI tahap sebelumnya lulus](https://github.com/man612/Kasana/actions/runs/53176275423).

- Pasangkan Flutter dan API dari revisi yang sama. [Pilih zona akun](../apps/flutter/lib/server_zone.dart) dari saldo Buku server. Zona buku lokal tetap terpisah. [API](../packages/backend/src/services/user-settings/patch-settings.ts) membandingkan zona sebelumnya sebelum menulis di bawah kunci baris pengaturan. Kontrak Expo lama dipertahankan. Tidak ada migrasi database.
- [Jam buku](../apps/flutter/lib/book_day.dart) memperbarui status tagihan pada tengah malam WIB, WITA atau WIT serta saat kembali dari latar. Pemilihan zona dapat mengubah bulan laporan. Nominal, waktu transaksi dan tanggal jatuh tempo tetap. Status mentah layanan dipertahankan saat memeriksa konflik. [Resolver server lama](../packages/backend/src/services/subscriptions/resolve-period-status.ts) serta pengingat dan pencatatan otomatis masih memakai UTC.
- Analisis Flutter, format Dart, typecheck backend, lint dan format tiga berkas TypeScript lulus. 110 tes host dan 13 integrasi API terisolasi lulus. Uji host 320 dan 393 dp tanpa zoom. Moto G45, HTTPS di HP, TalkBack dan iOS belum teruji.
- Berikutnya, tinjau pembayaran pinjaman yang telah ada di jurnal. [Penautan lama](../packages/backend/src/services/loans/link-loan-payments.service.ts) mengubah pengeluaran menjadi transfer ke rekening pinjaman dan dapat menerima kelebihan bayar setelah konfirmasi. Periksa pokok, bunga, keterkaitan ganda, koreksi dan konflik dua sesi tanpa mencatat pengeluaran kedua. Jangan memperlakukan bunga sebagai pelunasan pokok. Lanjutkan peninjauan transaksi sebelum izin sinkronisasi, penyelarasan anggaran, akses akun dan uji perangkat. Jangan aktifkan pengiriman notifikasi, gabungkan ke main atau rilis.

## Arsip · Flutter, koreksi periode dan pembayaran lama

Lanjutan [a2b665967](https://github.com/man612/Kasana/commit/a2b6659670a09bcdda6a20a032488106356fb3dd) di `product/flutter-indonesia`. [Bukti, layar, video dan prosedur uji](review-flutter-indonesia/periode/README.md) · [Matriks](FLUTTER-PARITAS.md) · [CI tahap sebelumnya lulus](https://github.com/man612/Kasana/actions/runs/53174673130).

- Gunakan Flutter dan API dari revisi yang sama. [Detail tagihan](../apps/flutter/lib/bills.dart) menawarkan Tautkan pengeluaran untuk mencocokkan pengeluaran IDR yang sudah ada. Buka ulang periode di riwayat memulihkan status terakhir tanpa menghapus transaksi manual ataupun transaksi yang sebelumnya dibuat lewat Bayar. Hanya penerus kosong yang sesuai jadwal dan tinjauan dapat diganti. Jadwal manual aktif sederhana saja.
- [Perintah server](../packages/backend/src/services/subscriptions/reviewed-period.ts) memakai antrean berbukti, rekening dan transaksi yang dikunci, versi tagihan dan kedua periode. Tidak ada migrasi skema. Bayar dan Lewati turut mengirim versi periode bila tersedia. Versi ini opsional untuk kompatibilitas klien lama. Jangan menggunakan pembalikan web lama untuk koreksi status Flutter.
- Analisis Flutter, format Dart, typecheck backend, lint dan format sembilan berkas terkait bersih. 104 tes host dan 12 skenario API terisolasi lulus, termasuk dua sesi dan pemulihan setelah respons hilang. Uji widget 320 dan 393 dp tanpa zoom. Belum ada uji Moto G45, TalkBack, HTTPS perangkat atau iOS.
- Berikutnya, benahi batas hari WIB, WITA dan WIT untuk status tagihan. [Resolver lama](../packages/backend/src/services/subscriptions/resolve-period-status.ts) dan pekerjaan terjadwal memakai UTC. Bedakan label tanggal buku dari status yang diperiksa saat menyimpan. Uji menjelang dan sesudah tengah malam tanpa mengaktifkan pengiriman notifikasi. Lanjutkan penautan pembayaran pinjaman lama, konflik sinkronisasi dan sisa matriks. Jangan gabungkan ke main atau rilis.

## Arsip · Flutter, transaksi serentak dengan saldo tetap

Lanjutan [ca35fe2c6](https://github.com/man612/Kasana/commit/ca35fe2c6d6e59f4fa13a510638b9398e8b635bb) di `product/flutter-indonesia`. [Bukti saldo, tampilan dan video](review-flutter-indonesia/serentak/README.md) · [Matriks](FLUTTER-PARITAS.md) · [CI tahap sebelumnya lulus](https://github.com/man612/Kasana/actions/runs/53173497549).

- Pasangkan Flutter dengan API dari revisi yang sama. Untuk pengiriman otomatis setelah izin, [Flutter](../apps/flutter/lib/data/outgoing.dart) menyertakan ID dan versi transaksi sejenis yang telah ditautkan. [Server](../packages/backend/src/services/transactions/incoming.ts) memeriksa himpunan setelah mengunci rekening dan sebelum menulis. Berlaku untuk transaksi biasa setelah izin, arah dan nominal sama, dengan hari sesuai zona buku lokal saat pemindaian. Di atas 256 tautan sejenis, tinjau manual. Tidak ada perubahan skema database.
- Konflik 409 dari pengiriman berizin mencegah kirim ulang. Periksa bukti, minta pembatalan bila perlu, lalu tinjau transaksi mirip. Aturan ini juga mencegah pengiriman ulang perintah lama tanpa data pembandingan dan antrean yang dipulihkan dari SQLCipher saat status brankas hilang. Transaksi yang telah diterima tetap memiliki bukti.
- 101 tes host dan 11 integrasi API lulus. [Uji WIB, WITA dan WIT](../apps/flutter/tool/simultaneous_test.dart) juga diulang dengan dua pengiriman paralel ber-UUID sama. Hasil akhir Rp88.000 dan enam baris di masing-masing buku. Analisis Flutter, typecheck backend, format dan lint terkait bersih. Tampilan dan gerak direkam pada Flutter host tanpa zoom. Perangkat Android, HTTPS di HP, TalkBack dan iOS belum teruji.
- Berikutnya, lanjutkan pembalikan periode tagihan dan penautan pembayaran lama. Audit kepemilikan, keterkaitan jurnal dan efek saldo sebelum menambah aksi. [Revert lama](../packages/backend/src/services/subscriptions/revert-period.ts) dapat menghapus transaksi otomatis secara permanen dan menghapus periode berikut. [Controller lama](../packages/backend/src/controllers/subscriptions/revert-period.ts) hanya menerima ID. Pisahkan koreksi tanpa mutasi jurnal dari pembalikan uang, periksa versi dan efek pada periode berikutnya, lalu uji dua sesi serta respons hilang. Jangan membatalkan transaksi manual pengguna untuk membalik penanda periode. Selesaikan juga pemeriksaan lintas perangkat ketika tersedia. Jangan gabungkan ke main atau rilis.

## Arsip · Flutter, tujuan pengiriman berubah

Lanjutan [e21be1899](https://github.com/man612/Kasana/commit/e21be1899916ca3c93a8c387e790ad5e8be73192) di `product/flutter-indonesia`. [Bukti UI, saldo, rekaman dan batas](review-flutter-indonesia/tujuan/README.md) · [Matriks](FLUTTER-PARITAS.md) · [CI tahap sebelumnya lulus](https://github.com/man612/Kasana/actions/runs/53172240554).

- Gunakan Flutter dan API dari revisi yang sama. Panel izin menyebut nama rekening dan kategori server. [Perintah berizin](../apps/flutter/lib/data/outgoing.dart) menyertakan nama tujuan serta kunci kategori. [Pencatatan server](../packages/backend/src/services/transactions/reviewed-command.ts) memeriksa nilai tersebut di dalam transaksi PostgreSQL. Perintah manual tanpa kolom approval tetap mengikuti kontrak sebelumnya. Tidak ada migrasi PostgreSQL.
- SQLCipher v9 menyimpan nama kategori yang ditampilkan. Persetujuan v8 yang belum diproses ditahan. Perintah lama yang sudah disiapkan dapat diperiksa atau dimintakan pembatalan tanpa mengirim ulang. Periksa bukti sebelum mengirim manual. Jangan hapus buku untuk membuka kunci.
- Analisis Flutter, typecheck backend dan lint dua berkas TypeScript bersih. 99 tes host serta 8 integrasi HTTP lulus. [Uji dua sesi](../apps/flutter/tool/outgoing_test.dart) menolak dua perubahan nama sesudah pembacaan terakhir, menjaga bukti historis, menolak UUID yang isinya diganti dan memeriksa satu pemasukan. Tangkapan 320 × 640 dan 393 × 852 dp serta video 320 × 640 dari Flutter host tanpa zoom. Tidak ada perangkat ADB.
- Berikutnya, uji dua transaksi yang masuk di antara pemindaian dan penyimpanan dengan dampak saldo bersih nol. Pertimbangkan pembandingan ID dan versi untuk nominal, arah, hari lokal dan rekening yang sama di bawah kunci akun. Izinkan catatan sah yang sudah ditautkan, tahan entri baru yang membutuhkan keputusan dan pertahankan penyelesaian UUID lama. Lanjutkan pembalikan periode tagihan dan penautan pembayaran lama.

## Arsip · Flutter, pengiriman transaksi lokal atas izin

Lanjutan [b5b450ffe](https://github.com/man612/Kasana/commit/b5b450ffea75c68ed0bacaacfe1f87039787c125) di `product/flutter-indonesia`. [Tangkapan, rekaman, APK dan batas](review-flutter-indonesia/kirim/README.md) · [Matriks](FLUTTER-PARITAS.md)

- [Periksa transaksi](../apps/flutter/lib/entry.dart) menawarkan pengiriman untuk satu pemasukan atau pengeluaran baru setelah pemetaan masuk. Izin wajib dipilih per draf, gugur saat mengubah isian dan baru dicatat bersama transaksi ketika disimpan. Jalur manual tetap tersedia. Varian lokal tetap tanpa server.
- [SQLCipher v8](../apps/flutter/lib/data/outgoing_store.dart) menyimpan persetujuan dan menjaga agar perintah yang sudah disiapkan tetap dapat ditemukan setelah aplikasi dibuka ulang. [Pengiriman](../apps/flutter/lib/data/outgoing.dart) memeriksa tujuan, saldo, kategori dan catatan mirip. Buku server aktif memproses hingga tiga izin saat dimuat. Bila status tidak diketahui, periksa bukti dengan UUID yang sama sebelum mencoba ulang. Mencabut izin tidak membatalkan perintah yang sudah diproses.
- Analisis Flutter bersih, 95 tes host dan 8 integrasi API terisolasi lulus. [Dua sesi sintetis](../apps/flutter/tool/outgoing_test.dart) mencakup respons hilang, buka ulang, konflik, jeda sebelum POST dan pembatalan. Pemeriksaan statis dua APK profile ARM64 lulus. Belum ada perangkat ADB, HTTPS Android atau iOS.
- Lanjutkan perlindungan konflik metadata saat menulis, pengujian perubahan serentak, pembalikan periode tagihan dan penautan pembayaran lama. Periksa batas akses, riwayat dan risiko entri ganda sebelum memperluas cakupan. Jangan mengirim seluruh jurnal atau mengubah data pengguna.

## Arsip · Flutter, perbandingan transaksi mirip

Lanjutan [708cec07b](https://github.com/man612/Kasana/commit/708cec07b38648041c91142b3f3d52de914e5eaa) di `product/flutter-indonesia`. [Layar dan video](review-flutter-indonesia/cocok/README.md) · [Matriks](FLUTTER-PARITAS.md)

- [Bandingkan transaksi](../apps/flutter/lib/match_review.dart) dari Buku server atau detail jurnal. Konfirmasi mempertahankan saldo melalui tautan atau menambah transaksi terpisah. Tombol Kembali kembali ke pilihan. Mode privat menutup seluruh isi buku termasuk nama rekening dan catatan. Tes pohon semantik host tidak menggantikan uji TalkBack.
- [SQLCipher v7](../apps/flutter/lib/data/incoming_store.dart) menyimpan ID tertahan per revisi izin. Satu keputusan tidak melepaskan transaksi lain. [Uji API dua sesi](../apps/flutter/tool/incoming_test.dart) menolak versi berubah, membuktikan saldo tetap saat ditautkan, penahanan lintas buka ulang dan idempotensi penyalinan terpisah. Server tetap memakai API tahap sebelumnya.
- Flutter analyze bersih, 88 tes host dan 7 uji integrasi lulus. Dua APK profile ARM64 diperiksa statis. Tangkapan 320 × 640 dan 393 × 852 dp serta 212 bingkai gerak 320 dp dari Flutter host, tanpa zoom. Belum ada perangkat ADB, pengujian HTTPS pada Android atau iOS.
- Lanjutkan sinkronisasi keluar berbasis izin, perlindungan konflik metadata, pembalikan periode tagihan dan penautan pembayaran lama. Periksa dampak penautan keliru sebelum merancang pelepasan tautan. Jangan mengaktifkan pengiriman tanpa persetujuan eksplisit.

## Arsip · Flutter, izin salin transaksi masuk

Lanjutan [b16b58fd9](https://github.com/man612/Kasana/commit/b16b58fd95a8dde2cb49bfb5f2b01694619d2217) di `product/flutter-indonesia`. [Bukti dan batas](review-flutter-indonesia/masuk/README.md) · [Matriks](FLUTTER-PARITAS.md)

- Buku server → **Salin otomatis**. Perangkat menyimpan izin eksplisit per pasangan rekening, kategori, asal, pengguna dan buku. Salinan masuk berlaku untuk transaksi pribadi IDR yang dibuat setelah persetujuan, termasuk catatan bertanggal lampau. Matikan semua izin dari pengaturan lokal tanpa jaringan. Jangan menguji dengan buku harian atau kredensial asli.
- Gunakan [API](../packages/backend/src/services/transactions/incoming.ts) dan [Flutter](../apps/flutter/lib/data/incoming.dart) dari revisi yang sama. SQLCipher v6 menambah tabel izin kosong, tanpa migrasi PostgreSQL. Pemuatan ulang membaca ulang ID sejak izin. Salinan tertaut, bukti kirim belum selesai, catatan yang berpotensi ganda dan data khusus punya penanganan terpisah. Putus di halaman kedua atau kehilangan izin membatalkan penulisan yang belum selesai untuk rekening itu.
- Analisis Flutter dan TypeScript bersih, 83 tes host dan 7 tes API terisolasi lulus. Inventaris 96 rute dan 11 widget cocok secara statis. APK profile ARM64 lokal dan loopback dicatat bersama bukti layar Flutter host, tanpa zoom. Belum ada uji perangkat, TalkBack atau HTTPS Android.
- Lanjutkan tinjauan khusus per entri yang ditahan, konflik metadata dan sinkronisasi keluar atas izin. Uji skalabilitas pembacaan ulang serta durasi transaksi lokal pada buku besar. Tagihan masih perlu pembalikan periode dan penautan pembayaran lama. Pertahankan perlindungan dari perubahan tanpa izin.

## Arsip · Flutter, ketahanan jadwal tagihan

Lanjutan [9d264ecd1](https://github.com/man612/Kasana/commit/9d264ecd1201e4d273a8577659b0acebf236c241) di `product/flutter-indonesia`. [Bukti dan cara uji](review-flutter-indonesia/jadwal/README.md) · [Matriks](FLUTTER-PARITAS.md)

- [Tagihan](../apps/flutter/lib/bills.dart) menampilkan nominal, status, rekening, frekuensi dan tanggal dalam satu kelompok. Pemilih tanggal mencantumkan nama hari, menandai hari ini sesuai zona buku, dan memvalidasi input manual. **Aktifkan lagi** hanya tersedia untuk langganan manual IDR yang memenuhi syarat.
- [Antrean](../apps/flutter/lib/data/reviewed.dart) dan [server](../packages/backend/src/services/subscriptions/reviewed-schedule.ts) memakai ID perintah tetap. Pembuatan mengembalikan ID jadwal dan periode pertama. Perubahan status memeriksa pemilik, versi dan periode, termasuk ketika jadwal lama tidak memiliki rekening. Gunakan backend dari revisi yang sama. Tidak ada migrasi baru. Pembayaran dan pelewatan periode tetap memakai BillCheck.
- [Tes API](../apps/flutter/tool/bills_test.dart) mencakup dua aktor, respons hilang, buka ulang, kirim ganda, penghentian usang sesudah aktivasi, pembatalan sebelum dan sesudah pengiriman, serta jadwal sintetis yang dihapus perangkat lain. [Tes layar](../apps/flutter/test/schedule_test.dart) di 320 × 640 dan 393 × 852 dp memakai respons simulasi. Tanpa zoom dan tanpa perubahan skala teks.
- Flutter analyze dan typecheck backend bersih. 77 tes host dan 6 tes API terisolasi lulus. Lint serta format berkas terkait bersih. Pemeriksaan statis mencocokkan 96 rute dan 11 widget. Dua konfigurasi APK profile ARM64 dicatat bersama bukti layar. HTTPS perangkat memerlukan server uji dan sertifikat tepercaya tersendiri.
- Lanjutan prioritas tinggi mencakup sinkronisasi transaksi baru atas persetujuan, konflik dan pembukaan ulang, pembalikan periode tagihan serta penautan pembayaran lama. APK bawaan tetap lokal. Belum ada hasil Moto G45, TalkBack atau server HTTPS pada perangkat.

## Arsip · Flutter, batalkan dan pulihkan cicilan utuh

Lanjutan [b80ab4202](https://github.com/man612/Kasana/commit/b80ab42022de9097fb3babfdef052e47446fbcee) di `product/flutter-indonesia`. [Bukti layar dan reproduksi](review-flutter-indonesia/cicilan/README.md) · [Matriks](FLUTTER-PARITAS.md)

- [Kelola cicilan](../apps/flutter/lib/loans.dart) tersedia di detail pinjaman termasuk saat lunas. Konfirmasi memperlihatkan perubahan saldo rekening, pokok, bunga dan sisa utang. Pembatalan dan pemulihan memakai antrean dengan bukti terurut.
- Gunakan backend dari revisi yang sama. [Pencocokan](../packages/backend/src/services/transactions/reviewed-installments.ts) memakai bukti asal BookCommands atau TransferCommands. [Perintah](../packages/backend/src/services/transactions/reviewed-command.ts) memeriksa pemilik, saldo, pasangan, versi, batas tanggal dan masa pemulihan. Tidak ada migrasi skema baru. Jangan memasangkan riwayat lama berdasarkan catatan atau waktu.
- Flutter analyze bersih, 74 tes host dan 5 tes API lokal terisolasi lulus. TypeScript, lint dan format berkas terkait bersih. [Tes pinjaman](../apps/flutter/tool/loans_test.dart) mencakup dua akun, bukti hilang saat buka ulang, pengiriman ganda, pelunasan dengan dan tanpa bunga, akses silang, pemulihan parsial dan kelebihan bayar. Pemeriksaan statis mencocokkan 96 rute web dan 11 widget Expo.
- APK profile ARM64 bawaan dikonfigurasi untuk mode lokal. Tanda tangan v2 dan pustaka SQLCipher ARM64 terverifikasi. SHA-256 lokal `507cf313dcd2432744f5c7a8540d445ead31b481123f795d4c4b02cf49881fba`. Buku server memerlukan build dengan origin HTTPS tepercaya. Moto G45 dan TalkBack belum diuji. Berikutnya periksa respons hilang saat membuat atau menghentikan tagihan, sinkronisasi transaksi baru atas persetujuan, penautan pembayaran lama dan peristiwa pinjaman. Audit jalur web lama terpisah dari perintah Flutter.

## Arsip · Flutter, cek salinan di luar halaman jurnal

Lanjutan [eb29b89cd](https://github.com/man612/Kasana/commit/eb29b89cdfb89821a517b9a4c6fc14942e504824) di `product/flutter-indonesia`. [Bukti baru](review-flutter-indonesia/salinan/README.md) · [Daftar fungsi](FLUTTER-PARITAS.md).

- [Buku server](../apps/flutter/lib/server.dart) memuat ulang saldo dan jurnal saat kembali aktif dengan nominal terlihat, termasuk ketika antrean kosong. [Pemeriksaan](../apps/flutter/lib/data/bridge.dart) berjalan di luar pengambilan halaman dan berhenti saat layar ditinggalkan. Perubahan filter tidak memulai pemeriksaan penuh lagi.
- [Ringkasan](../apps/flutter/lib/copy_report.dart) memisahkan salinan cocok, berbeda dan terbatas. Hanya nominal dan catatan yang dapat dikoreksi setelah persetujuan. Tidak ada pengiriman transaksi baru atau penghapusan lokal otomatis.
- Gunakan backend dari revisi yang sama. [Rute per ID](../packages/backend/src/controllers/transactions.controller/get-transactions-by-ids.ts) mendukung permintaan tinjauan, menolak cache dan menyertakan versi pada baris milik pengguna. [Layanan](../packages/backend/src/services/transactions/get-by-ids.ts) mempertahankan kontrak lama tanpa header. Server lama tanpa versi tidak dapat mengonfirmasi penyalinan.
- [Tes layar dan 51 salinan](../apps/flutter/test/server_widget_test.dart) serta [dua sesi terpisah](../apps/flutter/tool/bridge_test.dart) mencakup revisi usang, hilangnya akses, sampah dan pemulihan. Flutter analyze, typecheck backend, lint berkas TypeScript dan pemeriksaan paritas statis lulus. 72 tes host dan 5 tes integrasi API lulus. APK profile ARM64 bertanda tangan uji telah diverifikasi. SHA-256 `2399d9b161ac210e7610db688370c70699e5a0d407cab4ae3db5e3b80aaf4497`.
- Uji lanjutan mencakup koreksi cicilan secara atomik, tagihan, penyelarasan transaksi baru lintas perangkat atas persetujuan dan perilaku koneksi lambat. APK biasa tetap lokal. Belum ada uji Moto G45 atau server HTTPS dari perangkat.

## Arsip · Flutter, pulihkan bukti di Buku server

Lanjutan [bab3a5b7b](https://github.com/man612/Kasana/commit/bab3a5b7b93ea0677c29b0fe1f685b7d7f478588) di `product/flutter-indonesia`. [Bukti baru dan cara uji](review-flutter-indonesia/pemulihan/README.md) · [Panduan](../apps/flutter/README.md#pemulihan-saat-jaringan-terganggu).

- [Antrean](../apps/flutter/lib/data/reviewed.dart) memeriksa identitas, UUID, operasi, ID baris atau kedua sisi transfer. Bukti cocok menuntaskan tautan lokal sebelum perintah dihapus. Respons 404 tetap menunggu. Permintaan pembatalan tetap memerlukan konfirmasi server melalui aksi tersendiri.
- [Buku server](../apps/flutter/lib/server.dart) memeriksa bukti setelah masuk, memulihkan sesi, membuka nominal, memuat ulang atau kembali ke layar dengan perintah tertunda. Pemeriksaan tagihan mempertahankan pengingat sampai pengguna meninjaunya. Percobaan kirim terjadwal memerlukan izin pengguna dan memeriksa status layar lagi setelah menunggu respons. Tidak ada penyalinan seluruh buku atau pekerja latar belakang.
- [Uji layar](../apps/flutter/test/server_widget_test.dart) 320 × 640 dan 393 × 852 dp, DPR 1, tanpa zoom. [Uji antrean](../apps/flutter/test/reviewed_test.dart) mencakup bukti salah, kegagalan tautan, penghentian saat memeriksa profil dan bukti serta pembatalan. Flutter analyze bersih. 70 tes host dan 5 tes integrasi dengan PostgreSQL serta Redis terisolasi lulus.
- APK profile ARM64 lokal, 42.748.093 byte, ID uji `id.lajur.lab.lajur`, tanda tangan v2 terverifikasi dan `libsqlcipher4.so` tersedia. SHA-256 `038d460acca0805816f5a389d25cb1930bafdb836709f20131080ccf484fae15`. APK standar tetap lokal. Untuk pengujian selanjutnya gunakan origin HTTPS uji tepercaya dan akun sintetis. Verifikasi penyimpanan sesi serta pemulihan setelah penghentian proses Android pada Moto G45. Koreksi cicilan secara utuh, replikasi lintas perangkat dan paritas web masih terbuka.

## Arsip · Flutter, portofolio lokal

Lanjutan [fa4adc5dc](https://github.com/man612/Kasana/commit/fa4adc5dcc8e07431a9986bba2f830d3c8eaec6e) di `product/flutter-indonesia`. Gunakan rekening uji dengan nominal terlihat. [Panduan investasi dan CSV](review-flutter-indonesia/investasi/README.md) · [Gambar dan panduan terdahulu](review-flutter-indonesia/panduan/README.md).

- **Analisis → Portofolio investasi** membuka [catatan aset lokal](../apps/flutter/lib/portfolio.dart). [Perhitungan](../apps/flutter/lib/investments.dart) memisahkan modal tersisa, laba terbuka, laba penjualan dan hasil bersih. Harga manual. Saldo rekening dan jurnal tetap.
- [Skema 5](../apps/flutter/lib/data/investment_store.dart) menambahkan riwayat aset. Migrasi satu arah. [Tes penyimpanan](../apps/flutter/test/investments_test.dart) memeriksa migrasi dari v4, kegagalan impor di tengah penulisan, penyimpanan ganda dan pembukaan ulang. [Tes tampilan](../apps/flutter/test/portfolio_widget_test.dart) memakai 320 dan 393 dp.
- Uji lanjutan mencakup rekonsiliasi dengan posisi server dan mulai ulang proses di Moto G45. Gunakan data sintetis. Aplikasi belum siap rilis publik.

## Arsip · Flutter, rencana dan jurnal lokal

Lanjutan [8c2a7235f](https://github.com/man612/Kasana/commit/8c2a7235f293caddac6691526207b3b02f83e68b) di `product/flutter-indonesia`. Pakai APK uji ARM64, rekening sintetis dan nominal terlihat. [Panduan](../apps/flutter/README.md#rencana-lokal).

- **Ikon kalender → Rencana** membuka [jadwal lokal](../apps/flutter/lib/planner.dart), [anggaran dan target](../apps/flutter/lib/plan_goals.dart). Pencatatan, lewati dan hentikan perlu konfirmasi. Tidak ada pengiriman uang. Nominal aktual tidak menimpa periode berikutnya. Anggaran menunjukkan realisasi dan proyeksi terpisah. Target membatasi total alokasi per rekening.
- **Jurnal → ⋯** merangkum dan mengekspor hasil filter, serta membuka sampah. [Detail transaksi](../apps/flutter/lib/journal_actions.dart) memeriksa saldo hasil koreksi termasuk dua sisi transfer. Baris jadwal dan salinan tertaut dikunci. [Skema 4](../apps/flutter/lib/data/planning_store.dart) mempertahankan UUID, menambah riwayat dan memakai migrasi satu arah. Jangan kembali ke APK lama sesudah migrasi.
- [Tes host](../apps/flutter/test/planning_test.dart) memeriksa migrasi SQLCipher v3, kegagalan tulis, klik ganda, tanggal kabisat, WIT, pemulihan transfer, koreksi usang dan tautan server. [Tes Flutter 320 dan 393 dp](../apps/flutter/test/planner_widget_test.dart) memeriksa privasi, rencana, salin anggaran, alokasi, jurnal dan ekspor. Brankas pada tes host menggunakan memori.
- Agenda lokal dan buku server tetap terpisah. Uji lanjutan mencakup koreksi satu periode yang sudah dicatat, histori kontribusi target, penyelarasan dengan server HTTPS uji serta buka ulang setelah proses Android dimatikan di Moto G45. Tanpa data asli atau rilis publik.

## Arsip · Flutter, pinjaman dan cicilan

Lanjutan [b9b03b0d3](https://github.com/man612/Kasana/commit/b9b03b0d322b823b069ade8b86945c3a97d76ebf) di `product/flutter-indonesia`. Gunakan data sintetis. [Panduan uji](../apps/flutter/README.md#pinjaman-dan-cicilan).

- **Analisis → Simulasi pinjaman** tersedia di APK lokal saat nominal terlihat. [Simulasi](../apps/flutter/lib/loan_simulation.dart) membandingkan jumlah bulan dan bunga dengan tambahan pembayaran bulanan. Pembulatan rupiah tiap bulan bisa berbeda dari proyeksi server. Input hilang setelah ditutup.
- **Buku server → Rencana, aset dan pengaturan → Pinjaman** memuat [rencana, proyeksi, riwayat saldo UTC dan pembayaran](../apps/flutter/lib/loans.dart). Bunga diisi manual. Satu perintah mencatat dua sisi transfer pokok dan, jika ada, pengeluaran bunga. Rencana tidak memotong saldo. Belum ada pembatalan cicilan utuh setelah disimpan dan baris bunga masih bisa diedit sendiri.
- [Uji API lokal](../apps/flutter/tool/loans_test.dart) memeriksa dua pengguna, rencana usang, kategori salah, pengiriman serentak, pemulihan, pembatalan sebelum pencatatan dan pelunasan. Sebanyak 53 tes Flutter termasuk lima berkas integrasi lokal lulus. [Uji input](../apps/flutter/test/loan_simulation_test.dart) diulang setelah perbaikan pemisah ribuan. Analisis Flutter, typecheck backend, 64 tes unit pinjaman, 51 tes kompatibilitas Expo dan alur API lama lulus.
- Lanjutkan koreksi cicilan sebagai satu kesatuan dan uji pemulihan setelah proses Android dimatikan. APK standar hanya membuka buku lokal. Mode server memerlukan origin HTTPS tepercaya. Belum ada hasil fisik Moto G45 atau rilis publik.

## Arsip · Flutter, tagihan berulang

Lanjutan [bd4c8ac10](https://github.com/man612/Kasana/commit/bd4c8ac10303728d4eb88b920e72945aeb8e443b) di `product/flutter-indonesia`. Gunakan akun sintetis di **Buku server → Rencana, aset dan pengaturan → Tagihan**. [Panduan](../apps/flutter/README.md) dan [daftar migrasi](FLUTTER-PARITAS.md).

- [Detail dan riwayat](../apps/flutter/lib/bills.dart) memuat enam periode per halaman. Tagihan nonaktif hanya membuka riwayat. [Pengingat](../apps/flutter/lib/data/bills.dart) untuk Bayar dan Lewati tetap terpisah dari antrean transaksi. **Periksa hasil tagihan** hanya membaca server. **Tutup pengingat** perlu persetujuan dan tidak membatalkan perintah.
- [Uji API lokal](../apps/flutter/tool/bills_test.dart) mencakup enam frekuensi, tanggal 31 Januari → 29 Februari → 31 Maret 2028, respons Bayar dan Lewati yang diganti HTTP 503 sesudah server berhasil, pemulihan sesi dan penolakan riwayat lintas pengguna. Dua pemeriksaan menghasilkan satu pengeluaran Rp3.000 dan saldo Rp47.000. Brankas pengujian memakai memori.
- [Uji 320 dp](../apps/flutter/test/server_widget_test.dart) mencakup privasi, halaman lama dan baru, nominal berbeda dan transaksi di sampah. Uji Flutter dan empat berkas integrasi lokal lulus, total 46 tes. Pemeriksaan inventaris mencocokkan 96 ID rute dan 11 ID widget.
- Lanjutkan pemeriksaan setelah proses Android dimatikan dengan Keystore, server uji HTTPS dan Moto G45. Belum ada pengingat untuk pembuatan dan penghentian jadwal. APK standar hanya membuka buku lokal. Tidak ada data pengguna, pengiriman dana, perpindahan dari Expo atau rilis.

## Arsip · Flutter, ringkasan server

Lanjutan [f6c7d6ff9](https://github.com/man612/Kasana/commit/f6c7d6ff9a7a6608d8d51df0a6a10cdf652e648b), [CI lulus](https://github.com/man612/Kasana/actions/runs/53105448565). Buka nominal di Buku server lalu pilih **Ringkasan server**. Gunakan akun sintetis. [Panduan](../apps/flutter/README.md) dan [daftar migrasi](FLUTTER-PARITAS.md).

- [Laporan](../apps/flutter/lib/data/overview.dart) membaca rekening tunai, rencana, tagihan dan enam bulan kekayaan. Aset ditambah kewajiban bertanda harus sama dengan kekayaan bersih per periode. Acuan harga tidak lengkap memicu peringatan.
- [Uji API lokal](../apps/flutter/tool/server_test.dart) memeriksa kas Rp190.000, rencana, histori dan tagihan. [Uji 320 dp](../apps/flutter/test/server_widget_test.dart) memeriksa privasi, rekening lain, kewajiban negatif dan harga tidak lengkap. Teks tanggal dan nominal disediakan untuk aksesibilitas.
- Lima ringkasan ini memerlukan server dan belum bisa diurutkan seperti widget lokal. Status sebelas widget kini dua lokal dan sembilan sebagian. Belum ada impor empat format yang dinonaktifkan di beta IDR, sinkronisasi penuh atau uji Moto G45.

## Arsip · Flutter, kirim ulang terjadwal

Lanjutan [de93b917b](https://github.com/man612/Kasana/commit/de93b917bfeb7c6e13ac356d9b4c806dcfe35e69). [Kirim ulang](../apps/flutter/README.md) membutuhkan pilihan pengguna untuk satu UUID. Tiga percobaan maksimum selama halaman aktif. Penundaan dibatalkan saat layar ditinggalkan. Tidak ada tugas latar atau pengiriman transaksi baru.

Analisis bersih dan 12 uji terarah lulus. [Uji tampilan](../apps/flutter/test/server_widget_test.dart) mencakup penghentian jadwal, HTTP 503 dengan satu pencatatan dan konflik 409. [Uji antrean](../apps/flutter/test/reviewed_test.dart) menolak kunci lain dan niat batal. Belum diuji pada jaringan seluler atau saat proses Android mati.

## Arsip · Flutter, koreksi salinan

Lanjutan [6f09dc8f9](https://github.com/man612/Kasana/commit/6f09dc8f960d3ac393694451540ed47c22a0d926). Lihat [alur koreksi](../apps/flutter/README.md), [pengujian lintas buku](../apps/flutter/tool/bridge_test.dart) dan [migrasi SQLite](../apps/flutter/test/protected_test.dart).

- Setiap halaman jurnal server mendeteksi perbedaan nominal dan catatan transaksi tertaut. Setelah konfirmasi, data server dibaca ulang. Perubahan lokal dan riwayatnya masuk satu transaksi SQLite. Uji dua koreksi beruntun menolak nilai usang dan pengulangan, lalu memeriksa saldo Rp81.700 setelah membuka ulang.
- Skema 3 mempertahankan data versi 1 dan 2. Tautan tanpa asal terverifikasi tidak menerima koreksi. Riwayat berada di perangkat. Perubahan kategori, tanggal, rekening, penghapusan dan transaksi transfer tidak disalin otomatis.
- [Uji layar sempit](../apps/flutter/test/server_widget_test.dart) mencakup persetujuan koreksi. Tombol utama dapat membungkus teks panjang. Perangkat Android belum terhubung, uji iOS menunggu Mac.

## Arsip · Flutter, pengelolaan dan pemeriksaan mutasi

Lanjutan [357bf8d67](https://github.com/man612/Kasana/commit/357bf8d67c1505d42a6c165604e1706c6172374e) di `product/flutter-indonesia`. [CI dasar](https://github.com/man612/Kasana/actions/runs/53102972879) hijau. Dari Buku server uji, buka **Rencana, aset dan pengaturan**. Lihat [panduan](../apps/flutter/README.md), [menu](../apps/flutter/lib/organizer.dart) dan [matriks](FLUTTER-PARITAS.md).

- **Data sintetis.** [Uji API lokal](../apps/flutter/tool/organizer_test.dart) membuat dua pengguna. Penerima, kelompok, pelacak, aturan kategori, platform dan investasi privat dipisahkan per pengguna. Dua pengeluaran masuk satu kelompok dan pelacak tanpa pendebitan ulang. Modal investasi tidak mengurangi rekening. Akses statistik pelacak pengguna lain ditolak.
- **Aturan.** Pratinjau mengabaikan dua pengeluaran manual dan menemukan satu pengeluaran integrasi yang mengizinkan otomasi. Aturan dibuat nonaktif. Aktivasi dan penghentian diuji tanpa menerapkan aturan ke riwayat. Urutan ditampilkan, belum bisa diubah.
- **Periksa mutasi.** Kandidat transfer sintetis ditemukan, jumlah saldo tetap Rp98.000 setelah pemeriksaan. Riwayat rekonsiliasi, transaksi tertunda dan riwayat impor diuji dalam keadaan kosong. Tidak ada operasi penggabungan atau akses bank langsung.
- **Antarmuka.** Analisis Flutter bersih. Lebar 320 dp diuji dengan [respons sintetis](../apps/flutter/test/server_widget_test.dart). Periksa konfirmasi pembuatan aturan dan kelompok, penyaringan rekening lain serta selisih Rp100.
- **Cakupan.** 71 ID rute dalam kelompok sebagian, 4 belum, 15 perlu keputusan, 6 struktural. [Kebijakan IDR](../packages/backend/src/services/currencies/idr-beta-policy.ts) dan [registrasi rute](../packages/backend/src/setup-routes.ts) membatasi impor YNAB, BudgetBakers Wallet, MS Money dan OFX. Tidak ada perubahan backend, peralihan Expo, data nyata atau rilis. Uji perangkat, sinkronisasi koreksi dan konflik masih terbuka.

## Arsip · Flutter, buku terenkripsi, akses dan analisis

Revisi produk [f39e725d1](https://github.com/man612/Kasana/commit/f39e725d10e47de24ee58b9c027cc58592f11df0) di `product/flutter-indonesia`, sesudah [CI hijau untuk Design Studio](https://github.com/man612/Kasana/actions/runs/53100782276). [Panduan](../apps/flutter/README.md), [matriks](FLUTTER-PARITAS.md) dan [uji dua buku](../apps/flutter/tool/bridge_test.dart).

- **Data perangkat.** SQLCipher 4, brankas perangkat, skema 2. Tes host memakai brankas memori. Buka ulang, konversi dari versi 1, kunci hilang, file rusak dan 10.000 baris dengan waktu berulang sudah diuji. Kueri dibatasi 400 baris. Snapshot akhir masih memuat seluruh buku.
- **Kirim dan salin.** Pemasukan dan pengeluaran pribadi dapat disalin satu per satu dalam dua arah. Transfer dari lokal ke server memakai dua rekening. ID transaksi dikaitkan sesudah bukti server. Tidak ada penyatuan otomatis, propagasi koreksi, penghapusan atau penyalinan saldo awal. Salinan yang dikonfirmasi tetap di perangkat setelah keluar. Jangan pakai data pengguna.
- **Akses.** Uji HTTP lokal dengan dua akun sintetis mencakup respons hilang, pembukaan ulang, duplikat, pergantian izin, penolakan perubahan oleh pembaca, pencabutan, akhir sesi lain, arsip dan aktivasi rekening. Pengiriman email dinonaktifkan. Pratinjau rekening penerima terpisah dari saldo pribadi.
- **Tampilan.** [Ubah rekening](review-flutter-indonesia/buku/edit-account.png), [perbandingan bulanan](review-flutter-indonesia/buku/comparison.png) dan [simulasi investasi](review-flutter-indonesia/buku/simulation.png) memakai fixture di host. Buat ulang dari apps/flutter dengan `STUDIO_OUT=/tmp/lajur-uji flutter test test/studio_test.dart` di direktori keluaran baru. Bukti tambahan tersedia untuk [akun](review-flutter-indonesia/buku/320-edit-account.png), [arus kas](review-flutter-indonesia/buku/320-comparison.png) dan [simulasi](review-flutter-indonesia/buku/320-simulation.png) di layar sempit. Rangkaian 320 dan 393 dp tidak mengukur FPS di HP.
- **Pemeriksaan.** Pada f39e725d1, analisis Flutter bersih, 38/38 tes Flutter lulus termasuk dua alur HTTP, 51/51 tes Expo, lint aplikasi, typecheck dan test:flow lulus. APK profile android-arm64 dengan origin sintetis berukuran 44.943.694 byte dan menyertakan SQLCipher. Sesudah koreksi visual pada kolom nominal kosong dan format rupiah, analisis bersih dan 7/7 uji tampilan serta perhitungan lulus. [CI produk](https://github.com/man612/Kasana/actions/runs/53102468384) mencakup inventaris, analisis, uji tanpa server dan Widgetbook.
- **Tindak lanjut.** 96 ID rute dan 11 ID widget tercakup dalam inventaris. Status kelompok mencakup 55 rute sebagian, 20 belum, 15 perlu tinjauan dan 6 struktural. Prioritaskan uji TLS, Keystore, kehilangan proses dan konflik perangkat, kemudian penanganan koreksi di dua buku, rumah tangga dan sisa matriks. Moto G45 belum terhubung. Belum ada pengukuran GPU, pengujian iOS, migrasi data Expo atau rilis.

## Arsip · Flutter, Design Studio dan buku server uji

Revisi produk `f2abe0cf4` di `product/flutter-indonesia`, berangkat dari `43eccbf47`. [Cara menjalankan](../apps/flutter/README.md) dan [batas per menu](FLUTTER-PARITAS.md). Atur dasbor → Design Studio mengaktifkan gaya opsional. Widgetbook memakai komponen Flutter yang sama dengan data contoh. Bukti Chromium mencakup [editor lebar](review-flutter-indonesia/design-studio/wide.png), [editor 393](review-flutter-indonesia/design-studio/mobile.png), [formulir](review-flutter-indonesia/design-studio/form.png) dan [struk pratinjau](review-flutter-indonesia/design-studio/review.png). Pratinjau tidak memposting transaksi. Gaya tetap eksperimental sampai diuji di Moto.

- Flutter 3.50.4 dan Dart 3.14.4 di Linux. `flutter analyze --no-pub` bersih. `flutter test --no-pub --concurrency=2 test tool/server_test.dart` lulus 28/28. Uji pemasukan mencakup pembukaan ulang file SQLite dan empat tab. Uji 10.000 entri memeriksa jumlah widget yang dibuat. Pembacaan SQLite awal masih memuat semua baris.
- [Integrasi](../apps/flutter/tool/server_test.dart) lewat HTTP lokal ke Better Auth dan PostgreSQL terisolasi dengan dua pengguna sintetis. Brankas tes ada di memori. Pengujian meliputi otorisasi, sesi, respons hilang, percobaan ulang dengan UUID tetap, konflik, pembatalan dan bukti transfer. Buku server terpisah dari SQLite, nonaktif secara bawaan. Pembuatan entitas dan pembayaran tagihan belum memakai antrean. Jangan jalankan pengirim Expo untuk buku yang sama.
- Build Widgetbook berhasil. APK profile target android-arm64 dengan `LAJUR_API_ORIGIN=https://synthetic.invalid` berukuran 44.812.427 byte. Host tersebut hanya untuk memeriksa kompilasi. Arsip APK valid, ID uji `id.lajur.lab.lajur`, min SDK 24 dan target 36. Uji Expo 51/51, lint aplikasi, typecheck dan test:flow lulus. Pemeriksa inventaris menerima tabel rapat dan rata kolom untuk 96 rute dan 11 widget. Workflow GitHub Actions belum dijalankan di GitHub.
- Sebelum peralihan, uji brankas perangkat, HTTPS, kehilangan proses, pemulihan antrean, keyboard, TalkBack, transisi tab dan beban GPU di Moto G45. Belum ada sinkronisasi SQLite ke server, perpindahan data Expo, enkripsi tambahan SQLite, izin rilis atau pengujian iOS. Lanjutkan pengelolaan rekening, sesi, berbagi dan sisa matriks per menu.

## Arsip · Pelacakan migrasi fungsi Flutter

[Daftar migrasi per menu](FLUTTER-PARITAS.md) mengacu pada kode 7213f722e dan bukti 28a2f9526. Audit statis mencakup 96 deklarasi rute web dan 11 ID widget Expo. Periksa ulang dari root dengan `python3 apps/flutter/tool/check_parity.py` setiap kali katalog atau router berubah. Pemeriksaan ini menguji cakupan daftar saja. Mulai integrasi berikutnya dari login, isolasi dua buku sintetis, transaksi dan bukti server setelah buka ulang. Kondisi awal masih buku lokal. Tidak ada fungsi produk baru pada revisi dokumentasi ini.

## Flutter · cabang terpisah product/flutter-indonesia

Mandat pemilik beralih ke migrasi Flutter. [Kode 7213f722e](../apps/flutter/README.md), [bukti](review-flutter-indonesia/README.md), acuan Studio 7eb519c32, Kotlin 29a65798c. Expo dan backend tetap utuh. Di Flutter, pastikan build memakai ID uji dan buku lokal sintetis. Uji ulang masuk dua pengguna dan pembatalan pada server terisolasi sebelum mengaktifkan sinkronisasi. Pastikan antrean Expo selesai atau dimigrasi tanpa mengubah UUID, jangan jalankan dua pengirim. Selanjutnya uji gestur tepi, privasi, teks panjang, TalkBack, kinerja kaca di Moto G45 dan build iOS saat ada Mac. Jangan menganggap desain sudah disetujui, jangan merge atau rilis.

## Oyen dan saku 2D · draf untuk penilaian

Branch lokal `design/transaksi-grafit`. [Bukti, biaya aset dan batas pengujian](review-expo/tinta-2d/README.md). Kode gerak `9640d65b0`, cek ulang `cd417b651`. Pemilik meminta ilustrasi 2D atau 2,5D yang ringan. Jangan pakai prototipe Blender. Aset bank tidak diubah. Empat WebP, tanpa paket baru. Chromium 320 dan 393 tanpa zoom, 51 tes Node, lint, typecheck, flow, web dan ekspor Android dev lulus. Tinjau kelanjutan gaya khusus dan ukur memori di Android kelas bawah sebelum menyimpulkan performa. Belum disetujui. Jangan push, kirim atau rilis.

## Dompet, tarikan dan struk · 31 Desember 2026 WIB

Kode lokal `8a947660297527d2b27ef1404feec66b06206a39` pada `design/transaksi-grafit`. Draf menunggu penilaian Yasman. Jangan push, gabung, kirim atau rilis. [Catatan dan pembanding](review-expo/tarik/README.md) · [39 layar dan dua video](review-expo/tarik/index.html) · [Inventaris](review-expo/tarik/inventaris.csv).

- Tarik pendek membatalkan, tarik penuh membuka Analisis. Tepi saku dan kaki bergerak bersama dudukan kepala. Hanya lapisan terdepan menampilkan Oyen. Analisis dapat dibuka saat Oyen disembunyikan. Catat dan Periksa berbagi area nominal yang terpisah dari Oyen.
- Untuk buku tanpa susunan tersimpan dengan tinggi awal di bawah 790 dp, daftar semua waktu mendahului arus dan dua grafik. Pengaturan widget tersimpan tetap berlaku. Tidak ada perubahan backend, aset bank, dependensi atau data pengguna.
- Lulus 50 tes unit, alur server terisolasi, regresi Expo Chromium, typecheck, lint dan ekspor bundle pengembangan Android. Rekaman 1× tanpa pengujian zoom atau skala huruf. Berikutnya periksa Back, TalkBack, keyboard, inset dan tarikan bersama gulir pada Android. Belum ada hasil perangkat.

## Draf Dasbor dan struk · 31 Desember 2026 WIB

Aplikasi `6496c397077803b9ac620fe71abf0b9a82e86491`, branch lokal `design/transaksi-grafit`, basis `6d9dbb6e74633d46a082d741185aa4d2d22bc9ee`. Draf sebelumnya ditolak. Revisi ini belum disetujui. Jangan push, merge, kirim atau rilis.

- [Audit](review-expo/orbit/README.md) · [58 tangkapan dan tiga rekaman](review-expo/orbit/index.html) · [Inventaris](review-expo/orbit/inventaris.csv). Expo Chromium 320 × 640 dan 393 × 852, 1×, tanpa zoom atau perubahan skala huruf. Akun sintetis di server terisolasi.
- Header arang, dompet dua lapis, arus penuh dengan enam bulan, rincian kategori yang dapat diketuk, transaksi berkelompok dan kepala struk terang. Susunan tersimpan tidak ditimpa. Ringkas tersedia pada kedua ukuran.
- Lulus typecheck, lint, 48 tes unit, alur API, regresi Chromium dan ekspor Android pengembangan. Verifikasi berikutnya di Android mencakup TalkBack, Back, keyboard, gestur tepi dan frame pacing. Tidak ada instalasi baru atau perubahan backend.

## Arsip lipatan saldo · 31 Desember 2026 WIB

Branch lokal `design/transaksi-grafit`, basis `6d9dbb6e74633d46a082d741185aa4d2d22bc9ee`, aplikasi `d8811a92c77d8a9eaa4932568f407deeccaa3de0`. Gunakan HEAD lokal untuk dokumentasi dan media. Belum disetujui. Jangan push, merge, kirim atau rilis. Pekerjaan arang dan Pena di bawah adalah riwayat.

- [Audit terdahulu](review-expo/lipat/README.md), [galeri](review-expo/lipat/index.html), [inventaris](review-expo/lipat/inventaris.csv). Tiga rekaman dan 54 gambar baru. Chromium Expo, 320 × 640 dan 393 × 852 pada 1×, tanpa zoom, data sintetis. Draf ini menyatukan header dengan saldo di posisi pertama, memisahkan rekening, memperkecil huruf dan memakai satu bentuk serta respons Oyen pada Dasbor, Catat dan Periksa.
- Lulus typecheck dan lint mobile, 48 tes unit, alur API terisolasi, web dengan ketukan Simpan ganda serta nominal 12 digit dan ekspor Android pengembangan. Simulasi 422 menghasilkan satu antrean. Gerak dikurangi dan masuk ulang diperiksa. Belum ada pengujian Android fisik atau emulator. Lanjutkan dengan TalkBack, Back, keyboard, sentuhan tepi, performa dan bar sistem saat tersedia.
- Sembilan gambar kartu tetap, tidak ada paket atau layanan baru. Privasi nominal tetap menampilkan judul dan tanggal. Tidak ada aset 3D atau rig lengkap. Rancangan visual belum final.

## Arsip Pena · 31 Desember 2026 WIB

Branch lokal `design/transaksi-grafit` dimulai dari `6d9dbb6e74633d46a082d741185aa4d2d22bc9ee`. Kode `f11d49f999da64cfd02f5c9d4b200c7e4c5c787c`. Status draf menunggu penilaian pemilik. Jangan push, gabungkan atau rilis. Saat melanjutkan, pilih worktree branch lokal tersebut dan cocokkan HEAD dengan commit dokumentasi. Bagian sinkronisasi di bawah adalah riwayat.

- [Audit dan hasil](review-expo/pena/README.md), [galeri](review-expo/pena/index.html) dan [inventaris](review-expo/pena/inventaris.csv). 51 PNG dan 3 MP4 baru di Chromium Expo, viewport 320 × 640 dan 393 × 852 pada 1× tanpa zoom. Log masuk dan kredensial dikecualikan. Gambar dari dokumen lama tetap arsip.
- Dompet ringkas, grafik persegi, perbandingan dengan sapuan terukur, bulan, pilihan rekening, metadata dan tanggal berbahasa Indonesia. Kartu asli dan empat tab dipertahankan. Periksa perbedaan sumber dan saldo gabungan, tanggal nonaktif, tampilan satu rekening dan pilihan widget. Batas privasi saat ini masih memperlihatkan judul transaksi.
- Lulus 48 unit mobile, alur server sintetis, web, typecheck mobile, lint dan ekspor pengembangan Android. Peringatan lint di luar mobile masih ada. Lanjutkan verifikasi Moto G45 bila tersedia, termasuk TalkBack, Back, papan ketik, tepi sistem dan kecepatan. Tanpa bukti perangkat, jangan menyimpulkan FPS. Tidak ada dependensi baru.

## Riwayat sebelum revisi lokal

Repositori [man612/Kasana](https://github.com/man612/Kasana/tree/product/expo-indonesia), branch `product/expo-indonesia`. Kode draf `d1ab75fa2cceb1a3fda9dc3b8cef40b5a923be2d` di atas `43f66811301ea30a7d9d58199bd4b6a0ec6c4a75`. Gunakan `git rev-parse HEAD` untuk revisi termasuk catatan ini. [Cara menjalankan dan menguji](EXPO.md).

## Mulai dari akun atau komputer baru

1. Pilih branch **product/expo-indonesia**. Bila belum ada salinan lokal gunakan `git clone --branch product/expo-indonesia https://github.com/man612/Kasana.git`. Di salinan yang sudah ada, periksa `git status -sb` lalu `git fetch origin product/expo-indonesia`. Pertahankan pekerjaan lokal. Jangan menimpa branch atau melakukan force-push.
2. Baca [AGENTS.md](../AGENTS.md) dan [setup Expo](EXPO.md). Cocokkan `git rev-parse HEAD` dengan `git ls-remote origin refs/heads/product/expo-indonesia`. Pastikan hanya satu penulis Git aktif. Lanjutkan di sini, jangan membuat proyek Expo kedua atau kembali ke branch Compose.
3. Gunakan Node dari .nvmrc. Dari root jalankan `bash patches/runtime-dependencies/stage-ci.sh`, `npm ci`, lalu `bash scripts/mobile-dev.sh`. Buka terminal kedua untuk aplikasi. Server uji dan Metro menggunakan loopback 8090 dan 8091. Gunakan akun sintetis baru. Kredensial, isi database, perangkat, kunci tanda tangan, koneksi SSH, APK dan peluncur per lingkungan tidak dibagikan lewat Git.
4. Sebelum berpindah akun, catat revisi kode, bukti dan batas verifikasi di sini. Commit dan dorong perubahan hanya ke branch produk sesuai izin pemilik. Cocokkan hash di GitHub sebelum beralih. Riwayat lengkap ada di Git.

## Dompet dan Dasbor grafit · 31 Desember 2026 WIB

- Draf di atas 43f668113. Kode dompet dan sebelas widget 75edad45c, perbaikan tinggi kartu Akun dan uji regresi d1ab75fa2. [Rekaman 32 detik dan bukti](review-expo/dompet/README.md), [catatan desain](../DESIGN.md). Aset bank di apps/mobile/assets/cards tetap. Relief kulit indigo dibuat offline dengan [perender kecil](../apps/mobile/tools/folio.cpp). Tidak ada dependensi native baru.
- [BalancePocket](../apps/mobile/src/balance-pocket.tsx) memisahkan saldo rekening dan total, memakai tumpukan dengan tinggi tetap antarbank serta aksi menuju Akun. [Kategori](../apps/mobile/src/ledger-edge.tsx) bisa disentuh atau diubah lewat aksi aksesibilitas. [Tren](../apps/mobile/src/cash-flow.tsx) membuka perbandingan enam bulan. [Editor](../apps/mobile/src/widget-editor.tsx) mengikuti grid yang sama. Cek ulang warna grafik di Analisis karena memakai palet bersama. Aksi utama Button kini kapsul, sedangkan rel dan mekanisme navigasi tetap.
- Chromium Expo, data sintetis. Gestur, privasi, grafik, enam widget opsional, pemasangan ulang susunan awal, 393 × 852 dan 320 × 640 diperiksa. Di lebar 320 perlu menggulir agar grafik terlihat sepenuhnya. Akun BCA pada pengeluaran dipilih di formulir. Simpan Rp32.500 menghasilkan total Rp7.415.500 dan Makan & minum Rp221.000. Login baru dengan gerak dikurangi memberi nilai sama. Saat uji Akun, tampilan masuk ZoomIn sempat meninggalkan wadah setinggi nol di web. Peralihan skala kini dilakukan pada transformasi kartu. Empat siklus periksa dan kembali pada BCA berhasil.
- Uji mobile 48 lulus, lint, typecheck, alur API terisolasi, alur Expo Chromium, git diff --check dan ekspor bundle pengembangan Android. Tidak ada uji zoom dalam putaran ini. Belum ada pengujian emulator atau perangkat fisik. Verifikasi di Moto G45 untuk TalkBack, Back, haptik, penanganan geser cepat beruntun, penekanan saat gerak, status bar, keyboard, huruf besar dan waktu bingkai. Belum ada persetujuan visual atau rilis.

## Tab dan latar grafit · 31 Desember 2026 WIB

- `2f77e831b` menerapkan arahan Yasman dari gambar Screeny pada [jenis transaksi](review-expo/layar/lajur-middle.png), [rel bawah](review-expo/layar/lajur-rail.png) dan bagian Oyen. Penanda dan jalur satu baris membulat penuh. Catat dan Periksa memakai grafit netral. Aksen tombol dan mekanisme Kotlin tetap. Lihat [keputusan desain](../DESIGN.md).
- Instal ulang dependensi sesuai setup di atas untuk mendapatkan `figma-squircle` 1.1.0, MIT, tanpa dependensi runtime baru lainnya. Pustaka menghasilkan kurva saat layout berubah, memakai react-native-svg yang sudah tersedia. Warna dan kurva adalah perkiraan visual dari foto miring. Tidak ada bukti pustaka yang dipakai Screeny.
- Chromium Expo dengan data sintetis. Di 393 × 852 penanda Masuk berukuran 116 × 54, di [320 × 640](review-expo/layar/lajur-320Transfer.png) penanda Transfer sekitar 94 × 48. Sampel penanda tengah #706D73 dengan dan tanpa cahaya. Mode gerak dikurangi mempertahankan pusat penanda dalam toleransi 1 piksel CSS pada empat tab utama dan tiga pilihan transaksi. Susunan vertikal diperiksa pada lebar 270.
- Lulus 46 tes Node mobile, alur API terisolasi, alur Expo di Chromium termasuk uji posisi penanda, typecheck dan lint workspace, git diff --check dan ekspor bundle pengembangan Android. Belum diuji di Moto G45 atau emulator. Periksa tampilan dan ketajaman ujung kapsul pada layar fisik, teks besar, TalkBack, keyboard, Back, seret dan batal. Pengukuran 120 fps dan persetujuan visual tetap terbuka. Tidak ada rilis.

## Komponen Dasbor, Catat dan Periksa · 31 Desember 2026 WIB

- Draf React Native. Persetujuan visual tetap pada Yasman. Empat tab dan mekanisme navigasi dipertahankan. Lihat [DESIGN.md](../DESIGN.md). Kapsul pada rel dan jenis transaksi berbagi tinta kaca. BlurView pada rel memiliki latar pengganti. Panel transaksi terbaru mengelompokkan lima baris dengan tanggal lokal. Jurnal mempertahankan pengelompokan per hari. Matriks memakai enam bulan bersih dengan titik akhir bulan terakhir jika selisihnya tidak nol. Fokus menghilang dalam mode privasi.
- Skia 2.14.0 menggantikan gambar cahaya draf lama. Sumber tetap, intensitas berubah selama 10,9 detik tiap arah. Saat gerak dikurangi, posisi dan intensitas tetap. Pantulan berhenti saat aplikasi di latar. Penanda jenis dan aksi memakai Reanimated dengan atribusi di [kinetik.ts](../apps/mobile/src/kinetik.ts). Warna menjadi bawaan jika preferensi belum tersimpan. Pilihan putih lama yang disimpan sebagai nilai kosong mengikuti bawaan ini. Biru dan Putih dapat dipilih eksplisit.
- Sembilan sampul dan kantong cocok byte demi byte dengan [drawable-nodpi Kotlin](https://github.com/man612/Kasana/tree/29a65798c102a4c965e23d4efd0697123e09df9e/apps/android/app/src/lab/res/drawable-nodpi). [Sumber penerbit](https://github.com/man612/Kasana/blob/29a65798c102a4c965e23d4efd0697123e09df9e/docs/lab/native/ACCOUNT-LOGOS.md). Hak distribusi komersial belum diverifikasi. Sampul contoh ditentukan dari jenis dan nama rekening secara lokal. Sampel BCA ditampilkan hanya di 51% atas agar nomor dan nama tidak terlihat. Nama ambigu bisa memerlukan pilihan manual di iterasi selanjutnya.
- Kartu terdepan Dasbor tetap independen dari sumber transaksi seperti Kotlin. Jurnal dapat meneruskan filter ke isian. Tunai dan e-wallet disarankan sesuai jenis rekening, transfer memakai transfer bank. Pastikan pengguna memperhatikan sumber yang tertera ketika membuka isian.
- Rp0. Chromium Expo pada 393 × 852 dan 320 × 640 skala normal dengan akun sintetis dan server terisolasi. Mandiri Gold → BCA Utama → angkat → Catat → pilih BCA Utama pada isian → Periksa → Simpan Rp32.500. Saldo BCA Rp6.713.500 → Rp6.681.000. Gabungan Rp7.448.000 → Rp7.415.500. Makan & minum Rp188.500 (54%) → Rp221.000 (58%). Sebelumnya peralihan ke Periksa menyisakan celah bawah. Kini tepi bawah Simpan berada di y 832 dan 628. Uji regresi mencakup susun widget, lepas dompet, privasi, cahaya dan zona waktu.
- Lulus 46 tes Node mobile, test:flow, test:web, typecheck dan lint mobile, git diff --check, ekspor bundle pengembangan Android dengan tiga Paspor, enam Mandiri dan kantong. Lihat [setup](EXPO.md). Belum dijalankan pada emulator atau HP. Uji berikutnya pada development client dengan Skia mencakup Back, TalkBack, keyboard, privasi, tepi sistem dan frame timing. Tidak ada rilis.

## Iterasi sebelumnya dari 3a7c5680f · LAJUR Expo Android

- Branch produk lokal dan GitHub sama saat mulai. Perubahan di atas riwayat sebelumnya. Panduan di atas tetap berlaku. Di Cloud ini jalankan `source ~/.local/share/lajur/env.sh` pada shell baru. Untuk Gradle dan pengelola SDK gunakan juga `source ~/.local/share/lajur/android-env.sh`. Jangan salin konfigurasi rahasia ke Git.
- `f4812dd9a` memperbaiki radio dan tab React Native 0.88.2 serta RN Web 0.21.4. Chromium sebelumnya menghasilkan `null !== 'true'` pada Tekstur, Rajut. Periksa status aktif, nonaktif, hanya satu yang dipilih, sembunyikan, tampilkan, buka ulang dan reset. Pilihan lama tetap dimigrasikan oleh `readLook`.
- `119b61915` menambahkan bingkai sulam, 15 pilihan bagian dan posisi, tiga racikan dan pembatalan lokal selama panel terbuka. Jepit dan hiasan ekor dapat dilepas sendiri. Pastikan hiasan ikut ekor tetapi tidak ikut filter bulu. Uji nilai kendaraan sekarang beralih ke WITA sebelum membeli agar tidak keliru membandingkan harga beli dengan nilai sesudah satu hari penyusutan saat pukul 23 WIB.
- `8f36196b5` menangani fokus, istirahat, antrean, privasi, sentuhan ulang saat pegas kembali, label rel kecil dan tinjauan berstatus DRAF. Tes tumpukan memeriksa seluruh rekening yang terbentuk selama skenario. Rekening kendaraan dan pinjaman dapat berada di depan.
- `344142ed9` menghubungkan baris pengeluaran dan irisan cincin ke sorotan kategori. Ketuk tengah untuk menyorot yang terbesar atau kembali ke total. Mode tersembunyi tidak merender persentase atau kontrol sorotan. [Riset, sumber dan penerapan](EXPO-RISET-VISUAL.md) masih berupa eksplorasi. Persetujuan visual akhir ada pada Yasman.
- `5d1460c3a` menyimpan hingga tiga racikan lokal. Pematangan maskot ditunda sesuai arahan Yasman. Dahulukan hierarki, komposisi, warna dan gerak. `e4f23dce7` menghapus pemandangan Dasbor dan mengadaptasi Dock Bar serta Wallet Stack dari Kinetik. `f1eeeda9d` mengadaptasi Flip Ledger, Month Bars dan Glide Radio dengan atribusi MIT. Uji beralih ke enam bulan lalu kembali.
- `eb8712598` menyambungkan katalog widget, dompet, perpindahan ke rekening, sakelar cahaya, area aman dan gerak kartu yang dibatasi dari proyeksi sudut. `36688a57e` menambahkan pratinjau susunan, pengukur kategori terbesar dan matriks tren yang lebih terbaca. Expo mendukung 11 widget server dan 7 pada buku perangkat. Sepuluh ID mengikuti katalog Kotlin dan satu ID lokal untuk tren. Belum setara dengan 18 widget Kotlin.
- `66d50d59e` menyediakan Pengaturan → Aksen Dasbor → Putih atau Biru, terpisah dari Efek cahaya. Putih sebagai bawaan adalah percobaan. Aksen jingga ditolak. Gunakan `apps/mobile/tools/folio.py` dengan Blender 4.3 untuk membuat ulang kertas dan kulit. Di Android preferensi `lajur.accent` dan `lajur.lights` berlaku pada perangkat, susunan per buku dan origin. Penyimpanan uji web bersifat sementara.
- **Tugas desain independen** Mulai dari [prompt untuk AI berikutnya](PROMPT-DESAIN.md), [bukti visual, arsip dan kritik](review-expo/README.md), [riset](EXPO-RISET-VISUAL.md) dan [rekaman](review-expo/interaksi.mp4). Nilai kejelasan saldo rekening dan gabungan, keterlihatan kartu, kepadatan di 320 dp, arti dua grafik dan editor. Semua draf masih terbuka untuk koreksi. Bahan pihak ketiga dari percakapan dan folder APK pribadi tidak disalin.
- Lingkungan Rp0. GitHub, npm dan unduhan Google SDK berhasil. Cache npm dan Gradle tersedia. Chromium sistem, Node 24.22.1, npm 11.19.1, JDK 17, SDK 37, ADB, Docker, PostgreSQL 16 dan Redis 7 berjalan. Instalasi dari lockfile lewat staging dan `npm ci --prefer-offline` berhasil. `expo install --check` sesuai. Gunakan buku sintetis lokal, API 8090 dan Metro 8091.
- **Lulus di Cloud** Typecheck workspace, kemudian typecheck dan lint mobile setelah revisi terakhir. Hook lint repo masih mencetak peringatan di luar mobile. Mobile 42 dari 42 tes Node, `test:flow` dan `test:web` lulus. API terpilih 353 dari 353 tes integrasi dalam 18 suite. Uji Chromium dengan data sintetis pada 393 × 852 dan 320 × 640 meliputi tiga kartu, geser tanpa menutup dompet, pemilihan aksen, matikan cahaya, 11 widget, batal, lebar, sembunyikan, kembalikan susunan, privasi, nominal 12 digit dan gerak dikurangi. Video pengujian gerak aktif merekam pegangan bergeser 75 px dan tulisan 41,25 px kemudian kembali. Tidak mengukur frame perangkat.
- **Android** Bundle pengembangan terbaru lewat `expo export --dev --platform android` lulus dan memuat kedua PNG. Build debug arm64 dan x86_64 pada tahap sebelumnya berhasil untuk paket uji id.lajur.mobile.dev. Emulator API 30 tanpa KVM mencapai launcher dan ADB. Layanan sistem berulang kali gagal saat instalasi dengan StorageManager null dan broken pipe. Emulator dihentikan. Belum ada bukti aplikasi berjalan native. Konfigurasi edge-to-edge dan bilah transparan telah diperiksa, latar di luar SafeAreaView. Verifikasi takik dan keterbacaan bilah status pada perangkat tetap terbuka.
- Pengujian Moto G45, TalkBack, data SecureStore sesudah menutup proses di perangkat fisik dan frame 120 Hz masih perlu verifikasi. Uji kepala dan pangkal ekor saat drag terputus, pergantian panel, mode tenang, teks besar dan Back dengan keyboard terbuka. Jangan menimpa aplikasi privat atau menghapus data. Hasil pada instalasi lama di bawah bersifat historis.

## Iterasi sebelumnya dari 7a585bf75

- `7da13ff0b` menerapkan arahan baru di [DESIGN.md](../DESIGN.md). Pengaturan → Gaya Oyen mengatur warna dan tekstur bulu, kumis, tiap mata, warna dan panjang ekor, jepit serta sisinya. Gaya tersimpan lokal dengan kunci lama `lajur.oyen`. Web hanya memakai memori. Tombol sembunyikan mempertahankan pilihan. Aset dasar dan nama tetap draf. Tidak ada pustaka, aset pihak ketiga atau layanan berbayar baru.
- Oyen punya jalur di pemandangan Dasbor dan layar masuk serta ruang bebas di judul halaman lain. Pada layar yang cukup tinggi, Oyen mengintip di balik panel teratas dan bergeser saat beralih ke tinjauan transaksi atau impor. Layar pendek memakai versi kecil di samping judul. Mode tenang, reduced motion, privasi, antrean, keyboard dan aplikasi di latar menghentikan gerak spontan.
- **Bukti Cloud** 28 dari 28 tes Node mobile lulus, termasuk preferensi lama, pilihan per bagian, batas gerak, SQLite buka ulang dan antrean. Transformasi Babel dan pemeriksaan sintaks 33 berkas sumber, `node --check apps/mobile/tests/web.mjs`, tautan lokal dan `git diff --check` lulus. Render statis terisolasi di Chromium dengan pengganti komponen native memeriksa empat variasi dan dua posisi mengintip. Ujung ekor yang terpotong pada draf awal sudah disesuaikan.
- **Belum diuji di aplikasi** VPN Cloud tetap gagal tersambung dan registry npm mengembalikan HTTP 503. Typecheck, lint dan alur Expo web tidak dapat dimulai tanpa tsc, oxlint dan Playwright proyek. Belum ada hasil API, build Android, pengukuran frame atau Moto baru. Riset via GitHub mencakup Impeccable, Emil Kowalski, Oneko, VS Code Pets dan materi publik Cashew. Threads dan galeri web eksternal belum terbaca di sesi ini.
- **Berikutnya** Pulihkan koneksi dan dependensi sesuai [panduan](EXPO.md). Jalankan ulang pemeriksaan workspace, tes API dan Chromium. Cek pergantian bagian cepat lalu buka ulang aplikasi native, keterbacaan pada teks besar, mata saat privasi, mode tenang, gerak terputus saat disentuh, tarik ke Analisis, jepit dan ekor panjang saat menengok, keyboard, Back dan pemilih bertingkat. Ukur pada Moto G45 dengan interval yang sama dan minta penilaian Yasman untuk desain akhir.

## Iterasi sebelumnya dari 4d5234d7e

- `46569fed7` memisahkan ambang pratinjau usapan dari keputusan saat lepas sesuai WorkspaceSwipe.kt. Rel mengukur teks sebelum membuka label dan menjaga lebar saat pegas melewati tepi.
- `9bbb9e83a` memberi giliran Oyen kepada panel teratas, menyatukan gerak pangkal ekor dengan kepala dan mencegah pengulangan perayaan saat tab dibuka kembali. Sinyal berhasil menunggu bukti terakhir dan penyimpanan indeks antrean kosong. Pembatalan tidak memicunya.
- `e77ff017b` memperlihatkan dua saldo saat menyusun transfer, membedakan proyeksi jadwal, menata ulang pemilih saat teks besar dan menutup keyboard sebelum tinjauan. Privasi meliputi teks mentah impor, saldo awal, input nominal Rencana dan harga aset. Pembukaan sementara ditutup saat aplikasi kehilangan fokus di Android.
- `bfdda0fc4` mengikuti ambang WalletDeck.kt, 64 dp atau minimal 20 dp dengan kecepatan minimal 950 dp/detik. Kartu yang mengintip punya area sentuh tersendiri. Kartu aktif bertahan sepanjang sesi buku, terpisah dari filter jurnal dan sumber transaksi.
- **Bukti Cloud pada bfdda0fc4** Node 24.22.1, 25 dari 25 tes mobile lulus termasuk SQLite buka ulang, antrean putus dan batal, saldo saat ditukar, rel dan kartu. Pemeriksaan sintaks lewat transformasi Babel atas 30 berkas TS/TSX, `node --check apps/mobile/tests/web.mjs`, `git diff --check` dan pemeriksaan tautan lokal lulus. Git tree awal cocok dengan GitHub. Keempat commit sudah diverifikasi pada branch produk.
- **Belum terverifikasi** VPN Cloud gagal tersambung, Git langsung dan registry npm mengembalikan HTTP 503. Sinkronisasi memakai konektor GitHub. Staging dependensi gagal dan `npm ci` dihentikan setelah permintaan berulang gagal. Lint, typecheck dan Chromium tidak dapat dimulai karena paket belum tersedia. API uji di 8090 menolak koneksi. Belum ada hasil baru untuk bundle, emulator, Moto G45 atau frame time. Bukti perangkat di bawah berasal dari revisi terdahulu.
- **Verifikasi lanjutan iterasi sebelumnya** Setelah akses npm pulih, ulangi staging dan instalasi dari root. Jalankan lint, typecheck, alur API dengan server terisolasi dan `npm -w apps/mobile run test:web` dengan Metro. Skenario Chromium baru mencakup privasi grafik, impor dan panel, pergantian kartu lintas tab serta tukar rekening pada lebar 320. Di Moto uji sentuhan dan batal, teks besar, keyboard, Back, membuka tirai notifikasi saat panel terbuka, satu Oyen pada pemilih bertingkat, antrean parsial, reduced motion dan profil non-debug dengan interval sama. Paritas visual, desain Oyen dan target 120 fps masih terbuka.

## Redesign aktif

**Prioritas untuk akun berikutnya** Baca [PRODUCT.md](../PRODUCT.md) serta [DESIGN.md](../DESIGN.md), terutama koreksi pemilik, keputusan yang ditolak dan seluruh tautan inspirasi termasuk Meowny. Jangan mulai ulang fondasi atau membuat lab. Yasman meminta desain menyenangkan untuk seluruh produk, pengujian terarah dan push berkala. Satu penulis Git. HP mati tidak membatalkan commit GitHub. Tanpa HP lanjutkan kode dan tes Cloud. Akses akun, perangkat, proses dan database lokal tidak berpindah lewat Git. Lihat [setup lintas akun](EXPO.md).

- Basis audit bf35c7d39. Paket 735ec738b mencakup navigasi Kotlin versi Expo, input transaksi, tema dan Oyen. 604c9cdb9 berisi bootstrap referensi, petunjuk dan perbaikan panel. 5adf2f91e menambah tumpukan dan inspeksi kartu. 3d05b990a menambah analisis kategori, riwayat saldo, anggaran, investasi, pinjaman, Garasi, perencanaan, tagihan, impor, antrean dan respons Oyen. Lihat perbedaan dengan `git diff --stat bf35c7d39..HEAD -- apps/mobile`.
- Android fisik Moto G45, development build arm64 Expo 58 RN 0.88.2, paket id.lajur.mobile.dev diperbarui tanpa menghapus data. Dashboard Rp489.000. Geser kartu dari Saku Android Rp21.000 ke Dompet uji Rp468.000, buka popup lewat + kanan, tutup dengan tarik, geser rel ke Analisis. Tarik Oyen ke atas dari Dasbor membuka Analisis. Rencana lewat ikon kalender. Pengaturan memuat warna dan gerak Oyen, Kaca atau Air dan usap halaman.
- Performa **belum mencapai bukti 120 fps**. Layar melaporkan 120 Hz. Gfxinfo sesi debug menunjukkan persentil ke-50 sekitar 12–13 ms dan ke-90 sekitar 22–24 ms. Pada dua sampel singkat saat geser kartu, penghitung jank naik 28 dari 85 frame dan 37 dari 90 frame. Pengukuran ini mencakup kerja lain selama sesi. Jangan menyimpulkan perbaikan dari perubahan cache. Profilkan build non-debug, ukur ulang dengan dan tanpa blur, amati SVG dan render kartu sebelum menambah efek. Belum ada bukti emulator atau iOS untuk paket ini.
- Node dan API uji terisolasi berhasil untuk IDR, saldo, duplikasi, refund, rencana dan pemisahan pengguna. Chromium Expo berhasil menjalankan alur dari login sampai koreksi, anggaran, pinjaman, kendaraan, aset, tagihan, antrean, impor dan kekayaan bersih selama iterasi. Peringatan properti SVG web saat pengujian ditangani dengan transform rotasi. Verifikasi ulang seluruh alur setelah perubahan berikutnya. Chromium bukan bukti performa Android.
- Sisa kerja nyata meliputi paritas Kotlin per gestur dan layout, inspeksi dan kesinambungan tumpukan, tipografi besar, keyboard, pengujian privasi grafik dan sesi, pengujian fisik semua keluarga, kepribadian maskot yang disetujui, ilustrasi kendaraan final dan ikon penerbit berizin. Jangan menyebut seluruh redesign selesai. Riwayat di bawah adalah hasil paket fondasi terdahulu.

Font Plus Jakarta Sans diambil dari arsip LAJUR 29a65798c dengan lisensi OFL disertakan di apps/mobile/assets/fonts. Senja adalah komposisi ilustrasi prosedural baru. Oyen berasal dari sprite orisinal buatan AI. Tidak membawa aset bank, kendaraan atau materi dari aplikasi referensi yang haknya tidak jelas.

## Riwayat fondasi sebelum redesign

Keputusan terbaru Yasman di `1909b33bf`. Fokus Android di Moto G45. iOS ditunda hingga tersedia Mac. Web Vue dipensiunkan dari jalur produk. Pertahankan arsip, atribusi, backend dan required checks. Chromium hanya menguji kode Expo. Peluncur Windows terbaru hanya membuka Android. Pemeriksaan `check` dari Downloads di Windows lulus.

Di `a74808db3`, jika pengiriman berikutnya gagal, jurnal dan saldo memuat ulang transaksi yang telah dikonfirmasi. Penulis antrean memakai satu kunci per server dan profil ketika layar dimuat ulang. Kasus dua pengeluaran di Chromium sebelumnya gagal menampilkan saldo antara Rp479.000. Setelah koreksi, saldo Rp479.500 menjadi Rp479.000 lalu Rp478.000 setelah kirim ulang, masing-masing satu kali.

Di Moto G45, simulasi gangguan hanya pada dua transfer sintetis Rp5.000 berlawanan arah. Setelah transfer pertama saja diterima, saldo tampil Rp463.000 dan Rp26.000. Setelah kirim ulang, saldo Rp468.000 dan Rp21.000. API sesi kedua memeriksa tepat dua baris per transfer dengan satu debit dan satu kredit, sembilan baris jurnal keseluruhan dan saldo total Rp489.000. Simulasi dilepas. Pemeriksaan akhir lulus untuk typecheck dan lint workspace, 15 tes mobile, alur API finansial, alur Expo di Chromium dan ekspor development Android. Hasil backend sebelumnya tetap tercatat di bawah.

Di `2f5ad2634`, tombol mata menyimpan preferensi per server dan akun di SecureStore pada native. Pada web, preferensi hanya di memori. Panel detail, transaksi, tagihan dan edit batas anggaran dapat menampilkan nominal sementara. Fitur ini membantu privasi tampilan dan tidak menggantikan autentikasi. Pada Moto G45, panel parkir membuka Rp2.500 tanpa membuka total. Preferensi bertahan setelah penghentian dan pembukaan ulang proses aplikasi. Setelah uji, saldo ditampilkan kembali dan tetap Rp489.000. Uji web memeriksa panel ditutup dan dibuka lagi serta keluar dan masuk dalam tab yang sama. Typecheck dan lint mobile, 14 tes mobile, alur web dan ekspor Android/iOS lulus.

Di `aaffc0fce`, kalender memakai tanggal lokal dari periode terbuka terdekat tiap tagihan manual. Pilih tanggal dan nama tagihan untuk membayar atau melewati periode. Proyeksi menghitung semua jadwal dan satu periode per tagihan IDR dengan sumber valid. Proyeksi menunggu data saldo dan tagihan selesai diperbarui. Pencatatan otomatis dan tagihan tanpa nominal tidak dimasukkan.

Pada Moto G45, tagihan sintetis Rp32.000 menghasilkan proyeksi Dompet Rp436.000 dari saldo Rp468.000. Melewati periode 30 Desember 2026 menggeser penanda ke 30 Januari 2027 di WITA, WIT dan WIB. Pengaturan uji kembali ke WIB. API mengonfirmasi nol pembayaran, saldo gabungan Rp489.000 dan lima baris jurnal semula. Di Chromium, pembayaran dari kalender menurunkan saldo Rp462.500 menjadi Rp430.500, sementara proyeksi periode berikutnya Rp398.500. Lint, typecheck, 14 tes mobile, alur web dan ekspor dev Android serta iOS berhasil.

## Asal dan modifikasi

- Basis main terverifikasi `86d901d39f03668ab4f02100f0aa4dfbcd6d1d56`. Riwayat Compose dipertahankan. Jangan jadikan branch lab sebagai dasar aplikasi baru. Dari 25 jalur backend yang berbeda terhadap lab/aturan-komponen `29a65798c`, adaptasi terarah meliputi validasi saldo dan versi sebelum pencatatan, penguncian, idempotensi, bukti dua sisi transfer, penerima pembayaran dan tes terkait.
- Lajur. memodifikasi MoneyMatter di bawah AGPL-3.0-only. Pertahankan atribusi dan lisensi di root. Tag stabil yang ditemukan v0.37.2 `4088c6fed2`, ujung upstream diperiksa sampai `1a4ad1b075`. Indeks transfer, statistik dan tren mengacu pada `50ddeecb15`, `3e383a12ff`, `a287a93db8`. Pembulatan histori investasi mengacu pada `151bed905e` dan acuan tanggal rekomendasi refund pada `eafb2fbcfc`. Tidak ada merge upstream. Pengecualian grup refund dari statistik mengadaptasi 7ab3a6dc53.
- Aplikasi Expo dan API `6ce3ac261` memakai Better Auth, SecureStore, React Query, Uniwind dan Reanimated. Beranda, rekening, jurnal, pencarian, pengeluaran, pemasukan, transfer, pengembalian dan rencana berbagi token serta komponen. Anggaran bulanan, Garasi dan portofolio baru mendukung pembuatan serta daftar di versi terhubung.
- Buku SQLite `b27525d8a` khusus data sintetis di HP. Pengetatan IDR dan build uji `14f2a8dcf` membatasi konektor bank, kurs, impor aplikasi asing dan akses MCP. Mesin kurs internal dipertahankan.
- Revisi `fca42ae7e` menambahkan kalender interaktif, proyeksi, konfirmasi satu jadwal, koreksi nominal dan catatan transaksi biasa serta analisis pengeluaran per kategori. Perintah konfirmasi meninjau versi baris dan saldo, lalu memperbarui jadwal yang sama. Buku SQLite memakai tabel revisi tambahan tanpa mereset rekening. Transfer dan transaksi terkait refund dibatasi saat mengedit. Rentang tanggal kategori dapat menerima batas UTC presisi untuk WIB, WITA dan WIT.

- Di `d44677800`, antrean menyimpan hingga 24 perintah per profil dan server. Di native, SecureStore menyimpan isi sebelum indeks. Pengiriman ulang memverifikasi pengguna, versi, saldo dan bukti dengan ID lama. Pembatalan transfer memesan ID di server sebelum memutuskan apakah kedua sisi sudah tercatat. Web menyimpan antrean hanya di memori.
- Di `c544b7c90`, pengecualian transaksi memengaruhi ringkasan, rincian kategori serta aktivitas anggaran. Saldo tetap utuh. Sinkronisasi kurs asing tidak dijadwalkan. Di `4bca7c7e9`, pilih rekening lalu Riwayat saldo untuk melihat perubahan harian berdasarkan zona. Di `e4848dfc6`, Rencana → Pinjaman → Bayar pokok mencatat kedua sisi dan memeriksa batas utang.

- Di `e668ec821` dan `6f9491625`, Garasi dapat memperbarui nilai dan odometer. Anggaran mendukung batas kategori dan zona per rencana. Di `e4bfe48c0`, investasi privat menyimpan harga historis per portofolio IDR. Nilai unit × harga dibulatkan sekali. Contoh 1,5 × Rp10.001 menjadi Rp15.002 dan setelah pembaruan harga Rp12.000 menjadi Rp18.000. Pencatatan manual ini tidak memindahkan kas.
- Di `08de3aae8` dan `a39368e44`, Rencana → Tagihan dan Jurnal → Impor mutasi memakai otorisasi, kunci baris, pemeriksaan saldo dan konfirmasi eksplisit. Versi pembayaran mengabaikan perubahan gambar dari pekerja latar belakang. Dua permintaan bersamaan hanya mengurangi saldo Rp70.000 menjadi Rp55.000 sekali, jatuh tempo 31 Januari 2027 menjadi 28 Februari. Impor mutasi sintetis dengan referensi yang sama membatalkan seluruh kelompok, termasuk baris pertama yang valid. Uji Chromium setelah buka ulang menunjukkan Rp430.500 setelah pembayaran dan Rp440.500 setelah impor satu baris.

- Di `ddcb0c7a1`, zona tersimpan di akun dan dipakai untuk laporan pengeluaran, tabel pivot, kumulatif dan arus kas. Pilihan WITA bertahan setelah muat ulang. Batas lokal diperiksa dengan empat transaksi yang mengapit awal dan akhir bulan di setiap zona, baik dengan header maupun pengaturan akun. Di `ac1412c3c`, harga manual terakhir masuk laporan kekayaan bersih dan riwayat saldo gabungan sesuai hari yang dipilih. Di Chromium, kas Rp440.500 + investasi Rp18.000 + kendaraan Rp15 juta dikurangi utang Rp85.000 menghasilkan Rp15.373.500.

- Di `7af843d99`, pengguna bisa melewati satu periode. Uji secara serentak melawan pembayaran menyisakan satu pemenang dan satu periode berikutnya. Di `9c939c1de`, adaptasi MoneyMatter 76fe808d membatasi data pengguna di diagnostik dan menghentikan kueri analitik login saat fitur mati. 89 uji unit sesi, Sentry, cookie dan proxy lulus tanpa mengirim event ke luar.

## Verifikasi

PostgreSQL 16 dan Redis 7 terisolasi. Database baru menjalankan 184 migrasi. Pengulangan startup tidak menambah migrasi. Uji API Better Auth dengan pengguna sintetis memeriksa saldo Rp500.000 menjadi Rp487.500 saat pengeluaran Rp12.500 dikirim bersamaan memakai ID sama. Transfer Rp20.000 menghasilkan Rp467.500 dan Rp21.000 setelah masuk ulang. Refund menghasilkan Rp480.000. Saldo basi, akses pengguna lain dan mata uang USD ditolak.

Pengujian SQLite memakai Node dengan berkas yang dibuka ulang. Pengujian UI memakai Expo web Chromium 393 × 852. Bundel dev Android dan iOS berhasil diekspor. APK development client ARM64 id.lajur.mobile.dev berhasil dibangun. Di Linux, prebuild iOS tanpa pemasangan Pods menghasilkan proyek Lajur.xcodeproj dengan ID id.lajur.mobile.dev, scheme lajur-dev, tampilan Dark dan ATS tanpa NSAllowsArbitraryLoads. Tidak ada pengujian native iOS tanpa macOS dan Xcode.

Pemeriksaan revisi sebelumnya meliputi typecheck workspace dan 309 tes unit backend. Lima puluh kasus parser MS Money dilewati karena sampel opsional tidak tersedia. CI GitHub belum dijalankan untuk branch ini.

Setelah pembaruan dependensi di `52b092c26`, typecheck workspace, lint dengan peringatan, 11 tes mobile, 353 tes integrasi backend dalam 18 suite, alur API dan layar Expo web serta ekspor Android dan iOS berhasil. Audit npm masih melaporkan delapan temuan (dua tinggi pada css-select dan domutils transitif, enam sedang). Hindari SVG/CSS tak tepercaya dan verifikasi kompatibilitas React Native sebelum mengganti versi mayor. Salinan baru dari GitHub diuji dengan staging dependensi dan simulasi npm ci.

Uji fungsional berikut dilakukan pada jalur produk ini. Pada tiap zona, tiga transaksi di sekitar awal dan akhir Januari 2025 memastikan hanya Rp20 dalam rentang, baik di ringkasan maupun rincian kategori. Chromium menguji pemilihan tanggal 15 bulan berikutnya, konfirmasi Rp10.000, koreksi menjadi Rp8.000 serta pemuatan ulang. Pengeluaran bersih Rp20.500 dan saldo Rp479.500 sesuai. Uji lanjutan mengecualikan Rp8.000, memutus respons setelah penyimpanan server, lalu mengirim ulang dua transaksi. Saldo Rp478.000 dan perubahan harian −Rp22.000 sesuai. Pembayaran Rp15.000 menyisakan Rp85.000 dan saldo sumber Rp463.000 setelah muat ulang. Uji API serentak membuktikan satu pembayaran, pembayaran berlebih ditolak.

Di `ac1412c3c`, 16 suite integrasi sintetis lulus pada skema baru, termasuk saldo gabungan, kekayaan bersih, pengaturan, arus kas, pivot dan pembayaran. Lulus pula 87 tes unit statistik dan 17 pemeriksaan sesi, cookie aman dan proxy. Dengan 496 baris transaksi sintetis, EXPLAIN ANALYZE baca-saja memilih indeks transactions_user_id_time_idx, transactions_transfer_id_idx dan transactions_account_id_time_idx masing-masing untuk pembacaan jurnal, pencarian pasangan transfer dan agregasi rekening. Angka tersebut tidak mengukur beban produksi.

## Perangkat dan kelanjutan

**Android terhubung**. Development build arm64 dan x86_64 `id.lajur.mobile.dev`, emulator API 30 tanpa KVM. ADB dan React Native DevTools pada Metro mengoperasikan formulir nyata, termasuk pemanggilan handler komponen. Login Better Auth dan pembuatan Dompet uji Rp500.000 berhasil. Setelah memutus koneksi API dengan adb reverse, menyimpan, menghentikan proses dan membuka ulang dengan koneksi pulih, dua pengeluaran Rp12.500 dan Rp2.500 tercatat masing-masing sekali. Jurnal memuat keduanya. Saldo yang sempat tertinggal diperbaiki di `b2e5fc2bf` dengan cache per sesi dan pembatalan pembacaan lama. Saldo Rp485.000 benar setelah uji ulang. Fast Refresh di `c28b4d445` menambahkan WIB pada kedua jam di jurnal dengan proses dan halaman yang sama. Refund sebagian Rp3.000 mengembalikan saldo ke Rp488.000. Transfer Rp20.000 ke Saku Android bersaldo awal Rp1.000 memberikan saldo Rp468.000 dan Rp21.000, total tetap Rp489.000.

**HP Yasman**. Bridge Windows hanya menerima paket uji offline `id.lajur.lab.preview`, debuggable dengan sertifikat uji lama, tanpa izin jaringan atau backup. Versi 2 dikonfirmasi tampil oleh Yasman. Pembaruan ARM64 kode 4 dari `c28b4d445` terpasang dan Activity dibuka menurut bridge. SHA-256 `40230dff2d5f163a4b25bc4f22902fd708d755f2302d7551c6f6000b6f51498e` cocok. Bridge tidak memberikan akses layar. Jangan mengubah izin atau menghapus data. Buku SQLite khusus uji tidak diunggah ke server. Jalur ini historis untuk pengujian offline. Versi terhubung memakai paket pengembangan terpisah.

**Moto G45 5G Android 15, API 35**. ADB langsung melalui Windows dan USB terotorisasi. APK ARM64 `id.lajur.mobile.dev` terpasang setelah SHA-256 cocok. Sambungan privat SSH terverifikasi ke API dan Metro di loopback, tanpa membuka port publik. Pengujian memakai komponen dan callback aplikasi via React Native DevTools, bukan seluruhnya ketukan fisik. Akun sintetis masuk melalui Better Auth. Rp500.000 − Rp12.500 + Rp3.000 menghasilkan Rp490.500. Setelah menambah rekening Rp1.000 dan mentransfer Rp20.000, kedua saldo Rp470.500 dan Rp21.000. Fast Refresh menampilkan SERVER UJI dengan PID dan penanda runtime tetap sama. Setelah jalur API diputus, parkir Rp2.500 tersimpan dalam antrean. Jalur dipulihkan dan proses aplikasi dimulai ulang. Sesi pulih dengan PID baru. Jurnal dan pemeriksaan API melalui sesi kedua mengonfirmasi lima baris termasuk dua sisi transfer dan satu parkir. Saldo Rp468.000 dan Rp21.000, total Rp489.000.

**Pencarian dan analisis di Moto G45**. Sebelumnya pencarian Rp12.500 tidak menemukan transaksi. Di `f97b9fdbd`, pencarian Rp12.500 dan −Rp2.500 masing-masing mengembalikan satu baris yang benar. Analisis pengeluaran menunjukkan Rp12.000 bersih setelah refund, tanpa menghitung transfer. Kekayaan bersih Rp489.000. Lint, typecheck dan 12 tes mobile termasuk pencarian di SQLite lulus.

**Menyambung kembali**. Baca [panduan Windows](EXPO.md#uji-online-di-android-melalui-windows). Peluncur lokal di Downloads bernama Hubungkan-Lajur-Moto.cmd. Mode `check` lulus pada Windows. Penerusan dan peluncuran native diuji melalui perintah langsung. Yasman membuka CMD saat kedua port sudah dipakai oleh sesi SSH awal. Tidak ada sesi kedua. Memulai lewat klik ganda dari kondisi terputus belum diuji. Buat ulang peluncur saat lingkungan atau kunci host berubah. Jangan commit berkas khusus komputer ini. Pada `582e0bb17`, typecheck, lint dan 11 tes mobile, alur web dengan Chromium lokal dan ekspor Android/iOS lulus.

**Konflik Android**. Matikan penerusan API emulator sementara, antrekan pengeluaran Rp500 dan hentikan proses klien. Sesi kedua mencatat Rp1.000. Setelah API dipulihkan dan aplikasi dibuka ulang, pengeluaran Rp500 ditolak HTTP 409. Pembatalan dari antrean menyisakan satu transaksi sesi kedua. Dompet Rp467.000 dan total Rp488.000 cocok dengan API.

**Berikutnya**. Fondasi Android siap untuk iterasi desain layar produk melalui Fast Refresh. Gunakan [panduan perangkat](EXPO.md#pemeriksaan-perangkat-setelah-pemasangan). Koneksi development memerlukan USB, Windows, Cloud dan Metro aktif. Sesi baru memerlukan server. Prioritaskan pengujian sentuhan, keyboard dan aksesibilitas saat layar berubah. Periksa ulang temuan dependensi sebelum rilis. Belum ada rilis produksi atau uji perangkat iOS. Jangan mengaktifkan ulang web atau menjadikan akses Mac syarat pekerjaan Android.

## Studi Flutter lokal · faa78dc4e

Permintaan desain terpisah diterapkan pada cabang design/flutter-studio dari 283ffc7c0. Kode dan generator model di apps/flutter_studio. Expo dan backend tidak diubah. [Rekaman, inventaris, hasil tes dan batas verifikasi](review-flutter-indonesia/README.md). Data sintetis dalam memori. Belum ada persetujuan migrasi, push atau rilis. Uji perangkat fisik dan pemeriksaan biaya render masih diperlukan sebelum menilai kelancaran Android.
