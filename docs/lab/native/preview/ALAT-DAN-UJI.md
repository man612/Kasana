# Alat, skill dan pengujian yang bisa dilanjutkan

## Kemampuan yang perlu disiapkan

- Untuk instruksi Cloud, cari cloud-environment:cloud-environment-runtime bila tersedia. Untuk desktop ada cloud-environment:cloud-desktop. Periksa plugin-management:plugin-management dan GitHub bila perlu. Kemampuan Cloud, konektor GitHub dan sesi masuk milik akun baru. Periksa ketersediaan di sana. Akun lama tidak memberikan akses otomatis. Jangan menyalin kredensial, token, SSH, kunci tanda tangan, akun layanan atau cookie. Bundle lokal cukup untuk membaca dan memulihkan kode.
- Gunakan [Android Skills versi 1.0.29](https://github.com/android/skills/tree/c3391a1fd07434c7d4e4b34838cbca26e5f569d0). Tiga materi yang dipakai adalah [adaptive](https://github.com/android/skills/blob/c3391a1fd07434c7d4e4b34838cbca26e5f569d0/jetpack-compose/adaptive/SKILL.md), [jetpack-compose-performance](https://github.com/android/skills/blob/c3391a1fd07434c7d4e4b34838cbca26e5f569d0/jetpack-compose/jetpack-compose-performance/SKILL.md) dan [testing-setup](https://github.com/android/skills/blob/c3391a1fd07434c7d4e4b34838cbca26e5f569d0/testing/testing-setup/SKILL.md). Untuk membaca materi dan lisensi gunakan perintah berikut. Ini mengambil revisi persis dari GitHub ke direktori sementara. Periksa README dan .agents/plugins/marketplace.json sebelum memilih instalasi plugin. Tidak perlu memasang plugin untuk membaca SKILL.md.

```sh
SKILLS="$(mktemp -d)"
git -C "$SKILLS" init -q
git -C "$SKILLS" fetch --depth=1 https://github.com/android/skills.git c3391a1fd07434c7d4e4b34838cbca26e5f569d0
git -C "$SKILLS" checkout --detach FETCH_HEAD
git -C "$SKILLS" rev-parse HEAD
```

- CP32, CP35 dan CP38 memuat sumber riset, metode keputusan dan batasannya. Gunakan panduan Android Compose resmi, aksesibilitas, performa, sinkronisasi tes dan contoh komunitas sebagai referensi. Teknologi utama tetap Compose native dan Living Ledger. Jangan tambah dependensi APK hanya untuk riset atau hitung token.
- Alat bantu terdahulu di luar aplikasi meliputi Beautiful Soup 4.14.3, tree-sitter 0.25.2, tree-sitter-kotlin 1.1.0, js-tiktoken 1.0.21, Pillow, ImageMagick, Playwright dan Chromium untuk galeri. Tidak perlu memasang semuanya untuk membaca atau melakukan tes unit. Rujuk scripts/lab/native-preview/cloud/ untuk peta komponen, audit, perbandingan dan pemilihan rute.

## Lingkungan

Repo memuat sumber dan Gradle Wrapper. JDK, Android SDK, lisensi, node_modules, cache Gradle dan helper privat VM lama tidak ikut. Cek prasyarat di scripts/lab/native-preview/cloud/README.md dan scripts/lab/native/preflight.sh. Versi yang dipakai adalah Node 24.22.1 dari .nvmrc, JDK 17, JDK 21 untuk JAVA_HOME_21_X64, Android SDK 35 dan 36, build-tools 35.0.0, platform-tools, Python 3.10+ dengan Pillow 9.1+ dan Gradle Wrapper 8.11.1. Pastikan JAVA_HOME, JAVA_HOME_21_X64, ANDROID_HOME dan PATH benar. Ikuti persetujuan lisensi yang berlaku di akun baru. Jangan mengubah pemeriksaan SHA atau kebijakan installer. Hindari helper yang terikat checkout lama.

Gunakan Bash dari root checkout yang benar. Tinjau skrip di [handoff](../../../../scripts/lab/native-preview/handoff/) sebelum menjalankan. Siapkan dependensi melalui [panduan audit](../../../../scripts/lab/native-preview/cloud/README.md). Untuk mengisi cache awal, tambahkan --online ke audit.py jika diizinkan. Mode biasa offline. Catat dependensi yang gagal dimuat.

```sh
git status -sb
git rev-parse HEAD
bash scripts/lab/native/preflight.sh --require-sdk
python3 -B scripts/lab/native-preview/cloud/test_audit.py
bash "scripts/lab/native-preview/handoff/checks.sh"
python3 -B scripts/lab/native-preview/cloud/audit.py
bash "scripts/lab/native-preview/handoff/uji.sh" JournalBatchTest
```

Saat verifikasi alih akun, clone terpisah di commit 88050670e berhasil membangun dan menjalankan JournalBatchTest dengan skrip pendamping dan cache offline VM lama. Hasil 8 tes lulus tanpa skip. Itu memeriksa sumber yang dipulihkan. Mesin baru tetap perlu dependensi sendiri.

## Pengujian per tahap

1. Gunakan kode asli sebelum perubahan untuk mengambil pembanding. Pilih rute, status dan aksi, kemudian render lagi dalam locale, skala teks dan kondisi data yang sama. Skrip uji.sh membuat direktori sementara terpisah per run. Periksa log dan tes XML dahulu. Daftar [fokus CP40](performance/g45/motion/cp40/fokus.txt) merekam selektor historis CP40. Tes CP40 tambahan kini ikut pola cp40\*. Hitung nama tes unik agar tidak menghitung dua kali.
2. Contoh perintah tahap 4 setelah kebutuhan Android siap.

```sh
bash "scripts/lab/native-preview/handoff/uji.sh" BillNativeTest PlanReviewTest PlanningActionsTest PlanningInsightsTest BudgetNativeTest TrackerNativeTest GoalNativeTest DebtPlanningTest LoanNativeTest
rg -n 'fun .*([Bb]ill|[Pp]lan|[Ss]chedule|[Bb]udget|[Tt]racker|[Gg]oal)' apps/android/app/src/testLab
bash "scripts/lab/native-preview/handoff/uji.sh" 'LabRenderTest.journalSlipPlanningLinks*' 'RouteInteractionTest.billPaymentReview*'
```

3. Periksa berkas tests/_.xml, renders/_.png, geometry.tsv, interaction.tsv, visits.tsv dan returns.tsv bila tersedia. Bedakan inventaris, buka, ketuk, validasi domain dan uji visual. Utamakan cuplikan relevan dan periksa ukuran asli untuk detail. Gunakan jam Compose manual dengan langkah 32 ms untuk memahami urutan, lalu cek keadaan diam setelah transisi dan ulangi satu detik kemudian. Uji gerak dikurangi. Untuk G45 lihat scripts/lab/native-preview/g45/README.md dan performance/g45/pacing/PENCEGAHAN.md. Perlu perangkat nyata untuk bukti GPU, performa 120 Hz, suhu, IME dan TalkBack.
4. Jalankan pemeriksaan AGENTS.md termasuk git diff --check, format terarah, lint dan typecheck. Catat hasil aktual dan kegagalan lama. Jangan ubah ambang pemeriksa. CP40 memiliki 172 tes host berbeda. Daftar nama tes, pengukuran dan rute disimpan dalam docs/lab/native/preview/performance/g45/motion/cp40/. Tahap 4 memerlukan tes baru sesuai perubahan.
5. scripts/lab/native-preview/handoff/build-cp40.sh adalah resep profil lokal sintetis CP40. Dari checkout bersih dengan toolchain siap, lihat juga scripts/lab/native-preview/g45/build-m23u.sh. Reproduksi CP40 memakai bash "scripts/lab/native-preview/handoff/build-cp40.sh" 9e80e9ddd. Script membangun dari git archive sehingga perubahan belum di-commit tidak masuk. Kunci sementara baru menghasilkan hash APK berbeda. Jangan gunakan kunci produksi. Untuk checkpoint selanjutnya salin skrip ke ruang sementara, sesuaikan nomor CP, package, label dan nama output, lalu pakai SHA sumber baru. Jangan mengganti paket lama dengan nomor dan kunci berbeda. Cek contoh terisi melalui UI. Verifikasi apksigner, zipalign, aapt, izin, integritas ZIP dan SHA-256. Jangan melemahkan allowlist pemeriksaan perangkat atau menjalankan install. APK CP40 asli telah diverifikasi. Hash dan hasil ada di [catatan CP40](CP40.md). Kunci asli sementara tidak tersimpan.

## Hemat konteks

Mulai dari catatan CP terbaru dan peta tugas. Cari simbol dan pemanggil dengan rg. Baca potongan kode terarah, ringkas daftar tes dari XML dan kelompokkan gambar. Gunakan satu catatan progres yang bisa diteruskan. Simpan checkpoint lokal sesudah pengujian, bedakan SHA aplikasi dari commit tes dan dokumentasi. Catat jumlah token percakapan hanya bila tersedia. Di sesi lama jumlah input, output, cache dan biaya aktual tidak tersedia.

Untuk mengukur teks sumber tanpa menambah dependensi proyek, jalankan dari root repo dengan Node dan npm yang sesuai.

```sh
METER="$(mktemp -d)"
npm install --prefix "$METER" --ignore-scripts --no-audit --no-fund js-tiktoken@1.0.21
NODE_PATH="$METER/node_modules" node "scripts/lab/native-preview/handoff/count.cjs" 9e80e9ddd cb1e8c014
```

Argumen pertama SHA sumber dan kedua SHA pembanding. Hasil lama ada di [catatan CP40](CP40.md). o200k_base menghitung ukuran berkas dan diff, bukan token yang ditagihkan. Jangan menyalin seluruh 211 sumber Kotlin ke prompt.
