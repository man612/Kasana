# Garasi · Panduan penerapan

## Pengalaman yang dituju

Pengguna ingin tahu nilai gabungan kendaraannya hari ini, perubahan sejak dibeli, dan dampak koreksi nilai pada aset. Gunakan cahaya alami untuk mengenali kendaraan dan permukaan grafit untuk membaca angka. Di Garasi, total tetap terlihat saat kendaraan berganti. Di detail, skala waktu menempati pertemuan antara foto dan panel nilai. Di editor, fokus berpindah ke angka dengan kendaraan yang sama masih terlihat.

Gunakan satu panggung dan satu daftar. Susun thumbnail pada sumbu yang sama dan ratakan nominal ke kanan. Hindari deret kartu berwarna, gradien dekoratif dan pengulangan badge. Foto kendaraan harus dapat diganti tanpa mengubah latar atau posisi angka. Jika menerapkan konsep ini ke aset lain, pilih objek dan kontrol yang menjelaskan nilai aset tersebut. Batasi skala bulan dan pelat kendaraan pada konteks yang sesuai.

## Geometri dan tipografi

Acuan Chromium 390 × 844, skala 100%, font bawaan, inset sistem nol. [Data terukur](metrics.json) memakai urutan `[x, y, lebar, tinggi, ukuran font, bobot]` dalam piksel CSS dan bobot numerik. Nilai font pada wadah dapat diwarisi. Koordinat adalah hasil pengukuran untuk membandingkan tangkapan layar. Di Compose gunakan rasio terhadap lebar aman W, dp untuk ruang dan sp untuk teks. Ikuti [foundations](../../design-system/foundations.md) termasuk area sentuh minimal 48 × 48 dp, reflow teks besar dan inset sekali saja.

| Bagian               | Acuan 390                                  | Perilaku                                                                                                           |
| -------------------- | ------------------------------------------ | ------------------------------------------------------------------------------------------------------------------ |
| Tepi panel dan baris | 19,5 px                                    | 5% W per sisi. Lebar isi 90% W                                                                                     |
| Total di Garasi      | Inter 41 / 585                             | 10,5% W. Prefix Rp 61% ukuran nominal. Pertahankan presisi saat angka panjang                                      |
| Panggung kendaraan   | y 166,6 · tinggi 226,2                     | 58% W, menjadi 55% W pada tinggi maksimal 790                                                                      |
| Vario di depan       | x 7,8 · lebar 237,9                        | Sisi kiri 2%, lebar 61%, jarak ke bawah 10% tinggi panggung                                                        |
| Fazzio di belakang   | x 173,6 · lebar 208,6                      | Sisi kanan 2%, lebar 53,5%, jarak ke bawah 21% tinggi panggung. Gunakan bingkai 33                                 |
| Daftar grafit        | y 392,8 · radius atas 32                   | Tumpang tindih 32 px terhadap latar. Tinggi baris 19,7% W dibatasi 72–94, 17,9% W di layar pendek                  |
| Thumbnail            | 74,1 × 54,6                                | 19% × 14% W, jarak ke nama 3% W. Pertahankan rasio foto                                                            |
| Baris                | Plus Jakarta Sans 14,5 / 640, subteks 11   | Nominal Inter 14 / 560. Pangkas nama panjang lebih dulu. Nominal utuh                                              |
| Detail Vario         | tinggi panggung 343,2 · awal skala y 320,2 | Tinggi dasar 88% W dibatasi 306–390. Huruf latar berada di belakang objek dan tidak membawa informasi tunggal      |
| Nilai detail         | Inter 44,9 / 560                           | 11,5% W. Pusatkan terhadap layar. Perkecil angka panjang dan sediakan nominal lengkap bagi pembaca layar           |
| Tombol aksi          | detail 194,6 × 57 · simpan 351 × 54        | Satu tindakan utama per konteks. Gunakan role aksi aktif putih dan tulisan grafit dalam tema gelap                 |
| Warna                | panel y 692,9 · tinggi 151,1               | Lima lingkaran 39 px dalam sasaran 56,5 px. Centang dan nama menyatakan pilihan. Batal memulihkan warna sebelumnya |
| Koreksi              | panel y 249,7 · tinggi 594,3               | Nominal 45,4 / 575, penggaris 253 × 49, angka keypad Inter 23 / 500. Tinggi tombol angka 51,5 px, jarak 6 px       |

Ukuran cerita di atas khusus prototipe. Android menggunakan peran dari [palet](../../design-system/palette.md) dan [registry](../../design-system/components.md). Permukaan prototipe memakai grafit #1B1E23, tinta studio #152031 dan aksi #FFFFFF dengan teks #1C1C1E. Baja biru, Limau, Tembaga, Iris dan Grafit memengaruhi material pada detail per kendaraan. Jangan menimpa warna akun, merek atau status transaksi. Anton, Barlow Condensed dan Archivo Black hanya untuk tulisan latar studi. Migrasi font produk dan perubahan kontrak memerlukan keputusan tersendiri.

## Gerak yang bisa diuji

| Elemen           | Peran     | Mulai            | Durasi atau akhir                                                      | Hubungan                                                                                                 |
| ---------------- | --------- | ---------------- | ---------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- |
| Kendaraan aktif  | Utama     | Kontak jari      | Mengikuti 1:1 selama drag                                              | Tetangga masuk dari sisi yang sama sejauh satu lebar                                                     |
| Panggung         | Utama     | Saat lepas       | Pegas sampai jarak kurang dari 0,35 px dan laju kurang dari 8 px/detik | Indeks berganti langsung. Gestur baru dapat mengambil alih                                               |
| Objek terpilih   | Utama     | Ketuk model      | 495 ms                                                                 | Hubungkan pusat horizontal dan dasar foto asal dengan detail. Gerak balik tersedia melalui tombol Garasi |
| Mode nilai       | Pendukung | Ketuk mode       | 420 ms                                                                 | Indikator bergeser sesuai lebar target. Angka baru berlaku langsung                                      |
| Pilihan warna    | Utama     | Ketuk atau panah | 335 ms                                                                 | Lingkaran merespons bersamaan dengan perubahan cahaya 360 ms                                             |
| Editor           | Pendukung | Buka panel       | 420 ms untuk foto                                                      | Foto naik bersama panel. Input langsung aktif                                                            |
| Total dan daftar | Diam      | Selama geseran   | Selalu                                                                 | Membantu mata mempertahankan posisi baca dan memisahkan isi panggung dari total aset                     |

Kandidat HTML menggunakan ambang jarak 23% W, minimum 12 px untuk sentilan, laju 540 px/detik, kedaluwarsa sampel 55 ms dan batas 2100 px/detik. Gerak balik cepat dan pembatalan mengembalikan posisi. Pegas per satuan massa memakai kekakuan 420 dan redaman 39, langkah integrasi maksimal 1/240 detik. Nilai ini tidak mengganti [Motion.kt](../../../apps/android/app/src/lab/kotlin/id/lajur/lab/Motion.kt) atau [kontrak gerak](../../design-system/motion.md). Saat pengurangan gerak aktif, navigasi langsung ke hasil akhir. Hindari loop diam. Hanya Fazzio memiliki urutan putar dan pengguna harus memicunya.

**Uji rasa gerak.** Geser pelan satu layar lalu balikkan sebelum melepas. Coba ganti titik saat pegas belum berhenti. Objek tidak boleh melompat balik ke asal, menggandakan fokus atau membuka detail tanpa ketukan. Uji kontrol panah, kembali dari detail, perubahan warna cepat dan batal. Nilai keuangan tidak menunggu animasi. Periksa kelancaran pada perangkat nyata secara terpisah.

## Aset dan hak pakai

- `studio.day` memakai [studio.png](prototype/assets/studio.png), latar kosong yang dibuat dengan AI khusus studi ini, 1254 × 1254, 1.648.048 byte, SHA-256 `0745345e26ff37f280199ecddecfbfa7461c4125e8bead2163c2b76237026a48`. Muat satu kali sebagai latar. Permukaan cadangan berwarna perak. Tidak ada generasi gambar ketika pengguna mengganti data.
- `vario`, `mpv`, `bp1`, `y1…y36` berasal dari [Astra Honda](https://www.astra-honda.com/product/vario-125), [Hyundai](https://www.hyundai.com/id/id/find-a-car/stargazer/highlights), [Polygon](https://www.polygonbikes.com/urbano-5/) dan [Yamaha](https://www.yamaha-motor.co.id/product/fazzio/). URL, byte, dimensi dan hash per gambar tercatat di [registri](prototype/assets/references.json). Hak distribusi belum diverifikasi. Jangan menyertakan foto produk dalam APK tanpa izin. Pada produk, gunakan ID stabil, cache sesuai ukuran tampilan dan muat bingkai 360° sesuai kebutuhan.
- Kelompokkan maksimal dua kendaraan roda dua yang memiliki gambar transparan sejenis. Beri mobil dan foto pribadi panggung sendiri. Tampilkan pelat model dan tahun jika gambar tidak tersedia. Pada detail tanpa foto, gunakan persentase terhadap harga beli. Jangan mengirim foto pribadi ke layanan eksternal.
- Font Latin dan ikon Lucide untuk prototipe dicatat di [NOTICES](prototype/assets/NOTICES.txt). Gunakan glyph aplikasi dan font yang disetujui saat menerapkan ke native.

## Skenario penerimaan

1. Total awal Rp237.950.000 dari empat kendaraan. Sejak beli turun Rp89.250.000 atau 27,3%. Geser antarobjek tanpa mengubah total. Setelah enam kendaraan, pencarian menyaring daftar dan tetap mempertahankan total global.
2. Vario Rp17.250.000. Geser 12 bulan ke Desember 2027 sehingga proyeksi menjadi Rp13.800.000. Semua garis skala bulan dan titik puncak memakai pusat lingkar yang sama. Perubahan satu bulan setara 5°.
3. Kembali ke hari ini dan ketik Rp18.000.000. Perubahan aset +Rp750.000, perubahan kas Rp0 dan proyeksi setahun Rp14.400.000. Satu langkah penggaris 9 px setara Rp100.000. Simpan menghasilkan total Rp238.700.000. Urungkan segera dari detail mengembalikan angka awal.
4. Ganti foto, hapus, tambah kendaraan manual, lalu sembunyikan nominal. Uji tanpa gambar, input 12 digit, mode gerak terbatas, keyboard, 320 × 640 dan 430 × 932. Di Android periksa juga TalkBack, kontras, IME, fokus, font besar, pembatalan gestur, rotasi, penyimpanan serta kesesuaian ledger asli.
5. Acuan visual untuk studi berasal dari [Rivian](https://rivian.com/r2), [Porsche](https://www.porsche.com/usa/models/911/), [FM Widget](https://layers.to/layers/clxwu3w04004ei80dgpujultg-fm-widget), [Framer Keys](https://layers.to/layers/clg4yq26m001mjr0cuac7lpeb-framer-keys) dan [Color Picker](https://layers.to/layers/clx5h9h2i0008l20digny668n-color-picker). Setiap adaptasi harus punya fungsi yang bisa diuji pada aset keuangan.

## Rujukan untuk layar aset lain

| Hal yang dipelajari                              | Rujukan                                                                                                                                         | Penerapan di Lajur.                                                                                                          |
| ------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| Hubungan nilai kini dengan perubahan dan periode | [Monveo](https://monveo.app/), [Worthful](https://worthful.app/), [SAVVR](https://play.google.com/store/apps/details?id=app.savvr.mobile&hl=id) | Pertahankan angka dasar, tanggal acuan dan label proyeksi. Pisahkan koreksi penilaian dari arus kas                          |
| Penulisan rupiah dan nama sehari-hari            | [Bibit](https://play.google.com/store/apps/details?id=com.bibit.bibitid&hl=id), [Jago](https://www.jago.com/id)                                 | Gunakan locale id-ID dan tanggal yang mudah dibaca. Utamakan nama pilihan pengguna, lalu model dan tahun                     |
| Prioritas aksi dan pilihan warna                 | [Carbon](https://carbondesignsystem.com/components/button/usage/), [WAI-ARIA Radio Group](https://www.w3.org/WAI/ARIA/apg/patterns/radio/)      | Satu aksi utama per konteks, perubahan pilihan dapat dibatalkan, fokus jelas dan pilihan ditandai dengan bentuk serta teks   |
| Input nominal native                             | [Compose text input](https://developer.android.com/develop/ui/compose/text/user-input)                                                          | Gunakan ds.amount-input dan ds.fitted-rolling-money. Pertahankan satu field, posisi kursor, seleksi dan semantik nilai akhir |

Versi rujukan yang dicatat selama eksplorasi adalah Monveo 1.1.7, Worthful 2.18 dan SAVVR 4.3.248. Catatan sumber tidak menyatakan kesetaraan implementasi. APK, font privat, kode dan aset dari aplikasi lain tidak menjadi bagian paket ini.
