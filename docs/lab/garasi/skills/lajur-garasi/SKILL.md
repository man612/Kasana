---
name: lajur-garasi
description: Gunakan untuk merancang atau mengimplementasikan Garasi, detail aset kendaraan, koreksi nilai, dan pemilihan foto pada Lajur. Memetakan acuan 390 px ke Compose serta menjaga perilaku finansial.
---

# Garasi Lajur.

1. Temukan root Git. Baca AGENTS.md, docs/design-system/README.md, docs/lab/garasi/README.md dan DESIGN.md di folder yang sama. Untuk pekerjaan Android baca apps/android/AGENTS.md. Cek branch dan perubahan lokal. Pisahkan area agen lain.
2. Pilih satu alur. Petakan state, aksi, pembatalan, data privat dan nilai akhir sebelum memilih bentuk. Selaraskan VehiclePanel.kt dan VehiclesNative.kt dengan simbol yang masih hidup di registry. Warna kandidat di studi tidak mengubah kontrak LL.
3. Bangun prototipe lewat build.py. Bandingkan metrics.json pada 390 × 844 dengan hasil measure.py. Terapkan rasio lebar ke ruang aman yang tersedia. Pakai dp untuk geometri, sp untuk teks dan target sentuh minimal 48 dp. Jangan membekukan koordinat y hasil ukur. Uji font besar, angka panjang dan layar pendek.
4. Pisahkan latar studio, objek model yang diketahui dan foto pengguna. Hindari karangan merek, warna atau sudut. Uji tanpa foto, saat fotonya berubah, dua motor, satu mobil, aset manual dan koleksi panjang. Pakai satu bidang daftar dan satu garis rata kanan untuk rupiah. Warna konfirmasi mengikuti role aksi utama.
5. Untuk setiap perubahan, uji ulang nilai sebelum dan sesudah, pembatalan, kas, riwayat, kontrol privasi dan pembacaan TalkBack. Jalankan test_garasi.py untuk HTML. Gunakan tes Android terpisah untuk Kotlin. Catat bukti, commit dasar, ukuran, bagian yang belum diuji dan keputusan pemilik yang diperlukan.
