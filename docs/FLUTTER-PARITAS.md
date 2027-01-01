# LAJUR · Daftar migrasi fungsi ke Flutter

**Status — buku lokal untuk uji.** Empat tab bisa dibuka. Masih ada jarak antara alur lokal, fungsi Expo, dan web lama. Gunakan daftar ini saat melanjutkan migrasi atau memeriksa klaim bahwa satu menu sudah selesai.

Dasar audit adalah [kode Flutter 7213f722e](https://github.com/man612/Kasana/tree/7213f722eebdbe96ad5dd8a6e28717addf96b816/apps/flutter), [bukti 28a2f9526](review-flutter-indonesia/README.md), sumber Expo di cabang ini dan arsip web yang isinya sama dengan [main 86d901d39](https://github.com/man612/Kasana/tree/86d901d39f03668ab4f02100f0aa4dfbcd6d1d56/packages/frontend). Pemeriksaan rute bersifat statis. Akses bisa bergantung pada peran atau konfigurasi. Pengalihan, halaman induk dan modal tidak dihitung sebagai fitur mandiri. Tidak ada persentase kelengkapan berdasarkan jumlah rute.

## Apa yang sudah dapat dicoba

| Status | Alur | Batas dan bukti |
|---|---|---|
| Lokal | Buku kosong → tambah rekening → saldo awal dan kartu | [Formulir](../apps/flutter/lib/setup.dart), [satu rekening](review-flutter-indonesia/apps/320-single.png). Sembilan artwork. Belum ada pengelolaan penuh siklus rekening. |
| Lokal | Pilih rekening → pengeluaran → Periksa → Ubah isian atau Simpan | [Uji empat tab](../apps/flutter/test/edge_test.dart). Mandiri Rp734.500 dikurangi Rp32.500 menjadi Rp702.000. Total Rp7.415.500, kategori makan Rp221.000, pengeluaran Rp379.500. Ubah isian berlaku pada draf. |
| Lokal | Transfer, tukar sumber dan tujuan | [Uji navigasi dan transfer](../apps/flutter/test/navigation_test.dart). Total dan pengeluaran tetap, mutasi tujuan positif. |
| Sebagian | Pemasukan | [Formulir](../apps/flutter/lib/entry.dart) dan [perhitungan](../apps/flutter/lib/book.dart) tersedia. Perlu bukti khusus input pemasukan sampai buka ulang dan verifikasi keempat tab. |
| Lokal | Data tersimpan, tiga zona Indonesia, privasi nominal | [Uji file SQLite](../apps/flutter/test/ledger_test.dart). Uji tutup dan buka file di host. Belum diuji setelah proses Android dimatikan. Penyembunyian nominal tidak mengenkripsi SQLite. |
| Sebagian | Jurnal, analisis, anggaran dan widget | [Uji tampilan](../apps/flutter/test/studio_test.dart). Filter jenis, periode enam bulan, kategori pengeluaran, batas bulanan dan lima blok tata letak. Lihat rincian di bawah. |
| Simulasi | Antrean per server, pengguna dan buku | [Adaptor](../apps/flutter/lib/data/reviewed.dart) dan [tes](../apps/flutter/test/reviewed_test.dart). Transport dan brankas tiruan. Login, PostgreSQL dan sinkronisasi pengguna belum terhubung ke layar. |

**Lokal** berarti ada alur lokal teruji dengan data sintetis. **Sebagian** berarti fungsi terbatas atau bukti belum lengkap. **Simulasi** berarti hanya kontrak yang diuji. **Belum** berarti padanan operasional belum ditemukan. **Tinjau** berarti ada batas produk, peran atau platform yang perlu diputuskan. **Struktur** menandai rute teknis.

## Inventaris web dan kriteria per kelompok

Kolom pertama memakai kunci dari [router](../packages/frontend/src/routes/index.ts). Dari 96 deklarasi, 91 memakai nama dan lima pengalihan tanpa nama memakai path literal. Lihat juga [menu](../packages/frontend/src/components/sidebar/nav-items.ts) dan [penjaga akses](../packages/frontend/src/routes/guards.ts). Kriteria di kanan adalah pekerjaan tersisa, bukan hasil tes yang sudah lulus.

| Rute web | Kelompok | Status | Syarat sebelum dianggap setara atau ditutup |
|---|---|---|---|
| dashboard / | Pintu masuk | Struktur | Pulihkan sesi dan arahkan ke buku yang benar. |
| home | Dasbor | Sebagian | Cocokkan nominal, periode dan tata letak setelah tutup aplikasi dan pergantian buku. |
| accounts account settingsAccounts | Rekening dan mutasi | Sebagian | Uji buat, ubah, arsip, buka kembali dan riwayat memakai ID stabil dari server. |
| inventory accountsVehicleDetails | Inventaris dan kendaraan | Belum | Cocokkan nilai aset, perubahan nilai dan detail kendaraan dengan buku acuan. |
| /accounts/integrations accountIntegrationDetails | Koneksi rekening | Tinjau | Pertahankan pembatasan integrasi bank asing. Petakan detail yang relevan untuk IDR. |
| loans loanDetail | Pinjaman | Belum | Bedakan pokok dan bunga, cek batas pembayaran serta sisa pokok. |
| investments portfolioDetail portfolioTransactionsImport | Investasi dan portofolio | Belum | Uji posisi, kontribusi, valuasi dan impor tanpa transaksi ganda. |
| venture venturePlatformsList ventureDealDetail | Investasi privat | Belum | Cocokkan platform, detail kesepakatan dan nilai bersih. |
| analytics analyticsTrendsComparison analyticsCashFlow | Analisis, perbandingan, arus kas | Sebagian | Uji rentang, perbandingan, rincian dan batas bulan pada tiga zona. Pisahkan transfer internal. |
| analyticsNetWorthHistory analyticsNetWorthDrivers | Kekayaan bersih | Belum | Cocokkan histori aset dikurangi kewajiban dan sumber perubahan. |
| analyticsFire analyticsInvestmentContributions analyticsInvestmentCalculator | Proyeksi finansial | Belum | Pisahkan simulasi dari transaksi nyata dan bandingkan hasil skenario. |
| analyticsPivotReport | Laporan pivot | Belum | Cocokkan hasil per dimensi, filter dan total. |
| budget budgetPlan | Anggaran | Sebagian | Batas lokal per bulan tersedia. Uji rencana per kategori, revisi dan realisasi lintas bulan. |
| planned subscriptions subscriptionDetails | Pengalihan rencana | Struktur | Pertahankan tujuan dan ID detail bila menerima tautan lama. |
| plannedSubscriptions plannedSubscriptionDetails | Tagihan dan pembayaran berulang | Belum | Uji jatuh tempo, lewati, bayar dan hentikan tanpa pencatatan ganda. |
| plannedTrackers plannedTrackerDetails | Pelacak | Belum | Cocokkan item, periode dan progres. |
| goals goalDetails | Target | Belum | Uji kontribusi, penarikan dan progres terhadap target. |
| transactions | Jurnal dan detail | Sebagian | Telusuri, cari, filter rekening dan tanggal, paginasi dan koreksi catatan tersimpan. Jurnal Flutter kini semua waktu. |
| transactionsTrash | Sampah | Belum | Uji hapus dan pulihkan, termasuk dampak saldo serta otorisasi. |
| transactionGroups | Kelompok transaksi | Belum | Uji anggota, pengelompokan ulang dan total tanpa hitung ganda. |
| optimizations optimizationsTransfers optimizationsReconciliation | Pencocokan dan rekonsiliasi | Belum | Tinjau kandidat, cek selisih dan konfirmasi sebelum mengubah buku. |
| optimizationsAiCategorization | Kategorisasi AI | Tinjau | Periksa izin, biaya dan privasi. Jangan mengirim data otomatis. |
| automations automationCreate automationDetails | Otomasi | Belum | Uji aturan, pratinjau, urutan, aktivasi dan penghentian. |
| settings settingsAppearance settingsGeneral | Preferensi | Sebagian | Privasi, kaca, Pipit dan zona tersedia. Cocokkan pengaturan per pengguna dan persistensi. |
| settingsLanguage settingsCurrencies | Bahasa dan kurs | Tinjau | Pertahankan bahasa Indonesia, IDR dan mesin kurs internal. |
| settingsCategories settingsTags | Kategori dan tag | Belum | Kategori Flutter masih tetap. Uji tambah, ubah, relasi dan dampak pada laporan. |
| settingsPayees settingsPayeesManage settingsPayeesSettings settingsPayeeDetail | Penerima | Belum | Cocokkan daftar, aturan, detail dan riwayat terkait. |
| settingsDataManagement settingsDataManagementImport importHistory | Pengelolaan data | Belum | Uji pemetaan, pratinjau, histori, duplikasi dan kegagalan parsial. |
| importCsv importStatement | Impor CSV dan teks | Belum | Validasi tanggal, tanda, rekening dan baris gagal sebelum konfirmasi. |
| importYnab importBudgetBakersWallet importMsMoney importOfx | Impor format lain | Belum | Sediakan contoh sintetis per format, cocokkan hasil dan uji impor ulang. |
| settingsDataManagementExport settingsDataManagementExportConfigure | Ekspor | Belum | Uji pilihan kolom, rentang, jumlah baris, privasi dan pembatalan. |
| settingsPlanBilling settingsAdmin | Paket dan admin | Tinjau | Hormati peran serta biaya Rp0. Jangan aktifkan hak atau langganan otomatis. |
| settingsAi settingsAiFeatures settingsAiModels keys endpoints | Fitur dan model AI | Tinjau | Putuskan cakupan, privasi, biaya dan cara menonaktifkan. |
| settingsAiConnectedApps ai-integrations oauthAuthorize | Aplikasi terhubung | Tinjau | Cek persetujuan, batas izin dan pencabutan akses. |
| settingsSecurity settingsSecurityLoginMethods settingsSecuritySessions settingsSecurityPassword settingsSecurityDanger | Keamanan | Belum | Uji metode masuk, pencabutan sesi, perubahan sandi dan perlindungan tindakan sensitif. |
| settingsSharedWithMe settingsHousehold | Berbagi dan rumah tangga | Belum | Uji hak baca/tulis, pencabutan dan isolasi cache antarpengguna. |
| auth signIn signUp verifyEmail forgotPassword resetPassword authCallback | Autentikasi | Belum | Uji Better Auth, verifikasi, pemulihan sandi, kembali dari tautan serta keluar dan masuk ulang. |
| welcome | Awal penggunaan | Sebagian | Buku kosong lokal tersedia. Uji penyiapan IDR dan pilihan buku server tanpa mengubah data lama. |
| notFound | Tautan tidak dikenal | Struktur | Jalur aman ke halaman yang sesuai tanpa membuka data dari sesi lain. |

## Semua widget Expo

Acuan [katalog Expo](../apps/mobile/src/widgets.ts) dan [susunan Flutter](../apps/flutter/lib/dashboard.dart). Widget kategori dan tren berbagi satu blok. Pengaturan ukuran terpisah belum setara.

| ID Expo | Fungsi | Status | Padanan atau kekurangan |
|---|---|---|---|
| balance-trend | Dompet | Sebagian | Saldo dan kartu tersedia. Verifikasi histori saldo. |
| cash-flow | Arus kas | Lokal | Pemilihan bulan, masuk dan keluar. |
| spending-categories | Porsi kategori | Sebagian | Kategori terbesar di dasbor, detail pada Analisis. |
| net-flow | Tren enam bulan | Sebagian | Arus bersih digabung dengan kategori. |
| latest-records | Terbaru | Lokal | Lima transaksi terakhir semua waktu, buka Jurnal. |
| planned-overview | Rencana | Belum | Perlu daftar transaksi mendatang. |
| subscriptions-overview | Tagihan aktif | Belum | Perlu daftar jatuh tempo. |
| budget | Anggaran | Sebagian | Batas lokal dan sisa bulan terpilih. |
| cash-accounts | Rekening tunai | Belum | Perlu klasifikasi tunai. |
| assets-liabilities | Aset dan utang | Belum | Perlu nilai aset dan kewajiban. |
| net-worth | Kekayaan bersih | Belum | Perlu histori dan nilai gabungan. |

## Urutan tindak lanjut di luar rute

- [ ] Hubungkan [login](../apps/mobile/src/login.tsx), [sesi](../apps/mobile/src/api.ts) dan [antrean](../apps/mobile/src/outbox.ts) ke server terisolasi. Uji dua pengguna, respons hilang setelah commit, konflik 409 dan pembatalan. Jangan pakai indeks lokal sebagai ID server.
- [ ] Uji pemasukan, pengeluaran dan transfer lintas empat tab setelah proses Android dimatikan. Bandingkan saldo lokal dan server, termasuk pembatasan akses. Perintah yang masih menunggu tidak boleh dianggap berhasil.
- [ ] Pindahkan perubahan pascasimpan, refund terkait, pembagian nominal, pengecualian statistik, transaksi terencana dan konfirmasi. Rujuk [formulir](../apps/mobile/src/forms.tsx) dan [kontrak uang](../apps/mobile/src/ledger.ts). Draf dan rencana belum mengurangi saldo.
- [ ] Lanjutkan rencana, tagihan, anggaran, aset, pinjaman, impor dan laporan sesuai matriks. Bedakan hasil perhitungan dari simulasi.
- [ ] Uji [navigasi Kotlin](https://github.com/man612/Kasana/tree/29a65798c102a4c965e23d4efd0697123e09df9e/apps/android/app/src/lab/kotlin/id/lajur/lab), Back, keyboard, area sistem, TalkBack dan gerak di Moto G45. iOS menunggu Mac. Desain tetap draf.
- [ ] Uji transisi dari Expo dan jalur kembali dengan UUID utuh dan satu pengirim aktif. Jangan pindahkan data pengguna, gabungkan ke main atau rilis tanpa keputusan pemilik.

## Pemeliharaan

Dari root jalankan `python3 apps/flutter/tool/check_parity.py`. Pemeriksaan mencocokkan inventaris dengan deklarasi rute dan ID widget di checkout. Fungsi yang hanya muncul di modal tetap memerlukan tinjauan manual. Saat mengubah status, sertakan lokasi kode, tes dan hasil aktual di [handoff](EXPO-HANDOFF.md). Simpan bukti [Studio lama](review-pipit/) dan [Flutter baru](review-flutter-indonesia/) secara terpisah. APK uji, kunci, sesi dan data pengguna tidak masuk Git.
