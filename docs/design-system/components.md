# Perilaku komponen Android

Satu baris mewakili keluarga komponen. Kolom perilaku menyatakan kontrak desain, bukan bukti pengujian perangkat. Lokasi relatif terhadap [paket lab](../../apps/android/app/src/lab/kotlin/id/lajur/lab). Khusus SharedEditor gunakan [kode bersama](../../apps/android/shared/src/commonMain/kotlin/id/lajur/mobile/SharedEditor.kt). Cari simbol sebelum menambah varian. Semua baris mewarisi [aturan lintas komponen](README.md).

| Berkas | Simbol | Perilaku normal dan interaksi | Batas, pembatalan, akses |
| --- | --- | --- | --- |
| `designsystem/theme/LajurTheme.kt` | `Style` | Tema dan aksen mengikuti pilihan. Tanda dan bahasa mengikuti format buku. | Nilai negatif ekstrem dan angka besar harus utuh. |
| `designsystem/theme/LajurTheme.kt` | `LajurSpacing` | Permukaan memiliki inset. Isi memakai jarak antaritem. | Hindari inset ganda. Target sentuh minimal 48 dp. |
| `designsystem/theme/LajurTheme.kt` | `lajurType` | Sans sistem, angka tabular, berat mengikuti hierarki. | Hormati skala font. Jangan memotong nominal. |
| `Foundation.kt` | `Label` | Judul mendahului label tebal dan keterangan pada jam yang sama. | Teks statis tetap terbaca saat gerak dikurangi. |
| `Foundation.kt` | `ValuePair` | Ukur nilai dulu. Tumpuk saat ruang label sempit. | Nominal mendapat lebar penuh pada susunan vertikal. |
| `Foundation.kt` | `Card` | Isi solid, gunakan sheetCard di dalam panel. | Kartu pasif tanpa efek tekan atau kaca. |
| `designsystem/components/Actions.kt` | `IntentAction` | Utama kontras, sekunder field, destruktif merah. Tekan singkat tetap terasa. | Nonaktif tanpa klik. Jangan menunggu animasi untuk menyimpan. |
| `designsystem/components/IconButton.kt` | `LajurIconButton` | Ikon lokal bertepi dan bereaksi ke arah sentuhan. Pilihan aktif solid. | Label akses wajib, target tetap, tanpa tangkapan rekursif. |
| `designsystem/components/Confirmation.kt` | `Confirmation` | Judul, konsekuensi, batal, lalu tindakan eksplisit. | Saat sibuk cegah kirim ganda. Tumpuk pada font besar. |
| `designsystem/components/Fields.kt` | `TextEntry` | Fokus mengubah penekanan. Pertahankan kursor dan IME. | Transformasi sandi tidak boleh membuka isi saat transisi. |
| `designsystem/components/Fields.kt` | `MultilineField` | Tinggi menyesuaikan isi hingga batas baris. | Sisakan ruang gulir dan akses tombol simpan. |
| `designsystem/components/Fields.kt` | `ScrollableFormWithPinnedAction` | Badan dapat digulir, aksi tetap dapat dijangkau. | Baris akhir bebas dari keyboard dan navigasi sistem. |
| `designsystem/motion/Press.kt` | `motionClick` | Tekanan lebar lebih dangkal. Lepas dengan pegas. | Pembatalan gulir tidak memicu klik atau kilau tambahan. |
| `designsystem/motion/Press.kt` | `motionIconClick` | Respons posisi sentuh untuk ikon, bukan tombol berlabel. | Mode datar menghilangkan aksen optik. |
| `designsystem/motion/Press.kt` | `motionSelect` | Pilihan tunggal langsung mengikuti state. | Satu peran radio atau tab, tanpa klik ganda. |
| `designsystem/motion/Press.kt` | `motionCheckbox` | Beralih per entri dalam mode pilih banyak. | Pertahankan status tercentang saat daftar bergeser. |
| `designsystem/motion/Entrance.kt` | `RevealItem` | Kelompok masuk bertumpuk waktu sesuai urutan baca. | Batasi jeda. Jangan menumpuk isi pada koordinat sama. |
| `designsystem/motion/Entrance.kt` | `MotionVisibility` | Ekspansi membuka ruang dari atas lalu menampilkan isi. | Pembalikan mengikuti state terbaru. Mode ringkas langsung selesai. |
| `designsystem/material/ControlFaces.kt` | `floatingControl` | Dock, tambah dan tutup memakai satu sumber luar. | Opaque atau tanpa sumber memakai permukaan solid. |
| `designsystem/material/ControlFaces.kt` | `sheetFace` | Optik terbatas pada pita atas, badan solid. | Jangan menyaring teks atau membuat lapisan panel ganda. |
| `GlassMaterial.kt` | `lensedGlass` | Shader membiaskan tepi sampel separuh resolusi. | Tanpa akselerasi, shader gagal atau layer kosong, lukis alas aman. |
| `Icons.kt` | `LajurIcon` | Goresan dan bagian ikon mengikuti kemunculan, lalu diam. | Ikon pendamping tidak menambah fokus akses kedua. |
| `Icons.kt` | `SelectionGlyph` | Indikator mengikuti pilihan. | Status dibaca dari kontrol induk. |
| `DetailFields.kt` | `SmallToggle` | Thumb bergeser dan meregang sesaat. | Nonaktif tidak beralih. Reduced motion tanpa peregangan. |
| `EntrySheet.kt` | `KindTrack` | Satu indikator bergerak ke jenis aktif. Ikuti arah baca. | Adaptasi vertikal bila perlu. Jangan mengubah jenis saat menyimpan. |
| `EntrySheet.kt` | `Editor` | Urutkan jenis, uang, sumber, rincian, aksi. | Peralihan pemilih menjaga draf. Konfirmasi pembuangan perubahan. |
| `EntrySheet.kt` | `Picker` | Pilihan memperbarui field asal dan kembali ke editor. | Batal mempertahankan nilai, fokus dan draf. |
| `SharedEditor.kt` | `AmountInput` | Satu node editable. Pisahkan teks terformat dari digit masukan. | Kursor dan seleksi tetap sah ketika pemisah berubah. |
| `SharedEditor.kt` | `rememberDigitRoll` | Geser digit yang berubah sesuai arah nilai dan jejak singkat. | Hanya glyph nilai kini. Hentikan saat format atau ukuran tidak aman. |
| `ui/financial/Money.kt` | `FittedRollingMoney` | Nominal berubah dengan ukuran terukur dan semantik tunggal. | Jangan interpolasi uang atau mengumumkan nilai antara. |
| `ui/financial/Money.kt` | `BookBalanceAmount` | Pertahankan total presisi penuh di luar rentang Long. | Jangan konversi paksa, pembulatan atau animasi angka palsu. |
| `ui/financial/IdentityMarks.kt` | `Entity` | Gambar dan identitas warna kategori mengikuti entri. | Kontras berdasarkan permukaan, tanpa mengubah warna tersimpan. |
| `ui/financial/IdentityMarks.kt` | `AccountMark` | Logo institusi bila dikenal, selain itu monogram atau tunai. | Pertahankan rasio dan nama yang dapat dibaca. |
| `BookPresentation.kt` | `BookAccountLine` | Identitas dan saldo sejajar. Sentuh membuka akun. | Saldo negatif bertanda, rincian dapat ditumpuk. |
| `BookPresentation.kt` | `BookJournalRow` | Tap detail atau seleksi sesuai mode. Satu hit area. | Transfer netral. Mode pilih tidak membuka detail. |
| `ui/financial/TransactionRows.kt` | `EntryLine` | Gunakan baris bersama, pertahankan konteks refund dan porsi. | Buka bukti yang cocok dengan ID baris. |
| `ui/financial/TransactionRows.kt` | `JournalDayHeading` | Tanggal dan kontribusi bersih sesuai hasil terfilter. | Jangan tampilkan subtotal semu untuk transfer atau subset. |
| `JournalControls.kt` | `JournalHeader` | Ringkasan dapat dibuka. Pencarian melebar saat fokus. | Node pencarian bertahan. Kontrol pindah baris bila sempit. |
| `JournalControls.kt` | `FilterPanel` | Kelompok kriteria membuka opsi sesuai konteks. | Batal tidak menerapkan draf atau membuang pencarian. |
| `ActivityMap.kt` | `ActivityMap` | Sel hari mengikuti kontribusi aktual dan membuka hari terkait. | Jangan menandai hari di luar periode sebagai transaksi nol. |
| `ui/dashboard/DashboardCards.kt` | `BalanceFolio` | Saldo, delta, kurva aktual, akses rekening. | Saldo awal bukan pendapatan. Jangan menebak titik masa depan. |
| `ui/dashboard/DashboardCards.kt` | `RecentActivity` | Kelompokkan per tanggal dan gunakan EntryLine. | Subset tanpa subtotal harian. Semua menuju jurnal. |
| `DashboardInsights.kt` | `DueStamp` | Tanggal tagihan memberi konteks saat ada data. | Jangan menciptakan jadwal pada status kosong. |
| `AccountPortfolio.kt` | `AccountLayers` | Proporsi akun mengikuti data yang memenuhi syarat. | Utang dan total nol dibedakan dari aset positif. |
| `WalletDeck.kt` | `WalletDeck` | Kartu berlapis, perpindahan mengikuti drag dan pegas. | Geser tidak mengirim transaksi. Jaga rasio kartu. |
| `WalletDeck.kt` | `WalletVisibility` | Mata bereaksi pada perubahan privasi. | Rahasiakan data langsung, termasuk semantik dan layer keluar. |
| `SurfaceDetails.kt` | `edgeResponse` | Geometri mengikuti posisi tepi viewport. | Tanpa timer per baris. Tidak mengecilkan target sentuh logis. |
| `SurfaceDetails.kt` | `RatioRail` | Segmen tumbuh dari nilai positif terukur. | Total nol aman. Sertakan nilai tekstual di induk. |
| `ui/charts/MonthlyCharts.kt` | `Trend` | Kurva mengikuti observasi. Penunjuk mengikuti jari saat drag. | Nilai akses berasal dari titik nyata. Hormati data datar. |
| `ui/charts/MonthlyCharts.kt` | `CashFlow` | Periode dan metrik membuka jurnal terkait. | Keluarkan transfer dan koreksi dari arus kas. |
| `CatalogPanels.kt` | `Meter` | Progress mengikuti rasio yang dibatasi. | Jangan sembunyikan nilai melampaui batas dari label. |
| `BudgetPanel.kt` | `BudgetPanel` | Anggaran dan riwayat berbagi periode dan kategori. | Jangan memindahkan alokasi bulan lewat gerak visual. |
| `Dock.kt` | `Dock` | Satu indikator empat tujuan, geser dapat dibalik. Tambah terpisah. | Aksi sesuai buku aktif. Jangan jatuh ke buku lokal saat terhubung. |
| `MainActivity.kt` | `BookWorkspace` | Peralihan mengikuti arah dan posisi jari. | Lepas tampilan finansial lama. Isolasi sumber optik dari pembaca. |
| `ui/navigation/WorkspaceToolbar.kt` | `BookPeriodRail` | Panah berpindah satu periode, judul membuka pilihan. | Nonaktif pada batas data. Tetap solid. |
| `Overlay.kt` | `Overlay` | Satu permukaan dengan urutan judul, isi, pilihan, aksi. | Drag batal kembali. Lindungi draf. Tutup keluaran akses saat keluar. |
| `SectionTabs.kt` | `SectionTabs` | Indikator mengikuti bagian aktif, pertahankan navigasi kembali. | Perubahan bagian menghormati simpan dan kesibukan sesi. |
| `DirectoryPanel.kt` | `DirectoryPanel` | Cari atau buka kelompok menu dengan ikon konsisten. | Hasil kosong bisa dipulihkan, hormati akses dan mode beta. |
| `BookPanels.kt` | `EmptyPanel` | Ilustrasi kontekstual dengan satu aksi utama yang relevan. | Bedakan belum ada data, filter kosong dan kegagalan. |
| `BookArtwork.kt` | `BookArt` | Ilustrasi kantong mengikuti adegan buku. | Jangan memutar animasi dekoratif terus-menerus. |
| `designlab/ComponentCatalog.kt` | `ComponentCatalog` | Contoh lokal memakai komponen yang sama. Putar ulang secara eksplisit. | Tidak menyimpan keuangan atau menyalin transaksi pengguna. |
