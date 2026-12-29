# Audit sambungan Lajur Studio dan Kasana

**Keputusan yang disarankan** — satu implementasi komponen untuk aplikasi dan katalog. Pertahankan jalur input dan kartu Kasana yang sudah terbukti nyaman. Gunakan Pen untuk menilai struktur dan hierarki. Kode KMP yang sudah disetujui menjadi sumber perilaku saat aplikasi berjalan. Perubahan di Pen masih harus diterapkan dan diuji di KMP.

## Kontrak utama yang diterima

Paket Lajur-UI.zip berisi Lajur-UI.patch, UI-CONNECTIONS.md, Ringkasan.md dan indeks. Branch lokal lab/aturan-komponen berbasis 031368d9c1a4fb8b7222e44ef091de394b168ebe. Penghubung yang sudah ada adalah `apps/android/shared/src/commonMain/kotlin/id/lajur/mobile/LajurUi.kt`. Pakai LocalLajurUi. Jangan membuat API penghubung kedua.

**Pemeriksaan langsung terhadap paket** — 148 baris LajurUi.kt hasil ekstraksi cocok dengan ID blob a1e4f4f32 di patch. Semua 61 ID, nama simbol dan berkas pemilik cocok dengan register desain. CSV mencatat 46 keluarga lewat UiPart dan 15 lewat jalur khusus. Indeks aktual berisi 250 berkas, 669 fungsi Compose dan 129 lokasi LajurSlot di 66 berkas. Periksa kolom Jalur patch di Komponen.csv. Rujukan sintaksis mencakup tes dan fungsi senama. Ini belum menunjukkan proporsi halaman produksi yang tercakup.

**Bukti terdahulu dari ZIP** — semua 491 pasang hash dalam gambar.csv sama. Ringkasan membaginya menjadi 215 gambar dan 276 bingkai Garasi. tes.csv mencatat 110 lulus dan satu dilewati (catalogProgress, paket foto tidak tersedia). File gambar mentah tidak disertakan. Tidak ada pengulangan tes host tersebut atau pengukuran HP terhadap patch di sini.

**Batas verifikasi** — basis 031368d9c tidak tersedia pada remote yang bisa diakses. git apply --check pada salinan 51eab03f4 gagal karena perbedaan sumber. Patch tidak diterapkan pada salinan itu. Pemeriksa desain versi 51eab03f4 beserta 8 tes lokal lulus untuk revisi tersebut saja. Integrasi nyata harus memakai branch lokal yang sudah terpasang atau checkout basis yang cocok.

## Cara masuk ke penghubung

- Pasang instance LajurUi di LocalLajurUi untuk lingkup uji kecil. Untuk skala gerak aplikasi, letakkan provider di atas LabApp sebelum MotionEnvironment. Gunakan alur yang sudah ada pada Android dan commonMain.
- UiSpacing adalah object dengan ritme jarak saat kompilasi. UiMetrics mengatur ukuran terpilih per instance. Mengubah metrics tidak mengubah seluruh margin. Peta Pen mengikuti 4, 6, 8, 10, 12, 14, 16 dan 24 dp, kartu 24, grup 22, bidang 16, tombol 18, baris 64, target 48, ikon 42 dan inden transaksi 52. Radius 32 untuk sheet masih studi.
- Action, Card, Segments dan Form memiliki parameter spesifik. Aksi memiliki intent dan variant. Pakai modifier asli, satu onClick saat aktif dan hindari efek tekan ganda. Pilihan mempertahankan tag dan keadaan aktif. FormVariant.Sheet dan Vehicle mengatur header, body, footer. Pemilik isi mengendalikan keyboard, fokus dan scroll.
- Content(UiPart) menerima peran serta konten. Itu cukup untuk meneruskan tema. Tidak ada akses otomatis ke ID, nominal, posisi drag, urutan bidang atau isi filter. Jaga tepat satu salinan aktif. Jangan menambah pembungkus yang mematahkan weight, koordinat atau urutan lapisan. typography mempertahankan semantik dan fitur angka.
- UiMotion.durationScale dipakai satu kali di MotionClock Android. Jangan menggandakan kecepatannya dengan tempo LajurSpec. Pertahankan skala sistem nol. Gunakan pengaturan 270 ms untuk digit input dan 415 ms untuk pembaruan. allowBackdrop hanya memperketat batas efek. iOS masih BalanceTrial dan belum diuji.
- Studio saat ini tetap contoh terpisah. Gunakan adapter yang menghubungkan :design dan :lajur pada sisi Kasana. LajurUi sendiri berasal dari shared. Jangan menyertakan duplikat LajurUi.kt di Studio.

## Peta keputusan

| Area | Kasana 51eab03f4 sebelum patch | Studio yang terbaca | Keputusan untuk prototipe berikutnya |
|---|---|---|---|
| Tema dan bahasa | MainActivity.kt 125 dan 148, LocalStyle, Style, lajurType, InterfaceAccent | Dashboard.kt 130, LocalStudio, StudioTheme, TypeRole | Ambil preferensi dari aplikasi sekali. Jaga semantik mata uang, bahasa dan warna rekening. Aksen netral diuji terpisah. |
| Ukuran | LajurTheme.kt 19, tepi 16, kartu 24, baris 64, sentuh 48 dp | Foundation.kt 41–43, tepi 18, radius 32, baris 70 dp | Mulai dengan geometri Kasana. Pakai 32 untuk sheet. Uji varian bulat per peran. |
| Gerak | Motion.kt, LocalReducedMotion. Press 115 ms, filter 160, buka sheet 520, dompet 500 | Dashboard.kt 131 memakai LajurSpec.Default, Tempo 76–480 ms | Peta per kejadian. Hindari menyamakan semua dengan satu durasi. Ukur jalur nyata sebelum mengubah rasa gesture. |
| Permukaan | ControlFaces, GlassMaterial, Overlay | Wallet, Glass, Panels | Teks, nominal dan isi modal solid. Uji efek optik hanya pada kontrol mengambang yang layak. Sediakan bentuk solid untuk privasi dan perangkat terbatas. |
| Navigasi | Workspace, Dock, Overlay dan empat tab | Tiga tab dan tombol tambah | Pertahankan empat tab dan tindakan tambah terpisah. Status navigasi, hak buku aktif, riwayat dan aturan kembali tetap di Kasana. |
| Form | Editor, AmountInput, Picker, KindTrack | QuickEntry menyimpan sementara | Ambil gaya dan pola fokus dari library, pertahankan draf, validasi, pembayaran, split, transfer dan simpan di aplikasi. |
| Akun | WalletDeck dengan siklus dan syarat jarak atau laju | Pager tiga posisi termasuk total saldo | Pertahankan perilaku asli. Berikan slot artwork dan informasi rekening. Total buku terpisah dari pilihan kartu. |
| Jurnal dan Analisis | JournalQuery, JournalFilter, openJournal, ReportKind | Rekap data contoh per pekan | Aplikasi memiliki definisi nilai, ID transaksi dan filter. Library menerima data siap tampil dan mengembalikan pilihan. |

## Pembagian yang bisa dipakai di aplikasi lain

1. **Fondasi KMP** memiliki tema, tipografi, ukuran, bentuk, bahan, ikon, preferensi kepadatan dan aturan adaptif. Warna merek bank dipasok oleh aplikasi.
2. **Lajur Motion** memiliki aturan fisika dan gestur. Tombol, indikator dan panel memanggilnya melalui komponen. Setiap interaksi diselesaikan satu kali agar tidak ada pegas ganda.
3. **Komponen dan pola halaman** menyediakan kontrol, status, susunan, fokus, bantalan keyboard, slot tombol utama, gulir dan tampilan aksesibel. Pola keuangan dipisah dari komponen umum. Maskot memakai slot ilustrasi opsional, ruang aman dan pengganti statis.
4. **Adapter Kasana** berada di aplikasi karena Style dan Motion memakai visibilitas internal. Ia memetakan data tampilan dan peristiwa ke kelas yang benar-benar ada. Kasana mengelola keuangan, izin, penyimpanan, tujuan navigasi, transaksi, draf dan validasi. Hindari dependensi balik library ke aplikasi.
5. **Studio dan katalog** menggunakan komponen yang sama dengan aplikasi melalui contoh sintetis. Studi di Pen menetapkan maksud dan skenario. Variabel Pen belum tersinkron ke Gradle.

## Gerak mengikuti fungsi

| Pemicu | Respons bawaan yang diusulkan | Jika batal atau gerak dikurangi |
|---|---|---|
| Tekan tombol | Tekan, lepas, konfirmasi input satu kali | Batal di luar area. Tetap beri perubahan status tanpa skala. |
| Pilih tab atau filter | Indikator mengikuti pilihan. Daftar mempertahankan identitas baris | Perubahan baru menggantikan yang lama. Fokus tetap pada kontrol. |
| Tambah atau hapus | Sisip atau keluar dan susun ulang berdasarkan ID | Perubahan domain tidak menunggu gerak. Urungkan mengembalikan baris. |
| Saldo berubah | Gerakkan digit yang berubah. Tanda dan pemisah tetap | Privasi menghapus angka lama dan baru seketika. |
| Buka atau tarik panel | Satu lapisan gelap. Posisi mengikuti jari, lepas untuk menetap | Tarik batal kembali. Draf kotor memerlukan keputusan. |
| Geser kartu | Ikuti perpindahan, pertahankan laju saat arah berubah | Pertahankan rekening saat di bawah ambang. Beri alternatif daftar. |
| Fokus, simpan dan gagal | Fokus ke isian salah, tombol sibuk, hasil terbaca | Pembaca layar menerima status. Jangan mengandalkan warna atau getar. |
| Ganti tema | Transisi warna role yang sesuai | Pertahankan keterbacaan angka dan aset institusi. |

Buat eksperimen profil Subtle → Precise, Smooth → Default, Expressive → Elastic. Reduced mengambil prioritas dari sistem dan preferensi pengguna. Profil ini usulan pemetaan. Ambang drag, pembatalan, hak akses dan waktu penyimpanan tidak ikut berubah.

## Urutan pembuktian

1. Di checkout yang cocok, ulangi uji adapter Action pada tombol umum dan Garasi. Ubah fieldHeight menjadi 60 dp untuk dua editor di dalam lingkup uji dan periksa kontrol di luar tetap 52 dp.
2. Ubah UiSpacing.rowHeight pada build uji. Telusuri pemakai ds.entry-line dan ds.book-journal-row di Dasbor, Jurnal dan detail akun. Keduanya melewati UiPart.Transaction, tetapi hanya pemakai ukuran itu yang otomatis berubah. Nominal, identitas, ketukan, mode pilih dan subtotal tetap benar. Batalkan perubahan uji setelah merekam hasil.
3. Uji perjalanan 04 → 05 → 06 → 07 di Pen. Pada implementasi, periksa empat ID sumber dan Rp985.000, kembali dua kali, uji refund, transfer, pembagian kategori, hasil kosong dan pergantian bulan.
4. Lindungi Editor dan WalletDeck dengan bukti sebelum/sesudah. Tambahkan keadaan sempit, terang, privat, tanpa gerak, offline, gagal, kosong dan sibuk pada katalog yang sama.
5. Hitung per halaman dan per aspek jumlah lokasi yang melalui kontrak dibagi seluruh lokasi yang memenuhi syarat. Pisahkan token, komponen, pola dan gerak. Catat pengecualian beserta alasan. Angka geometri grafik dan identitas bank bukan otomatis pelanggaran.
6. Bandingkan gambar dengan data sintetis identik. Ukur frame aktual di perangkat pada build dan beban yang sama. Layar 120 Hz menyediakan sekitar 8,33 ms per frame. Catat median, p95, frame terlambat dan versi perangkat. Tidak ada hasil FPS untuk desain statis ini.
