# Lajur. · man612/Kasana

## Pintasan Yasman · `lanjut lajur paling baru`

Saat Yasman memakai pintasan ini, lanjutkan LAJUR di `man612/Kasana`, cabang `product/flutter-indonesia`. Flutter di `apps/flutter` adalah aplikasi utama. Aktifkan Codex Goals jika tersedia dan gunakan HEAD GitHub terbaru. Periksa perubahan lokal, pertahankan pekerjaan yang ada, dan cocokkan `git rev-parse HEAD` dengan SHA dari `git ls-remote origin refs/heads/product/flutter-indonesia`. Gunakan fast-forward bila checkout tertinggal dan bersih.

1. Baca bagian paling atas [handoff](docs/EXPO-HANDOFF.md), lalu [produk](PRODUCT.md), [matriks paritas](docs/FLUTTER-PARITAS.md) dan [README Flutter](apps/flutter/README.md). Baca [keputusan desain](DESIGN.md) untuk perubahan antarmuka. Ikuti prioritas terbaru di handoff dan periksa CI pada SHA yang dikerjakan.
2. Kerjakan milestone yang bisa diuji. Pakai data sintetis, biaya Rp0, uji Flutter host 320 dan 393 dp sesuai perubahan, tanpa uji zoom atau skala font. Pertahankan navigasi dan susunan tambah transaksi Kotlin. Jaga satu penulis Git. Gunakan token dan log secukupnya. Jangan menyentuh data pengguna, mengirim email nyata, menggabungkan main, atau merilis.
3. Sebelum pindah milestone, perbarui bagian teratas handoff dengan hasil, bukti uji, batas dan langkah berikutnya. Commit dan push tiap milestone teruji ke cabang Flutter, lalu cocokkan SHA GitHub. Saat Yasman meminta berhenti, simpan dan verifikasi checkpoint yang siap diserahkan.

**Keputusan tetap Yasman, 2 Januari 2027 WIB.** LAJUR khusus Indonesia. IDR adalah satu-satunya mata uang pengguna. Zona buku WIB, WITA dan WIT. Integrasi bank luar negeri di luar cakupan. Seluruh fitur AI dan otomasi berbasis AI ditunda sampai Yasman meminta kembali. Aturan kategori dan penjadwalan berbasis aturan tetap masuk cakupan. Pertahankan mesin kurs internal untuk fungsi perhitungan yang sudah ada. Pengujian HP ditunda pada tahap penuntasan fungsi sebelum rombak UI/UX.

Keputusan Yasman, 30 Desember 2026. Jalur produk ini berawal dari main. Aturan Kotlin, Compose UI, lab, checkpoint desain lama dan urutan roadmap web bersifat historis. Pertahankan riwayat, lisensi AGPL-3.0-only, pemberitahuan modifikasi, atribusi MoneyMatter, LICENSE, docs/upstream/CLA.md, identitas dan aset asli.

## Pedoman historis untuk cabang Expo

- Fokus aktif Android, acuan Moto G45. Sesuai keputusan Yasman, iOS ditunda hingga ada Mac. Pertahankan kompatibilitas Expo. Aplikasi web Vue dipensiunkan dari jalur produk. Jangan menambahkan fitur produk di packages/frontend atau membukanya sebagai alternatif di HP. Simpan riwayat dan required checks. Chromium hanya untuk pengujian tambahan atas komponen Expo.
- Satu aplikasi utama di apps/mobile, Expo Router, React Native dan TypeScript. Pertahankan npm workspaces, packages/backend, packages/shared, dan kontrak uang serta otorisasi pada [pedoman teknik](docs/ENGINEERING.md). Impor tipe bersama tanpa memasukkan Node atau Vue ke bundle.
- Indonesia, IDR, WIB/WITA/WIT, metode lokal. Pertahankan mesin kurs untuk perhitungan internal. Jangan aktifkan bank asing, mata uang pengguna lain, backup produk atau pemulihan instalasi lama.
- Utamakan mode gelap. Ubah token, komponen dan motion di apps/mobile/src/ui.tsx. Gunakan pustaka matang, aksesibilitas, reduced motion, safe area, keyboard dan Back. Untuk perubahan lintas halaman baca [.agents/skills/lajur-ui-impact/SKILL.md](.agents/skills/lajur-ui-impact/SKILL.md).
- Satu penulis Git. Periksa branch dan perubahan lokal sebelum menulis. Jangan reset database, hapus data perangkat, cetak rahasia, ganti identitas Compose privat, berlangganan, menerbitkan atau merilis tanpa otorisasi. Biaya Rp0. Gunakan data sintetis dan ID paket uji saja.
- Dari root jalankan `bash patches/runtime-dependencies/stage-ci.sh`, `npm ci`, `bash scripts/mobile-dev.sh`. Di terminal lain jalankan `npm -w apps/mobile run android` pada perangkat yang disetujui. Gunakan `npm -w apps/mobile start` untuk Fast Refresh. Lihat [setup](docs/EXPO.md).
- Uji dengan `npm -w apps/mobile test` dan `npm -w apps/mobile run test:flow` pada server terisolasi. Jalankan pemeriksaan domain terkait, lint, typecheck dan git diff --check. Pertahankan seluruh required checks. Bedakan pengujian web, perangkat, dan pemeriksaan bundle.
- Selesai berarti alur produk dapat dipakai, data tetap benar sesudah buka ulang, akses lintas pengguna ditolak dan percobaan ulang aman. Perbarui [handoff](docs/EXPO-HANDOFF.md) dengan revisi, bukti, kendala dan langkah lanjutan. Lanjutkan pekerjaan independen jika satu jalur terhambat.
- Baca [produk](PRODUCT.md) dan [keputusan desain pemilik](DESIGN.md). Pertahankan navigasi dan susunan tambah transaksi Kotlin dengan implementasi React Native. Maskot belum final. Sinkronkan perubahan produk dan satu handoff ke product/expo-indonesia. Verifikasi SHA remote. Tanpa HP lanjutkan implementasi dan uji Cloud. Laporkan pengujian perangkat secara terpisah.
