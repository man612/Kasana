from pathlib import Path
p=Path('Audit-sambungan.md')
s=p.read_text()
s=s[:s.index('## Yang')]+'''## Kontrak utama yang diterima

Paket Lajur-UI.zip berisi Lajur-UI.patch, UI-CONNECTIONS.md, Ringkasan.md dan indeks. Branch lokal lab/aturan-komponen berbasis 031368d9c1a4fb8b7222e44ef091de394b168ebe. Penghubung yang sudah ada adalah `apps/android/shared/src/commonMain/kotlin/id/lajur/mobile/LajurUi.kt`. Pakai LocalLajurUi. Jangan membuat API penghubung kedua.

**Pemeriksaan langsung terhadap paket** — 148 baris LajurUi.kt hasil ekstraksi cocok dengan ID blob a1e4f4f32 di patch. Semua 61 ID, nama simbol dan berkas pemilik cocok dengan register desain. CSV mencatat 46 keluarga lewat UiPart dan 15 lewat jalur khusus. Indeks aktual berisi 250 berkas, 669 fungsi Compose dan 129 lokasi LajurSlot di 66 berkas. Periksa kolom Jalur patch di Komponen.csv. Rujukan sintaksis mencakup tes dan fungsi senama. Ini belum menunjukkan proporsi halaman produksi yang tercakup.

**Bukti terdahulu dari ZIP** — semua 491 pasang hash dalam gambar.csv sama. Ringkasan membaginya menjadi 215 gambar dan 276 bingkai Garasi. tes.csv mencatat 110 lulus dan satu dilewati (catalogProgress, paket foto tidak tersedia). File gambar mentah tidak disertakan. Tidak ada pengulangan tes host tersebut atau pengukuran HP terhadap patch di sini.

**Batas verifikasi** — basis 031368d9c tidak tersedia pada remote yang bisa diakses. git apply --check pada salinan 51eab03f4 gagal karena perbedaan sumber. Patch tidak diterapkan pada salinan itu. Pemeriksa desain versi 51eab03f4 beserta 8 tes lokal lulus untuk revisi tersebut saja. Integrasi nyata harus memakai branch lokal yang sudah terpasang atau checkout basis yang cocok.

## Cara masuk ke penghubung

- Pasang instance LajurUi di LocalLajurUi untuk lingkup uji kecil. Untuk skala gerak aplikasi, letakkan provider di atas LabApp sebelum MotionEnvironment. Gunakan alur yang sudah ada pada Android dan commonMain.
- UiSpacing adalah object dengan ritme jarak saat kompilasi. UiMetrics mengatur ukuran terpilih per instance. Mengubah metrics tidak mengubah seluruh margin. Peta Pen mengikuti 4, 6, 8, 10, 12, 14, 16 dan 24 dp, kartu 24, grup 22, bidang 16, tombol 18, baris 64, target 48, ikon 42 dan inden transaksi 52. Radius 32 untuk sheet masih studi.
- Action, Card, Segments dan Form memiliki parameter spesifik. Aksi memiliki intent dan variant. Pakai modifier asli, satu onClick saat aktif dan hindari efek tekan ganda. Pilihan mempertahankan tag dan keadaan aktif. FormVariant.Sheet dan Vehicle mengatur header, body, footer. Pemilik isi mengendalikan keyboard, fokus dan scroll.
- Content(UiPart) menerima peran serta konten. Itu cukup untuk meneruskan tema. Tidak ada akses otomatis ke ID, nominal, posisi drag, urutan bidang atau isi filter. Jaga tepat satu salinan aktif. Jangan menambah pembungkus yang mematahkan weight, koordinat atau urutan lapisan. typography mempertahankan semantik dan fitur angka.
- UiMotion.durationScale dipakai satu kali di MotionClock Android. Jangan menggandakan kecepatannya dengan tempo LajurSpec. Pertahankan skala sistem nol. Gunakan pengaturan 270 ms untuk digit input dan 415 ms untuk pembaruan. allowBackdrop hanya memperketat batas efek. iOS masih BalanceTrial dan belum diuji.
- Studio saat ini tetap contoh terpisah. Gunakan adapter yang menghubungkan :design dan :lajur pada sisi Kasana. LajurUi sendiri berasal dari shared. Jangan menyertakan duplikat LajurUi.kt di Studio.

'''+s[s.index('## Peta keputusan'):]
s=s.replace('Kasana yang terbaca','Kasana 51eab03f4 sebelum patch').replace('Pastikan revisi penghubung. Ambil satu keluarga kecil yang dipakai lintas layar, misalnya ds.entry-line dan ds.book-journal-row. Render baris yang sama di Dasbor, Jurnal dan detail akun.','Di checkout yang cocok, ulangi uji adapter Action pada tombol umum dan Garasi. Ubah fieldHeight menjadi 60 dp untuk dua editor di dalam lingkup uji dan periksa kontrol di luar tetap 52 dp.').replace('Ubah tinggi baris sekali pada tema uji. Ketiga pemakai harus mengikuti.', 'Ubah UiSpacing.rowHeight pada build uji. Telusuri pemakai ds.entry-line dan ds.book-journal-row di Dasbor, Jurnal dan detail akun. Keduanya melewati UiPart.Transaction, tetapi hanya pemakai ukuran itu yang otomatis berubah.')
p.write_text(s)
p=Path('Baca-dulu.md')
s=p.read_text().replace('Rancangan 01','Rancangan 02').replace('Acuan Kasana','Kontrak lab/aturan-komponen berbasis 031368d9c. Acuan visual Kasana').replace('## Keputusan yang harus bertahan','6. **Sambungan Kasana** memetakan UiSpacing, UiMetrics, UiMotion dan LajurUi sesuai patch. Halaman 05 menunjukkan jalur tiap keluarga. Baca Audit-sambungan.md untuk detail.\n\n## Keputusan yang harus bertahan').replace('Kelima halaman berhasil diekspor dengan CLI resmi pen.dev 0.3.26 di Windows.','Ekspor menggunakan CLI resmi pen.dev 0.3.26 di Windows.')
p.write_text(s)
