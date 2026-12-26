# Lajur. Android · Mulai di sini

**Android U0 di Moto G45** · [Branch pengembangan di Kasana](https://github.com/man612/Kasana/tree/lajur/motion-g45) · [Kode, hasil uji dan cara melanjutkan](preview/LANJUT.md). Periksa revisi yang dipakai sebelum membandingkan dengan catatan pengujian lama di bawah.

**Motion 23 CP24–CP28 · U0** · [Serah terima CP28 dan audit 369 entri](preview/LANJUT.md#mulai-di-akun-lain--motion-23-cp28). Kode Android `e4df3f3e6` lulus 743 tes unik di host, satu tes integrasi dilewati. Peninjauan visual, pengukuran perangkat dan keputusan pemilik tetap terbuka.

[Arsip preview Android](preview/README.md) · Enam iterasi desain, alat verifikasi APK, hasil pemasangan dan audit frame di HP.

## Target Android 31 Desember 2026 · U0 aktif

**P0 crash owner #249 · REPRODUCED, candidate verification OPEN; jangan pakai #249** · Moto G45 5G / Android 15 fresh install: FC setelah Simpan di HP, Gunakan sementara, dan Jelajahi demo. Tanpa log HP, [reproduksi APK asli di Android 15](https://github.com/man612/Kasana/actions/runs/50945771070/job/157272706919) verifikasi SHA-256 `da84e6a0de793ecb71cc61cf9085f099cd7696d62ae4ced718277c49a14ef097` dari `c8f477501384910649ad6c131941600f4b896a26`, tap Create empty book, Back, Explore sample data, lalu FATAL EXCEPTION `VerifyError`: DEX `t1.Qc.k(Object)` pada 0xAA, register v306 Object bukan Float; caller Dock `t1.y7.S`. Marker DEX R8 8.10.24 dan instruksi `Float.valueOf(float)` membuktikan kegagalan verifier kode hasil optimasi. Kandidat mengisolasi callback glass-rim bernama dengan keep rule Profile khusus; mempertahankan visual, cache, minify/shrink, motion U0 semula, ledger dan enkripsi. Belum terbukti APK perbaikan lulus. [Run #250](https://github.com/man612/Kasana/actions/runs/50943698877) gagal tes host U0 (timeout/fixture penyimpanan bersama); uji sentuh save sekarang menggunakan store terisolasi. Gate baru wajib memasang APK sample R8 signed yang sama persis pada emulator API 35, input nyata, demo, tabs, sheet, sesi sementara, penyimpanan AndroidKeyStore, saldo Rp125.000, expense Rp12.500, saldo Rp112.500, reopen. Crash/process exit/missing state menggagalkan publikasi; receipt SHA-256 dan provenance wajib. Bootstrap emulator yang terbukti kini menginstal komponen SDK, memverifikasi AVD dan log diagnosis. CP4/CP5, penerimaan rute dan fisik Moto tetap terbuka; jangan hapus data/menimpa paket pemilik. Tidak ada APK baru yang dinyatakan siap sebelum gate lulus.


**IMPLEMENTING · beta gratis** · [Mandat delivery U0 + D1–D8](DELIVERY-ROADMAP-20261222.md) · [OWNER-ANDROID-BETA-66-20261221](EXECUTION-MANDATE.md#owner-android-beta-66-20261221) · [96 identitas](../../../apps/android/tools/roadmap/release-scope.csv) · [Rute A1](#a1--pemeriksaan-per-rute) · [Inventaris parity](#posisi-menurut-inventaris)

**Checkpoint U0 22 Desember · IMPLEMENTING / FULL blocked** · Kandidat lintas sembilan komposisi [287c52e](https://github.com/man612/Kasana/commit/287c52e055b7e92c490a9e2beb246ea6b36e8036), tree `a26b9680d9eb9effdd93006a6428cf7a6151910f`, [run #246](https://github.com/man612/Kasana/actions/runs/50924512195). Sistem visual bersama, hierarki saldo, UI akun/jurnal/entry/receipt/analisis/perencanaan/menu dan keluarga motion diubah; nilai uang tampil utuh tanpa digit campuran. Review sumber independen menemukan celah hide-all; perubahan berikut pada HEAD menutup render/touch/semantics finansial lain sampai reveal, termasuk mode daftar, modal dan konflik jam, serta menambah frame gestur kartu/ekspansi dan pembatalan release sheet. Ini pilihan cover konservatif ketika hide-all aktif, bukan penguncian buku. Tidak ada mutasi ledger atau perubahan kontrak backend. Uji cepat: 21 tes alat roadmap, 19 tes pemeriksa APK/native, identitas/link/route map lulus; JDK/SDK dan Docker lokal tidak tersedia. FULL exact HEAD masih wajib; jangan menggunakan run #246 sebagai bukti perubahan setelah 287c52e. CP4 artifact, CP5 perangkat (paket sampel lama ada, jangan timpa), CP6 staging, X1 dan seluruh D2 sembilan rute tetap belum diterima.

**Diagnosis U0 #246** · 872 tes aplikasi, 1 gagal; 63 shared lulus. XML diagnostik [artifact 17490673702](https://github.com/man612/Kasana/actions/runs/50924512195/artifacts/17490673702), ZIP SHA-256 `81503f7d662959639e4d3b6334d8927d3dca7caf452633ca209c17384929cce9`. Uji khusus `exactPostedAmountAtEveryClockSampleIncludingRapidRetarget` masih melihat nominal sebelumnya setelah update state pada root Activity buatan; uji Jurnal lama dan isolated-book lulus. Profile dilewatkan. [#247](https://github.com/man612/Kasana/actions/runs/50926772094) menguji privacy dan motion tambahan pada `e4d151f79641592613a3bfcbb3601c5085771c57`, tree `89b3ad42d65f503bfe1c5c3a67b6a7ca247cf7f2`, tetapi masih membawa uji khusus yang gagal. Koreksi uji berikut memakai pemilihan filter Jurnal nyata dengan oracle ledger, cek nilai penuh, ketiadaan teks lama dan retarget sebelum emphasis selesai. FULL exact kandidat koreksi tetap wajib; tidak ada pembebasan assertion uang.

**Keputusan pemilik 22 Des · konfigurasi agregat PNG** · Pemilik mengizinkan batas agregat 48.000.000 byte untuk bukti sintetis U0 saja; limit dekompresi per stream 32.000.000 byte, validasi PNG, exact SHA/tree/run, skenario, checksum, retention satu hari dan Rp0 tetap. Diagnostik XML dipindah ke akhir job host supaya kegagalan collector/A1 juga tercatat. [Aturan penanganan blocker permanen](DELIVERY-ROADMAP-20261222.md#7a-owner-clarification-blockage-handling-and-synthetic-evidence-budget--22-december-2026-wib). Kandidat baru wajib FULL, tidak ada pemakaian ulang APK #245.

**Hasil exact FULL #248 · BLOCKED, bukan READY_FOR_REVIEW** · [Run #248](https://github.com/man612/Kasana/actions/runs/50927578392), source `0aba204c2931ecee1eb028518cf21d964a4054a5`, tree `937cc29f2f8a8fe0154161643ec637c50ec4d710`. Gradle host BUILD SUCCESSFUL (9m53s), backend 297 dan signup 8 lulus; enam galat tipe Vue lama tetap ada. Tes uang yang mengganti root buatan dengan filter Jurnal nyata lulus bersama seluruh suite host. Kolektor gagal setelah tes: `lossless_preview_bytes=36147491->34892523 repacked=627`, melampaui batas 32.000.000 byte sebesar 2.892.523 byte. Profile dilewatkan, tidak ada ZIP visual/manifes atau APK baru yang terbit. Tidak ada perubahan guard, cache, alokasi runner, jumlah skenario, atau kualitas piksel untuk memaksa kelulusan. Render host yang berhasil bukan bukti artefak yang sudah diperiksa dan belum merupakan FULL hijau. Jangan mengulang run yang sama tanpa solusi anggaran PNG. Uji lossless alternatif pada PNG lama #245 adalah riset kompresi, bukan bukti visual #248: adaptive scanline/filter + libdeflate dan Zopfli (12 gambar: 1.897.600 → 1.874.929 byte, 1,19%) tidak membuktikan penghematan 8,29% yang dibutuhkan. Palet eksak per gambar tidak dapat dipakai pada 593 PNG acuan (>256 warna). Tidak menambah dependensi baru atau merendahkan kualitas.

**Posisi U0 dan D2** · Sembilan komposisi U0 sudah disentuh di sumber (Dashboard, Akun, Detail Akun, Jurnal, Entry, Detail Transaksi, Analisis, Perencanaan, Menu); perubahan bersama meliputi press/release, selection, tab, sheet/dialog, deck/swipe, expansion/placement, chart/reveal dan reduced-motion; uang eksak, hide-all yang menutup view/aksi sampai reveal, penghapusan data dan state/semantics segera adalah pengecualian animasi disengaja. Cakupan setiap pemanggil, review visual dan perangkat belum terbukti; U0 0/9 siap dinilai penuh, 0/9 diterima. Review sumber independen menemukan dan membantu koreksi privasi serta viewport swipe; bukan CP4 artefak. Diagnostik #246/#247 disimpan privat; #247 [artifact 17493145660](https://github.com/man612/Kasana/actions/runs/50926772094), ZIP SHA-256 `ffb706e48583db56a257888567cd6d1338db857d67c2fe6fac5076c519c98d68` (874/875 app, 63/63 shared sebelum koreksi tes uang). Jangan gunakan sebagai bukti SHA #248. D2 0/9 READY_FOR_REVIEW dan 0/9 ACCEPTED. Inventaris oracle `3f19afa12a51723886f3807238986538edc23b91`: 233 berkas, 85 kandidat, 705 anchor unik (338 lebih dalam), 637 edge dan 1.920 flag manual; digest sumber `0d50746f75771f016c93a05e5293fedb0f661bfd0065d519bf377b36d489da2f`. Belum ada receipt rute R002, R003, R004, R037, R038, R048, R050, R052, R054; detail gap per kelompok di bawah. FULL_NATIVE_PARITY 0/80, beta native 0/66 tetap. CP4, CP5 (sampel lama atau buku ada, jangan timpa), CP6 dan X1 masih terbuka. Lanjutkan dari source tepat dengan solusi lossless yang terbukti untuk kolektor; bila tidak mungkin di bawah cap yang berlaku, diperlukan keputusan pemilik atas kebijakan pengemasan tanpa menghilangkan skenario atau menurunkan kualitas. Ulang FULL pada source solusi, periksa ZIP asli dan APK/digest, lalu lanjutkan D2 utuh. Checkpoint dokumentasi ini tidak mengganti SHA yang diuji.

**Acuan sumber terakhir terbukti #245** · 2dcd0db99facf903e56add5c9e9a2a9bba6c00e4, tree 6fe7e8535dbcaa4683dc5f04c4f132504103ae18. Host 931 (868 app + 63 shared), backend 297, kapasitas 8, visual 609 skenario/593 PNG; 137 hash frame sama dengan #242; Profile offline 0.1.245 lulus. Ini bukan bukti kelancaran di HP atau penerimaan rute. Roadmap docs-only 22 Desember bukan source yang diuji; kandidat kode berikutnya wajib FULL dan APK offline dari SHA tepat. Gerbang native dan A1 masih 0; regresi S baru juga belum memiliki receipt.

Cabang `lab/lajur-android-motion-integration-20261216`. Acuan sebelum perubahan cakupan [#242](https://github.com/man612/Kasana/actions/runs/50721850219), source `d7f40b7cd899d1dbe9d4d1fac2ab3b658da41044`, tree `5e1a9925a90de4d3af608b2f77748a55f518ae54`. Perbaikan PeriodRail setelah #241 lulus. Host 922 tes, 592 PNG, 608 skenario dan 594 checksum. Backend 259 tes dan kapasitas signup 8. Cache 956 berkas. Enam kesalahan tipe Vue masih terbuka. Profile offline 0.1.242 lulus, SHA-256 APK `890081c6923720f4edb2739b5a05b3257030382ef000d4572c24d6a5e79cea61`. Cocokkan HEAD dengan [run aktual](https://github.com/man612/Kasana/actions/workflows/android-motion-integration-preview.yml) dan manifest baru. Bukti tidak diwariskan.

| Gerbang | Posisi | Syarat berikutnya |
| --- | --- | --- |
| FULL_NATIVE_PARITY | 0/80, A1 0/9 | CP2–4 asli dan X1. Semua rute parsial tetap terbuka. |
| BETA_SCOPE | 0/66 native, 0/14 batas, 16/16 struktur lama | Uji ulang 16 struktur. Verifikasi tindakan aktif, penolakan aman, perangkat dan bukti independen. |
| PUBLIC_READY | Tertutup | BETA_SCOPE, CP5/6, #49, operator dan pemulihan. RELEASE_ADMITTED memerlukan keputusan pemilik. |

**Urutan aktif** · U0 UI/UX + motion menyeluruh beserta APK Profile offline → D2 kas harian (9) dengan dependensi D1/D3 sejak perlu → sisa D1/D3, D4, D5/D6, D8, D7 menurut dependensi nyata. [Peta 8 paket](../../../apps/android/tools/roadmap/delivery-packages.csv) mencakup 66 native tepat. W1–W4 tetap historis untuk pemetaan dependensi. S dan 14 batas tetap diuji. Satu paket utuh per putaran sebagai target, bukan klaim selesai tanpa bukti. Tidak ada janji publik atau pembayaran.

**Diagnosis #243** · [2a7258d](https://github.com/man612/Kasana/actions/runs/50785080454), 1 gagal dari 864 tes aplikasi. Penolakan HTTP 403 tidak selalu membawa kode beta. Uji penolakan cookie lintas origin dan penolakan kebijakan beta secara terpisah. Profile tidak berjalan. Periksa run pengganti sebelum menilai perubahan.

**Diagnosis #244** · [d86c60c](https://github.com/man612/Kasana/actions/runs/50787744151), 865/866 tes aplikasi. Waktu tunggu 540 detik habis saat pengujian backend masih aktif di tahap reviewed-writes. Ukur durasi tiap tahap dan batasi persiapan secara terpisah dari waktu uji pengguna. Jangan anggap integrasi atau Profile lulus.

**Cakupan tes** · 66 pasangan fokus terdaftar. B1 12, B2 8, B3 5 dan B4 1. Rute terbatas tetap memerlukan bukti penolakan dan tindakan yang dipertahankan. Jalankan pemeriksa beta dengan tambahan `--queue /tmp/antrean-baru.jsonl --checkout DIREKTORI_ORACLE` untuk menyiapkan daftar A1. Tiap entri yang belum diperiksa tetap UNRESOLVED.

**Backlog kas/identitas yang diteruskan ke D2/D1/D3** · Uji server dua pengguna untuk susunan beranda, sesi, penolakan API dan pembacaan ulang. Lengkapi grup, hak, periode dan penyesuaian R002–004. Periksa mati proses, lampiran, koreksi dua rekening, refund, pemulihan dan kedaluwarsa R037–038. Selesaikan hierarki, ikon, pengurutan, aturan, jadwal, notifikasi dan referensi R048/R050. Lengkapi lokasi, logo, otomasi, batal dan perubahan izin R052/R054. Pertahankan konkurensi dan bukti uang #242.

**Verifikasi dari akar repo** · Jalankan `python3 -B apps/android/tools/roadmap/check.py --batch A1`, `python3 -B apps/android/tools/roadmap/beta_scope.py` dan `python3 -B -m unittest discover -s apps/android/tools/roadmap`. Tambahkan `--manifest ZIP --source SHA --tree TREE --run-id RUN` untuk bukti tepat. Pemeriksa beta dengan `--require-complete --checkout DIREKTORI_ORACLE` menolak bukti yang belum lengkap. Periksa keaslian referensi manual. Buat daftar pemanggil dengan `python3 -B apps/android/tools/roadmap/a1_callers.py --all-imports --checkout DIREKTORI_ORACLE --out /tmp/a1.json` pada oracle `3f19afa12a51723886f3807238986538edc23b91`. A1 menjangkau 705 titik termasuk 338 lebih dalam. X1 global 237 berkas, 1.364 titik dan 18 berkas manual. Ketiadaan catatan berarti UNRESOLVED.

**Batas pengujian** · Kebijakan server uji hanya diaktifkan pada fixture Android terisolasi. Origin dan izin build staging, HP fisik Moto G45 dan reviewer independen masih terbuka. Profile sampel offline `id.lajur.lab.profile.sample` khusus instalasi baru, kunci sementara dan artefak satu hari. Jangan menimpa buku. Pertahankan cache dependensi lab saja. Pendaftaran publik tetap tertutup.

<details>
<summary>Arsip sebelum keputusan beta 66</summary>


[Execution protocol — package closure](EXECUTION-MANDATE.md#execution-protocol--package-closure) · [Rute A1](#a1--pemeriksaan-per-rute) · [Inventaris](#posisi-menurut-inventaris)

**Arsip · A1**

Cabang `lab/lajur-android-motion-integration-20261216`. Checkpoint FULL host [#240](https://github.com/man612/Kasana/actions/runs/50719008005), source `dccd6ffeada8ad7680ce872f90e90bab1b5c20b2`, tree `18855f260854a1549247c353408024adc6a88994`. Host lulus dengan 919 tes, 590 PNG, 592 checksum dan 606 skenario. Backend 259 tes, kuota pendaftaran 8 tes. Cache 956 berkas. Host 595 detik. Profile sampel #240 lulus dengan paket offline versi 0.1.240, tanpa izin internet, debug atau backup. SHA-256 APK `47a33f1bc98ff44c71462cc4143c2714a2410837ae276a7fc1068f09f7332b15`. Perangkat fisik belum diuji. Enam galat web lama. Cocokkan HEAD aktual dengan manifest run terkait. Jangan mewariskan hasil lama.
Run [#236](https://github.com/man612/Kasana/actions/runs/50696786238) di `61b02fd` gagal pada tipe ID label. Gunakan ID dari baris terkunci. Perbaikan pada #237 lulus bersama tes cakupan dasbor per sesi, mutasi dari direktori, rincian lampiran dan pembagian pembayaran IDR. Untuk bukti pemanggil, jalankan `python3 -B apps/android/tools/roadmap/a1_callers.py --all-imports --manifest ZIP --source SHA --tree TREE --run-id RUN --out /tmp/a1.json` pada checkout yang diuji. Baca sumber Vue pada oracle `3f19afa12a51723886f3807238986538edc23b91` melalui `--checkout DIREKTORI` bila checkout aktif berbeda. Relasi literal dari 233 berkas menjangkau 705 titik unik di 85 kandidat, termasuk 338 titik di luar dua tingkat pertama. Simpan seluruh pemanggil langsung, telusuri setiap alur dan periksa modul perantara, slot serta pemanggilan dinamis secara manual. Angka ini tidak menyatakan jumlah fungsi atau kelulusan.

| Rute | Tindakan yang masih perlu dibuktikan |
| --- | --- |
| R002–004 | Uji pergantian periode gaji, rentang kustom, tata letak widget, persistensi dan hak grup. #240 menguji pembatalan akses rumah tangga dan penyesuaian bersamaan dengan pengeluaran. |
| R037–038 | Uji proses mati di HP, operasi lampiran, koreksi utuh pembayaran dua rekening, kelompok di luar cakupan Sampah dan referensi lintas izin. |
| R048/R050 | Urutan, ikon, hierarki, pemindahan referensi anggaran dan aturan, jadwal, pemicu, riwayat serta notifikasi. |
| R052/R054 | Benturan dua tujuan gabung diuji pada #240. Periksa pembatalan, operasi massal, otomasi, lokasi, logo, riwayat berbagai pembayaran dan perubahan izin. |

**Diagnosis** · [#241](https://github.com/man612/Kasana/actions/runs/50721341954) gagal kompilasi sebelum pengujian. Pisahkan dua perbandingan navigasi periode Kotlin. Wajib ulangi FULL dan Profile untuk revisi berikutnya.

**Perbandingan** · [#239](https://github.com/man612/Kasana/actions/runs/50716308356) di `e98f1a7` lulus host dalam 607 detik, 918 tes, 197 backend dan 8 kapasitas. Profile gagal pada tiga pembacaan StateFlow. #240 mengamati status saat aplikasi aktif. Tinjau bukti masing-masing run secara terpisah.

**Dependensi** · A2 editor dan rincian, B1 sesi, B2 hak akses. Ulangi alur buku lokal Rp125.000 → Rp112.500 → buka ulang → sampah Rp125.000 → pulih Rp112.500 dan perjalanan server dua pengguna. Periksa X1, Back, IME, rotasi, TalkBack dan gerak minimal. Belum ada kandidat dengan bukti lengkap untuk CP4. Penerimaan tetap per rute.

**Otorisasi 21 Des** · Khusus push lab, simpan hanya ZIP distribusi Gradle terverifikasi dan dependensi. Sesudah FULL pada SHA yang sama, job terpisah boleh menghasilkan Profile offline sintetis `id.lajur.lab.profile.sample` dengan versi nomor run, kunci sekali pakai dan artefak publik satu hari. Instalasi baru saja. Jangan hapus atau timpa buku yang ada. Staging `id.lajur.lab.staging` terpisah dan nonaktif tanpa origin HTTPS sintetis dari pemilik. Tanpa deploy atau distribusi staging.

**BLOCKED** · Uji fisik Moto G45, origin staging dan review independen. Periksa kegagalan Vue terpisah. Jangan menyentuh produksi, data asli, kunci tetap atau paket lama.

**Lanjut dari akar repo** · `git diff --stat de20642 HEAD`, lalu `python3 -B apps/android/tools/roadmap/check.py --batch A1`. Verifikasi ZIP dari SHA yang sama memakai tambahan `--manifest ZIP --source SHA --tree TREE --run-id RUN` sebelum menyiapkan bukti reviewer.


</details>

<details>
<summary>Checkpoint pemulihan sebelum protokol penutupan</summary>

**Tujuan pemilik** · Bisa membuka Lajur. di HP, membuat buku, mencatat uang, menutup aplikasi dan membuka kembali dengan saldo yang benar. Prioritaskan aplikasi Android. Jadwal toko terpisah. Gunakan data rekaan saja. Belum ada bukti instalasi, sesi produksi atau sinkronisasi HP untuk revisi ini.

**Mulai dari sini setiap berganti sesi atau akun** · Cabang `lab/lajur-android-motion-integration-20261216`. Cocokkan HEAD dengan [Actions](https://github.com/man612/Kasana/actions/workflows/android-motion-integration-preview.yml?query=branch%3Alab%2Flajur-android-motion-integration-20261216). Jalankan `python3 -B apps/android/tools/roadmap/check.py --batch A1`. Periksa kegagalan terbaru dulu, lalu [sisa sembilan layar](#a1--pemeriksaan-per-rute). Mandat pemilik 20 Desember menggantikan urutan serial. A1 prioritas, dependensi lintas paket boleh langsung dikerjakan. Syarat CP2–4 tetap berlaku per rute. Angka nol penerimaan penuh tidak menghapus kode yang sudah berjalan.

**21 Des · R002–004 dan R037–038** · Draf yang dipulihkan sudah masuk di [e26318e](https://github.com/man612/Kasana/commit/e26318e1e2aca188c1b01d72f28668727b166e0d). Gunakan HEAD aktual. `BookWorkspace` mengelola navigasi, `BookPresentation` menampilkan baris rekening, jurnal dan rincian. Perintah lokal tetap milik buku perangkat. Perintah server memakai sesi pemilik, saldo yang ditinjau dan versi baris. Bila bukti belum ditemukan, penyelesaian mengunci ID perintah sebelum menyatakan tidak tercatat. Jangan mengirim ulang transaksi. Transfer memakai bukti dua sisi tersendiri.

**Bukti acuan** · [#230](https://github.com/man612/Kasana/actions/runs/50677241114) pada `2fce7a5` lulus 845 tes aplikasi dan 63 tes bersama. Arsip berisi 579 PNG dan 581 checksum. Angka tersebut hanya untuk acuan itu. Perubahan berikutnya perlu bukti dari HEAD sendiri.

**Pemeriksaan tipe** · [#233](https://github.com/man612/Kasana/actions/runs/50680430875) sudah melewati tipe backend. Vue lama gagal pada `immediate-section-transition.vue` baris 24 dan `subscriptions-overview.vue` baris 414. Keduanya sudah tercatat sebelum pemulihan. Jangan ubah Vue dalam mandat Android. `LAJUR_LEGACY_WEB_TYPE_ERRORS` di atas nol berarti pemeriksaan web tetap gagal walaupun host Android lulus. Periksa hasil web dan rilis secara terpisah.

**21 Des · [#234](https://github.com/man612/Kasana/actions/runs/50681471230)** · Gradle berhasil, 44 tes transaksi dan 8 kapasitas lulus, enam kesalahan tipe Vue lama tetap ada. Arsip PNG melewati 32.000.000 byte. Kolektor berikutnya hanya mengompresi ulang IDAT jika perlu, memeriksa byte hasil dekompresi dan mempertahankan hash sumber serta seluruh skenario. Verifikasi ZIP milik HEAD sebelum memakai bukti.

**Uji kandidat** · Cocokkan sumber, pohon Git dan nomor run dengan ZIP. Periksa empat tangkapan `server-connected-*` (rekening, detail, pilihan, hasil belum pasti), kehilangan balasan, putus sebelum kirim, dua penulis, pemulihan di luar halaman, serta saldo saat berpindah tab. Log `LAJUR_METRIC` memuat jumlah baris, mode (0 lama, 1 bertahap), permintaan, mikrodetik, byte alokasi utas dan panjang respons ASCII sintetis. `LAJUR_BACKEND` memisahkan jumlah tes transaksi dari tes kapasitas pendaftaran. Setelah pemanasan, ambil median lima pembacaan baru per mode dengan urutan bergantian. Waktu dan alokasi utas host ini tidak mengukur kecepatan atau puncak RAM HP. Rute tetap parsial sampai pemeriksaan CP2–4 independen. Cek terpisah perubahan hak berbagi, penambahan label massal, mutasi rekening, pemulihan transfer setelah proses mati, aksesibilitas dan instalasi perangkat.

</details>

| Yang bisa dipakai ulang | Yang perlu dituntaskan |
| --- | --- |
| **Di HP** · [Mulai buku](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/BookPanels.kt) → [sesi](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/Session.kt) → [simpan lokal](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/DeviceBook.kt). | Uji pemasangan bersih pada jalur lab yang disetujui. Buku tersimpan harus bisa dibuka setelah proses berhenti. Buku sementara tidak boleh muncul kembali. |
| **Di server uji** · Android sudah berbicara dengan layanan rekening, transaksi, kategori, label dan penerima melalui pengujian. Lihat [pemasangan rute backend](../../../packages/backend/src/setup-routes.ts). | Pertahankan kontrak web. Uji pergantian pemilik, data usang dan kehilangan balasan. Pisahkan pembuktian di komputer dari sambungan HP. |
| **Penghubung** · Layar terhubung, pembaca data dan klien pengujian sudah ada. [Manifest](../../../apps/android/app/src/main/AndroidManifest.xml) menghapus izin internet, [konfigurasi](../../../apps/android/app/build.gradle.kts) menonaktifkan release. | Pertahankan lab offline. Transport terpisah di [HttpBookChannel](../../../apps/android/app/src/connected/kotlin/id/lajur/lab/HttpBookChannel.kt) hanya dikompilasi pada tes. Konfirmasi tujuan HTTPS, origin, cookie dan identitas perangkat sebelum memasang varian staging. Gunakan satu jalur sesi dan data untuk semua layar. Jangan memasukkan alamat loopback, data contoh atau kredensial tes ke produk. |

### Urutan kerja dan bukti

| Sasaran WIB | Hasil yang bisa dilihat | Bila belum lolos |
| --- | --- | --- |
| 20–21 Des | A1 · Satu alur lokal. Saldo awal Rp125.000, belanja Rp12.500, tutup paksa setelah tersimpan, buka lagi Rp112.500, hapus Rp125.000, pulihkan Rp112.500. Pastikan tidak ada pemasukan palsu. | Catat langkah gagal dan perbaiki pada alur yang sama. Pisahkan hasil komputer, APK dan HP. |
| 22–24 Des | A1 · R037/R038. Dua sesi membaca transaksi, satu mengoreksi lalu memulihkan, sesi lama tidak bisa menimpa atau menghapus permanen. Uji putus balasan dan buka ulang pemulihan transfer. | Jika dua permintaan benar-benar bersamaan, cek dukungan versi di server. Baca ulang sebelum menulis saja belum menjamin operasi serentak aman. |
| 25–27 Des | A1 · Rekening dan beranda R002–004 lalu direktori R048/R050/R052/R054. Pakai ulang satu buku dan pembanding untuk setiap hasil. Periksa dialog, izin, rotasi, data tertaut, kegagalan dan aksesibilitas per baris. | Tutup per rute dengan bukti lengkap, tinjau independen. Perbaiki dependensi tanpa menunggu paket penuh. |
| 28–30 Des | Ulangi pengujian instalasi, mulai dingin, penyimpanan, HP lambat, teks besar dan pemulihan. Ulangi juga sesi B1 dan hak akses B2 sejak integrasi pertama. | Bila izin, perangkat atau server uji belum ada, tandai hal itu secara eksplisit. Kerjakan syarat lain yang dapat diuji. |
| 31 Des | Laporkan tiga hasil secara terpisah — berkas yang dapat dipasang, alur yang terbukti di HP, sambungan server yang terbukti. Sertakan SHA, versi, bukti, dan kegagalan tersisa. | Tanpa artefak terverifikasi jangan sebut siap pasang. Tanpa HP jangan sebut siap dipakai. Tanpa CP6 jangan terbitkan atau gunakan data keuangan nyata. |

Tanggal adalah sasaran kerja. Seluruh 80 rute tetap tercatat. Tidak ada pengurangan cakupan atau janji selesai berdasarkan tanggal. Mulai dari data, nominal, sesi, transport dan pemulihan → A1/A2 dengan B1/B2 terkait → A3/A4 → A5/B3 → B4 dan sisa B1/B2 → verifikasi kumulatif serta perangkat → persetujuan rilis. Sertakan S dan X1 saat mengubah perilaku. Hindari putaran terpisah untuk kosmetik status. Satu perubahan utuh menyertakan kode, kasus gagal dan pembaruan catatan. Saat CI berjalan, periksa kontrak dan kasus berikutnya dari A1 tanpa menimpa revisi yang diuji.

**Bukti acuan sebelum pemulihan** · [266e3e6](https://github.com/man612/Kasana/commit/266e3e657f2736f9537688f58768c2442df3c8d6) · [run 228](https://github.com/man612/Kasana/actions/runs/50628765864) · 841 tes aplikasi dan 63 tes modul bersama lulus di komputer. 579 PNG, 581 checksum. Tanpa APK atau bukti HP. Bukti ini tidak mencakup perubahan berikutnya.

**Validasi kandidat HEAD** · Periksa seluruh kasus wajib dari checker. Ulangi uji dua penulis dengan versi transaksi, bukti perintah, rollback dan pembacaan saldo setelah commit. Periksa rotasi, pergantian hari dan perbedaan saldo dengan arus bersih.

**Penerimaan internal** · Usulan terpisah yang memerlukan persetujuan pemilik. Satu eksekusi manual pada SHA lab hijau, satu paket offline untuk Moto G45 5G, runner standar, data buatan, akses hasil terbatas. Verifikasi lint, Profile, manifest tanpa internet, nama paket, versi, sidik jari penanda tangan, checksum dan pemeriksa pemasangan sebelum pengiriman. Hentikan bila identitas berbeda. Uji pasang dan pembaruan di tempat, tutup proses setelah tersimpan, buka lagi, ketik, rotasi dan ukur animasi. Jangan menghapus aplikasi berdata. Preview tetap tanpa APK. **Penerimaan publik** memerlukan seluruh rute, X1, S, perangkat, keamanan, privasi, kesiapan operasi dan persetujuan pemilik.

### Keputusan rilis dan penggunaan ulang

| Kelas | Cakupan, dampak dan syarat |
| --- | --- |
| RELEASE REQUIRED | Semua fungsi aktif, hak, nominal, penyimpanan, sesi, animasi, aksesibilitas, performa, X1/S, instalasi dan pembaruan aman. Uji ulang interaksi yang mengubah uang meskipun komponen bersama sudah lulus. |
| RELEASE REQUIRED | [#49](https://github.com/man612/Kasana/issues/49) dan [pemeriksaan peluncuran](../../security/2026-11-17-public-clean-bootstrap-gates.md) · buktikan basis data baru, HTTPS, origin, email, pemulihan akun, pembatasan trafik, isolasi, privasi, hapus akun, pemulihan operasional terenkripsi, monitoring dan respons insiden. Pastikan lisensi AGPL, asal logo, penandatangan, verifikasi pengembang dan ketentuan kanal. Pengujian server sementara tidak mengizinkan pendaftaran publik. |
| REUSE / EQUIVALENT EVIDENCE | [#51](https://github.com/man612/Kasana/issues/51) · ulangi delapan kasus PostgreSQL bawaan pada salinan template kosong di luar kedua buku uji. Periksa 5 dari 40 pendaftaran bersamaan, batas nol, rollback dan kebijakan akun. Hasil itu hanya berlaku bagi pemicu database, belum membuktikan semua akses HTTP di infrastruktur tujuan. |
| REUSE / EQUIVALENT EVIDENCE | `python3 -B apps/android/tools/roadmap/check.py --x1` mengelompokkan usulan kontrak 1.364 titik. Tambahkan filter seperti `DesktopOnlyTooltip` atau nama berkas. Pertahankan informasi lewat label dan semantik. Uji contoh hanya menunjuk pola. Periksa pemanggil, efek, batal, kesalahan, izin dan pembaca layar per titik. 18 berkas tanpa titik tetap manual. |
| POST-RELEASE | Distribusi iOS dan ekspansi desktop tidak mengubah Android. Risiko perbedaan platform ditangani saat masing-masing punya mandat, perangkat dan peninjau. Pertahankan kontrak bersama. |
| POST-RELEASE | Eksperimen material di luar D039/D040, optimasi tambahan, perluasan matriks HP, refactor besar dan pergantian dependensi nonkritis bisa menambah regresi. Tunda hanya bila target kualitas, performa, keamanan dan perangkat wajib sudah terbukti. Buka kembali bila pengukuran atau pemeliharaan membutuhkannya. |
| POST-RELEASE | Hindari duplikasi galeri, video dan laporan selama bukti primer masih bisa diperiksa. Arsipkan hasil minimum sebelum artefak kedaluwarsa. Buat ulang media bila dibutuhkan peninjau. |
| NOT APPLICABLE | Port tampilan ke Vue dan hover desktop tidak diperlukan untuk Android. Fungsi, informasi dan aksesibilitas setara tetap wajib. [#45](https://github.com/man612/Kasana/issues/45) hanya tidak berlaku bila target benar-benar baru dan kosong. Bila ada data, hentikan peluncuran dan buktikan migrasi tanpa reset. |
| OWNER_SCOPE_REMOVED | Cadangan produk lama dan lima penyedia bank yang dicabut tetap di luar cakupan. Lunch Flow nonaktif. Impor, ekspor, undo, refund dan pemulihan operasional server tetap wajib. Tidak ada PASS otomatis. |

**Siklus cepat** · Saat diagnosis, jalankan pemeriksa Python, `bash -n apps/android/tools/isolated-api.sh` dan di lingkungan Android yang siap jalankan `./gradlew :app:testLabDebugUnitTest --tests '*LocalBookTest' --tests '*TransferRecoveryTest' --tests '*ServerAccessTest' --tests '*ServerCashTest'` dari `apps/android`. Kasus basis data hanya sah pada runner lab resmi. Jangan memalsukan variabel runner. Tetap jalankan seluruh pengujian cabang pada kandidat gabungan. Gunakan dua pekerja hanya di runner yang ditentukan. Pertahankan cache baca saja dan jangan salin hasil tes, cookie atau basis data.

**Bukti sebelum perubahan ini** · [0038feb](https://github.com/man612/Kasana/commit/0038feb141526d521cfcfa064f94cdca2c4c765d) · [50598717963](https://github.com/man612/Kasana/actions/runs/50598717963) · 824 Android + 63 bersama, 581 berkas diperiksa, 24 kasus wajib saat itu, tanpa APK atau HP. A1 mencakup 9 alur dan 0/9 diterima penuh pada acuan tersebut. Transfer Rp5.000 menghasilkan dua mutasi dari satu pengiriman. Saldo akhir sesudah pengembalian dan pembagian kategori Rp33.500.

<details>
<summary>Riwayat pengujian sebelum checkpoint ini</summary>

| Kode | Bukti | Cakupan pada saat pengujian |
| --- | --- | --- |
| 193279b | [884 tes](https://github.com/man612/Kasana/actions/runs/50595831307) | Grup, proyeksi, pengingat label, jumlah transaksi kategori |
| 92ade99 | [878 tes](https://github.com/man612/Kasana/actions/runs/50594890961) | Formulir rencana, filter dan pengelolaan penerima |
| 76572e2 | [871 tes](https://github.com/man612/Kasana/actions/runs/50593976902) | Dompet digital, koreksi saldo awal, penggabungan penerima, pengalihan kategori dan pemulihan |
| a79a10e | [861 tes](https://github.com/man612/Kasana/actions/runs/50588487728) | Acuan sebelum perluasan A1 |

</details>

[Posisi dan paket](#posisi-menurut-inventaris) · [Cara memperbarui](#cara-memperbarui) · [Inventaris rute](route-reconstruction.json) · [Mandat native](EXECUTION-MANDATE.md) · [Prioritas repositori](../../MAINTENANCE-PRIORITIES.md) · [Syarat keluar](../../MAINTENANCE-EXIT-REGISTER.md)

Cabang kerja Android ini `lab/lajur-android-motion-integration-20261216`. Bagian di atas arsip adalah panduan kerja cabang ini. Inventaris menentukan status resmi tiap rute. Tugas di bawah menerjemahkan mandat G-N0 sampai G-N8 tanpa mengubah syaratnya. Jalur iOS, keputusan desain pemilik dan kesiapan seluruh repositori dinilai terpisah.

## A1 · Pemeriksaan per rute

**Cara membaca** · Kolom tengah merujuk ke kode dan skenario yang harus dijalankan ulang pada SHA aktif. Tanda lulus satu skenario tidak meluluskan seluruh rute. Periksa [alur antarmuka](../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/IsolatedBookTest.kt), [kas](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/ServerCash.kt), [direktori](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/ServerCatalog.kt), [pengujian kontrak](../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/BookContractTest.kt) dan [pemeriksaan PostgreSQL](../../../apps/android/tools/isolated-auth.ts).

| Rute | Pemeriksaan yang dapat diulang | Periksa sebelum menutup rute |
| --- | --- | --- |
| R002 Beranda | Bandingkan saldo dengan rekening dan jurnal. Buat rencana Rp7.500 lewat formulir, tolak tanggal tidak sah, pertahankan draf dan batalkan pratinjau. Simpan lalu buka detail esok hari tanpa mengubah saldo. Uji batas hari 0 dan 6 di zona lokal. | Pengaturan arus, rencana, mutasi dan rekening aktif berlaku selama sesi. Periksa tata letak dan persistensi lintas sesi. |
| R003 Rekening | Buat kas, ubah nama, arsipkan dan aktifkan lagi. Buat dompet digital, pilih QRIS, cocokkan saldo sebelum dan sesudah pengelompokan. Buat grup, ubah nama, masukkan dan keluarkan dompet, hapus grup kosong. | Sebelas jenis manual menambah Rp1.155. Periksa grup, penerima berbagi langsung dan rumah tangga, pencabutan hak serta penulisan terbatas. |
| R004 Rincian | Koreksi saldo awal dompet dari Rp1.000 ke nol tanpa transaksi baru. Sesuaikan saldo berjalan ke Rp2.500 lalu ke nol. Periksa dua penyesuaian, tanpa mengubah saldo awal. Bandingkan saldo awal kas Rp45.000, akhir Rp28.500 dan empat mutasi (−Rp16.500). Filter transfer menampilkan −Rp5.000, saldo tetap. Perkiraan 30 hari Rp21.000 setelah rencana Rp7.500. Tolak pembacaan rekening oleh pengguna kedua. | Cocokkan histori berbagai jenis rekening dan perubahan hak selama koreksi setelah pengujian konflik dua penulis. |
| R037 Jurnal | Filter tanggal, rekening, penerima, metode, kategori dan label. Minta konfirmasi sebelum membuang draf, koreksi transfer Rp5.000 → Rp6.000 → Rp5.000, periksa dua sisi. Hilangkan balasan setelah server menyimpan transfer. Periksa jurnal dalam mode baca, lalu baca bukti tanpa pengiriman kedua. Uji pengeluaran dua rekening Rp70 + Rp30, putar layar, hilangkan balasan dan periksa saldo Rp30 dan Rp71. TransferRecoveryTest membuat objek baru dari penanda lokal dan mengecek ID kedua sisi. | Pemulihan setelah proses mati, operasi lampiran, koreksi seluruh pembayaran gabungan dan perubahan bersamaan. |
| R038 Sampah | Batalkan, pulihkan ID tunggal dan kelompok, tolak pemulihan ulang dari daftar lama. Bandingkan semua baris setelah memulihkan transfer, pecahan dan refund. | Kedaluwarsa saat aplikasi berhenti, semua kaitan lintas modul dan konflik selama permintaan. |
| R048 Kategori | Cegah nama ganda, siklus dan induk terlalu dalam. Baca jumlah transaksi saat meninjau dan baca ulang sebelum mengalihkan transaksi ke kategori pengganti. | Periksa urutan, ikon serta dampak pada aturan dan anggaran. |
| R050 Label | Simpan warna, ikon dan deskripsi, cegah duplikat, lepas label tanpa menghapus transaksi. Terapkan lagi dari penerima dan cek tabel relasi. Buat pengingat nonaktif, ubah batas, batalkan lalu konfirmasi penghapusan. | Pelepasan label setelah balasan hilang dan waktu pemicu sudah diuji. Periksa notifikasi dan riwayat seluruh tipe transaksi. |
| R052 Kelola penerima | Tambah alias, batalkan lalu setujui penggabungan. Periksa transaksi dan alias pindah, ID asal hilang. Hapus beberapa penerima uji, abaikan nama lalu izinkan kembali tanpa memaksa penghapusan. | Uji Back dan pembatalan pada konfirmasi, mode massal saat ada penerima baru dan dampak pada otomasi. |
| R054 Rincian penerima | Atur lokasi manual dan kategori mode saran. Cocokkan laporan server, kategori teratas dan mutasi setelah koreksi. Tolak ID pengguna lain. Direktori melanjutkan setelah 50 nama. | Rincian lintas tipe pembayaran, logo selain inisial dan hak yang berubah saat dibuka. |

**Urutan pemeriksaan untuk AI berikutnya** · Utamakan fondasi A1 dan dependensi terkait. Lihat [hasil pengujian cabang](https://github.com/man612/Kasana/actions/workflows/android-motion-integration-preview.yml?query=branch%3Alab%2Flajur-android-motion-integration-20261216). Cocokkan SHA lengkap sebelum menyebut suatu hasil berlaku. Jika pengujian gagal, baca nama tahap di XML IsolatedBookTest dari arsip diagnostik, perbaiki penyebabnya dan ulangi pengujian cabang. Jangan mengubah nilai harapan agar tes lulus. Jika lulus, unduh bukti dan jalankan perintah berikut dari akar repositori. Periksa setiap baris tabel sebelum mengubah inventaris.

```sh
python3 -B -m unittest discover -s apps/android/tools/roadmap
python3 -B apps/android/tools/roadmap/check.py --batch A1
python3 -B apps/android/tools/roadmap/check.py --batch A1 --manifest "$ARSIP_BUKTI" --source "$(git rev-parse HEAD)"
```

Isi `ARSIP_BUKTI` dengan jalur ZIP hasil pengujian dan pastikan cabang lokal sudah sama dengan GitHub. Kombinasi `--batch A1 --manifest` memeriksa keberadaan tes khusus A1 dan menolak arsip yang kehilangan salah satunya. Jumlah rute yang diterima tetap dihitung dari inventaris beserta bukti masing-masing.

Gunakan [filter waktu](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/BookDates.kt), [kelola penerima](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/PayeeManagement.kt), [kasus batas](../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/BookProjectionTest.kt) dan [tes bukti transfer](../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/TransferRecoveryTest.kt). Rincian penerima menampilkan statistik server sesuai cakupan laporan, terpisah dari mutasi rekening IDR yang didukung. Selisih hasil filter tidak menggantikan saldo rekening. Data uji tidak boleh disamakan dengan data produksi.

**Pemeriksaan tambahan A1** · [Grup](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/BookGroups.kt) menyertakan rekening yang diarsipkan saat membaca keanggotaan. Tampilan saldo hanya menjumlahkan rekening IDR aktif yang didukung. [Pengingat label](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/LabelRules.kt) menggunakan pengaturan layanan. Pengujian membuat aturan nonaktif dan tidak mengirim notifikasi. [Kasus batas](../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/BookDirectoryRulesTest.kt) mencakup siklus grup, keanggotaan ganda, data usang, batas nominal dan tanggal serta proyeksi saldo penutupan harian.

**Validasi angka pada kode terkini** · Pastikan dua pengguna tetap terpisah. Dalam basis data uji kedua, akun pemilik memiliki lima baris mutasi biasa (termasuk dua sisi transfer), dua penyesuaian dompet yang saling meniadakan dan satu rencana. Akun pengguna kedua tidak menerima mutasi pemilik. Saldo akhir kas Rp28.500 ditambah dompet Rp5.000 menghasilkan Rp33.500. [Uji penyesuaian](../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/AccountAdjustmentTest.kt) menolak tanggal mendatang, daftar terpotong, nilai yang sama dan saldo usang. [Transport pengujian](../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/LoopbackLogin.kt) membuang balasan setelah layanan menerima perintah dan menahan pembacaan bukti pertama. Pastikan hanya satu pengiriman. Pengujian ini memakai loopback. Uji putus jaringan pada perangkat tetap terpisah.

**Batas pemulihan transfer** · Pilihan simpan bukti hanya menyimpan ID acak per sumber di direktori tanpa cadangan, tanpa nominal, catatan atau sesi. Saat dibuka ulang, cocokkan bukti server dengan dua mutasi, tanpa mengirim perintah lagi. Jika belum cocok, transfer dari rekening tersebut tetap tertahan. Uji pembuatan ulang objek belum membuktikan penghentian proses Android sesungguhnya. Jangan menghapus penanda untuk memaksa percobaan kedua.

**Status masuk sesi** · Baca angka CP2–4 dari perintah pemeriksa, kemudian buka A1 pada SHA terbaru. Jangan menggunakan arsip G-N5 atau angka cakupan sebagai tanda selesai. Setelah bukti terbaru cocok, periksa kolom kanan per rute. Prioritaskan sisa tindakan pengguna dan pengujian kegagalan. Catat cabang, SHA, hasil, batasan dan peninjau pada setiap bukti. Jika belum ada peninjau independen, pertahankan status parsial.

**Pemisahan tanggung jawab** · A1 harus menjaga nominal dan hak yang dipakai layar A1. Pengaturan kurs dan undangan memiliki rute sendiri di B2. Uji B2 bersama A1 bila hak akses memengaruhi hasil. Periksa fungsi acuan dan semua dialog yang dipanggil dari rute terkait. Tinjau penerimaan per tindakan, jangan menandai satu berkas penuh hanya dari satu tes. Setelah pengujian, periksa `manifest.json`, SHA dan hasil baca database, lalu perbarui [inventaris](route-reconstruction.json) dan [bukti](../../../apps/android/tools/roadmap/receipts.json) hanya jika CP2–4 benar-benar terpenuhi. Angka 71 adalah konsekuensi sembilan kelulusan, bukan kuota.

## Arsip G-N5 · A1 dan B1 · acuan a79a10e

**Fokus kerja** · Ujian di bawah berjalan di komputer. Periksa [hasil cabang](https://github.com/man612/Kasana/actions/workflows/android-motion-integration-preview.yml?query=branch%3Alab%2Flajur-android-motion-integration-20261216) untuk SHA yang sedang ditinjau sebelum mengutip kelulusan. Tabel otomatis tetap menampilkan skenario lama sebagai pembanding. Status resmi tidak naik hanya karena satu alur berhasil.

[Pengujian Android](../../../apps/android/app/src/testLab/kotlin/id/lajur/lab/IsolatedBookTest.kt) menjalankan dua rangkaian berurutan pada basis data sementara berbeda. Rangkaian pertama tetap menggunakan identitas tiruan. [Rangkaian kedua](../../../apps/android/tools/isolated-auth.ts) menjalankan modul Better Auth di luar Jest dengan PostgreSQL, Redis, alamat loopback dan identitas sintetis. Tidak ada kredensial, izin jaringan, atau alamat produksi baru di APK. Antarmuka terhubung diaktifkan oleh penguji. Jalur ini belum membuktikan perangkat, penyimpanan sesi setelah proses berhenti, atau login produksi.

| Rute | Perubahan yang diuji | Syarat yang masih terbuka |
| --- | --- | --- |
| A1 · R002 R003 R004 | Buat, ubah nama, arsipkan, aktifkan lagi dan periksa saldo rekening aktif setelah masuk ulang. | Riwayat penuh lintas jenis akun, berbagi, mata uang lain, rencana dan komponen beranda. |
| A1 · R037 R038 | Koreksi nominal dan catatan, transfer IDR dengan pemeriksaan bukti, dua kategori, pengembalian sebagian, sampah dan pemulihan ID tunggal atau kelompok. | Konflik perubahan bersamaan di server, berkas lampiran, penyuntingan transaksi kompleks, pemulihan perintah setelah proses terhenti. |
| A1 · R048 R050 R052 R054 | Kelola direktori, induk kategori, label otomatis dan riwayat penerima. Cocokkan dengan jurnal setelah koreksi dan pemulihan. | Gabung penerima, alias, ubah label massal, pengalihan referensi saat menghapus kategori yang digunakan. |
| B1 · R079 R080 R081 R082 | Periksa metode, cabut sesi lain, ganti sandi, kosongkan buku saat akses dicabut dan verifikasi ulang identitas sebelum menghapus akun sekali pakai. | Penautan penyedia, pemilihan perangkat satu per satu dan peninjauan keamanan menyeluruh. |
| B1 · R087 R088 R092 | Pendaftaran terbatas, masuk, keluar, inisialisasi IDR sekali dan penolakan akses rekening lain. | Alur sambutan lengkap, pemulihan proses dan pemeriksaan konfigurasi layanan yang dituju. |
| B1 · R089 R090 R091 R093 R094 R096 | Tetap di luar alur autentikasi terhubung ini. | Verifikasi email, lupa dan atur ulang sandi, callback, persetujuan OAuth, pemulihan tautan tidak dikenal. |

**Pemeriksaan angka** · Rp45.000 dikurangi belanja yang dikoreksi menjadi Rp10.000 menghasilkan Rp35.000. Transfer Rp5.000 ke dompet kedua mempertahankan total. Pengembalian Rp2.500 dan belanja dua kategori Rp4.000 menghasilkan Rp28.500 dan Rp5.000. Cocokkan total Rp33.500 setelah login ulang, lima baris, tautan label, pecahan, refund dan nol sesi aktif setelah keluar. Buku kas mengambil 100 baris per permintaan hingga 10.000 baris dan membatasi tampilan ke mutasi yang didukung. Jangan menyimpulkan saldo dari jumlah baris itu.

**Riwayat perbaikan** · [Uji berikutnya](https://github.com/man612/Kasana/actions/runs/50587677585) berhasil melewati login, sesi, pemeriksaan pemilik dan koreksi. Server menolak transfer dengan HTTP 422. Android kini memakai nilai API `transfer_between_user_accounts` saat mengirim dan membaca mutasi. [Uji awal](https://github.com/man612/Kasana/actions/runs/50573343883) dan [diagnosis](https://github.com/man612/Kasana/actions/runs/50574219190) tertahan saat memuat model Sequelize. Jalankan skrip layanan terpisah dengan konfigurasi TypeScript backend agar dekorator model dikenali. Jangan mengubah pemetaan modul Jest atau menghilangkan tes lama untuk meloloskan hasil.

## Acuan sebelumnya · 4b1133f

- Acuan kode aplikasi [4b1133f](https://github.com/man612/Kasana/commit/4b1133f0bf5aa9f890508cdb476ce6d7fa673826) · [hasil 50566896731](https://github.com/man612/Kasana/actions/runs/50566896731). 786 tes aplikasi dan 63 tes bersama lulus, nol dilewati. Angka 837 terdahulu sudah tertinggal. SHA-256 arsip pratinjau `8bf0c5a4d154fd9d7fee8d280e232a9764705bed44edcb3510a31f238c10f730`.
- Dari 80 fungsi parsial pada acuan, 40 punya masing-masing satu tes perilaku lokal dan satu interaksi dengan pembuatan ulang layar di Robolectric. Bukti delapan rute yang menyentuh server merupakan bagian dari 40 itu. Masih ada 32 rute fokus di luar skenario server ini. Untuk 40 lainnya, pasangan bukti belum dipetakan. Jangan simpulkan fiturnya kosong.
- Perkembangan terakhir setelah pengujian lokal adalah integrasi direktori lalu kas. `IsolatedBookTest.authenticatedCatalogRoundTrip` memakai HTTP, PostgreSQL dan Redis sementara, identitas tiruan dan transport khusus tes. Saldo IDR yang diharapkan berturut-turut 100.000 → 87.500 → 117.500 → 130.000 → 117.500. Periksa ID yang sama setelah pemulihan, tanpa duplikasi, lalu isolasi pengguna kedua. R054 belum masuk skenario ini.
- Tampilan kas terhubung terbatas pada rekening aktif milik sendiri dalam IDR dan transaksi sederhana. Masih perlu alur dari layar utama, riwayat lengkap, transfer, konflik, sesi sungguhan dan kegagalan jaringan. APK kandidat, login produksi dan perangkat fisik belum dibuktikan oleh proses ini.

## Cara mempercepat tanpa mengulang

- **F0** · Untuk satu revisi, periksa satu kali SHA, [lingkungan](ENVIRONMENT.md), hasil CI dan status inventaris. Bukti lama untuk pembanding saja. Pisahkan kegagalan kompilasi, pengujian dan pembuatan berkas.
- **F1** · Satu sumber per buku. Pertahankan nominal bulat, waktu lokal, identitas pemilik, izin, status simpan dan pencegahan kirim ulang. Jika respons hilang, periksa bukti sebelum mengirim lagi. Ketika sumber berubah, jangan gabungkan buku HP dan server secara otomatis.
- **X2** · Ikuti [jalur uji dan pemasangan](DISTRIBUTION-UPDATE.md). APK uji sekali pakai berbeda dari kandidat yang bisa diperbarui. Jangan mencopot aplikasi berisi data demi memasang versi bertanda tangan berbeda.
- **Acuan teknik** · [Now in Android](https://github.com/android/nowinandroid) memisahkan demo dan server. [Architecture Samples](https://github.com/android/architecture-samples) memisahkan sumber uji dan produk. Terapkan pemisahan pada sumber data, gunakan ulang layar dan aturan yang ada. Jangan menyalin seluruh arsitektur.

## Arti checkpoint

| Tahap | Kapan lulus | Bukti yang masih dibutuhkan |
| --- | --- | --- |
| CP1 · Navigasi | Alamat, pengalihan, akses dan kembali sesuai referensi. | 96 alamat terpetakan. 16 khusus struktur meliputi tujuh pengalihan, lima induk tab, dua indeks adaptif dan dua tata letak. Ulangi S saat alur berubah. |
| CP2 · Fungsi | Semua tindakan yang berlaku, dialog, validasi, hasil, batal, kosong, memuat, gagal, rotasi dan pemulihan teruji. | G-N3/4 dan [kesetaraan fungsi](FEATURE-PARITY.md). Satu tes lokal dan satu interaksi hanya bukti awal. |
| CP3 · Data | Antarmuka normal → layanan terisolasi → basis data → muat ulang. Cocokkan catatan, nominal dan kepemilikan. | G-N5. Uji jaringan putus, balasan terlambat, konflik versi dan kirim ulang. Untuk fungsi lokal murni, dokumentasikan alasan, kebenaran hasil dan ketiadaan perubahan server. |
| CP4 · Ketahanan | Bukti CP2–3 ditinjau, termasuk kehilangan proses, akses lintas buku, sesi, penyimpanan, log dan kegagalan sebagian. | [Model ancaman](SECURITY-THREAT-MODEL.md) dan pemeriksaan independen. Hanya ubah status fungsi setelah seluruh syarat rute terpenuhi. |
| CP5 · HP | Berkas uji yang sama pada perangkat tercatat. Ukur mulai dingin, gulir, animasi, memori, input, mode hemat gerak, teks besar, TalkBack dan rotasi. | G-N2 dan [G-N6](PERFORMANCE-REPORT.md). Simpan model, versi OS, kondisi, frekuensi, jejak dan hasil ulang. Sertakan instalasi dan [pembaruan G-N7](DISTRIBUTION-UPDATE.md) pada jalur yang diizinkan. |
| CP6 · Rilis | Semua pemeriksaan sebelumnya, audit keamanan konfigurasi tujuan, privasi, identitas dan tanda tangan, pemulihan, materi toko serta keputusan pemilik. | G-N8. Tinjau kembali persyaratan Play yang berlaku saat pengajuan. Persetujuan pemilik dan publikasi merupakan keputusan terpisah. |

**X1 di luar rute** · [237 berkas kandidat](overlay-source-inventory.json) dari 970 berkas Vue dan [1.364 titik sumber](overlay-action-candidates.json). Satu dialog bisa muncul pada banyak titik. Cari pula pemanggil dinamis dan berkas tanpa titik. Mulai dari editor transaksi, lampiran, pecahan, transfer, refund dan tindakan massal. Lanjutkan per paket, lalu periksa tindakan lintas layar seperti tautan, izin, papan ketik dan aksesibilitas. Catat ID titik, pemicu, paket, hasil dan bukti. Jelaskan titik yang berbagi tindakan yang sama. Jangan menganggap titik yang belum dipetakan sudah lulus.

**Batas produk** · Ikuti [kebijakan data](../../PRE-RELEASE-DATA-POLICY.md). Pemulihan cadangan lama dan lima penyedia bank yang dicabut tetap OWNER_SCOPE_REMOVED. Lunch Flow tetap nonaktif. Pertahankan impor, ekspor, pembatalan, refund dan isolasi pengguna. Jangan gunakan basis data nyata atau bersama. Jangan menyatakan kepatuhan keamanan berdasarkan daftar ini.

## Cara memperbarui

Jalankan dari akar repositori dengan Python 3. Pemeriksa ini pendamping manual untuk inventaris resmi. Perintah terakhir memang harus menolak kandidat selama syarat belum terpenuhi.

```sh
python3 apps/android/tools/roadmap/check.py --batch A1
python3 -B -m unittest discover -s apps/android/tools/roadmap
python3 apps/android/tools/roadmap/check.py --manifest "$PREVIEW_ZIP" --source "$SOURCE_SHA"
python3 apps/android/tools/roadmap/check.py --write
python3 apps/android/tools/roadmap/check.py
python3 scripts/lab/native/check-route-reconstruction.py --require-complete
```

1. Ambil SHA lengkap dan arsip dari proses GitHub yang sama. Cocokkan SHA-256 unduhan dengan nilai GitHub sebelum memakai arsip baru. Arsip sementara kedaluwarsa setelah satu hari. Pemeriksaan nama metode tidak membuktikan seluruh alur. Simpan ringkasan hasil tanpa data pribadi.
2. [Rute](../../../apps/android/tools/roadmap/routes.csv) mengikat ID tetap ke alamat. [Paket](../../../apps/android/tools/roadmap/batches.csv) menentukan dependensi, contoh titik mulai dan hasil bersama. Telusuri berkas Kotlin di `apps/android/app/src/lab/kotlin/id/lajur/lab` dan layanan di `packages/backend/src/services`. Contoh penerimaan di bawah adalah target uji. Cocokkan perilaku lengkap dengan komponen web yang ditunjuk inventaris dan keputusan produk.
3. Perbarui implementasi dan pasangan bukti pada inventaris. Setelah seluruh bukti CP2–4 tersedia, masukkan satu entri di [bukti penutupan](../../../apps/android/tools/roadmap/receipts.json) dengan kunci ID rute dan bidang `path`, `sha` penuh, `run` berupa URL GitHub Actions, `behavior`, `integration`, `failure`, `actions` dan `review`. Cantumkan kasus, hasil terukur, lokasi bukti dan peninjau. Bersamaan dengan itu ubah status resmi menjadi `verified`. Jika regresi, kembalikan ke `partial` dan keluarkan bukti aktif yang tidak berlaku. Riwayat tetap ada di Git.
4. Bangun ulang tabel dengan `--write`. Pemeriksa memeriksa struktur catatan dan kecocokan inventaris. Peninjau harus membuktikan isi, cakupan dan hubungan SHA dengan hasil uji. Catat hambatan terbuka, perubahan hitungan dan satu langkah berikutnya sebelum berganti sesi. Dilarang mengubah tanda verifikasi perangkat atau tindakan tanpa bukti.

## Acuan dan riwayat

- [START-HERE](START-HERE.md) dan [pratinjau Compose](COMPOSE-RECONSTRUCTION-PREVIEW.md) menjelaskan cabang pendahulu. [Pemeriksaan 16 Desember](RECONSTRUCTION-GATE-2026-12-16.md) merekam angka 87 dan 9 saat itu. [Kandidat gerak](MOTION-INTEGRATION-CANDIDATE.md) mencatat eksperimen APK lama. Gunakan [alur GitHub cabang ini](../../../.github/workflows/android-motion-integration-preview.yml) untuk mengetahui apa yang dibangun sekarang.
- Dasar pemisahan bukti mengikuti [tingkat pengujian Android](https://developer.android.com/training/testing/fundamentals/strategies), [aksesibilitas Compose](https://developer.android.com/develop/ui/compose/accessibility/testing), [pengukuran performa](https://developer.android.com/topic/performance/benchmarking/benchmarking-overview) dan [OWASP MASVS](https://mas.owasp.org/MASVS/) untuk sesi, penyimpanan, jaringan, platform dan privasi.

<!-- roadmap:start -->

## Posisi menurut inventaris

**0/80 rute fungsi terverifikasi** · 80 parsial · 16 struktur navigasi · 96 rute total.

Di luar rute, 0/237 berkas dan 0/1.364 titik interaksi berstatus verified. 18 berkas tanpa titik terdeteksi tetap perlu dibaca manual.

| Paket | Rute | Lokal + layar¹ | Server lama² | Tuntas fungsi | Prasyarat integrasi |
| --- | ---: | ---: | ---: | ---: | --- |
| [A1 · Buku kas dan direktori](#paket-a1) | 9 | 9 | 8 | 0 | F1 + login uji yang sudah ada |
| [A2 · Kontrol transaksi](#paket-a2) | 6 | 6 | 0 | 0 | A1 + kontrak transfer |
| [A3 · Anggaran dan rencana](#paket-a3) | 8 | 8 | 0 | 0 | A1 + periode dan kurs B2 |
| [A4 · Aset dan kewajiban](#paket-a4) | 9 | 9 | 0 | 0 | A1 + kurs B2 |
| [A5 · Laporan dan perhitungan](#paket-a5) | 8 | 8 | 0 | 0 | A1 + A3 + A4 untuk angka gabungan |
| [B1 · Identitas dan sesi](#paket-b1) | 13 | 12 | 0 | 0 | F1 untuk login uji |
| [B2 · Preferensi dan berbagi](#paket-b2) | 8 | 8 | 0 | 0 | B1 + A1 untuk hak atas buku |
| [B3 · Impor dan ekspor](#paket-b3) | 11 | 5 | 0 | 0 | A1 + A4 untuk R013 |
| [B4 · Layanan terbatas](#paket-b4) | 8 | 1 | 0 | 0 | B1 + keputusan cakupan per layanan |
| [S · Regresi navigasi](#paket-s) | 16 | — | — | — | Setiap paket |

¹ Pasangan tes bernama di inventaris. Angka nol berarti belum dipetakan berpasangan.
² Hanya arsip 4b1133f. Lihat pemeriksaan per rute untuk pekerjaan sesudahnya. Kolom bukti saling tumpang tindih.

## Daftar kerja per rute

### Paket A1

**Buku kas dan direktori** · Buku baru → penerima → transaksi → rincian → sampah → pulihkan → buka ulang. Saldo identik pada tiga layar dan buku lain tetap kosong.

Mulai di Android · `ServerCash ServerCatalog Workspace EntryReview`

Telusuri layanan · `accounts balances transactions categories tags payees`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R002 `/dashboard` | Beranda · partial | Saldo setelah pulih | Cocokkan saldo setelah transaksi dan pemulihan, pisahkan rencana tujuh hari dari uang yang sudah masuk. |
| R003 `/accounts` | Rekening · partial | Buat kas IDR | Buat, ubah dan arsipkan rekening lalu muat ulang daftar tanpa menggandakan saldo. |
| R004 `/account/:id` | Detail rekening · partial | Saldo kas IDR | Cocokkan mutasi, saldo awal dan saldo akhir setelah edit. Tolak akses rekening pengguna lain. |
| R037 `/transactions` | Jurnal · partial | Pemasukan dan belanja kas | Simpan, ubah dan batalkan pemasukan, belanja, transfer, pecahan dan refund, cek saldo setelah kirim ulang. |
| R038 `/transactions/trash` | Sampah · partial | Batal, hapus dan pulihkan satu ID | Batalkan penghapusan, hapus dan pulihkan ID yang sama sekali saja. Uji seleksi banyak dan konflik. |
| R048 `/settings/categories` | Kategori · partial | Kelola kategori | Ubah hierarki lalu cek transaksi lama, siklus, konflik nama dan penghapusan kategori terpakai. |
| R050 `/settings/tags` | Label · partial | Kelola label dan warna | Simpan nama dan warna, uji duplikat serta pelepasan label tanpa menghapus transaksi. |
| R052 `/settings/payees/manage` | Kelola penerima · partial | Kelola penerima dan label bawaan | Buat, ubah, hapus dan muat ulang penerima beserta label bawaan, uji referensi terpakai. |
| R054 `/settings/payees/:id` | Detail penerima · partial | — | Buka dari daftar, cocokkan transaksi dan total milik penerima setelah edit lalu uji ID asing. |

### Paket A2

**Kontrol transaksi** · Pasangkan transfer lalu rekonsiliasi dan jalankan ulang aturan. Tidak ada entri ganda atau transaksi hilang.

Mulai di Android · `TransferReview OptimizationNative AutomationNative TransactionGroups`

Telusuri layanan · `transaction-groups transactions transaction-automations`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R039 `/transaction-groups` | Kelompok transaksi · partial | — | Tambah dan lepas anggota lalu hapus kelompok tanpa menghilangkan transaksi atau menggandakan jumlah. |
| R041 `/transactions/optimizations/transfers` | Pencocokan transfer · partial | — | Cocokkan dua sisi, tolak pasangan ambigu, batalkan dan pastikan saldo gabungan konsisten. |
| R043 `/transactions/optimizations/reconciliation` | Rekonsiliasi · partial | — | Cocokkan saldo buku dan rekening, tinjau selisih dan pastikan koreksi tidak dibukukan dua kali. |
| R044 `/transactions/automations` | Daftar otomatisasi · partial | — | Uji urutan, aktif atau nonaktif dan aturan bentrok setelah membuka ulang buku. |
| R045 `/transactions/automations/new` | Buat otomatisasi · partial | — | Validasi pemicu, tinjau dampak tanpa menulis, lalu simpan satu aturan meski permintaan diulang. |
| R046 `/transactions/automations/:id` | Edit otomatisasi · partial | — | Pisahkan edit dari pembuatan, uji versi lama, batal dan muat ulang aturan yang sama. |

### Paket A3

**Anggaran dan rencana** · Bayar tagihan dan koreksi nominal. Anggaran dan pelacak berubah sekali serta histori target konsisten.

Mulai di Android · `BudgetNative BillsNative TrackersNative GoalsNative`

Telusuri layanan · `budget-plans subscriptions trackers goals`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R026 `/budget` | Daftar anggaran · partial | — | Buat periode, cek tumpang tindih dan muat ulang total tanpa memasukkan transfer internal. |
| R027 `/budget/:planId` | Detail anggaran · partial | — | Ubah batas kategori, periksa sisa setelah refund dan pembatalan serta konflik edit. |
| R029 `/planned/recurring-payments` | Tagihan berkala · partial | — | Periksa jatuh tempo akhir bulan, tahun kabisat, zona waktu dan status setelah pembayaran. |
| R030 `/planned/recurring-payments/:id` | Detail tagihan · partial | — | Bayar, lewati dan ubah seri. Uji kirim ulang agar satu periode hanya dibukukan sekali. |
| R031 `/planned/trackers` | Pelacak · partial | — | Cocokkan total pemakaian dengan transaksi yang lolos filter saat periode berganti. |
| R032 `/planned/trackers/:id` | Detail pelacak · partial | — | Ubah ambang, uji tepat pada batas dan pastikan peringatan tidak berulang setelah sinkronisasi. |
| R033 `/goals` | Target tabungan · partial | — | Cocokkan total kemajuan tiap target setelah setor dan tarik tanpa menghitung saldo dua kali. |
| R034 `/goals/:goalId` | Detail target · partial | — | Ubah nominal dan tenggat, batalkan setoran dan periksa riwayat setelah masuk kembali. |

### Paket A4

**Aset dan kewajiban** · Rekonsiliasi perubahan posisi dengan kas dan utang setelah penjualan sebagian dan pembayaran.

Mulai di Android · `LoansNative PortfolioNative VentureNative VehiclesNative`

Telusuri layanan · `vehicles loans investments venture`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R005 `/accounts/inventory` | Inventaris · partial | — | Cocokkan nilai per barang dengan total setelah tambah, ubah nilai, hapus dan muat ulang. |
| R006 `/accounts/vehicles/:id` | Kendaraan · partial | — | Kaitkan biaya ke kendaraan yang tepat, periksa riwayat dan tangani ID hilang. |
| R009 `/loans` | Pinjaman · partial | — | Buat pinjaman dan cocokkan total sisa pokok setelah pembayaran parsial. |
| R010 `/loans/:id` | Detail pinjaman · partial | — | Pisahkan pokok dan bunga, batalkan pembayaran lalu cocokkan ulang jurnal dan sisa utang. |
| R011 `/investments` | Investasi · partial | — | Bandingkan total posisi dan kas di semua portofolio dengan harga dan kurs pada tanggal yang sama. |
| R012 `/portfolios/:portfolioId` | Portofolio · partial | — | Rekonsiliasi beli, jual, dividen dan biaya dengan jumlah unit dan kas setelah muat ulang. |
| R014 `/venture` | Modal usaha · partial | — | Cocokkan total dana masuk, pengembalian dan nilai tersisa antarplatform. |
| R015 `/venture/platforms` | Platform · partial | — | Ubah nama platform, uji konflik dan cegah investasi kehilangan induknya saat dihapus. |
| R016 `/venture/deals/:dealId` | Detail investasi usaha · partial | — | Catat pencairan sebagian dan penutupan, lalu telusuri hasilnya ke jurnal tanpa hitung ganda. |

### Paket A5

**Laporan dan perhitungan** · Telusuri total sampai transaksi asal lalu cocokkan dengan hitungan independen termasuk bulan tanpa data.

Mulai di Android · `ReportPanels ReportDrilldown FirePanel ContributionReport`

Telusuri layanan · `stats balances exchange-rates`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R018 `/analytics/trends-comparison` | Perbandingan tren · partial | — | Bandingkan periode beda panjang, batas hari lokal dan persentase saat pembanding nol. |
| R019 `/analytics/cash-flow` | Arus kas · partial | — | Jumlahkan jurnal per periode, kecualikan transfer internal dan cocokkan pengembalian dana. |
| R020 `/analytics/net-worth-history` | Riwayat kekayaan · partial | — | Uji saldo historis dikurangi kewajiban pada tanggal lampau setelah koreksi transaksi. |
| R021 `/analytics/fire` | Kemandirian finansial · partial | — | Verifikasi asumsi, pengeluaran nol, target tak tercapai dan pembulatan dengan contoh hitung mandiri. |
| R022 `/analytics/net-worth-drivers` | Perubahan kekayaan · partial | — | Telusuri kontribusi kas, utang dan perubahan harga sampai jumlah sama dengan selisih awal dan akhir. |
| R023 `/analytics/investment-contributions` | Kontribusi investasi · partial | — | Bedakan setoran bersih dari kenaikan harga, dividen dan perpindahan dana antarportofolio. |
| R024 `/analytics/pivot-report` | Tabel silang · partial | — | Cocokkan baris, kolom, filter dan rincian transaksi dengan total jurnal untuk periode yang sama. |
| R025 `/analytics/investment-calculator` | Kalkulator investasi · partial | — | Uji bunga nol, setoran rutin, pembulatan dan input tidak valid tanpa mengubah saldo. |

### Paket B1

**Identitas dan sesi** · Masuk tanpa autentikasi tiruan lalu ganti pengguna dan cabut sesi. Draf lama dan respons terlambat tidak boleh muncul.

Mulai di Android · `IdentityPanel Session SecurityPanels ConsentPanels`

Telusuri layanan · `user email`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R079 `/settings/security/login-methods` | Metode masuk · partial | — | Uji penautan dan pelepasan setelah verifikasi ulang, cegah hilangnya metode masuk terakhir. |
| R080 `/settings/security/sessions` | Sesi · partial | — | Bedakan sesi sendiri dan perangkat lain, cabut akses serta pastikan sesi lama benar-benar ditolak. |
| R081 `/settings/security/password` | Kata sandi · partial | — | Verifikasi ulang, tolak input salah, uji perubahan dan kebijakan sesi lama tanpa mencatat rahasia. |
| R082 `/settings/security/danger` | Hapus akun · partial | — | Uji pembatalan, verifikasi ulang dan penghapusan hanya pada akun uji sekali pakai, lalu cek pencabutan akses. |
| R087 `/sign-in` | Masuk · partial | — | Uji login server uji tanpa tiruan, sesi kedaluwarsa, masuk ulang, logout dan pemisahan dua buku. |
| R088 `/sign-up` | Daftar · partial | — | Cegah akun ganda saat pengiriman diulang, cek validasi dan transisi ke verifikasi. |
| R089 `/verify-email` | Verifikasi email · partial | — | Uji tautan sekali pakai, kedaluwarsa, kirim ulang dan pemulihan setelah aplikasi ditutup. |
| R090 `/forgot-password` | Lupa kata sandi · partial | — | Samakan respons akun dikenal dan asing, uji batas kirim dan pemulihan kegagalan. |
| R091 `RESET_PASSWORD_PATH` | Atur ulang sandi · partial | — | Uji token sekali pakai, kedaluwarsa dan sesi lama menggunakan tautan uji. |
| R092 `/welcome` | Sambutan · partial | — | Uji pengguna baru dan lama, ulangi setelah terputus tanpa membuat buku awal ganda. |
| R093 `/auth/callback` | Kembali dari login · partial | — | Cocokkan permintaan awal dan tujuan kembali, tangani pembatalan dan respons berulang. |
| R094 `/oauth/authorize` | Izin OAuth · partial | — | Uji cakupan, tujuan kembali terdaftar, penolakan, pemberian dan pencabutan izin. |
| R096 `/:pathMatch(.*)*` | Alamat tak dikenal · partial | — | Pulihkan ke daftar aman sesuai profil, uji tautan masuk dan pastikan data mentah tidak tampil. |

### Paket B2

**Preferensi dan berbagi** · Periksa dua anggota dengan peran berbeda lalu cabut akses dan buka ulang. Preferensi dan izin tetap terpisah.

Mulai di Android · `CurrencyPanel GeneralPanel DisplayPreferences SharingNative`

Telusuri layanan · `user-settings currencies sharing`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R053 `/settings/payees/settings` | Preferensi penerima · partial | — | Ubah aturan pengisian otomatis, periksa transaksi baru dan pastikan riwayat tidak ditimpa. |
| R055 `/settings/currencies` | Mata uang · partial | — | Uji kurs hilang, pembulatan dan perubahan mata uang acuan tanpa mengubah nilai asli transaksi. |
| R056 `/settings/accounts` | Pengaturan rekening · partial | — | Uji urutan, grup bertingkat, arsip dan rekening bawaan setelah berganti buku. |
| R068 `/settings/appearance` | Tampilan · partial | — | Ganti tema, ukuran teks dan tata letak, lalu uji rotasi, kontras dan buka ulang. |
| R069 `/settings/language` | Bahasa · partial | — | Ganti bahasa, cek format nominal dan tanggal, lalu buka ulang tanpa kehilangan draf. |
| R070 `/settings/general` | Umum · partial | — | Uji awal periode, zona waktu dan preferensi setelah keluar dan masuk akun berbeda. |
| R084 `/settings/shared-with-me` | Dibagikan ke saya · partial | — | Terima dan tolak undangan, uji baca saja serta hilangnya akses setelah dicabut. |
| R085 `/settings/household` | Rumah tangga · partial | — | Uji hak pemilik dan anggota, perpindahan buku serta pencabutan saat draf masih terbuka. |

### Paket B3

**Impor dan ekspor** · Impor berkas contoh dua kali lalu ekspor dan batalkan impor. Jumlah dan saldo harus dapat ditelusuri per baris.

Mulai di Android · `CsvImportNative RegisterImportNative DataExportNative PortfolioImportNative`

Telusuri layanan · `import-export data-export investments`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R013 `/portfolios/:portfolioId/import-transactions` | Impor portofolio · partial | — | Tinjau simbol dan tanggal, tolak baris rusak, cegah duplikat dan pastikan hanya portofolio tujuan berubah. |
| R058 `/settings/data-management/import` | Pusat impor · partial | — | Pilih sumber, tolak izin, batalkan lalu mulai ulang tanpa perubahan buku. |
| R059 `/settings/data-management/export` | Pusat ekspor · partial | — | Cek isi, format, pemilik buku dan kegagalan menulis berkas tanpa meninggalkan salinan terbuka. |
| R060 `/settings/data-management/export/configure` | Konfigurasi ekspor · partial | — | Uji pilihan kolom, akun dan rentang waktu lalu cocokkan sampel dengan berkas hasil. |
| R061 `/settings/data-management/import/csv` | CSV · partial | — | Uji pemisah, tanda kutip, desimal lokal, tanggal dan baris rusak sebelum persetujuan impor. |
| R062 `/settings/data-management/import/text-source` | Teks sumber · partial | — | Tinjau hasil pemetaan teks, perbaiki baris cacat dan batalkan tanpa menyimpan input sensitif. |
| R063 `/settings/data-management/import/ynab` | YNAB · partial | — | Petakan akun, transfer berpasangan dan kategori tanpa menduplikasi transaksi pada impor kedua. |
| R064 `/settings/data-management/import/budget-bakers-wallet` | BudgetBakers Wallet · partial | — | Cocokkan tanda nominal, akun dan mata uang dengan contoh ekspor yang diketahui. |
| R065 `/settings/data-management/import/ms-money` | Microsoft Money · partial | — | Uji tanggal, saldo awal, transaksi terpecah dan akun tidak dikenal dengan sampel acuan. |
| R066 `/settings/data-management/import/ofx` | OFX · partial | — | Uji identitas transaksi FITID, zona waktu, berkas rusak dan pengulangan impor. |
| R067 `/settings/data-management/import/history` | Riwayat impor · partial | — | Cocokkan jumlah berhasil dan gagal, batalkan satu impor tanpa mengubah entri di luar kelompoknya. |

### Paket B4

**Layanan terbatas** · Verifikasi penolakan tanpa izin dan kegagalan aman. Semua efek keluar tetap pada layanan uji.

Mulai di Android · `ServiceBoundaryPanels AiConfigurationPanels AiCategorizationPanel GrantProjection`

Telusuri layanan · `entitlements billing admin ai ai-categorization`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R008 `/accounts/integrations/:connectionId` | Detail koneksi · partial | — | Pastikan hak pemilik, status terputus dan pencabutan izin tanpa mengaktifkan penyedia lama. |
| R040 `/transactions/optimizations` | Pusat optimasi · partial | — | Periksa jumlah saran per jenis, akses tanpa izin dan pembaruan setelah saran diproses. |
| R042 `/transactions/optimizations/ai-categorization` | Kategori otomatis AI · partial | — | Minta persetujuan, tinjau saran dan tolak perubahan saat layanan gagal atau izin dicabut. |
| R049 `/settings/plan-billing` | Paket dan tagihan · partial | — | Baca hak dari server, uji kedaluwarsa dan pembatalan dengan data uji tanpa pembayaran sungguhan. |
| R071 `/settings/admin` | Administrasi · partial | — | Uji penolakan pengguna biasa dan pratinjau admin terbatas dengan penerima sintetis tanpa pengiriman. |
| R073 `/settings/ai/features` | Fitur AI · partial | — | Matikan izin per fitur dan verifikasi data tidak dikirim saat izin mati atau layanan gagal. |
| R074 `/settings/ai/models` | Model AI · partial | — | Uji pilihan model tersedia dan hilang, batas penggunaan dan kesalahan tanpa membocorkan kunci. |
| R075 `/settings/ai/connected-apps` | Aplikasi terhubung · partial | — | Tampilkan cakupan izin, batalkan lalu cabut akses dan verifikasi permintaan berikutnya ditolak. |

### Paket S

**Regresi navigasi** · Ulangi pengalihan dan tombol kembali pada profil tamu dan pemilik serta layar sempit dan lebar.

Mulai di Android · `Navigation SectionTabs AdaptiveSections Workspace`

Telusuri layanan · `-`

| ID dan rute | Fungsi | Bukti server acuan | Contoh penerimaan yang harus dibuktikan |
| --- | --- | --- | --- |
| R001 `/app` | Tata letak aplikasi · structural-verified | — | Buka /app dari enam profil, kembali dari jurnal dan pertahankan posisi gulir. |
| R007 `/accounts/integrations` | Alih koneksi · structural-verified | — | Pastikan alamat koneksi lama menuju daftar rekening tanpa memulai koneksi. |
| R017 `/analytics` | Indeks analitik · structural-verified | — | Pindah layar sempit dan lebar, cek tujuan awal, pilihan, delapan laporan dan tombol kembali. |
| R028 `/planned` | Indeks rencana · structural-verified | — | Pindah tab tagihan dan pelacak lalu kembali dari detail ke daftar yang sesuai. |
| R035 `/planned/subscriptions` | Alih langganan · structural-verified | — | Buka tautan langganan lama ke daftar tagihan tanpa mencatat pembayaran. |
| R036 `/planned/subscriptions/:id` | Alih detail langganan · structural-verified | — | Teruskan ID ke detail tagihan dan pulihkan ke daftar jika ID tidak dikenal. |
| R047 `/settings` | Indeks pengaturan · structural-verified | — | Pastikan pilihan dan hak akses konsisten saat ukuran layar berubah dan saat kembali. |
| R051 `/settings/payees` | Tab penerima · structural-verified | — | Pindah antara kelola dan preferensi tanpa mengubah data atau kehilangan pilihan. |
| R057 `/settings/data-management` | Tab pengelolaan data · structural-verified | — | Berpindah tab tanpa membuka pemilih berkas atau menulis apa pun. |
| R072 `/settings/ai` | Tab AI · structural-verified | — | Arahkan tiap tab secara konsisten tanpa mengirim permintaan layanan ketika tab dibuka. |
| R076 `/settings/ai/keys` | Alih kunci AI · structural-verified | — | Arahkan ke model tanpa membuka atau menyalin rahasia. |
| R077 `/settings/ai/endpoints` | Alih alamat AI · structural-verified | — | Arahkan ke model dan pastikan tidak ada permintaan eksternal otomatis. |
| R078 `/settings/security` | Tab keamanan · structural-verified | — | Pindah tab tanpa memperbarui kredensial, mengakhiri sesi atau menghapus akun. |
| R083 `/settings/ai-integrations` | Alih integrasi AI · structural-verified | — | Masuk ke daftar aplikasi terhubung tanpa memberikan izin baru. |
| R086 `/auth` | Tata letak masuk · structural-verified | — | Uji profil tamu, kembali dan pemulihan layar tanpa melakukan autentikasi otomatis. |
| R095 `/` | Alih beranda · structural-verified | — | Buka akar ke beranda dan periksa riwayat tombol kembali. |

<!-- roadmap:end -->

---

# Arsip kronologis · angka dan instruksi lama berlaku pada revisi masing-masing

# Native checkpoint history

## Android route inventory · 20 December 2026 WIB

The [inventory](route-reconstruction.json) is authoritative. Older counts
below describe earlier commits. Of 96 router records, 80 remain partial.
Sixteen have structural navigation evidence only, including seven redirects,
five tab hosts, two adaptive parents and two layouts. No route remains
structural-open. No end-to-end production route is certified.

[Run 50500553362](https://github.com/man612/Kasana/actions/runs/50500553362)
at 736c24b passed 633 app and 63 shared tests without skips. The two layout
contracts were checked against the router and layouts at 3f19afa.

- /app uses the same local destination as /dashboard for all six profiles.
  Check the four ordered tabs, blocked swipes, scroll restoration across
  tabs and the activity map, reset on filter change, and Back from the guide.
  Device gestures, wide desktop behavior and authenticated startup still need
  independent evidence.
- /auth resolves like /sign-in. Exercise the language control across all
  eight child screens including the local callback and consent sheets.
  A sheet language change does not update book preferences. Actual remote
  authentication and physical lifecycle testing remain outstanding.

### G-N5 · Cash and journal integration · 20 December 2026 WIB

The connected host uses owned, active IDR cash accounts, simple cash
transactions, server balances and recoverable single-entry trash. It
uses the same dock and never saves the remote draft to the offline book.
The balance comes from the accounts API. Analytics covers the displayed
subset of the latest 100 records. Shared accounts, transfers, linked
transactions, full history, investment and other currencies are outside
this scenario. A read before a write is not a concurrency guarantee.
Never resubmit an unconfirmed write automatically.

Check the matching manifest for IsolatedBookTest.authenticatedCatalogRoundTrip
and ServerCashTest before accepting this revision. Expected IDR balances
are 100000 at creation, 87500 after an expense, 117500 after income,
130000 with the expense in trash and 117500 after restoring the same ID.
The fixture also checks database rows and the absence of duplicates.
The offline build remains disconnected. No live session or physical
device has been verified. No route changes status based on these flows.

### G-N5 · Server-backed directory editors · 20 December 2026 WIB

The first [isolated run](https://github.com/man612/Kasana/actions/runs/50561077812)
failed compiling the test client at 1c7c088. The [transport correction](https://github.com/man612/Kasana/actions/runs/50564914299)
at 92a9416 uses a test-only HTTP client, bounded reads and no automatic
connection retry. Its manifest recorded 775 app and 63 shared tests
with zero errors, failures or skips. The authenticatedCatalogRoundTrip
test at that revision exercised the Kotlin client directly for tags and
payees and checked saved and deleted rows in temporary PostgreSQL. It
did not exercise UI controls. The CI archive SHA-256 was
90b0da4b1e9e88ccf790e8bb0c8c6f76cda58cc4b768886ab50424dbdc94136d.

[Run 50566012996](https://github.com/man612/Kasana/actions/runs/50566012996)
at 6d6377b passed 782 app and 63 shared tests without skips or errors.
The artifact SHA-256 was
bcfae1c7bb3d3839decc1b9f372a1b6f3af33a93a445439bdb08347b07060f75.
The host scenario exercised Compose controls in TagDirectory,
PayeeDirectory and Categories on a temporary account. Create, recolor where
applicable, rename, set default tags, recreate the activity, switch users,
check the database and cancel then confirm deletion. The server uses the
repository's test authentication adapter, real HTTP handlers and disposable
PostgreSQL and Redis. Check IsolatedBookTest.authenticatedCatalogRoundTrip
in the matching manifest with zero skips before counting this evidence.
ServerCatalogTest covers rejected edits, ambiguous responses, duplicate
submission, expiry and late data after a session switch.

The injectable catalog belongs to a single book and never overwrites local
ledger records. Only the test host installs its loopback transport. Offline
lab builds still have no Internet permission. A preflight read detects
existing conflicts but does not serialize concurrent server edits. Full
directory and dialog behavior, real authentication, device testing and
production synchronization remain open. The route counts are unchanged.

### G-N4 / G-N5 · Resume active work · 20 December 2026 WIB

[Run 50557631142](https://github.com/man612/Kasana/actions/runs/50557631142)
at c32d539 passed 767 app and 63 shared tests. The first correction
prototype moved generated payments to trash.
[Run 50558282400](https://github.com/man612/Kasana/actions/runs/50558282400)
at 37d8065 passed 769 app and 63 shared tests without skips. All 40
RouteInteractionTest flows now recreate the Android activity during use,
verify model, ledger and selection continuity, then exercise the output.
The inventory names the interruption point under host_activity_recreation_step.
The new in-memory values stay out of the operating system state bundle.
They expire with the process. The payment review requires confirmation
again after recreation.

The subsequent billing change follows services/subscriptions/revert-period.ts
and subscription-period-actions.e2e.ts. Check permanent reversal of an
eligible generated posting, a previously trashed posting, preservation
of manually linked entries, and independent unlinking without reopening.
Only the latest period can be reopened locally. A paused schedule with a
future due date stays paused. A separate keep-entry operation is available.
Batch linking rechecks uniqueness across active schedules before publishing
any changes. Budget proposals cover one deficit from the largest available
allocations first, reserving scheduled expenses and excluding future income.
Review the proposed amounts before committing. Neither operation posts cash.

Use the current run manifest for these changes. Activity recreation on a
host does not establish process recovery, physical input, isolated API and
database results, or complete route and dialog functionality. All 40 target
routes retain partial status.

### G-N4 / G-N5 · Android interaction coverage · 20 December 2026 WIB

[Run 50536145050](https://github.com/man612/Kasana/actions/runs/50536145050)
at cc31d0b passed 719 app and 63 shared tests.
[Run 50538829640](https://github.com/man612/Kasana/actions/runs/50538829640)
at 31c3038 passed 731 app and 63 shared tests with zero skips. That run
includes the first eight RouteInteractionTest methods and four calendar,
valuation and journal reconciliation cases.

The same 40 inventory records now pair a local behavior with a separate
Compose interaction. Check each named method against the current commit's
test manifest before reporting success. The test fixture starts at a known
screen and exercises controls and resulting state. The web component listed
on each record remains the reference for outstanding actions.

Calendar views include empty periods. A missing quote stays unknown.
Tag rows can overlap, so the pivot displays an independent unique total.
The payment form requires confirmation after simulation. Applying default
tags to existing entries is a separate reviewed operation with undo.

These are synthetic host checks only. Full dialog and action coverage,
isolated backend contracts, physical accessibility, lifecycle and frame
measurements are outstanding. Do not promote routes based on a single flow.

### Forty partial routes under review · 20 December 2026 WIB

Baseline b4d1583 passed 671 app and 63 shared tests in
[run 50516200218](https://github.com/man612/Kasana/actions/runs/50516200218).
[Run 50533458051](https://github.com/man612/Kasana/actions/runs/50533458051)
at 46c302d retained those tests and passed eight additional ReportToolsTest
cases. Each of the eight analytics routes has a separate behavior to check.
[Run 50534866428](https://github.com/man612/Kasana/actions/runs/50534866428)
at bad4197 passed 713 app and 63 shared tests without skips. All 734 baseline
test names and 591 capture scenarios were retained. The new cases include
12 asset, eight analytics, eight planning, eight transaction and four
directory checks, plus Compose interactions for pivot bookmarks and
selected payee category modes. Each of the 40 inventory entries has a
distinct `local_behavior_test` reference. This describes one local behavior
per route. It does not certify the remaining actions on that route.

For subsequent revisions, verify the exact workflow manifest. Additional
checks cover cross-period credits outside a budget, deduplication of import
drafts, chart links into the journal, applying calculated contributions,
retirement assumptions and custom deposit periods.

Forecasts do not post to the ledger. Payment suggestions require review.
A daily goal reconstruction assumes current shares, and previews of
automation changes do not execute rules on stored entries. Keep the
physical, server, overlay and full parity gates open until evidenced.

### Local account management and in-app notifications

[Run 50513804975](https://github.com/man612/Kasana/actions/runs/50513804975)
at 13dd1fa passed 657 application and 63 shared tests, no skips. The 591
host scenarios are intact. The Android lab now supports manual account
archive and reactivation, an explicit opening-balance revision with undo,
and deletion restricted to unused zero-opening accounts. Archived entries
are selectable after active entries, matching stores/accounts.ts at 3f19afa.
Active group and wallet totals omit archived accounts. The ledger and past
reports keep both sides of transfers. A local credit display preference is
saved with the book. Server ownership and deletion with history remain open.

[Run 50514829807](https://github.com/man612/Kasana/actions/runs/50514829807)
at f1bbfc6 passed all 667 app and 63 shared tests without skips. All 591
host scenarios were retained. The following checks ran on that revision.

- In-app notices follow the local observation date. Read, hide, restore
  and mark-all actions cover tag rules, due recurring items, reached goals
  and tracker thresholds. See components/notifications-popover at 3f19afa.
  Rules and notice markers persist with an opted-in book. No background
  worker, email, device notification permission or live service is involved.
- A failed write can be retried from the open sheet. The four
  saveFailureIsRecoverableInside tests inject one failure per route,
  verify the previous disk copy, tap retry and reopen the encrypted result.
  The 40 routes share this recovery check. Their other acceptance criteria
  and the handset, integration and installer requirements remain separate.

### Tracker directory and exceptions

Use TrackersPage.vue, tracker-time-status.ts and rejected-transactions-dialog.vue
at 3f19afa as behavioral references. Check automatic and manual filters,
matching archives, inclusive date groups and latest three ended periods.
The 30-day archive prompt is dismissible and stored with the opted-in book.
Recheck on a new end date. Allowing a previously excluded transaction
clears that exclusion. Only current matching local rules can add it back.
Check unchanged balances, archived and missing rows, switched-off rules,
and a narrow Compose layout in the next host run. No remote suggestions,
model scoring, sharing changes or device verification.

### Lab interactions and reports · 19 December 2026 WIB

[Run 50501490640](https://github.com/man612/Kasana/actions/runs/50501490640)
at c59fc0b stopped at compilation on a permission label. The next change
fixed that call and the custom date aggregation of external transfers.
[Run 50502036727](https://github.com/man612/Kasana/actions/runs/50502036727)
at 977a15a passed 645 of 646 app tests and all 63 shared tests. The budget
year rollover timed out waiting for the save after confirmation. Synchronize
the host main loop on each budget save poll and keep the deadlines, balance
checks and original year rollover captures. Check the next run independently.

- Match all 20 quick-start actions to the onboarding store at 3f19afa.
  Separate evidence in the sample book from visiting a screen.
- Tag checks and sharing offers are session simulations. No background
  delivery, email, new access or provider requests. Account scope and
  tracker permissions differ. Use only synthetic recipients.
- A transfer outside this book keeps one posting and no invented account.
  Test reclassification, undo, restore, local reopen, filtered export,
  all four report dimensions and equal opposing movements.
- RangePanel serves Trends, Cash Flow, Net Worth, Drivers, Spending and
  Pivot. Follow use-period-navigation.ts and report-periods.ts at 3f19afa.
  Trends uses full calendar periods when aligned. Cash Flow compares the
  same number of days and uses payday for presets. Only posted dates
  through the observation day are included. Compare either side of
  income, expense and net changes including groups that disappeared.
  Live aggregation, device review and end-to-end acceptance remain open.

### Earlier structural checks

[Run 50453328172](https://github.com/man612/Kasana/actions/runs/50453328172)
at d16f5c4 passed 572 app and 63 shared tests.
The expanded and compact parent views were checked against the web
navigation targets. Exercises cover all 15 settings entries across
synthetic roles, direct returns from the eight analytical reports at
200% text size and all 14 missing record destinations at 320 dp.
Endpoint authority, child features, installed lifecycle and physical
accessibility still require separate verification.

The vertical menu uses manual activation. Arrow keys, Home and End
move focus. Enter activates the selection. Back cancels a held review
before returning to the directory. See [keyboard activation](https://www.w3.org/WAI/ARIA/apg/patterns/tabs/)
and [Compose keyboard input](https://developer.android.com/develop/ui/compose/touch-input/keyboard-input/commands).
Use a fresh run for these keyboard changes.

## First native checkpoint

**15 December 2026 WIB.** These are pre-integration checks on the first
Android source batch; use the Git history and Actions run for the exact
integrated SHA. No result below claims full native acceptance.

| Gate                  | Witness or limitation                                                                                                                                                                                                                                                                                                   |
| --------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| G-N0 recovery         | Exact base/tree and isolated writer assignment in [START-HERE](START-HERE.md).                                                                                                                                                                                                                                          |
| G-N1 private cloud    | Reusable Only me draft and JDK test present; standalone environment lacks an accepted Android SDK; publish/new-task reuse not demonstrated. Use the independent pre-provisioned runner for first build.                                                                                                                 |
| G-N2 Android evidence | Local Gradle configuration and host Kotlin/Compose diagnostics executed; 8 focused ledger tests passed in the host harness. Lab APK, lint, host Compose PNG and exact hosted check not yet observed at this checkpoint.                                                                                                 |
| G-N3/4                | Source contains the four Android destinations, chart, Add editor, nested pickers, and local Design Lab. The frozen real web fixture generator projects 572 records, 6 accounts, 11 categories and 4 recurring entries. The fixture does not establish server-side writes, full route parity or physical visual quality. |
| G-N5–G-N8             | Isolated HTTP/persisted parity, physical performance, in-place update and owner acceptance remain open. No publication or cutover.                                                                                                                                                                                      |
| I-R0                  | Latest [iOS addendum readback](IOS-ADDENDUM-READBACK.md) amends this checkpoint in place. Android-only code compiles on Android/JVM paths; that is not iOS evidence.                                                                                                                                                    |
| I-R1–5                | Actual shared app and simulator witness pending. No physical iPhone/signing, no distribution approval; App Store and license review open.                                                                                                                                                                               |

Prior checks: official pinned wrapper and JDK/SDK command-line archive digests
verified. Bash syntax and actionlint passed; public identity and maintained
documentation checks passed. The Compose-boundaries Docker check could not
execute on the working host (no Docker); no Docker or backend configuration
was edited. Do not use host source compilation as proof of APK or iOS binary.

## Multiplatform increment

The unchanged first Android checkpoint tree `ad503a4494ec80d3b2db917592d5a59edbed1673`
is published as [d513a4df](https://github.com/man612/Kasana/commit/d513a4df5568e8061e1901092d06d6115e779df7)
and has a separate [exact Android CI run](https://github.com/man612/Kasana/actions/runs/49591385974).
It predates the shared increment and is not a result for that increment.

The minimal KMP/CMP increment keeps Android as the full lab and adds a
portable balance/editor shared by Android and a thin iOS host. Local host
compilation and 11 focused JUnit cases (8 prior ledger, 3 shared) passed in the
diagnostic harness. The configured Gradle graph listed the real Android host
test, iOS simulator test and iOS framework link tasks. This verifies source
and configuration only. The Apple lane must still execute both Native tests
and XCUITest against the same remote commit as the Android lab before I-R1
can pass. Apple distribution and the existing Vue fallback are out of scope.

### First hosted Android run

The [d513a4df Android job](https://github.com/man612/Kasana/actions/runs/49591385974/job/152709444883)
built the APK, ran the app test task and ran lint successfully in the same
Gradle invocation (3m36s, 54 actionable tasks, 52 executed and 2 from cache).
Its separate artifact collector exited 1, so the overall job failed and no
APK, PNG, exact JUnit totals or certificate digest were published.
Source diagnosis: the collector assumed a single minimum-SDK label, while
AAPT2 has used two spellings. The follow-up parser accepts both documented
spellings while requiring one exact numeric value; it retains exact lab ID,
target SDK, debuggable, permissions, signature and screenshot gates. Five
parser regression test groups ran locally. The fixed collector still needs
hosted readback and is not a backdated pass for the first job.

## Android lab journal integration, 17 December 2026 WIB

Recovered the isolated motion branch at cde14aa6b79ba5934cc5083379e740fc3d594ee8.
Run 49963988150 produced 222 app tests, 44 shared tests, zero failures or
skips and 204 Compose host images. Its verified artifact SHA-256 was
125ccdfe8b1286dacfd26aa11fbe64b11a189df763f63f7678e5c13a23a90c49.
This baseline evidence applies to that commit alone.

The initial journal integration is 5a019e404412d3441999c47e7c37247a0b40e3f1.
Use the latest isolated branch commit and its matching push run to check
saved views, rolling ranges, journal export, selection and report navigation.
The associated manifest records the tested commit, tree, test cases and PNG
hashes. Only host evidence counts here. The release gate remains closed.
No production endpoints, owner data, APK, GPU timings or physical input tests.

Run 49965501819 identified two UI failures in 5a019e4. Restore the
all-month count label on unfiltered navigation from the dashboard and
exercise the pinned filter actions directly, outside the scrolling body.
Retain the existing dashboard assertion and re-run the full host suite.

## Compact native workspaces · 17 December 2026 WIB

The previous 99f3e07 push (run 49966157014) passed 230 app and 44 shared
host tests with 211 synthetic captures. This iteration consolidates the
workspace toolbar, groups upcoming plans with the journal totals, keeps
amounts intact in narrow rows, and prioritizes transaction entry. New host
checks cover 320/390 dp, simulated 1.5× text, touch separation, scrolled
navigation, and a 12-digit input. Check the matching push manifest for results.
IME/OEM insets, 120 Hz frame times, optics and owner review remain open.
No route promotions, package delivery, production writes or cutover.

521d354, push run 49968881790, passed 232 app and 44 shared tests with
221 PNGs. Review still caught the account mark and payment label wrapping
at 1.5× and a gap above the moving picker header at 96 ms. Follow-up
changes anchor the header, adapt detail labels and logo size, group draft
switches in the scrolling area, and keep only Save pinned. Additional
checks cover a 12-digit negative row and the moving header's position.

15b8cc8, run 49969786769, passed 277 host tests and produced 222 PNGs.
The 150% note capture showed the second line at the Save boundary. Reserve
a fixed gutter outside the scroll viewport and bring the whole note into
view on focus or line growth. Check the clearance without a second manual
scroll, and verify localized names on both switches.

## Native entry, discovery and review · 17 December 2026 WIB

600c2d6 (49970568722) passed 277 host tests, 222 synthetic PNGs. Next
candidate adds a searchable directory of feature and report destinations,
short-list and category pickers, selected-period grid, day targets for
narrow screens, digit clock entry, individual filter removal, and revised
receipt and refund details. Date Apply is pinned outside scrolling content.
The balance trial is reached through the lazy directory. Host tests should
exercise these actual controls and preserve draft and account invariants.
Compare only the latest matching push manifest. Route status is unchanged.

adc7764 (49972275211) passed 238 app + 44 shared host tests with 233
synthetic PNGs. Review found an extra period row at 390 dp in Indonesian,
repeated menu symbols and a projection that included later months. The
next candidate adds direct daily chart selection and journal navigation,
one shared comparison control, grouped pivot details and exact projection
bounds. Test period limits, overflow, tap/drag, accessible progress,
day filtering and unchanged controls against the matching push SHA.
No physical performance or release acceptance is implied.

23a9642 (49972991518) passed 240 app and 44 shared tests with 235
synthetic PNGs. Follow-up keeps one-day journal scopes together, uses
the native balance, spending, bills and recent-activity tiles even when
customized, and adds a selectable layout preview with search and pinned
Save. Pace compares the same number of days for the selected months.
Inspect 320/390 dp, chart and saved-layout evidence in the next matching
push run. The native lab remains unaccepted for device performance.

47bf3e1 (49973643955) stopped at Kotlin compilation because horizontal
and bottom padding were combined in one unsupported overload. Use explicit
start/end edges. Follow-up also makes each bar pair selectable, keeps the
six-month window stable, and tests monthly income and expense drill-down
against the selected month's ledger totals. Re-run all host checks.

3c30adb (49974256287) passed 243 app and 44 shared tests. All 240
synthetic PNGs verified. At 390 dp the paired cards now align, the
customization preview retains the native charts, and the selected bar
pair reflects the chosen month. Follow-up labels the comparison dates,
separates positive and negative account shares and traces an account to
its journal. Sample both tab travel and editor entry at 32 ms intervals
on the Compose test clock. These frames demonstrate intermediate UI
states only. Device animation timing and user acceptance remain open.

8cd14eb (49975053604) ran 247 app tests. The narrow mixed-saldo case
passed the geometry checks but matched two Rp0 nodes in the unmerged
tree (the fitted text and its accessibility wrapper). Check the single
merged value and the two signed row values separately. No screenshot
or performance acceptance from the failed run.

92e3466 (49975645407) passed 247 app and 44 shared tests with 277
verified PNGs. Sampling revealed cross-faded headings and graph bars
bleeding through the entering editor at 96 ms. Keep a single active
workspace during retargeting. Translate the whole sheet without fading
its content over the chart. Compare matching test-clock frames and check
the unmerged outgoing balance node. Actual refresh rate remains unmeasured.

7b96954 (49976378465) passed 291 host tests and produced 277 PNGs.
The 96 ms images show one heading and a solid editor surface. Reviewing
the dock strip across all 17 samples revealed transient intermediate
captions while crossing unselected tabs. Only measure the destination
caption and show the whole label after the icon clears its space. Move
all editor fields with the sheet instead of revealing the template row
ahead of the rest of the form. Recheck tap, scrub and reduced motion.

## Android entry and draft controls · 17 December 2026 WIB

The verified 7cd7aa7 parent (push 49977052898, tree 1f4e284c232cfbdcd7dcacccccc2b671f605fe17)
passed 247 app and 44 shared tests. Its 277 images match the handoff.
This candidate retains the amount-first path and direct Add, moves templates
to the header and repeat entry to the footer. A single disclosure contains
planning, splits and metadata. Recheck whole-IDR paste, cancellation, transfer
direction, accidental repeat saves and picker transitions on its own push.
Physical input, assistive technology, frame pacing and acceptance remain open.

074f80e compiled. Run 49980224738 had 2 failures in 250 app tests.
The 320 dp paired tiles fell back to a column and the repeat-save case
timed out. Reallocate the chevron to the label row and dispatch two taps
on the visible action. Exercise contextual entry, name search, day totals,
income/undo, and 360/412 dp at 100–200% in the follow-up. No route promoted.

c087a2a (49981319223) passed the narrow pair and repeat-tap assertions.
Four of 258 app cases failed. Both new sizes exposed a 40 dp editable
semantics area inside 52 dp of layout. Move the inset into decoration,
keep the measured targets at least 48 dp, and let long amounts fit at
large scales. Await asynchronous publication through the activity rule
as in the existing save tests. Exercise retry from a seeded failure state.

80d4fd4 (49982287669) passed 259 app and 44 shared tests with 402 PNGs.
Sampling every 32 ms exposed a clipped Save row while options grew and a
full-height transient on discard. Pin the editor actions to the measured
surface, reveal options from the top, and give alerts independent geometry.
Check the action bounds during travel. Block Save during payee removal.
Also exercise bilingual directory aliases and the export account scope.
An empty explicit choice must never silently widen to every account.
Only synthetic data and host rendering are in scope. No route promoted.

0e7b941 (49983658189) passed 259 app and 44 shared tests. All 405 PNGs
matched the manifest. The options samples kept Save visible and the discard
dialog opened at its own height. Connect receipt allocations, tracker links
and import batches to their scoped journals. Check that a dirty automation
opened by search still asks before discarding, and a goal's account returns
to that goal. Keep the full route, device and service gates open.

### 17 Dec 2026 · Account identity

The previous c31ecd4 run 49984558954 passed 307 host tests with 407 PNGs.
Show local bank and wallet artwork in the editor, transfers and account lists.
Test the full catalog, chooser, encrypted restart, aliases and a transfer
direction change. See [account logos](ACCOUNT-LOGOS.md) for source records
and release review. No provider integration or physical acceptance.

Run 49991363177 reported a timeout on the first account save in the new
chooser test. Clear text focus on picker changes and check the preview,
editable name, submission readiness, account amount and saved key separately.
Align cash and logo slots. Give category icons distinct silhouettes, spoken
labels and a visible selection boundary. Keep the stored icon codes.

Run 49992180182 passed 267 app and 44 shared tests. All 432 renders matched
the manifest. The picker capture showed a clipped preview after selection
and thin marks lost detail at mdpi. Bring the selected preview into view,
downsample artwork in steps and print the provider beside custom nicknames.
Test opening a transaction from this account and finding it by regional alias.

Run 49993077771 passed the account-to-transaction and logo checks. The import
result previously placed summary, balances and action on top of one another.
Give CSV and OFX results a single layout with the target account and fixed
action. Verify non-overlap, keep the CSV undo path, and move transfer
identities in opposite directions on reversal with reduced-motion support.

Run 49993802456 stopped at compilation. Read LocalLayoutDirection during
composition because GraphicsLayerScope only provides density for offsets.

Run 49994237344 passed the import layout and reversal tests. The account
test intermittently timed out on its second asynchronous save while polling
a cached model. Synchronize each poll with the activity and the main looper.
Keep the 20-second timeout, zero balance, stored key and validation checks.

Run 49994921530 passed all 311 tests and 434 PNGs matched the manifest.
At 32 ms the translated text layer cut off the first and last letters of
the swapped names. Move the text using a direction-aware placement offset
inside the existing tile padding and preserve full text opacity.

### Wallet, journal and entry surfaces · 2026-12-17

Verified 2df696d as parent. The wallet view uses the manual account set, current
sort and posted balances. Its six original finishes are cosmetic. A nullable
allowlisted key shares the account save and encrypted reopen path. No payment
credentials, issuer connection, images from user devices or network requests.
Compact marks use the same nodpi resources as the full picker. Preserve the
existing asset review requirements in ACCOUNT-LOGOS.md.

Separate the dock viewport, align Template and Close across type scales,
animate the pinned forms with the measured sheet edge, distinguish actual
spend from average recurring expenses, and sample wallet and journal motion.
Local review remains synthetic. Host rendering does not verify device IME,
GPU blur, frame pacing, or physical accessibility.

Run 50008001217 caught a duplicate November label in the dashboard. Give
spending an explicit date interval for full months as well as partial months.
Keep the original navigation assertion. Add sibling touch-rectangle checks
for settled sheet captures, narrow 150% wallet coverage and shared icon motion.
Only one artwork chooser can be expanded in an account editor at a time.

Host tests passed on fb7d62a. Collection then rejected the combined PNG size
above 32,000,000 bytes. Keep the same workflow, budget, resolution, scenarios
and sampling cadence. Recompress locally generated PNG rows in the host test,
dropping only fully opaque alpha and checking decoded pixels against the source.
Reuse six immutable card paths instead of rebuilding them as card height moves.

2ee09a9 passed 316 host tests and 479 PNGs on run 50010125077. Review of the
320 dp, 150% capture found the fourth type off-screen. Wrap all four into
a two-axis selector and require four visible, distinct targets. Adjust the
dashboard card footprint and remove duplicated scope text. Add Sky and Pine
finishes, distinguish the default DANA and BCA cards, keep emblems upright at
rest and give the pattern grid priority over the name and fallback fields.

### Account deck and activity calendar · 17 December 2026 WIB

Parent 4753fa9, run 50011852126. Render full-size overlapping cards, bring
the selected instrument to the front and let content scroll behind the dock
with 96 dp of end padding. Replace the prior hard viewport cutoff assertions
with coverage of the extended viewport and reachable end of the journal.
Provide two- and three-month activity views over the same filtered local dates
and attributed amounts as Journal. The scale counts visible records including
transfer legs, while cash flow excludes transfers and adjustments.
Simplify dashboard tiles, expose journal totals on demand, align template
details and pin split completion separately from category selection.

The capture step still checks every sample at 32 ms intervals. A PNG named
motion-<scene>-<first>-hold-<last>.png represents an inclusive sequence of
byte-identical captures, not an interpolation. Both endpoints are in ms.
This frees space for new scenarios within the unchanged 32 MB preview budget.

Run 50018560643 found a wrapped monthly Journal toolbar and two outdated
scroll assumptions. Keep the period rail inline when space permits, reserve
dock clearance in the wallet scroll request and verify the pinned split
action without scrolling it. Check both wallet controls before the deck moves,
then the foreground targets at 150% type after the scroll.

Run 50019777780 on 662bd16 passed 319 host tests and produced 437 PNGs.
Review found the activity glyph resembled the menu, three recent rows
left a gap above the dock, and regional wordmarks lost detail. Give the
activity map a filled cell icon, show five recent rows (eight when tall)
and isolate additional emblems. Add six provider illustrations, reuse
real picker art in the aspect-ratio test and open each demo account.

17 Dec · following db02eb8 (321 host tests on 50021595090). Bundle offline
product images for BCA and Mandiri and the BPD DIY mobile icon. Use shared
scroll edge fades, paired square insights, an observation-preserving chart,
and journal date sections. Reuse the shared trial reducer in a sheet slot.
The budget card appears only after customization. No route is newly signed
off. Verify host evidence at the exact candidate and keep device tests open.

50029914097 on fe6c405 failed one outdated assertion for the expired
permission text. Verify both the new localized text and the actual state.
Keep the light account sample, then use dark for the provider journey.
Separate the collapsed balance from printed Paspor lettering.

### 17 December 2026 · Android lab review after e7f2903

- Restore grouped dates in the lazy journal while keeping transaction-level hit targets. Put amounts in the top band across the deck. The eye in the wallet toolbar removes amounts, account labels and record controls from the cards. It is local presentation state, not an app lock. The bank artwork can still contain printed sample information.
- Review the report selector, expandable pivot rows, adjustment preview, CSV stages, billing scenarios, connected apps and permissions, household, account entry, valuation and FIRE views in dark Indonesian. Simulated workflows remain isolated. Calculations and ledger write boundaries are unchanged.
- Host evidence includes a hidden wallet and funded portfolio paths. Opaque PNGs may use an unfiltered RGB stream if smaller. The host compares every decoded pixel before saving. Check the workflow on the exact commit for test results. Physical shader, font, keyboard, touch and frame time qualification remain open.

Host run 50036428365 on f98be52 passed 323 tests. Review found mismatched
toolbar circles, dense permission labels and a cash-only holding example.
Align the eye with a 36dp face inside a 48dp button, sample the transition,
separate permission scopes and exercise an unpriced position followed by
a manual quote. Refine venture, goal, tracker and bill details in the same
lab. Recheck the follow-up SHA separately.

50038082603 detected overlapping wallet header hit boxes after tightening
the stack. Round each slot's height once in physical pixels and share that
value for the header and every offset. Keep the strict hit-box assertion.

## 18 December 2026 WIB · Entry, plans, assets and rules

Baseline e5921aa passed 324 host tests in run 50039107690. Review the
new SHA separately. Stay on the isolated Android lab with synthetic data.

- In Add, check optional details, clearing a single field, templates,
  scheduled flows, split notes and the over-allocation warning. Even fill
  divides only the unassigned amount among blank lines and the primary
  category. Whole-rupiah residue stays in the primary category. The
  existing validation, cancel boundary and single-entry write still apply.
- Loan and vehicle charts share a date-aware selector with horizontal
  touch, step buttons and accessibility range actions. Review the principal
  preview and asset change alongside actual journal effects. Review import
  rule ordering and local AI scope without making service calls.
- Check the exact Actions run for the tests, screenshots and any follow-up
  fixes. Device gestures, TalkBack, IME, performance, web parity and owner
  visual approval remain open. No installer, merge or deploy.

Run 50174773883 on ca78f0a passed 327 tests. The review of its host renders
found a left-aligned amount below a centered date and truncated percentages
for indivisible totals. Center the chart readout and round only the displayed
percentage. Verify date shortcuts before committing the selection, the
activity return-to-today control, group identity and the revised split states
against the new commit. Keep physical acceptance open.

## 18 December 2026 WIB · Dashboard highlights and layout rhythm

The baseline f7f3aa0 passed 328 host tests in 50176106807. The two
dashboard shortcuts now explain their totals with the leading expense
category and the earliest outstanding expense schedule. The category uses
the same refund-adjusted allocations as the report. The due amount refers
to one occurrence, separate from the monthly equivalent. Missing amounts,
empty months and inactive schedules need no invented amounts or dates.

Check the 360, 390 and 412 dp paired layouts, stacked cards with enlarged
text, schedule and spending drill-downs, sheet controls, template fields
and grouped rows. Inspect the workflow for this exact commit. These
synthetic host checks do not certify physical keyboard, touch, TalkBack,
GPU or frame times. No APK, merge, production write or deployment.

## 18 December 2026 WIB · Review before recording and storage feedback

Starting at da04c6f (332 host tests, run 50181678739), review new manual
entries that match the same account, date, direction and amount plus
supporting details. Keep posted and planned entries separate. Require a
fresh explicit decision without merging, dropping or persisting a draft.
Compare the source and destination for transfers. CSV and bank imports
keep their separate matching policies. This heuristic cannot prove identity.

Distinguish a change to the session from a verified, opt-in local write.
Exercise failed writes, retry and removal on an in-memory fake, plus undo,
stale confirmation, long notes, empty journals and no search matches. Inspect
the run for this exact source. Physical Keystore, process death, keyboard,
TalkBack and frame times remain unverified. Use synthetic data only.

## 18 December 2026 WIB · Device book and reconciliation

The synthetic lab now serializes access to its device copy in one process,
rejects stale writers and requires a choice when opening fails. Reconciliation
in General settings independently sums posted amounts and checks transfer
pairs, allocations and report totals without modifying the book. Journal,
directory and collection empty states share spacing and recovery actions.

Check the matching workflow for compile, lint, tests and host screenshots.
The new 500 / 10,000 / 50,000 row scenarios test correctness, not device
latency. Large snapshots beyond the v1 ceiling use a compressed authenticated
envelope (16 MiB encrypted, 64 MiB expanded). Old readers cannot read the
new envelope. Existing v1 books retain their format while they fit. Tests
include encrypted file round trips for 10,000 and 50,000 synthetic entries.
The interrupted write test rolls back a partial AtomicFile write
using a host key. Process death, hardware Keystore recovery, physical frame
times, TalkBack, restore after upgrade and G-N5 through G-N8 remain open.

## 18 December 2026 WIB · Verify daily history and protect the device copy

Run 50193300312 on b02ba55 passed 310 app and 44 shared host tests.
For this follow-up, inspect the exact SHA and matching preview manifest.

- Inject a missing key and a partial write into the same AtomicFile path used
  by the app. Compare the previous ciphertext before retrying. Reject future
  postings and per-account overflow before writing. Use synthetic keys only.
- Walk all chart days backwards from the account balances and compare monthly
  cash flows after refunds. Include a bad intermediate point with a good close.
- Check spacing at 320 dp with large type, directory results, opt-in and the
  empty-range action. Source-specific journal filters keep their scope.
- Restrict recurring exports by account and recorded due dates, including
  past periods. No recurrence projection. Check JSON, CSV and XLSX. Skip
  building transaction rows for unrelated groups.
- Keep physical Keystore, low-storage and process-death testing, TalkBack,
  frame times and G-N5 through G-N8 open. No distribution or deployment.

Follow-up checks for the same candidate include a short write without an
exception, a colliding transfer ID reserved by trash, reuse of a draft key,
and a payment outside the selected bill account or date. Validate long
amounts as text in XLSX beyond 15 digits. Check the journal total at 96 ms
for a single current amount. These test cases need a new host run.

## G-N2 / G-N3 / G-N4 · Android candidate after f8b55a0, 18 December 2026 WIB

The previous host run 50219635833 passed 322 Android and 44 shared tests.
This candidate needs fresh evidence. Target and compile against API 36,
retaining min SDK 26 and the existing lab-only variants. Robolectric API 35
screens cannot establish Android 16 behavior or Google Play acceptance.

- Scoped exports limit account metadata to ID and name on referenced rows.
  Include only referenced categories and ancestors, payees and tags. Keep the
  complete catalogue on unfiltered exports. Selecting specific accounts also
  excludes global investments and budgets. Check all three formats and interrupted
  writes. Stream JSON encoding by row. The table data still resides in memory.
- Verify the encrypted staged bytes before replacement. Exercise same-length
  corruption as well as short writes. Reject inconsistent transfer dates,
  aggregate overflow and future opening dates. Check on physical Android across
  legacy and current AtomicFile layouts, storage pressure and process death.
- Do not rewind previously processed billing periods through edits. Show posting
  day and projected device-book balance before recording. Mark-only stays the
  default. Verify both routes with the synthetic ledger.
- G-N5 through G-N8 remain open. No live financial data, distribution, merge,
  APK, deployment or owner design approval is implied.

Run 50232420850 on 756b73d timed out after confirming the record-and-pay
preview. Its passing domain checks do not establish UI success. Pin the
action outside the scrolling content and check the bounds, event receipt,
completed state and exactly one posting. Keep the same timeout. Compare
December account export counts and account delta against the frozen fixture
using an independent Python and SQLite calculation.

On 7c0ab9f (run 50233494654), the geometry and submit assertions passed.
The pending write timed out polling a cached model. Synchronize through
the activity as in awaitRefundWrite so the Robolectric main looper can
deliver the worker result. Keep all 20-second bounds and ledger checks.
The December scope oracle passed. Extend the host test dependency to
Robolectric 4.16.1 to cover Android 16 as well as the existing API 35
suite. Verify Back before committing a bill and the pinned export action
at 320 dp with 150% text. No physical gesture or device timing claim.

Run 50234294859 (de2a606) did not execute the render suite. The API 36
sandbox requires Java 21. Use the installed Java 21 toolchain for app
host tests only. JAVA_HOME_21_X64 exposes the runner installation. The
Gradle daemon and Android bytecode remain on Java 17. Keep preview-only
task graph protections and both SDK levels.

Run 50234969621 passed 332 app tests and 44 shared tests for 11d2947.
All 485 preview PNGs matched the manifest. Visual review still found an
orphan letter in the 320 dp account list and a disclosure near the fade.
Split institution and purpose for narrow or enlarged account labels.
Check the disclosure above the footer while the group selector is visible.
Require fresh evidence for this revision. The API 36 host examples cover
a programmatic Back event and a narrow view, not physical gestures.

Run 50236044853 passed all 376 host tests. In the 320 dp API 36 capture
the account purpose now fits, but the group heading wraps mid-word beside
the action. Give each its own row on compact layouts. Check the heading's
width, one-line height and separation from the control in a fresh run.

### First use and local continuity · 18 December 2026 WIB

G-N3/G-N4 candidate. Only a confirmed missing book offers a clean, zero-IDR
cash wallet or explicit sample exploration. Encrypted creation requires
consent, a second absence check and readback. An ambiguous outcome requires
rediscovery. Existing lab books retain their sample clock. Tests exercise
prior envelope shapes, interrupted replacement, two writers and the first
journal entry. Use synthetic inputs only. The lab has no network permission.
G-N5 real authenticated backend/tenant integration, G-N6 physical kill and
hardware measurements, and G-N7 signed in-place update remain unaccepted.
No APK, distribution or live-account change is implied by host evidence.

The optional first cash target uses the existing adjustment path. It must
not inflate income. The host reconstruction uses the same AtomicFile and
AES-GCM codec with a test key, never an Android Keystore claim. A temporary
sample can be exited with confirmation from General. This discards transient
sample edits and performs a new discovery instead of replacing any file.

The separate branch-scoped G-N5 workflow stages only the synthetic test
suite into the existing disposable backend harness. It targets IDR, anonymous
denial, member read and revocation, denied transfer and an injected failure
after the destination insert. The existing auth mock, real API handlers and
isolated PostgreSQL do not constitute an Android session or a live login.
Required repository checks and release settings are unchanged.

### Local continuity and isolation · 18 December 2026 WIB

Baseline d5ac768 (preview 50241718992, lab book 50241718788). Candidate
evidence must come from fresh runs on the new tree. The 96 route inventory
still marks 87 partial and 9 structural-open.

- G-N3/4: new-book entry shows source balance before posting. Temporary
  storage and settings are reachable from the initial wallet. Recheck the
  empty journal, negative balance, large text and clock conflict renders.
- G-N5: compare the disk revision before autosave and inspect after writing.
  A mismatched or unreadable revision suspends replacement and deletion.
  Reconstruct the ledger before sealing. Never promote an orphan staging
  file. A corrected clock can rewind the observation date while preserving
  entries, undo and drafts. A conflict with existing history requires a
  date check. Model restarts and host IO faults are not OS process kills.
- The shared BookSync contract is serial and disconnected. Its default journal lives in memory.
  It tests invalidation and ambiguous writes. It is not a durable outbox,
  a new authentication method or a multi-user file format. The HTTP lab
  deliberately characterizes the risk of resending an acknowledged transfer
  after discarding the response. Do not silently retry a POST. A reviewed
  server command identity and reconciliation protocol are still required.
- G-N6 physical performance and G-N7 installed update remain open. Align
  packaging checks to SDK 36 and reject incompatible stable identity or
  version metadata. Sample signing creates a disposable key each run.
  Metadata tests do not verify an APK. G-N8 still requires owner review.

At 96e0c83, [Android preview](https://github.com/man612/Kasana/actions/runs/50247247206)
passed 353 app and 49 shared tests. On 320 dp with large text, the first
storage action scrolled into the bottom fade. Move storage first for a
new empty ledger and check action bounds and cancellation. Keep posted
rows readable when a clock correction conflicts with history.
The [isolated HTTP run](https://github.com/man612/Kasana/actions/runs/50247247215)
reproduced duplicate transfers. Its seventh test incorrectly expected an
empty payload for HTTP 401. Assert the exact unauthenticated error envelope
separately from revoked access (200 and null).

For future owner-approved stable lab comparisons, supply the prior signed
APK via LAJUR_PROFILE_PREVIOUS_APK whenever the previous version is nonzero.
Verify its signature and manifest independently of the candidate. The ELF64
PT_LOAD check complements ZIP alignment. Neither proves process survival,
Keystore continuity, execution on a 16 KiB device or a working upgrade.

At 4f9a378, [HTTP](https://github.com/man612/Kasana/actions/runs/50248496940)
passed 7/7. The [Android run](https://github.com/man612/Kasana/actions/runs/50248496937)
rejected the new rollover fixture because it omitted the explicit refund
amount required for a local reservation. Keep that rejection as a negative
case. Use the real changeRefund operation for the IDR 2,500 credit and
verify net December expense, January opening and the next bill after reopen.
The HTTP duplicate test also tracks the first transfer ID across both legs
before and after replay.

### First use and account screens · 18 December 2026 WIB

Baseline 643be10. G-N3/4 now covers illustrated first use, storage choice,
empty wallet, Jurnal and Analisis, empty collections, and identity screens.
The entry point on the first screen is strictly an offline exercise. Never
attach it to a restored book, enable network permission or send credentials.
Returning from this exercise must leave the ledger absent, the disk mode
off and the original first-run choices available. Keep the synthetic security
panel path separate. Verify 320 dp at 150%, 390 dp in both themes, error
recovery, keyboard traversal and the two ways of leaving the account flow.

The existing G-N5 negative transfer witness remains a blocker. The latest
independent HTTP results at the baseline are
[run 50249502745](https://github.com/man612/Kasana/actions/runs/50249502745).
This visual batch does not edit the API suite or the backend. G-N6 device
performance, G-N7 updates and G-N8 owner review remain open. Use actual
host captures for comparison, never as device or real authentication proof.

[Run 50253779672](https://github.com/man612/Kasana/actions/runs/50253779672)
exposed a regression opening storage at 320 dp and 150% type. Put the
storage row first, reduce spacing on compact screens and assert its clearance
from the dock and the route before checking the existing sheet assertions.
The host journey also covers empty planned entries, cash breakdown,
contributions and the account-specific entry action.

### First allocation and transfer evidence after ff7e2c7

- A fresh book and its encrypted reopen start without sample invitations,
  members or grants. Sharing remains a temporary exercise. Sample books
  keep their fixture. A first allocation creates a single calendar period
  only when the selected categories pass validation. Cancelling creates
  nothing. Amounts do not post cash. There is no automatic renewal.
- Portfolio search distinguishes empty holdings, disabled portfolios and
  filtered results. Resetting the search must leave the ledger untouched.
- The serial BookSync lab reserves the command before returning a ticket.
  Transfer review needs current permissions on both accounts and exactly
  two matching, opposite whole-IDR rows under the same pair ID. A status
  code, missing evidence or a changed session cannot release the reservation.
  A fresh read must follow confirmation. Never retry a transfer implicitly.
- JournalReopenTest uses a temporary host file and synthetic IDs only. The
  test adapter is neither a production persistence format nor an Android
  process-death test. The default journal is volatile. No network, server
  change, production key, durable queue or installed upgrade is included.
  The duplicate POST witness on 643be10 remains open.

[Run 50261379899](https://github.com/man612/Kasana/actions/runs/50261379899)
timed out waiting for the detail view after cancelling and reopening the
first allocation. Give each editor its own ID before composing it. Reject
callbacks from a cancelled editor even if the ledger is unchanged. Capture
the first limit and categories in a single command. Check the selected
category, enabled action, persisted model amount and later adjustment
separately. Retain the encrypted reopen and calendar boundary checks.

### Explicit monthly budgets after 8d6fe00

A fresh wallet keeps first-entry and local storage actions after its first
allocation. Only user confirmation copies category limits into the current
book month. Do not create missing months, move cash or carry unspent funds.
The old plan remains available with separate line IDs. Journal links and
receipts resolve the original period. Widget data follows the displayed
month. The end date of a plan is exclusive, including in date-scoped exports.
Reject category changes that would silently remap archived allocations.

Books without history retain the v1 payload. A first confirmed archive
uses v2 with validated ordered periods and unique allocation IDs. The
encrypted envelope is unchanged. Old readers cannot open v2. This is a
synthetic host migration exercise, not an installed upgrade, rollback
guarantee or release approval. Historical net activity is recalculated from
the ledger and can change if earlier transactions are edited.

### Lab only · transfer commands and first archive

The isolated PostgreSQL run 50270162282 on 1c119bf exercised the optional
Idempotency-Key header on POST /transactions. Use one UUID per confirmed
intent and the same payload for retries. Only direct whole-rupiah expenses
between two owned IDR accounts are covered. No automatic resend. The legacy
route without the header still creates distinct pairs. Changed evidence or
intent requires review. The reservation and both postings share a transaction.
The database retains the key, intent hash, row IDs and receipt hash until
account owner deletion. Downgrade refuses a nonempty command table.

The Android lab remains offline. BookSync rejects journal regression in a
live owner and treats read or write exceptions as missing authorization.
An independent fresh process still needs trusted durable evidence. Exercise
the first encrypted archive before and after publication, unavailable keys,
calendar changes during review, linked refunds and large text on a short
screen. A host test cannot establish OS kill safety, real Keystore behavior,
upgrade continuity or release approval. G-N5 through G-N8 remain open.

Host run 50271018188 passed 368 app and 58 shared cases. Follow-up:
surface save failure in the focused budget sheet, offer a user-triggered
retry only for WriteFailed, and withhold it on an unverifiable revision.
Exercise staged v2 ciphertext at five cut points and a competing session.

### Lab only · inspect a pending transfer without a second POST

GET /transactions/transfer-receipt accepts the original Idempotency-Key in
a header under session authentication. Only the same actor and two current
owned IDR accounts can return the verified posting IDs and signed amounts.
The endpoint never reserves, retries or recreates a transfer. A missing
receipt, changed evidence or loss of access does not authorize a resend.

TransferJournal implements encrypted Android command storage separately
from the book. Require explicit enrollment, the original key, cross-writer
exclusion, readback and append/confirmation-only transitions. A missing or
unreadable journal does not imply an empty one. Hardware Keystore, rollback
of an entire valid old file and physical process interruption remain unproven.
The device adapter is not enrolled by the offline app. The design lab uses
only in-memory synthetic receipt data. No HTTP transport or credentials are
active on Android. Transfer match review in the local editor requires
explicit confirmation of a distinct second operation. No change to APK,
network permission, distribution or public readiness.

The dc3828f API run 50275566021 and Android run 50275565880 passed
independently. The latter showed the second timestamp below the initial
fold at 320 dp and 150% font. Check both timestamps before scroll, then
check access to notes and both controls. Discard pending lookup authority
even on a malformed session transition.

### G-N5/6 · receipt envelope and interrupted journal publication

Baseline 60c0275 passed Android run 50277193188 (377 app and 58 shared).
The isolated API suite now compares the HTTP success envelope against
the Android host fixture after replacing only generated IDs. Recheck
creator, direct transfer nature, posted status, non-adjustment rows and
both owned IDR accounts. This is a contract test across two jobs with
mock session auth. No Android transport, credential or automatic resend.

The design lab maps synthetic book and account IDs to a synthetic grant.
It distinguishes missing evidence (also possible when access is hidden),
changed records, expiry, explicit denial, sign-out and a lost response.
Only an explicit read checks again. The ledger stays isolated.
The encrypted adapter now reserves confirmation bytes and checks an
authenticated witness. Missing or mismatched files block use, including
after an interrupted publication. Never enroll over older state. Restoring
both files together, hardware keys, OS death, physical storage exhaustion,
TalkBack, IME, frame timing and an installed same-signer upgrade remain
open. Verify both CI receipts before admission. No release decision.

### G-N5–7 · scoped journal, import, export and account checks

API run 50279917784 at 3c2270b passed all seven isolated groups, including
the normalized wire fixture and planned-leg refusal. Android run 50279917702
finished the Gradle build and tests but the preview archive exceeded its
32,000,000-byte budget. Retain that cap, the original scenario list and
pixel checks. Store a byte-identical optional motion frame once and resolve
each scenario through the manifest file field. The new negative API probe
removes ownership of a destination after posting in a disposable test only.

Exercise keyboard activation, read-only timeouts, clustered transfer times,
empty search vs internal transfer, filtered selection count, exact month
boundaries and stacked choices. Standalone Profile metadata rejects split
and shared-user packages. Metadata checks cannot prove installation.
Monorepo lint passed with warnings. Backend types passed. Legacy Vue
typecheck reports six diagnostics in immediate-section-transition and
subscriptions-overview. The web client is outside this lab change.

At b71dac0, API run 50281018110 passed all seven groups, including
post-commit destination ownership loss. All 3,997 backend unit cases
passed with the sample databases present. Android run 50281018185
reported one failure among 389 app tests. The receipt action was visible
but unfocused in touch mode. Scope keyboard mode to that host test and
retain the focus assertion and actual Enter event on both buttons.
Switching input devices and TalkBack on hardware still require observation.

### 18 December 2026 WIB · Transfer generations and import consent

Base e53ee74 passed Android run 50282467411 (389 app and 58 shared).
The next source batch requires fresh verification in both jobs.

- G-N5 checks actor, book, account mapping and the balance owner separately
  against a synthetic grant. A failed new read invalidates an older ticket.
  In the isolated server suite hold credit creation before commit, check
  absence and balances, then exercise opposite directions plus a retry.
  Reject a third active posting sharing the actor's pair on GET and replay.
  This is a read-time check, not a new database uniqueness constraint.
- G-N6 alternate two independent witness key aliases. Verify both files and
  retire the old key before success. Restored file pairs fail against the
  current key inventory. Missing, ambiguous or pre-rotation state blocks
  use and requires external reconciliation. No automatic re-enrollment or
  destruction of records. Host doubles do not test rollback of the keystore,
  OS termination, hardware key deletion, storage exhaustion or device timing.
- Require fresh affirmative review of selected similar rows, recomputing the
  preview before import. Known OFX identities remain blocked. Test dismissal,
  stale callbacks, repeated taps, 320 dp receipt details, date labels and
  recovery from invalid calendar and clock input. No client network, device
  enrollment, installation, signing, independent acceptance or release.

Follow-up on 98cb37b (isolated API run 50285536221 passed). Route
the pair count through the shared creator policy after the repository
lint boundary rejected direct queries. Include planned rows and adjustments
in that count. Exercise a concurrent same-key race with unequal amounts.
The local lint rerun and all 3,997 backend unit tests passed. Existing
Vue type errors are unchanged. New CI evidence is required for this tree.

For the local book preserve both candidates on a legacy backup collision.
On denied, expired and signed-out receipt exercises block backdrop pixels
as well as private receipt fields. G-N7 checks both ends of the synthetic
stable Profile channel for offline policy, standalone installation flags
and version names. Those checks are still metadata only.

In 50285536222 two of 398 app cases failed. Enter the CSV review
through the actual button, not simultaneous model setup and launch.
Replace the nested date scroller on narrow screens with four-date pages
and bring the active group into the form viewport. Retain visibility,
keyboard, consent, duplicate-write and invalid-input assertions.

At 12aab6b, isolated API run 50286841312 passed all seven groups
including the contested amount. Run 50286841281 stopped at compilation
of the new backup test. Theme choice is nullable when it follows the
system. Select a distinct explicit value even for that default.

At 1c47286, run 50287528972 passed 398 of 399 application cases
and 58 shared cases. Calendar visibility, privacy pixel checks and
backup collision tests passed. The new import case timed out waiting
for review on a cached model. Use the ActivityScenario wait pattern of
the passing CSV/OFX tests for both async boundaries and verify the initial
selection as well as the two resulting transactions and single batch.

09f3dfe passed Android run 50288819512. All 399 app and 58 shared cases
passed without skips. All baseline scenarios remained, with 423 static
screens and 194 motion samples. Pixel review found a faint time error at
the scroll boundary and misleading format feedback for 2026-02-29. Pin
each error outside the fade. Check an actual leap day, reversed range,
whitespace and malformed dates. Only a genuinely empty field removes a
bound. No change to the server suite or API since 12aab6b.

## Portfolio review and export read-back

Parent cbb3839 passed Android run 50290161690 with 399 app tests and 58 shared
tests. That evidence applies to the parent only. See the push run for this tree.

- Rehearse the selected trades against the dated portfolio history. Show fees
  and remaining cash or a blocking cause. Invalidate the projection on every
  selection change and check it again before posting. Edited events retain
  their incoming identity even across a change of event kind.
- Reject an oversized paste as a whole in the statement, register and portfolio
  flows. The previous field stays visible and cannot be submitted until edited.
- Bind the document result to one outstanding request. Close the destination,
  then compare its length and SHA-256 with the bytes written. Distinguish
  mismatch, inaccessible read-back, cancellation and write failure. Never
  silently retry, delete the document or persist a permission.
- The stream tests exercise synthetic providers. Rendered outcome examples
  use explicit UI states. No live picker, remote provider durability, physical
  device, real account or production readiness is implied.

## Locating a blocked trade and checking export feedback

Android run 50324632228 at 4844dbc passed 409 app and 58 shared tests.
Inspection of the 320 dp / 150% capture showed the blocking row below the fold.
The warning now names the security and links to the row without changing the
selection. A blocked summary no longer labels a missing projection as cash
after import. Follow-up tests navigate to the row and correct the selection.

The export footer is scoped to the reviewed options. Its three examples now
exercise the model through synthetic ContentResolver streams, including a
duplicate document callback, a same-size change and a denied read. No external
picker or physical provider is involved. See the corresponding push run for
the result on this revision.

## Transfer authorization timing

Parent 9114702 passed Android run 50326393248 with 410 app and 58 shared
tests. Check the new push run separately. The lab now snapshots the journal
and account mapping before requesting synthetic grants. A single-use response
must match the active request, account pair, book and actor. A changed journal
requires a fresh read even if another writer has already confirmed both legs.
A new receipt lookup also invalidates the prior proof in shared code before
reading storage. These tests do not establish real server authority or prevent
an intentional new transfer with a different key after fresh authorization.

## File results, migration identity, transfer comparison and storage recovery

Parent 9b1ca97 passed Android run 50329574913 with 413 application and 59
shared tests. Use the corresponding push run for this revision.

- One pending document operation covers CSV/OFX, register, portfolio, Money
  and statement panels. Reject mismatched destinations, late or repeated
  callbacks and non-document URIs. Check known provider size against actual
  bytes without trusting it for allocation. Unknown size remains supported.
- Register review is scoped to the exact book, date order, format, preview
  and single confirmation. New fingerprints preserve row multiplicity while
  ignoring input order. Existing ordered hashes are still checked. An old
  hash alone cannot reconstruct the order-independent identity.
- Show all matching transfer debits in the same pool and prioritize exact
  references. An edit excludes its own posting. Stepping through comparisons
  cannot authorize a write. No changes to posting or balance semantics.
- Only offer delete retry when the last verified copy still exists unchanged.
  If a key remains without a file, block fresh enrollment and preserve it.
  An interrupted initial write can also produce this conservative lockout.
  Recovery requires separate evidence. Never auto-delete an ambiguous key.

The synthetic tests do not validate an actual file manager, device keystore,
process death, live identity or production readiness.

Run 50333283998 on 967db5d reached Kotlin test execution but timed out
waiting for first-run state in host renders. The new empty-book discovery
requires an alias check even before opt-in. Robolectric now explicitly
supplies test-only AES keys while still using the actual gate, AtomicFile
and codec. Platform keystore errors on device remain fatal to discovery.

Run 50339517652 on 3d8879d passed 423 of 424 app tests. The comparison
test queried the child tag inside a merged live region. Check the accessible
text on the merged parent and the warning visibility on the unmerged child,
including disappearance and restoration while navigating candidates.

## G-N5 and G-N6 · Document lifetime and synthetic authority

Run 50341021090 at 100998e passed 424 app and 59 shared tests. Its unique
PNGs used 31,448,412 of 32,000,000 bytes. This is the parent receipt only.

- Register the picker outside moving sheets. Retire a cancelled read before
  interrupting it. Check cancellation inside the bounded stream loops and
  before parsing. Close an active stream off the UI thread on cancellation.
  Two read workers limit blocked providers across model changes.
  If both remain blocked, subsequent reads must wait or be cancelled.
- Bind synthetic grant answers to the issuing revision and request. Check
  again before reservation, lookup and receipt inspection. The serial lab
  source cannot establish real server authority or cross-device freshness.
- Verify the pending book with the currently resolved key before publication.
  Test key loss and replacement, cold model state, picker recreation and
  delayed callbacks. Exercise a journal beyond the 4 MiB bound without
  truncating history on rejection. These tests do not kill an OS process.
- Fit date order choices to measured text. Identify an existing trade that
  would fail after a backdated insertion. Preserve the duplicate rule and
  indicate that identical executions may require separate review.

Candidate verification requires its own host run. Device and isolated
server evidence remain separate. No changes to transport or distribution.

Run 50346085559 at b08d9d6 passed 434 app and 59 shared tests. Its 565 PNGs
used 31,557,663 bytes. At 320 dp and double text size, the lower viewport
fade crossed the selected date order. Keep the edge clear in large-type
import choice forms. Group the existing trade with its symbol and provide
a way back to the problem after scrolling. Recheck on the next host run.

## Register entry and bounded import work

Parent fb63f1f passed Android run 50347717238 with 434 app tests and 59
shared tests. The next candidate needs independent build and PNG verification.

- File and paste are exclusive entry methods. The draft stays in the current
  composition only. Show date examples, a collapsible guide, one active
  submission path and a distinct reading state. Retain explicit review and
  consent. A blocked review can return to source selection without a write.
- Hold at most two blocking document slots across model replacements. Reject
  a third read promptly instead of retaining a queued URI. Metadata queries
  accept a cancellation signal. Actual provider exit releases the slot.
- The isolated authority has a 60 second request budget including wait time.
  Reject stale grants at acceptance, reservation, lookup and receipt handling.
  This is a synthetic limit, not a live service contract.

No device, signing, release or server integration evidence is implied.

## Register correction, statement entry and interrupted storage

- Accept UTF-8 comma or tab YNAB registers and keep transaction and replay
  identity across delimiters. Retain the semicolon Wallet contract. Refuse
  currency-only amounts, repeated currency prefixes, mixed date separators,
  ambiguous transfer labels and a 201st CSV column. Keep rejected data rows
  visible even when none qualify. A pasted register is editable on return
  from review in the same composition. Consent must be renewed.
- Use separate file and text modes for statements. Keep document preflight
  distinct from local CSV mapping and disabled server processing. Align the
  CSV, OFX and Money entry screens with register and portfolio workflows.
- Authenticate the prior book before recovery can discard pending bytes or
  promote a backup. Verify staged journal bytes, live key and prior witness
  before finishing replacement. These checks cost extra reads and decryption.
  They cannot guarantee atomicity across the file and platform keystore.
- Exercise blocked imports, content correction, interrupted writes, key
  replacement and permission expiry. Check the exact candidate run and all
  prior captures before acceptance. Hardware, live transport, signed updates,
  complete route coverage and independent release review remain open.

Run 50351549408 at b13f983 failed two of 439 application tests. The fixed
cancel action has no scroll ancestor. Assert its visibility directly. Two
blocked opens also delayed admission of a third request. Reserve capacity
before dispatch, releasing on job completion including pre-start cancellation.
Keep both old providers blocked until the third request has been refused.

Run 50352823634 at 6ca38d4 passed 446 of 450 app tests. Four new host
cases timed out while polling background completion without driving the
paused main queue. Use the Compose idle barrier in those predicates. Keep
the original deadlines, both close counts, admission checks, actual clicks,
review state and unchanged-ledger assertions. Await the new revision's CI.

## G-N5 and G-N6 · Permission changes during publication

Parent 4d07a19 passed Android run 50354198214 with 450 application
and 59 shared tests. This revision needs its own Android and isolated API
results. The two jobs use the same receipt fixture with normalized IDs.
They do not connect the Android app to a live server.

- On the isolated HTTP path, pause the account owner query for a new
  reservation, a replay and a receipt lookup. Change ownership in a second
  transaction. Check both balances and postings, then exercise a burst of
  six identical submissions and four receipt reads after restoration.
- Recheck grants after disk waits and serialize local publication with
  synthetic revocation. Refuse stale tickets even after a successful rename.
  Preserve a committed intent for read-only review. Never infer permission
  to send again. Hide the receipt and the background on a late response.
- Keep journal reads observational. Compare staged data in 8 KiB chunks
  and test both sides of the chunk boundary and the 4 MiB ceiling. No
  device latency, system process termination or hardware keystore claim.
- Distinguish import source and date selection. Show both date orders in
  words and numbers. Group rejection reasons by row. Omit duplicate account
  projections for a register that has already been imported.

Real identity integration, physical accessibility and performance checks,
installation, signing and distribution remain open.

## G-N5 and G-N6 · Owner projection and register integrity

Isolated API run 50402716481 at abfa71c passed all seven groups including
permission changes at the three barriers and simultaneous equal requests.
Require fresh results for the expanded tests here.

- Project the selected account IDs, user IDs, ownership flags, currency,
  activity status and current balances from the isolated accounts endpoint.
  Check that an accepted share differs from an owned account. Verify the
  projection before and after posting, revocation and restoration. The
  Android host tests use the same normalized contract. They do not make
  network calls. The source is still synthetic and cannot grant live access.
- Read account facts after journal observation. Reject incomplete, shared,
  duplicate and stale replies. A newer read supersedes an earlier one even
  when the later lookup fails. Do not hold the session monitor while waiting.
- Refuse ambiguous nonzero amounts like 12.000. Show the interpreted date
  range. Keep invalid rows visible even when the valid subset was previously
  imported. Bind undo and completion to the exact import and ledger.
- Index reciprocal transfers, categories and payee labels per import.
  Compare all 63 nonempty subsets of six Wallet postings to a direct scan.
  Check both 2,000 ambiguous postings and 1,000 distinct pairs at the limit.
  These are correctness cases, not a phone performance measurement.

## G-N6 · Import storage visibility and large text

Android run 50402716480 at abfa71c passed 458 app and 61 shared
tests. Its 569 PNGs retained the earlier 440 static and 194 motion
scenarios and added the obscured late receipt. The 320 dp register
header was partly scrolled off the top at 200% after selecting the
second date order. Use a compact format line and shorter input labels
with full spoken names. Assert header and pinned action clearance.

The expanded isolated API run 50403684568 passed all seven groups on
14e0b87. Its server source and isolation tests are unchanged here.

- Distinguish session changes from successful device publication on
  register, statement CSV/OFX and portfolio result panels. Observe a
  publication counter so rapid storage state changes cannot leave the
  last save mislabeled. Only retry a known failed write and only from
  its current session. Do not resubmit an import.
- Exercise interrupted replacement, lost acknowledgement, verified
  readback, undo, conflicting copies and temporary sessions. Check the
  encrypted round trip of 1,000 paired transfers and reordered replay.
- Use the run for this tree for actual results. No physical device,
  live integration or release acceptance follows from these host tests.

Android run 50403684573 at 14e0b87 also passed. This result precedes the
storage UI, persistence and large-text fixes above.

## G-N5 and G-N6 · Captured isolated responses and storage pressure

At 213ee5e, Android host run 50404848189 passed 473 app and 61 shared
tests. Its 571 synthetic PNGs retain the earlier scenarios. The capture
budget remaining was 197,479 bytes.

The isolated PostgreSQL suite now exercises an independent IDR 31,700
transfer and checks the projected account responses before posting, after
posting, during owner loss and after restoration. Retain the synthetic
IDs, exact receipt body, status codes and two allowlisted response headers
for disconnected Android playback. Never copy a session, request, user
record or arbitrary error body. This is a test bridge between independent
jobs, with no live account or network permission in the Android app.

Compare the final published ciphertext using the bounded 8 KiB reader
and reject an unfinished replacement. Hold a writer across 2,000 state
changes and check publication count, readbacks and the last revision on
success and after failure. These measure work, not phone latency. Check
the exact runs for this revision before using these results.

## G-N5 and G-N6 · Replay, document deadlines and import review

Isolated book run 50408163504 passed all seven groups on 786cc50.
The Android test fixture is the exact synthetic observation from that
run. The API and PostgreSQL job and Android host run independently. On
the host, reopen a real temporary encrypted journal, recheck the owner
projection after a receipt arrives, reject a removed account even without
a local notification, and reconcile only the original pending command.
Changing a balance is allowed. Changing the owner is not. No POST, network
permission or authenticated service has been enabled in the app.

- The document reader has a 30-second experimental UI deadline. The two
  slots cover provider cleanup as well as reading. A late file cannot
  supersede a new preview. A supplier that ignores cancellation can still
  hold a slot until both operations actually return.
- The YNAB and Wallet review separates opening balances, income, expenses
  and internal transfers. Inspect a pair once by either original row
  number, filter events or search within the preview. No search or filter
  selects a subset to import. Reconfirm after leaving the detail view.
- For non-ISO YNAB dates with materially different interpretations,
  compare the same example from the input, recompute the other preview
  on the parsing worker, and discard approval on switching. Do not
  retain a document URI, CSV table or search in persistent state.
- The host exercises an injected deadline, output snapshots and synthetic
  ledger data. Physical lifecycle, handset timings and live authentication
  remain unverified. Use the CI result for this revision for test counts.

Android host job 155527548380 at 786cc50 also passed before these changes.

## G-N5 and G-N6 · Bank and broker import consistency

Android run 50408163485 at 786cc50 passed 475 app and 61 shared tests.
The next revision extends the register review work to bank and trade files.

- Recognize a lone debit or credit column and state its direction in the
  mapping step. Do not guess based on column position. Disable overlapping
  mappings, reversed known columns or incomplete debit and credit pairs.
  Show an example for local dates and clear the order on column change.
- Use the same strict local date parser for trades and statements. Decline
  ambiguous three-zero grouping for nonzero trade units, prices and fees.
- Accept the bounded OFX processing instruction in the XML header.
  Decline corrections, currency overrides and mismatched statement or
  record boundaries in the supported subset. Two rows sharing an OFX ID
  with different posting dates or amounts are both blocked. Check the
  original posting facts after encrypted reopen. No automatic correction,
  multi-account or full OFX compatibility is implied.
- Separate file guidance and paste state in the YNAB sheet. The file
  illustration is decorative. The count is text, and does not replace
  byte, row or format checks.

References include the [OFX 2.2 specification](https://financialdataexchange.org/common/Uploaded%20files/OFX%20files/OFX%202.2.pdf),
[OFX Banking](https://www.financialdataexchange.org/common/Uploaded%20files/OFX%20files/OFX%20Banking%20Specification%20v2.3.pdf),
[Actual file import](https://actualbudget.org/docs/transactions/importing/),
[Android AtomicFile](https://android.googlesource.com/platform/frameworks/base/+/HEAD/core/java/android/util/AtomicFile.java),
and [Kotlin interruptible execution](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/run-interruptible.html).

Android run 50409331607 at ed01918 passed 488 app and 61 shared tests with
574 synthetic PNGs. This includes the captured PostgreSQL replay. The
following revision adds the bank and broker changes above and a compact
type picker to keep all register filters reachable at 320 dp and 150%
font size. Use the matching run for these new checks. Physical performance
and release remain open.

Run 50410686793 on dffe4f6 had one failure out of 559. The compact
type picker merged the live count into its button semantics. Surface
that count independently and keep the same merged-tree test. The new
run must verify both the search text and the result after filtering.

## G-N2 / G-N4 · Route reconstruction against the frozen web router

Baseline 86a47ef passed 498 app and 61 shared tests. The router still
matches bff4764c6403540bafcf903acb06f3f8c698ed0c. RouteCoverageTest reads
the 96 records in order and asserts their destination, book identity and
the absence of document requests. It includes 14 parameterized records,
missing targets, stale books, aliases, archive navigation and first use.
RouteGuardTest applies synthetic access conditions after redirect resolution.
Explicit sign-in demonstrations in a local book have their own guest state.
No route grants real access or accepts reset credentials or external links.

Search also exposes ten nested shortcuts with return to the directory.
Previous budget links open a read-only period with journal drill-down.
The structural cases include actual Compose input and destination checks.
This change does not certify the business logic of all 87 component pages.
Keep production auth, device acceptance and the release gate open.

References include [Vue redirect guards](https://router.vuejs.org/guide/essentials/redirect-and-alias.html),
[Android conditional navigation](https://developer.android.com/guide/navigation/use-graph/conditional)
and [Compose navigation tests](https://developer.android.com/guide/navigation/testing/compose).

## G-N2 / G-N4 · Seven redirect contracts and offline planning

[Android run 50414145293](https://github.com/man612/Kasana/actions/runs/50414145293)
at 4021682 passed 507 app and 63 shared tests, including the inventory
matrix and real Compose text entry for the nine structural paths. The
seven redirect-only records now have structural evidence. The two parent
layouts remain open for real sessions and device navigation. The other
87 records have dispatch coverage only at this level. Keep the non-route
and physical checks false. Structural verification is limited to the
internal route contract and is not a feature or distribution approval.

The next batch covers the following parts of those pages.

- Planning. Compare active goals against median complete-month surplus,
  prioritizing by deadline and separating amounts due in 30 days. Reprice
  historic closes at current shares and try a monthly deposit without
  editing. Track daily allowance, projected spending or income, category
  allocations and monthly totals. Filter planned entries without posting.
- Recurrence. Preview 30 days including today, showing the next overdue
  period separately. Bound installments by paid and skipped periods.
  Unknown amounts are not treated as known zeroes. Preview up to six dates.
- Analysis. Reconcile day and seven-day blocks, matched-day comparisons,
  six-month pivot series and posted account movements. Reach the journal
  with the selected filters. Account movement uses actual posting dates.
  Cash-flow reports use the existing net refund attribution.

The local IDR projections are estimates. No scheduled bank operation,
historical allocation claim, FX, or server-backed progress update.
See the checked-in goal-math, use-goals-feasibility, tracker-insights and
report-periods sources, [custom report dimensions](https://actualbudget.org/docs/reports/custom-reports/),
[transfer treatment](https://actualbudget.org/docs/transactions/transfers/),
[date handling](https://developer.android.com/reference/java/time/LocalDate)
and [rounding](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/math/RoundingMode.html).

### Section navigation and display choices

The original planned parent maps detail pages to two lists. Four settings
parents select ordered child pages. SectionTabs exposes those destinations,
preserves a directory return and refuses stale or busy switches. AI health
is a local exercise. Compare the original component lists in RouteCoverageTest
and the actual taps, selected states and detail returns in LabRenderTest.

Appearance has three theme modes, three accents and a workspace gesture
switch. Old local books keep blue and swipe enabled. Indonesian and English
preview numbers and dates with unchanged currency. Persist choices only
with the existing optional book save. Check the display contrast matrix,
restart, large type and horizontal input. Other locales and online profile
sync remain outside this lab.
See [selection semantics](https://developer.android.com/develop/ui/compose/components/radio-button),
[touch targets](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)
and [pointer handling](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/understand-gestures).

Run 50415327378 rejected a new split-refund test because its sample credit
predated the purchase. The case now selects a valid earlier purchase via
refundCandidates. The date guard and the net-allocation assertions remain.

### History review, currency usage and contribution reports

Compare pages/automations/components/apply-to-history-dialog.vue and
pages/optimizations/index.vue with the native picker. Only eligible
imported entries can be changed. Review the proposed note, category, payee
and tags per row. The preview shows at most 500 pending changes from the
latest 5,000 eligible entries. A replacement book invalidates the preview
and prevents the undo action from overwriting later changes. The local AI
indicator describes test profiles only.

The IDR beta mirrors the locked control and account count in
settings/subpages/currencies. The investment contributions report groups
external capital by calendar month or quarter with explicit partial periods.
Compare with the previous window through the corresponding day and use
net journal cash flow for the savings denominator. Suppress zero baselines
and non-positive savings. Funding remains separate from journal entries.
Compare contributions-derivations.ts, the calculator FIRE link,
[rule selection](https://actualbudget.org/docs/budgeting/rules/),
[immutable UI state](https://developer.android.com/develop/ui/compose/architecture)
and [stable row identities](https://developer.android.com/develop/ui/compose/lists).

[Run 50416327164](https://github.com/man612/Kasana/actions/runs/50416327164)
at a32d143 passed the refund correction, planning and reports, all four
settings tab contracts, both planned parent returns, large-text controls,
display preferences and legacy-book defaults. The inventory now records
navigation evidence separately for those five parents without promoting
any child workflow or production feature on menu evidence alone.

### Journal selection and rule review

Run 50417371108 timed out opening a rule after filtering. Use a keyed
review action that releases text focus. Verify the selected panel and
rule before checking the async result and the original single-row undo.

The journal now supports a reviewed payee change, optional default tags,
explicit tag replacement and group creation or joining. Validate membership,
size and eligibility again before committing. Group sorting reuses the
account natural-name comparison. Metadata changes keep balances intact.

### Account credit, payday and budget pace

Manual IDR account type and limit edits retain the opening balance and all
journal amounts. Credit estimates default to negative balances as debt.
Switch individual accounts to remaining credit to model the other
convention in common/utils/account-balance.ts. This view is local to the
panel and never changes net worth. Report excess over the limit separately.

General settings save the payday locally. Use days 1–28 as in
settings/subpages/general/rows/payday-row.vue. Both the shortcut and date
picker resolve to a fixed inclusive range ending on the book date. The
date picker retains the other journal criteria. No income is inserted
and no budget month is shifted.

Compare pages/budget/helpers.ts, panel-pace-section and
panel-scheduled-section. The plan and individual lines compare elapsed
days to net usage. Reserve outstanding planned spending including overdue
entries in the same period. Exclude transfers and uncovered split amounts.
Projected balance includes planned income but daily allowance excludes it.
Recurring rules without planned records are outside this calculation.

Journal references include transactions-list/bulk-edit-dialog.vue and
sort-groups.ts. See also [date arithmetic](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/time/LocalDate.html),
[locale comparisons](https://developer.android.com/reference/java/text/Collator)
and [Compose selection and touch targets](https://developer.android.com/develop/ui/compose/accessibility/api-defaults).
These checks use synthetic data. Device, backend and release gates remain open.

Run 50448904470 reached both new reviews but timed out waiting for
commit results. Release text focus before group review. Check the visible
enabled confirm actions through Compose accessibility semantics and
assert the exact result, error state, destination and undo. The existing
touch tests for history and batch delete remain in place.

Run 50449798400 passed the selected history update. Account edits and
group creation both entered saving but polling a captured model timed
out. Synchronize with the host main looper on each poll, preserving
the 20-second deadline and result checks. Exercise group confirmation
through both pointer input and the accessibility action in separate tests.

### Nested sections, auth layout and unavailable destinations

The 6095fbf baseline passed 546 app and 63 shared tests in
[50450444692](https://github.com/man612/Kasana/actions/runs/50450444692).
All 446 earlier static and 194 motion samples survived, with one new
budget capture. PNG headroom was 26,825 bytes.

The web RouterTabs pushes child routes. Native system Back walks up to
32 recent sibling taps within one section. The close affordance leaves
that sequence. Only panel identifiers are held in the current ViewModel.
The two planned detail pages first return to their list. Check focus,
selection, collection positions, repeated visits, interrupted operations,
Activity recreation, directory returns and invalid AI profiles. Tab tests
do not count as child feature tests.

The auth layout offers a transient language switch. Back leaves the
exercise through the launching surface without changing the book locale.
A local book is still independent of online access. Missing details
provide a link to the owning list. Unknown input remains hidden. Even for
recognized details, only a fixed route template is shown. Direct arrivals
have no invented Back destination.

References include the pinned router-tabs.vue, layouts/auth.vue,
routes/guards.ts, planned/index.vue and not-found.vue, plus
[child routes](https://router.vuejs.org/guide/essentials/nested-routes.html),
[Android Back](https://developer.android.com/guide/navigation/backstack),
[restoration](https://developer.android.com/develop/ui/compose/state-saving)
and [semantic collections](https://developer.android.com/develop/ui/compose/accessibility/semantics).

### Adaptive reporting and settings

The analytics parent follows analytics/index.vue. Its executable wide
redirect selects Trends, despite the stale cash-flow comment. The side
menu uses the eight original child routes in order plus native Spending.
The settings index follows settings/settings.vue, including the Appearance
default on wide windows. Both lists support collapse, dashboard return,
a local guide and separate scroll areas. For a compact layout search for
All settings or Semua pengaturan in the directory. The ordinary local
settings index has no grant to show admin or billing. Separate exercises
are still available from the lab directory. There is no entitlement fetch.

The layout needs width >= 840 dp, height >= 480 dp and font scale <= 1.6
for two panes. Height and text thresholds are conservative lab choices.
See [Android window classes](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes),
[adaptive layouts](https://developer.android.com/develop/ui/compose/layouts/adaptive/list-detail)
and [keyboard traversal](https://www.w3.org/WAI/ARIA/apg/patterns/tabs/).
Test both widths and separate process-restored committed data from transient
Activity state. No permission, document launch, identity exercise or navigation
stack is recovered from the encrypted book. IDR account counts refresh when
the local book changes. A local formatting guide replaces an external link.

[Run 50451939061](https://github.com/man612/Kasana/actions/runs/50451939061)
on 577899c passed 554 app and 63 shared tests, including the five
parent components with redirects. The navigation inventory records these
as structural-verified only. Each parent has ordered destinations, checked
selection and history, Activity recreation, and an independent return path.
The five parents are distinct from the seven earlier redirect-only records.
No child workflow or non-route gate was promoted. The app and auth layouts
still need a real authority and device lifecycle evidence.

### Synthetic route access review and detail recovery

[Run 50452578669](https://github.com/man612/Kasana/actions/runs/50452578669)
on 317e279 passed 561 app and 63 shared tests. The verified archive has
575 PNGs and 23,936 bytes of image headroom. All previous scenarios remain.
The two adaptive parents now carry test references separate from the five
previously verified tab hosts. Their child operations remain independent.

Choose Test navigation in the directory, enter an internal path such as
/settings or /app and choose Review access changes. Hold a result, change
the sample state, then try again. A role change retires the held result
even after changing back. The UI keeps this decision outside saved state.
Exercises distinguish a guest, a pending verification, a missing base
currency, a member, billing access and an admin without billing. The
ordinary settings index keeps privileged entries hidden. A preview of a
role can be explicitly ended. No real account, entitlement or network
request is involved. Direct access to synthetic lab examples remains.

Unknown plain guest paths have a way back to first use without storing
the submitted text. Reject malformed URLs before first use. For local
books check missing records against all fourteen detail patterns. Return
direct report paths to Analysis at large font sizes. Device and connected
checks remain open. See the pinned routes/guards.ts,
[conditional navigation](https://developer.android.com/guide/navigation/use-graph/conditional),
[Compose effects](https://developer.android.com/develop/ui/compose/side-effects)
and [UI synchronization](https://developer.android.com/develop/ui/compose/testing/synchronization).

### Book operations · custom statements and budget changes

The Android lab now derives a date-bounded cash report on six surfaces.
Compare the inclusive period with the preceding equal number of days.
Account openings, posted transfers, corrections and cross-period refund
timing explain changes in the selected bank balance separately. The
breakdowns reuse the journal's payment, account, category and payee
semantics. Only cash flow in the selected scope goes to document export.

Budget layout drafts support group management, line placement, ordering
and shifting unspent assignments without making a ledger transfer.
Validate the source plan, unchanged line membership and total allocation
again on submission. Use the current monthly plan, never the archive.
Reopening committed data requires explicit local storage opt-in.

Host checks use synthetic data. No connected reporting, exchange rates,
funding pool, external document provider or device acceptance is implied.
Compare the pinned pivot-report/index.vue, budget/components/manage-layout-dialog.vue,
[report filters](https://actualbudget.org/docs/reports/custom-reports/),
[allocation moves](https://support.ynab.com/moving-money-in-your-plan-ryyCKbBJi)
and [Compose state](https://developer.android.com/develop/ui/compose/state-hoisting).

### Local plans and existing payments

Match the current bill against ordinary posted entries with exact account,
direction, amount and configured payee. Compare the whole-day tolerance
in packages/backend/src/services/subscriptions/period-match-window.ts.
Review a single candidate before linking. Reopening the last resolved
period deliberately keeps its transaction. No automatic debit or deletion.

Tracker category limits can be edited, reordered and removed. Nested limits
use the nearest matching category and account for splits and linked refunds.
Check category migration and ownership before persisting. Preview and adopt
a monthly goal amount or distribute one envelope across active goals by
deadline. These amounts affect plans only. Reject stale book submissions.
Exercise the screens and storage round trips with synthetic host tests.

### Manual investment returns and payment selection

The previous host attempt stopped at the payment candidate loop. Enumerate
entries with their indices. Verify the payment, savings and tracker changes
together with the new return panels on the next host run.

Use chronological closes and external cash movements for manual portfolios.
Keep missing historical prices visible, including when a later price exists.
Include quiet holding days through the selected cutoff. Only offer a valid
annual rate to the calculator after 365 days. For venture cash flows use
actual dates, explicit fees and carry, same-day residual values and a single
sign transition. Decline ambiguous yields. These calculations use offline
sample data and manual marks. No external pricing or order submission.

### Loan and journal controls

Compare the web loan aggregate-metrics, paid-off-stats and loan-balance-series
helpers. The lab uses only manual IDR balances. Show the share of outstanding
loans repaid, balance-weighted rate, coverage of projected interest and
upcoming dates. Build the actual principal history from posted transfers
and corrections. Do not infer a settlement date from an empty opening.
Simulate an alternative monthly plan or solve for a target duration. A
reviewed save updates the plan and event history without posting money.
Do not convert a matched bill entry to a loan transfer.

The filtered journal supports changing payment methods, adding to or
replacing notes and clearing payees, tags or reference numbers. Validate
every selected row at commit. Retain undo. The preview writer also tries
PNG Up on identical rows, with the existing full decoded pixel check.
All UI and calculation changes require the corresponding host run.

### Selection, journal views and tracker amounts

At 309a5cb the Android module compiled again. Its host run
[50485333582](https://github.com/man612/Kasana/actions/runs/50485333582)
reported two timeouts waiting for the main thread after bill matching
and tracker creation. Drain the Compose host queue while polling the
save flag and retain the original timeout and data assertions.

- Trash search considers either transfer leg and filters by record type.
  Review a bounded set of whole batches. The preview excludes plans from
  balance changes. Reject missing keys and stale books instead of widening
  to all items. Permanent deletion retains the existing reference cleanup.
- The journal can filter by split, missing tags or notes, reference, link,
  correction, CSV provenance, bill payments and loan transfers. A saved
  view can be renamed, reordered or updated with reviewed criteria.
- Tracker lines and unallocated shares drill into a transient journal
  scope. A split refund reduces only its attributed amount. Scoped exports
  keep the original amount and the signed contribution in separate fields.

The inventory describes local operations. All affected route statuses
remain partial. Use the run for this tree before accepting these changes.

### Android lab · 40 functional checks after c42ac34

Use the Android job on the exact tree for results. Numbers below identify
user checks, not route completions or individual JUnit cases. Each group
names the nearest regression suites. Some cover calculations only. Screens,
physical accessibility and server behavior need their own acceptance.
The earlier bill matching, saving proposal and tracker editor in c42ac34
are excluded from this count even though the compile fix restores them.

#### Bill calendar

See BillBalances, PlanningInsightsTest and
LabRenderTest.switchBillProjectionAccountTermAndIncomeWithoutPosting.

1. Project one manual account from its posted balance without including another account or a separate plan.
2. Switch the horizon between 7, 30 and 90 days, including the observation day and respecting installment limits.
3. Find the first negative daily close and the lowest close even when a later deposit covers the gap.
4. Withhold projected income and compare closing balances without posting an entry.
5. Identify excluded schedules with missing amounts, unresolved arrears or missing dates. Count unassigned schedules separately.

#### Manual investments

See InvestmentReturnsTest, ReturnsPanel, InvestmentCalculator and
LabRenderTest.manualReturnCutoffChangesTheResultWithoutUpdatingTheBook.

6. Choose a past cutoff and inspect the portfolio value without borrowing a later price.
7. Measure cumulative performance independently of external contributions and withdrawals.
8. Annualize a sufficiently long holding, including quiet days through the cutoff.
9. Use an eligible historical rate and ending value as calculator inputs after an explicit choice.
10. Reconcile dated contributions, withdrawals and net funding over a custom interval.
11. Calculate one venture's dated return after entry fees, follow-on capital and carry.
12. Combine venture cash flows on a platform and withhold a result if a required same-day valuation is missing.

#### Loan review

See DebtPlanningTest, DebtPanels, LoanPanel and
LabRenderTest.debtReviewCancellationAndSavedPlanAreSeparatedFromPayments.

13. Inspect repayment progress and the annual rate weighted by remaining debt across active loans.
14. Check monthly commitments and distinguish missing plans from loans with a usable interest projection.
15. Prioritize balances by payment date or highest rate.
16. Reconcile principal changes by day, distinguishing transfers from balance corrections.
17. Inspect settlement date and months ahead of term when there is a recorded closure.
18. Review dated installments broken down into principal, interest and remaining balance across short months.
19. Solve for the lowest whole-rupiah payment meeting a target duration and lender minimum.
20. Compare payoff duration and interest with the current plan before deciding.
21. Cancel or save a reviewed plan to history without recording a payment.

#### Journal batch changes

See JournalBatchTest and LabRenderTest.appendedBatchNotesPreviewAndUndoAcrossTwoPostedRows.
Check the preview and undo. Invalid rows must reject the entire selection.

22. Change the payment method.
23. Append to each selected record's own note.
24. Replace notes across selected records.
25. Clear payees without clearing unrelated fields.
26. Remove tags from the selected records.
27. Clear reference numbers.

#### Deleted items

See TrashNativeTest, TrashSelection and
LabRenderTest.selectiveRestoreReviewDoesNotIncludeHiddenItems.

28. Search deleted batches by either transfer account, date, amount or descriptive fields.
29. Narrow by record type and sort by transaction date.
30. Review the net effect of restoring the selection per account, excluding plans.
31. Restore a subset while preserving transfer pairs and leaving hidden rows alone.
32. Permanently discard a reviewed subset and reject obsolete selections.

#### Journal and tracker analysis

See JournalQueryTest, JournalViews, TrackerLines and
LabRenderTest.recordDetailCanBeSavedRenamedAndApplied.

33. Locate incomplete records by missing note or missing tags.
34. Isolate records carrying a reference, URL or CSV origin.
35. Inspect split transactions or balance corrections independently.
36. Trace linked bill entries and loan transfers without counting a transfer as income.
37. Rename a saved search while retaining its criteria.
38. Move a saved search up or down.
39. Replace saved criteria with the reviewed current filter.
40. Open a tracker line or unallocated share and export the original amount alongside its contribution after refunds.

The calendar treats each date as a single closing balance. It cannot
determine intraday order. The January 2024 loan test explicitly starts
in that month and checks February in both 2024 and 2025.

#### Host evidence and visual follow-up

[Run 50487541849](https://github.com/man612/Kasana/actions/runs/50487541849)
on 370a364 passed 627 app and 63 shared tests with no skips. The receipt
maps 591 scenarios to 575 distinct PNGs. All earlier af868b4 case names
and scenario keys remain. Visual review caught a duplicated percent sign
on the loan detail. The same suffix was redundant on the list. Use the
existing localized rate formatter once and assert the rendered text at
0% and 12%. Check the run for the follow-up commit separately. No APK or
physical device was involved.

### Interaction follow-up to 736c24b

The menu guide uses the 20 identifiers in stores/onboarding.ts. A visit
is distinct from evidence in the book or session. Existing sample data
counts as present. The guide does not update a server profile.
Use the exact follow-up run for the following changes.

- Tag details support local rule previews based on check-reminders.ts.
  Amounts use gross posted whole IDR and a strict greater-than check.
  Rule state and reviewed row IDs are session-only. Scheduled checks
  show the book date. No background notifications are delivered.
- Account and tracker details review local invitations. Only synthetic
  addresses are accepted. No mail or actual sharing occurs.
- Review a standalone posted transaction to mark or unmark an external
  transfer. Retain one signed row and its account balance, exclude it
  from cash flow, and restore its classification before editing. The
  transaction export includes an outside_wallet ID table when relevant.
  Paired transfers, splits and protected postings cannot be converted.
- AlertSharingTest and LabRenderTest exercise these operations. No APK,
  real account or change to the production acceptance flags.
