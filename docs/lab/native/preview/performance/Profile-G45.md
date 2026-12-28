# Moto G45 5G · Hasil Profile 23 Desember 2026

**Saat pindah tab, 0 dari 775 interval tampilan berada di sekitar 8,33 ms. Saat menggulir, 1.347 dari 1.439 interval (93,6%) berada di kisaran itu.** Semua 16 skenario kunjungan ulang punya median interval 11,10–11,13 ms, konsisten dengan 90 Hz. Mempercepat gambar saja belum menjamin layar menyajikan 120 frame per detik.

[CSV 40 skenario](hasil-20261223-141410.csv) · [Asal build](g45/profile/provenance.txt) · [Metode](UI-thread.md#definisi-pengukuran)

## Hasil per kelompok

Dua proses, masing-masing tiga putaran empat tab dan delapan geseran. Semua ID unik dan sesuai urutan pengujian. Putaran pertama mencakup kunjungan pertama ke setiap tab setelah contoh dibuka. Dua putaran berikutnya dihitung sebagai pengulangan. Tiap persentase memakai jumlah pembilang dan penyebut seluruh kelompok.

| Kelompok | Lewat tenggat | Lebih dari 50 ms | VSync sekitar 120 Hz | Interval tampilan 7,7–9 ms |
| --- | ---: | ---: | ---: | ---: |
| **Putaran pertama** | 24/270 (8,9%) | 36/270 (13,3%) | 0/270 (0,0%) | 0/230 (0,0%) |
| Akun | 11/58 (19,0%) | 16/58 (27,6%) | 0/58 (0,0%) | 0/48 (0,0%) |
| Jurnal | 7/66 (10,6%) | 6/66 (9,1%) | 0/66 (0,0%) | 0/56 (0,0%) |
| Analisis | 2/75 (2,7%) | 4/75 (5,3%) | 0/75 (0,0%) | 0/65 (0,0%) |
| Dasbor | 4/71 (5,6%) | 10/71 (14,1%) | 0/71 (0,0%) | 0/61 (0,0%) |
| **Pengulangan** | 20/625 (3,2%) | 35/625 (5,6%) | 0/625 (0,0%) | 0/545 (0,0%) |
| Akun | 6/155 (3,9%) | 11/155 (7,1%) | 0/155 (0,0%) | 0/135 (0,0%) |
| Jurnal | 6/159 (3,8%) | 8/159 (5,0%) | 0/159 (0,0%) | 0/139 (0,0%) |
| Analisis | 4/155 (2,6%) | 8/155 (5,2%) | 0/155 (0,0%) | 0/135 (0,0%) |
| Dasbor | 4/156 (2,6%) | 8/156 (5,1%) | 0/156 (0,0%) | 0/136 (0,0%) |
| **Semua transisi** | 44/895 (4,9%) | 71/895 (7,9%) | 0/895 (0,0%) | 0/775 (0,0%) |
| **Semua geseran** | 65/1519 (4,3%) | 9/1519 (0,6%) | 1492/1519 (98,2%) | 1347/1439 (93,6%) |
| Akun | 34/329 (10,3%) | 7/329 (2,1%) | 318/329 (96,7%) | 267/309 (86,4%) |
| Jurnal | 19/435 (4,4%) | 0/435 (0,0%) | 432/435 (99,3%) | 386/415 (93,0%) |
| Analisis | 2/386 (0,5%) | 0/386 (0,0%) | 376/386 (97,4%) | 356/366 (97,3%) |
| Dasbor | 10/369 (2,7%) | 2/369 (0,5%) | 366/369 (99,2%) | 338/349 (96,8%) |

Tenggat Android bergantung pada frame. Durasi di atas 50 ms dan keterlambatan diukur terpisah. Sebagian waktu presentasi tidak tersedia, jadi penyebut kolom terakhir lebih kecil. CSV tidak mengukur waktu membuka contoh, panel, editor, atau semua rute aplikasi.

## Bagian paling berat

| Kunjungan pertama ke Akun | Lewat tenggat | Lebih dari 50 ms | Total P50 | UI P50 / maksimum | Layout P50 | Gambar P50 | Kirim perintah P50 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Proses 1 | 8/18 | 14/18 | 73,22 ms | 9,61 / 138,5 ms | 0,07 ms | 2,87 ms | 16,16 ms |
| Proses 2 | 3/40 | 2/40 | 16,18 ms | 3,90 / 98,3 ms | 0,04 ms | 2,14 ms | 6,38 ms |

Proses pertama jauh lebih berat. Ada lonjakan UI juga saat pertama membuka Jurnal (113,7 dan 104,7 ms) serta kembali ke Dasbor (108,4 dan 116,9 ms). Ketika menggeser Akun, 34 dari 65 keterlambatan seluruh geseran terjadi di tab itu. Dua kali geser balik Akun mencatat median pengiriman 6,26 dan 6,37 ms. Angka tersebut berasal dari jendela terpisah. Fase bisa tumpang tindih. CSV tidak mengisolasi biaya dekode gambar, komposisi, atau driver.

## Identitas pengujian

Paket `id.lajur.lab.profile.sample` berasal dari `598e6d715`, R8 aktif. SHA-256 APK di folder pengujian Windows sama dengan [bukti build](g45/profile/sha256sums.txt) dan signed.sha256. Skrip Python cocok dengan [pengukur](../../../../../scripts/lab/native-preview/measure-g45.py) di Git. CMD cocok setelah konversi baris ke CRLF. CSV asli 3.172 byte memiliki SHA-256 `603cbae306e1445784bf1c49f3d080d1a5094425115ab03b3c9881cd140377ac`. Salinan Git memakai LF. Jangan menyimpulkan dampak kode dari selisih dengan Preview debug.

## Kandidat berikutnya

Kode `1a0bcdecc7be37867f3c487e37333359148cb0ac` di cabang `lajur/frame-pacing` belum diukur di HP.

- Jendela aplikasi meminta refresh tertinggi yang didukung hingga sekitar 120 Hz pada resolusi yang sama. Permintaan dilepas saat jeda, penghemat daya, atau pengurangan gerak. Android tetap menentukan mode aktual. Periksa konsumsi daya saat diam.
- Gambar asli kartu dan kantong dipakai ulang dengan batas cache 10 MiB. Dasbor mempersiapkan hingga empat gambar kartu Akun di luar thread UI. Cache hanya memuat aset paket. Jalur gambar uang tunai yang rumit dibuat saat diperlukan.
- Jurnal memakai ulang format jam, menghindari pembuatan nama hari yang tak ditampilkan serta pemformatan tanggal ganda. Durasi, kurva, gestur, warna, dan ukuran gambar tetap.
- Host Android lulus 58 tes terarah termasuk gerak terbatas, tab, pembalikan gerak, privasi, jurnal, ukuran sempit, pemulihan permintaan refresh dan penggusuran cache. Delapan PNG empat tab pada dua tema identik dengan hasil host sebelum perubahan di `4af73cc5a`. Kontrak desain, delapan tes penjaga desain dan simulasi pengukur 40 skenario lulus. Ini belum menguji keputusan refresh, efek GPU atau rasa gerak di HP.
- Cakupan terkait mencakup `ds.account-layers/positive`, `ds.balance-folio/populated`, `ds.wallet-deck/swipe`, `ds.wallet-deck/privacy`, `ds.entry-line/open` dan `ds.journal-day-heading/filter`.

Uji berikutnya perlu membandingkan Profile yang setara. Pertahankan perangkat, skala animasi, kondisi daya dan urutan pengukuran. Pisahkan kedua pembukaan pertama Akun. Periksa 120 Hz saat ketukan, interval presentasi, keterlambatan dan lonjakan UI. Bila interval masih 11,1 ms, periksa mode layar serta FrameTimeline saat transisi. Ukur pula panel, editor, pencarian, dan perjalanan pertama sebelum menyimpulkan hasil untuk seluruh aplikasi. Sertifikat Profile lama sekali pakai. Jangan menimpa atau menghapus paket lama untuk mengatasi perbedaan tanda tangan.
