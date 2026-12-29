# Lajur Motion · 0.3.0 · 29 Desember 2026 WIB

pemilik meminta 57 komponen Compose yang bisa dipakai bersama di aplikasi lain, perbaikan interaksi per nomor dan tes langsung di HP. Gunakan folder studio/LajurMotion dalam checkout ini. Baca ../../AGENTS.md, KOMPONEN.md dan bagian teratas CODEX/TEKNIS.md.

## Posisi saat ini

- Moto G45 5G sudah memakai Lajur-Motion-0.3.0-verified.apk, kode 5. File berakhiran final adalah build sebelumnya dengan versi sama. Gunakan SHA-256 di TEKNIS.md. Simpan APK lama.
- Katalog 57 → Compose → pilih nomor. Profil A untuk pemakaian biasa. Tombol Uji nomor ini dan Audit 57 memakai profil Default. Bandingkan dengan referensi membuka simulasi Canvas lama. Intent --ei demo N --ez compose true membuka Compose saat Activity baru.
- Modul lajur berisi 57 fungsi publik bernama sesuai KOMPONEN.md dengan state, callback atau slot konten. Komponen tampilan menerima data dan Modifier. Palet, profil gerak dan konten dapat diganti. Lihat contoh konsumen di motion/src/commonMain/kotlin/lajur/samples/Examples.kt. Katalog internal terpisah dari lajur.kit. Nomor 55 Compose menerima input Android. Nomor 55 Referensi tetap simulasi.
- Bukti terbaru di G45-030-verified pada PC. Audit otomatis 57/57 lulus dalam 57 detik. Simpan salinan sebelum menjalankan lagi jika bukti di HP diperlukan. Desktop Cloud lulus 20 tes utama dan 12 tes dari ZIP KMP mandiri, termasuk skenario 57 contoh. Tidak ada perubahan Kasana atau Garasi.

## Yang masih membutuhkan penilaian

Rasa gerak dan profil pilihan pemilik, khususnya 18, 34, 35, 41, 44, 46 dan 56. Uji di layar aplikasi tujuan, TalkBack, font besar, animator sistem nol, RTL dan perangkat lain. Belum mengukur FrameMetrics per komponen pada versi ini. Belum ada uji iOS, publikasi Maven atau integrasi produksi. Nomor 48, 50 dan 57 memakai data contoh. Operasi berkas, clipboard dan transfer nyata tetap tanggung jawab aplikasi.

---

## Arsip 0.2.0 · 29 Desember 2026 WIB

pemilik mengonfirmasi tujuan library dengan karakter sendiri untuk seluruh aplikasinya. Ia meminta beberapa tahap dikerjakan dalam satu rilis. Preferensi profil akhir masih harus dinilai dari pemakaian. Baca ../../AGENTS.md, LAJUR.md lalu CODEX/TEKNIS.md sesuai kebutuhan.

## Versi saat itu

- PC Windows PEMILIK, studio/LajurMotion. Paket id.lajur.motion.playground, versionCode 4. Berkas yang terpasang di Moto G45 5G adalah Lajur-Motion-0.2.0-final.apk. APK tanpa akhiran final adalah pengukuran pertama sebelum optimasi. Kedua APK memakai kunci debug lokal dan nomor versi yang sama. Konfirmasi SHA-256 bila ragu. APK dan proyek lain tetap dipertahankan.
- Modul lajur berdiri sendiri. Press, Flow, Morph, Number, Magnet, Feedback, tokens, pengurangan gerak dan getar opsional. Contoh lintas tema ada di aplikasi desktop fokus. Modul motion berisi 57 studi internal. Tidak ada integrasi Kasana atau perubahan Garasi.
- Motion Lab dibuka saat peluncuran biasa. Coba, Setel dan Uji A/B. Intent --ei demo N tetap membuka contoh. Katalog 34 menyimpan urutan antarseret, 35/41/46 menggunakan proyeksi kecepatan. Nomor 55 masih simulasi dan mengarah ke input sungguhan di Lab. RenderTest kini mengirim notifikasi snapshot dan merender frame tambahan.
- Build APK di PC dan Cloud berhasil. 17 tes desktop Cloud lulus, mencakup 8 tes kit, 8 tes katalog dan 1 tes integrasi Fokus. Uji ulang dari arsip mandiri terpisah juga lulus dengan 9 tes. PC sempat mengalami konflik lock Gradle, jalankan tugas berurutan. Bukti HP dan batas metrik ada di TEKNIS.md.

## Hal yang masih terbuka

Validasi rasa oleh pemilik untuk profil dan nomor 44. Audit gesture langsung 34/35/41/46 terhadap pemutar setelah perubahan, uji TalkBack, font besar, skala nol, privasi dan performa di perangkat lain. Belum ada uji iOS, penerapan aplikasi produksi, publikasi Maven atau klaim semua demo mencapai 120 FPS. Simpan katalog referensi untuk studi internal. Versi ini adalah kandidat untuk pemakaian awal.

---

## Arsip 0.1.2 · checkpoint 29 Desember 2026 WIB

## Baca cepat

Pemilik pemilik. Folder kerja studio/LajurMotion di PC Windows PEMILIK. Proyek lokal tanpa Git pada checkpoint ini. Jangan membuat ulang atau menimpa folder tersebut dengan ZIP. Buka sebagai folder utama di Codex Desktop. Kalau memulai dengan salinan di komputer lain, buka direktori yang memuat settings.gradle.kts dan AGENTS.md. Beri tahu bila akses PC atau HP belum tersedia.

Versi 0.1.2, versionCode 3, paket id.lajur.motion.playground. APK terpasang pada Moto G45 5G saat pengujian terakhir. Nama berkas Lajur-Motion-0.1.2.apk. Build dan 7 tes desktop lulus. Semua 27 berkas sumber di PC cocok dengan ZIP 0.1.2 pada waktu serah terima. Tidak ada permintaan baru untuk mengubah kode. Penilaian akhir pemilik atas nomor 44 masih terbuka.

Katalog berisi 51 adaptasi gerak dari demo gratis transitions.dev dan 6 tambahan Lajur. Lihat REFERENSI.md untuk tautan. Tujuannya mengembangkan komponen yang kelak dapat dipakai ulang di aplikasi keuangan. Saat ini mayoritas adalah simulasi Canvas dengan data contoh. Tidak ada integrasi otomatis ke Kasana, jaminan sama persis dengan referensi, atau bukti 120 FPS di semua interaksi. Gunakan sebagai studi internal. Jangan publikasikan ulang koleksi. Periksa terms sebelum rencana distribusi.

## Dua koreksi yang menentukan kualitas

- 18 Petunjuk grafik, versi 0.1.1. Dulu seleksi langsung lompat saat jari bergeser. ChartPicker.kt mempertahankan kecepatan, menaikkan batang, menggeser sorotan dan menggulir nominal. Saat dilepas, penanda memilih batang terdekat lalu menutup. Tes geser tetap harus lolos saat waktu putar ulang dibekukan.
- 44 Filter dinamis, versi 0.1.2. Dulu Kas terlalu cepat lenyap. FilterMotion.kt menguncupkan Kas ke ×, memutarnya ke + Kas dan merapatkan tetangga. Ketuk atau seret vertikal, lepaskan, atau balik arah. Durasi 420/380 ms. Sembilan sampel dua arah identik pada render desktop. Lihat Filter-44.png di PC. Jangan menyimpulkan seluruh interaksi sempurna dari tes ini.
- Tes awal pernah membaca gambar lama. FilterTest.kt mengirim notifikasi snapshot dan merender satu frame tambahan sebelum membandingkan. Saat memperluas tes, perhatikan hal yang sama di RenderTest.kt. Tes umum hanya mencari variasi piksel.

## Apa yang penting bagi pemilik

Respons terasa cepat dan punya momentum. Perubahan angka, gesture, label, tombol, modal dan daftar punya perilaku masing-masing. Gerak saat dipakai sama pentingnya dengan saat muncul. Suka mode gelap premium, tipografi kompak, bento asimetris, aksen warna terarah. Garasi adalah acuan konsistensi komponen jika kelak masuk Kasana. Jangan menjiplak tema kendaraan ke semua layar. Minta bukti Compose asli jika menilai visual. Tidak ada persetujuan mengganti sistem desain.

Playground 1× mengikuti rancangan, 2× berdurasi separuh dan ½× memperlambat. Sistem HP pernah disetel 0,5×. Player menormalkan skala animator nonnol untuk demo. Jangan mengubah pengaturan HP. Garasi dan mesin gerak lama Kasana punya riwayat terpisah. Laporan lama menyebut man612/Kasana, branch design/garasi-material-study, commit lokal 1805592a5. Status remote itu belum diverifikasi di sini.

## Jalur lanjut jika diminta

Buka CODEX/TEKNIS.md untuk build, bukti dan batas pengujian. Bila diminta mengaudit, prioritaskan perbedaan antara pemutar ulang dan gesture. Kandidat pertama 34 pindah prioritas, 35 penggeser magnet, 41 lembar bawah, 46 geser rekening dan 55 ketik rupiah. Ini usulan, belum dinyatakan rusak. Periksa kode dan reproduksi sebelum menyunting. Untuk integrasi produksi, pisahkan perilaku dari gambar demo dan uji pada komponen Compose dengan state, semantik, fokus dan data nyata yang sesuai.
