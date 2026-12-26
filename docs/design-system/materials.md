# Materials — LL-03

Lima kelas, dipilih berdasarkan peran dan backdrop, bukan dekorasi. Palet [LL-00](palette.md) tidak berubah. Warna/tint adaptif yang berasal dari sampling bukan izin mengganti warna role. Foreground tajam. Kontras biasa >=4.5:1, large/significant controls >=3:1 sebagai sasaran pengukuran; tidak cukup menebak dari alpha.

<!-- prettier-ignore -->
| Kelas | Peran | Batas |
| --- | --- | --- |
| Graphite (G) | Card, tabel, row, label, angka, form, aksi teks pilihan/simpan | Solid, readable; struktur/artwork memberi karakter. Tidak glass karena ramai. |
| Tactile Objects (T) | Wallet deck, kantong budget, target, receipt, bill identity, onboarding | Massa, ketebalan, offset, artwork original atau berizin; logo proporsional. Tidak semua row ilustrasi. |
| Polished Controls (P) | Inline icon, toggle, kontrol lokal latar statis | Kilau lokal mengikuti tekanan ikon. Panah memakai lingkaran tanpa lensa. Fokus dan status tetap terlihat. |
| Living Glass (L) | Bilah navigasi, tambah, ikon toolbar dan tutup | Sumber saudara aman. Kaca dan Air memakai lensa lokal. Air menambah respons permukaan. Ikon dan label tetap tajam. |
| Layered Sheets (S) | Sheet/modal dengan header optik terlokalisasi dan isi solid | Tutup membaca sumber saudara. Teks aksi dan form solid. Critical/privat/lightweight opaque. |

## Motion 23 · Lajur G45

[Implementasi dan batas verifikasi](../lab/native/preview/MOTION23.md). Kaca dan Air sekarang sama-sama memakai blur dan pembiasan kedalaman Kyant pada jalur lokal API 33+ dengan akselerasi. Air mempertahankan gerak permukaan terpisah. Dock, indikator, tambah, ikon toolbar, tutup dan pita header membaca bidang saudara yang sama. Indikator tidak memfilter hasil dock. Sumber opak hanya memuat geometri dan warna. Lensa tidak diterapkan pada pil periode, label, tombol teks, baris, isi formulir atau kartu.

Perubahan penyamaran membuat lapisan baru. Hemat daya, Ringan, Solid dan sesi terhubung meniadakan lensa workspace. Canvas software tetap opak termasuk saat View melaporkan akselerasi. Gerak terbatas menghentikan perubahan sudut kilau akibat tekanan dan geser. Tinjau kontras dan anggaran frame di perangkat.

## Motion 22 · 26 Desember 2026 WIB

Koreksi pemilik berlaku untuk lab G45. Bidang ikon di dalam konten memakai pantulan lokal. Hanya ikon toolbar di luar daftar yang menerima `LocalToolbarSource`. Tombol tutup dan templat membaca sumber geometri yang sama dengan header, tanpa mengambil gambar header itu sendiri.

Sumber merekam bidang transparan dan lingkaran sesuai posisi, ukuran dan warna tanda yang terlihat. Daftar hanya menyumbang geometri warna. Nama, logo, teks dan nominal tidak masuk ke sumber. Pantulan dilepas saat komponen keluar. Kaca memakai tint dan kilau tetap di atas hasil blur lokal. Bilah dan tombol tambah memakai logika yang sama dengan contoh di Tampilan. Mode Air tetap terpisah.

## Motion 21 · 26 Desember 2026 WIB

[Arahan pemilik M21-A–E](../lab/native/preview/MOTION21.md) memperbarui pemakaian material pada lab G45. `Session.shell()` meneruskan pilihan ke `BookWorkspace`. Pada jalur lokal dengan akselerasi perangkat keras API 33+, `WorkspaceBackdrop` merekam geometri bidang dari posisi baris yang terlihat. Isi buku berada di lapisan terpisah dengan `LocalGlassSource provides null`. Pratinjau Tampilan memakai bidang warna sintetis tersendiri.

Kaca memakai kandidat blur 3 dp pada area kontrol, tint mengikuti tema, tanpa shader Air. Air tetap memakai `DockWater` serta respons gulir pada tambah saat gerak diizinkan. Header modal memiliki blur terpisah, pita atas maksimal 84 dp dan isi solid mulai 72 dp. Kalibrasi kontras dan biaya GPU perlu perangkat fisik.

<!-- prettier-ignore -->
| Kondisi | Rendering |
| --- | --- |
| Local ordinary + opt-in optik + source tersedia + GPU/API aman | Hanya role L/S boleh baca backdrop yang sesuai |
| Solid, ringan, terhubung, sumber tidak aman, render tidak didukung atau gagal | Fallback solid dengan role/palet resmi; indikator dan feedback tetap |
| Inline icon, CTA teks, data/row, logo | P atau G/T; tidak blur/refraction, tidak menyalin layer privat |

Privasi menyembunyikan nominal sebelum animasi dan mengganti lapisan geometri. Sumber tidak pernah berisi nominal. Jangan simpan bitmap finansial lama atau screenshot private. Tidak stacking glass-on-glass, tidak blur per digit/row/logo, tidak alokasi bitmap per frame, cache shader/layer berdasarkan dependencies dan ukuran yang benar. Audit jank/overdraw; A/B optics vs solid dengan data sama. `LocalGlassSource` available bukan bukti efek aktual.

Rujukan [Apple materials](https://developer.apple.com/design/human-interface-guidelines/materials), [Haze](https://github.com/chrisbanes/haze), [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass); pelajari pendekatan, jangan meng-copy aset/UI atau otomatis menambah dependency.
