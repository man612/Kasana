# Lajur. Android · Serah terima Motion 20

> Untuk pekerjaan baru baca [perubahan arahan pasca-Motion 20](MOTION21.md) terlebih dahulu. Isi berikut mencatat riwayat dan kondisi build Motion 20.

## Mulai dari sini di akun atau mesin lain

Repo [man612/Kasana](https://github.com/man612/Kasana/tree/lajur/motion-g45), branch `lajur/motion-g45`. Nama produk **Lajur.**. Fokus pekerjaan ini Android native Compose dalam `apps/android/app/src/lab/kotlin/id/lajur/lab/`. Bahasa komunikasi Indonesia. Snapshot ini bisa dipahami tanpa riwayat chat, komputer Windows atau akses HP.

1. Cocokkan HEAD dengan GitHub. Lihat [LANJUT.md](LANJUT.md) untuk perubahan yang lebih baru. Demi keamanan perubahan lokal, gunakan worktree terpisah untuk perbandingan.
2. Baca [panduan Android](../../../../apps/android/AGENTS.md), [sistem desain](../../../design-system/README.md), [keputusan](../../../design-system/decisions.md), [tata kelola](../../../design-system/governance.md) dan [pencegahan regresi G45](performance/g45/pacing/PENCEGAHAN.md). Cari ID komponen yang relevan di [katalog](../../../design-system/components.md).
3. Cari nama panel atau kasus uji di [peta Motion 20](performance/g45/motion/panels-M20.md). Buka pemanggil, state dan jalur gambar yang terkait saja. Gunakan data sintetis. Jangan memasukkan data pemilik perangkat, token akses, sertifikat privat, log pribadi, atau tangkapan layar pelanggan.
4. Pilih tes yang sesuai, cek render yang berubah, lalu jalankan audit lengkap untuk perubahan lintas aplikasi. Publikasikan SHA yang benar-benar diuji, hasil, batas bukti dan checkpoint. Riwayat penggunaan akun, kredensial dan izin perangkat tidak ikut berpindah bersama Git.

```sh
git clone --branch lajur/motion-g45 https://github.com/man612/Kasana.git Kasana-G45
cd Kasana-G45
git status -sb
git rev-parse HEAD
git ls-remote origin refs/heads/lajur/motion-g45 'refs/tags/checkpoint/m20-*'
git merge-base --is-ancestor checkpoint/m20-cp7 HEAD
git diff --stat checkpoint/m19-cp5..checkpoint/m20-cp7
```

## Maksud pemilik dan batas desain

Pemilik meminta satu paket yang perbedaannya bisa dilihat langsung saat memakai aplikasi. Pertahankan karakter setiap halaman. Jaga kesamaan peran komponen, kepadatan, material, ikon, bahasa, dan perilaku. Tampilkan lokasi untuk mengecek perubahan dengan presisi. Beri satu APK uji setelah validasi dan checkpoint per tahap. Hemat konteks dengan pencarian terarah dan ringkasan hasil. Hindari mengirim video atau gambar besar tanpa permintaan. Jumlah tes yang lulus, jumlah layar yang diubah dan persetujuan visual adalah tiga hal berbeda.

- **Tema dan optik.** Pertahankan kelima permukaan Grafit, Pekat, Arang, Baja dan Klasik, mode terang/gelap, aksen, merek serta logo institusi. Kartu bersarang dan kolom input harus bisa dibedakan dari alasnya. Kaca air navigasi dan tombol tambah harus bening, dekat warna tema, serta memiliki momentum terbatas. Pantulan pada ikon halus. Pertahankan jalur solid, perangkat ringan dan pengurangan gerak. Nominal tidak boleh ikut tersampel kaca.
- **Saldo dan privasi.** Sembunyikan nominal saja. Pastikan nama dan daftar rekening, navigasi dan panel lain tetap tampil. Pada kartu dompet yang disembunyikan tidak ada deretan bintang pengganti. Periksa perubahan digit, penutupan dan pengisian bar komposisi, label aksesibilitas serta kembalinya bentuk mata ke 1:1 setelah ditekan, dibatalkan atau diketuk cepat.
- **Navigasi.** Pertahankan transisi antarhalaman termasuk Jurnal dan Aktivitas, indikator dan ikon aktif yang terkoordinasi. Pergantian tab utama kembali ke atas, ketuk dua kali tab aktif menggulir ke atas. Jaga pemulihan draf, pencarian dan arah kembali dari submenu. Sisakan ruang navigasi untuk item terakhir. Tepi atas meredup saat digulir, tanpa tampilan bocor di atas judul.
- **Dasbor.** Pertahankan dompet, urutan buka dan kartu saat kembali, tarikan berlebih di atas, penataan ulang, serta nota terbaru tunggal berisi 5 atau 8 entri sesuai widget. Tanggal dipotong sesuai konteks tanpa subtotal semu. Periksa nama, ikon rekening dan ketukan setiap entri.
- **Jurnal.** Pertahankan satu nota per tanggal, tanggal persegi, tali mendahului terbukanya kertas dari nol saat menggulir. Isi satu tanggal bergerak bersama. Hindari goyangan per baris. Periksa gulir balik, hari panjang, pemilihan lintas halaman dan filter. Seluruh area ringkasan bisa membuka rincian. Ketukan Terjadwal punya aksi terpisah. Periksa kembali dari Anggaran ke Jadwal.
- **Akun.** Pertahankan swipe untuk membuka komposisi saldo, kipas kartu yang melebar, kartu turun bertahap saat mode berubah dan tumpukan rapat dengan kartu belakang terlihat saat mencapai bawah. Jangan menggeser seluruh panel sebagai pengganti gerak kartu individual.
- **Interaksi.** Fokus pada bagian yang berubah. Saat jenis transaksi berubah, indikator, kategori atau tujuan dan kontrol terkait berganti sesuai konteks. Kolom dan latar yang tetap tidak boleh mengulang animasi masuk. Jaga nominal, fokus dan keyboard. Periksa template saat transfer, gerak label, ikon, tombol, checkbox, toggle, panah, pilihan, gestur batal, dropdown yang masuk ke area pandang, isi sidebar dan modal saat masuk serta keluar.
- **Kinerja.** Target 120 Hz memberi sekitar 8,33 ms per interval. Utamakan input cepat, animasi bisa berbalik, waktu istirahat tanpa pekerjaan berulang dan pengukuran nyata. Pertahankan pengujian buka, gulir, kembali, tutup, tap berulang, teks besar, layar sempit dan mode gerak dikurangi. Ini daftar perilaku yang perlu dijaga lintas versi. Sebagian berasal dari iterasi sebelum Motion 20.

## Checkpoint dan cara mengecek

Basis `checkpoint/m19-cp5` di `a9580b40651e4b8d9e53a5ae40d0e784f5589e7e`. Semua tag tahap berikut berawalan `checkpoint/m20-`. Gunakan misalnya `git worktree add --detach ../Lajur-M19 checkpoint/m19-cp5` untuk membandingkan dengan versi lama. Hindari reset paksa pada branch bersama.

| Tahap | SHA                  | Perubahan dan pemeriksaan yang terlihat                                                                                                                                                                                                     |
| ----- | -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| cp1   | `1e172ec21`          | Kartu dan kelompok solid memiliki tepi tipis, ikon bertingkat, kolom fokus beraksen, aksi utama lebih tegas. Coba cari menu, ketik, hapus dan batalkan.                                                                                     |
| cp2   | `c2d1082cf`          | Di Dasbor cek ubin Pengeluaran dan Tagihan rutin serta Semua. Di Jurnal cek tanggal emas Terjadwal. Di Akun cek bibir kantong berjahit yang turun saat komposisi dibuka. Di Analisis cek dua bidang masuk dan keluar menuju jurnal terkait. |
| cp3   | `703c67637`          | Di tombol tambah, ganti Keluar, Masuk dan Transfer. Indikator berpindah warna. Buka tanggal, coba Kemarin, Hari ini dan Besok, lalu buka detail nota. Di Jurnal cek panel filter serta dua nilai terpisah di jadwal.                        |
| cp4   | `2d7a90e34`          | Di menu empat kotak, lihat jumlah per kelompok. Dua kolom memerlukan ruang isi setidaknya 320 dp, skala huruf maksimal 1,08 dan kelompok tanpa keterangan akses. Hasil pencarian satu kolom. Lihat juga Laporan, Tampilan dan Bahasa.       |
| cp5   | `43c058b92`          | Ikon judul panel sesuai fungsi jika ruang cukup. Judul dan tombol mendapat prioritas. Cek dialog konfirmasi dengan Batal, pencarian kosong dan peringatan gagal simpan pada simulasi.                                                       |
| cp6   | `331f4da98`          | Tekan pilihan cepat dan balik arah. Pilihan melentur, ikon menu masuk berurutan, kartu ilustrasi kosong membuka kipas. Cek pelepasan ikon setelah kontrol dinonaktifkan.                                                                    |
| cp7   | `checkpoint/m20-cp7` | Tes tambahan, tinjauan visual, perbandingan layar, identitas Profile dan dokumentasi. Tag menunjuk commit serah terima.                                                                                                                     |

### Peta keluarga dan skenario yang terdampak

Penamaan berikut mengikuti katalog. Ini peta pemeriksaan, bukan skor kelulusan per skenario.

- CP1 · `ds.card` (populated, passive, narrow), `ds.intent-action` (pressed, cancel, disabled, busy), `ds.text-entry` (focus, validation, ime, privacy), `ds.multiline-field` (expand, ime, validation), `ds.lajur-icon` (entrance, selected, readability).
- CP2 · `ds.recent-activity` (grouped, subset, empty), `ds.journal-header` (collapse, search, filter-empty, large-type), `ds.account-layers` (positive, liability, zero), `ds.cash-flow` (period, transfer-exclusion, drill-down).
- CP3 · `ds.kind-track` (retarget, narrow, busy), `ds.editor` (entry-sequence, draft, validation, ime, busy), `ds.picker` (open, select, cancel, return-focus), `ds.filter-panel` (open, apply, cancel, restore), `ds.ratio-rail` (zero, ratio, retarget).
- CP4 · `ds.directory-panel` (search, empty, access), `ds.section-tabs` (retarget, restore, disabled), `ds.selection-glyph` (selected, retarget, semantics).
- CP5 · `ds.overlay` (open-sequence, drag-cancel, dirty-guard, exit), `ds.confirmation` (enter, reverse, busy, large-type), `ds.empty-panel` (first-empty, filter-empty, error).
- CP6 · `ds.motion-icon-click` (direction, cancel, disabled), `ds.motion-select` (retarget, disabled, semantics), `ds.book-art` (once, populated, reduced-motion).

## Ulangi di cloud tanpa HP

Pakai [panduan audit host dan emulator](../../../../scripts/lab/native-preview/cloud/README.md) untuk dependensi Gradle, Python dan JDK, termasuk mesin baru dengan cache kosong. Pintasan `/workspace/.lajur-android/lajur-audit` hanya tersedia pada workspace yang pernah disiapkan. Jangan mengandalkan berkas scratch dalam percakapan lama.

```sh
python3 -B scripts/design-system/check.py
python3 -B scripts/design-system/test_check.py
python3 -B scripts/lab/native-preview/g45/check-pacing.py
python3 -B scripts/lab/native-preview/cloud/test_audit.py
python3 -B scripts/lab/native-preview/cloud/audit.py --panels
```

Jika cache Gradle kosong, tambahkan `--online`. Bandingkan dua direktori hasil dengan `python3 -B scripts/lab/native-preview/cloud/compare_views.py "$BEFORE" "$AFTER" > /tmp/lajur-views.tsv`. Baca nama yang ditandai dahulu. Termasuk gerak bila memakai `--frames`. Jangan mengganti acuan tanpa meninjau selisih. Peta dan XML tes lebih kuat daripada sekadar menghitung nama di enum. Workflow GitHub [audit Android](../../../../.github/workflows/android-cloud-audit.yml) menjalankan tes host terpilih dan navigasi emulator, dengan penanda commit `[cloud-audit]` pada branch ini jika pengiriman sudah diizinkan. Jangan menggabungkan hasil kedua lingkungan menjadi jumlah tes unik.

## Build yang diberikan kepada pemilik

Kode produksi akhir `331f4da9843bcea99f282bcd0ebeb7db33547daf`. Checkout build dan audit lengkap `3175373a1c50666f8f7d8ecca5b23c2dc3da81dc` menambah tes. Acuan tinjauan `b57b3f958fb86cb8d190039d6724e5057a96bf97`. Tidak ada perubahan ke izin, data buku, perhitungan atau merek. Tidak ada aset pihak ketiga baru. Perubahan berlaku pada pemanggil Compose terkait dalam lab. Jalur server langsung, iOS dan web tidak divalidasi sebagai bagian desain ini.

- APK contoh `Lajur-Motion20-G45.apk`, label launcher `Lajur. G45 120`, paket `id.lajur.lab.profile.g45`, versionCode 1. SHA-256 `529fc65ca2abee74604809996d02f66630028edeae89313deb88941b16375c71`. Sertifikat cocok dengan Motion 19. Nama launcher sama. Cara tercepat membedakan di HP adalah melihat kisi pada menu empat kotak di ukuran standar, warna dua ubin Dasbor, kantong berjahit Akun dan tanggal transaksi berbentuk kapsul.
- Baca [petunjuk build dan alat G45](../../../../scripts/lab/native-preview/g45/README.md). Pakai worktree uji terpisah. Salin `ProfileSweep.kt` sebagai `Sweep.kt` di paket lab, panggil `Sweep()` segera setelah `LabApp(model)` untuk build uji saja. Salin `AndroidManifest.xml` dan `g45.init.gradle` dari folder alat G45 ke direktori kerja terpisah. Dari `apps/android`, jalankan `./gradlew -I "$G45_DIR/g45.init.gradle" :app:assembleLabProfile -PlabProfileTrack=sample -PlabVersionCode=1`. Keluaran unsigned ada di `$G45_DIR/app-build/outputs/apk/lab/profile/`. Pulihkan perubahan temporer. APK uji tidak menjadi rilis publik.
- Verifikasi berkas dengan zipalign 16 KiB, apksigner, manifest, R8 dan `scripts/lab/native/check-native-pages.py`. Sertifikat penandatangan yang sama diperlukan untuk memperbarui paket lama. Repo berisi sumber dan alat uji. APK dan kunci penandatangan tidak ditambahkan ke Git. Akun lain dapat menjalankan pengujian host tanpa kunci. Jangan menghapus aplikasi atau data untuk mengatasi sertifikat berbeda.
- Untuk validasi fisik berikutnya gunakan buku contoh G45 dan skrip `measure-menus.py` serta `measure-touch.py` di folder G45. Ukur buka, gulir, kembali dan tutup pada empat tab, direktori, jadwal dan editor. Simpan pengukuran baru dengan versi, build, refresh rate dan kondisi termal. CSV terdahulu tetap baseline historis.

## Bukti dan batas penerimaan · 26 Desember 2026 WIB

- Host Compose memakai data contoh. [350 kasus](performance/g45/motion/host-M20.txt) lulus tanpa skip, meliputi 4 tab, 31 tujuan fitur dan 9 laporan. Sebanyak 148 panel masuk lewat skenario lulus dan 30 panel dirender dengan kondisi yang disiapkan langsung. Lihat [peta per panel](performance/g45/motion/panels-M20.md). Pengujian baru memeriksa dua lebar menu, hasil pencarian, ketukan Pinjaman dan kesesuaian ikon tujuan.
- [Selisih render terhadap Motion 19](performance/g45/motion/views-M20.tsv) membandingkan 562 nama yang sama di luar urutan frame. Ada 8 berkas identik, 319 dalam ambang dan 235 melewati ambang perubahan. Dua render baru menguji direktori. Tidak ada render yang hilang. Satu layar bisa memiliki banyak variasi. Status `review` di tabel ini berarti selisih melewati ambang terhadap **Motion 19**. Ini berbeda dari pemeriksaan acuan aktif Motion 20. Tinjauan kelompok kecil mencakup semua 235 hasil yang ditandai, termasuk perubahan ikon, kontras, susunan kartu, header, filter, jadwal dan pilihan. Tinjauan visual berskala kecil tidak menjamin keterbacaan setiap piksel.
- Lima belas acuan dibandingkan berpasangan, 11 dipertahankan dan dua acuan direktori ditambahkan. Verifikasi akhir hasil host terhadap 28 acuan lulus. Ambang tidak berubah. Tinjauan langsung atas 29 panel fitur dan 9 laporan juga dilakukan. Dua fitur lainnya mengarah ke tab Akun dan Jurnal. Tidak ada klaim desain khusus baru untuk setiap panel.
- [GitHub Actions 51879201276](https://github.com/man612/Kasana/actions/runs/51879201276) lulus pada `b57b3f958` dengan 51 tes terpilih, 26 acuan sebelum kedua acuan direktori ditambahkan, dan emulator API 30. Urutannya Dasbor → Akun → Jurnal → Analisis → Dasbor. Pemeriksaan isi mengabaikan area dock. [Frame pacing statis](https://github.com/man612/Kasana/actions/runs/51879206721) lulus. Pengujian alat lokal meliputi 7 tes cloud, 8 tes pemeriksa kontrak dan 10 tes pacing. Kontrak memeriksa 209 file Kotlin dan 61 keluarga komponen.
- [Workflow umum 51879206714](https://github.com/man612/Kasana/actions/runs/51879206714) gagal pada beberapa pekerjaan web, Docker dan backend. Lokal, lint dan typecheck npm terhalang berkas `packages/backend/vendor-public/sequelize-typescript-2.1.6+lajur.public.1.tgz` yang tidak ada saat instalasi dependensi. PowerShell tidak tersedia di host ini. Periksa jalur tersebut terpisah dari Android.
- Belum ada pemasangan HP, validasi GPU, pengukuran baru atau persetujuan visual pemilik. Berikutnya cek nomor build melalui SHA berkas, uji daftar di atas pada Moto G45, lalu catat temuan spesifik per menu. Jangan mengklaim target 120 FPS berdasarkan emulator. Tidak ada merge ke main atau rilis publik.
