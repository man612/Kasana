---
name: lajur-motion-review
description: Audit gerak antarmuka Lajur. untuk geser, perpindahan objek, perubahan pilihan warna, skala bulan dan koreksi rupiah. Gunakan saat ada lompatan, respons lambat atau gerak dekoratif.
---

# Audit gerak Lajur.

Baca docs/design-system/motion.md dan bagian gerak docs/lab/garasi/DESIGN.md dari root Git. Bedakan parameter studi HTML dengan Motion.kt yang berlaku. Ambil rekaman pada ukuran logis yang sama ketika membandingkan dua versi.

- Tentukan objek utama, unsur yang mengikutinya dan unsur yang harus tetap diam. Tulis waktu mulai, akhir atau kondisi berhenti. Periksa apakah mata dapat mengikuti pilihan tanpa menunggu animasi.
- Pegang objek setengah jalan lalu balik arah. Coba lepas pelan, sentil cepat, geser vertikal, batalkan pointer dan sentuh lagi ketika masih bergerak. Layar harus tetap menerima input. Tidak boleh ada duplikasi fokus atau klik kendaraan tetangga.
- Uji pergantian fokus warna lewat sentuh dan tombol panah, lalu batal. Gosok penggaris, pindahkan kursor, tempel nominal, simpan lalu urungkan. Sembunyikan angka saat transisi. Pastikan nilai yang dibaca teknologi bantu sudah final dan konten lama tidak bocor.
- Matikan animasi sistem. Periksa hasil akhir identik, centang dan label pilihan tetap terlihat. Jangan mengubah preferensi permanen pengguna. Validasi 60 dan 120 Hz terpisah pada perangkat bila tersedia.
- Laporkan bukti untuk tiap mode, masalah dengan langkah reproduksi, perbaikan terkecil yang mengatasi penyebab dan status pengujian. Video sintetis tidak cukup untuk klaim performa.
