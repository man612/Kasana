---
name: lajur-ui-impact
description: Petakan dampak perubahan desain, tata letak, komponen, animasi, atau library UI Lajur di Kasana. Cari bagian bersama dan pengecualian per fitur pada Android Lab dan commonMain. Gunakan sebelum mengusulkan migrasi UI atau saat ditanya apa yang akan ikut berubah.
---

Jalankan dari root Kasana. Gunakan Python 3.10+, JDK 17+ dan cache Gradle Kotlin proyek. Gunakan opsi -B agar tidak menulis bytecode ke repo. Tidak memerlukan jaringan, login, Gradle build, HP, atau perubahan aplikasi.

1. Pilih sumber. `--source head` membaca commit saat ini, `--source work` membaca file lokal termasuk eksperimen (default), `--source both` membandingkan kedua ringkasan. Jangan menyamakan HEAD dengan APK atau remote tanpa bukti versi. Bila commit berganti, gunakan versi yang diminta sebagai acuan terpisah.
2. Mulai dari satu pertanyaan. Contoh perintah berikut mengambil ringkasan kecil dari indeks lokal.
   - `python3 -B .agents/skills/lajur-ui-impact/scripts/impact.py --find tombol`
   - `python3 -B .agents/skills/lajur-ui-impact/scripts/impact.py ds.intent-action --source head --limit 3`
   - `python3 -B .agents/skills/lajur-ui-impact/scripts/impact.py GarageControls.kt --source both`
   - `python3 -B .agents/skills/lajur-ui-impact/scripts/impact.py BasicTextField --source both`
   - `python3 -B .agents/skills/lajur-ui-impact/scripts/impact.py 'GarageControls.kt#GarageAction' --source both`
   - `python3 -B .agents/skills/lajur-ui-impact/scripts/impact.py Cue.Success`
   - `python3 -B .agents/skills/lajur-ui-impact/scripts/impact.py UiPart.TextField`
   - `python3 -B scripts/design-system/ui_connections.py` memeriksa 61 keluarga dan jalur tambahan di salinan kerja yang memiliki LajurUi.kt.
3. ID ds.* mencakup pembungkus pilihan sesuai kolom Nama tambahan. Nama fungsi mencari nama itu saja. LajurSpacing dan Motion mencakup properti. Telusuri pemanggil perantara satu per satu dengan nama simbol. Cek definisi Kotlin dan dua pemanggil nyata sebelum menyimpulkan dampak. Pisahkan aturan bersama, gaya khas fitur, konten lokal, dan aksi bisnis. Untuk gerak, gunakan juga lajur-motion-engineering.
4. Untuk permintaan peta lengkap saja, tambahkan `--export <folder-baru-di-luar-repo>`. Jangan memuat seluruh CSV ke percakapan. Kolom langsung menandai titik pemeriksaan seperti literal dp, animasi, dan kontrol dasar. Ini juga bisa muncul dalam implementasi pusat yang sah. Jumlah pemanggil berdasarkan nama sintaksis tidak membuktikan cakupan layar, status runtime atau pemanggilan transitif. Nama ganda perlu diperiksa manual.
5. Laporkan versi, pemilik, jangkauan, pengecualian, dan ketidakpastian secara ringkas. Jangan mengubah UI, memasang library atau menerbitkan sesuatu untuk pekerjaan pemetaan.

Cache di luar repo pada direktori cache pengguna hanya menyimpan simbol, berkas, baris dan konteks fungsi. Isi sumber, parser, konfigurasi Kotlin dan registri di-hash saat dijalankan. Indeks dihitung ulang jika berbeda. `--refresh` memaksa pembacaan ulang. Jika cache Gradle belum ada atau parser gagal, nyatakan keterbatasannya dan gunakan pencarian sumber spesifik. Hindari angka lama.
