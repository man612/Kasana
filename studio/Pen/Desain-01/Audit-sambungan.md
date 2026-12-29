# Audit sambungan Lajur Studio dan Kasana

**Keputusan yang disarankan** — satu implementasi komponen untuk aplikasi dan katalog. Pertahankan jalur input dan kartu Kasana yang sudah terbukti nyaman. Gunakan Pen untuk menilai struktur dan hierarki. Kode KMP yang sudah disetujui menjadi sumber perilaku saat aplikasi berjalan. Perubahan di Pen masih harus diterapkan dan diuji di KMP.

## Yang bisa dibuktikan

- Versi [Kasana 51eab03f4](https://github.com/man612/Kasana/tree/51eab03f4922eae711220a1545d975bf68b80681) mendefinisikan Living Ledger di docs/design-system. Pemeriksa kontrak melaporkan 199 berkas Kotlin, editor bersama dan 61 keluarga terkunci. Delapan tes pemeriksa lulus. Ini bukti aturan repositori. Jangkauan pemakaian dan kesetaraan visual belum terbukti.
- Pencarian simbol persis di berkas Kotlin terlacak pada versi itu, main lokal 86d901d39 dan cabang GitHub d6eb457 (runtime-repro-249), d6ed77e (ui-prototype) serta 0ee4d88 (motion-integration) belum menemukan LajurUi, UiSpacing, UiMetrics atau UiMotion. Versi di workspace lain bisa berbeda. Minta SHA atau patch sebelum merancang antarmuka final. Jangan membuat empat kelas paralel hanya dari namanya.
- Studio 0.4.x punya modul design, aplikasi contoh dan dependensi :lajur dari LajurMotion f9fc698. DashboardState masih membawa data fiktif, dua akun dan riwayat tujuh pekan. Komponen di layar contoh belum otomatis tersedia lewat penghubung Kasana. Jangan gunakan model data tersebut di aplikasi.
- Jumlah berkas pada audit lain bisa memakai cakupan berbeda. Jangan menafsirkan 199 dibagi 249 sebagai persentase integrasi. Bukti 215 gambar versi lain belum diverifikasi di sini.

## Peta keputusan

| Area | Kasana yang terbaca | Studio yang terbaca | Keputusan untuk prototipe berikutnya |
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

1. Pastikan revisi penghubung. Ambil satu keluarga kecil yang dipakai lintas layar, misalnya ds.entry-line dan ds.book-journal-row. Render baris yang sama di Dasbor, Jurnal dan detail akun.
2. Ubah tinggi baris sekali pada tema uji. Ketiga pemakai harus mengikuti. Nominal, identitas, ketukan, mode pilih dan subtotal tetap benar. Batalkan perubahan uji setelah merekam hasil.
3. Uji perjalanan 04 → 05 → 06 → 07 di Pen. Pada implementasi, periksa empat ID sumber dan Rp985.000, kembali dua kali, uji refund, transfer, pembagian kategori, hasil kosong dan pergantian bulan.
4. Lindungi Editor dan WalletDeck dengan bukti sebelum/sesudah. Tambahkan keadaan sempit, terang, privat, tanpa gerak, offline, gagal, kosong dan sibuk pada katalog yang sama.
5. Hitung per halaman dan per aspek jumlah lokasi yang melalui kontrak dibagi seluruh lokasi yang memenuhi syarat. Pisahkan token, komponen, pola dan gerak. Catat pengecualian beserta alasan. Angka geometri grafik dan identitas bank bukan otomatis pelanggaran.
6. Bandingkan gambar dengan data sintetis identik. Ukur frame aktual di perangkat pada build dan beban yang sama. Layar 120 Hz menyediakan sekitar 8,33 ms per frame. Catat median, p95, frame terlambat dan versi perangkat. Tidak ada hasil FPS untuk desain statis ini.
