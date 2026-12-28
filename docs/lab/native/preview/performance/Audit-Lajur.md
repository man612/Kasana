# Audit kelancaran Lajur Preview

**Perangkat uji** · moto g45 5G, SM6375, Android 15, layar 720 × 1600, kerapatan 280 dpi. Pengukuran ADB melalui YASMAN. Paket `id.lajur.lab.preview` versi 1, debuggable, offline, 6 akun dan 572 transaksi simulasi. Basis kode `51eab03f4922eae711220a1545d975bf68b80681` dengan perubahan lokal. SHA-256 artefak yang dikirim sebelumnya `d3811f4f4e91048bf84ad97ce9cd3f348a0439c0eab86551687a5d3132516187`.

## Kesimpulan

1. Patah-patah bisa direproduksi. Efeknya paling buruk saat membuka area aplikasi yang belum disentuh dalam proses tersebut. Berulang kali menggulir membuat jeda panjang lebih jarang, tetapi tidak menghilangkan semua frame terlambat.
2. Akun punya masalah tersendiri pada tahap pengiriman perintah gambar. Waktu tahap ini tetap tinggi setelah beberapa putaran dan ketika kaca dimatikan. Prioritas pertama adalah mengisolasi bagian visual di Akun.
3. Kaca menambah beban secara terukur, terutama waktu pengiriman perintah gambar. Menghilangkan seluruh efek kaca tidak cukup. Uji Jurnal juga menunjukkan pengaruh urutan percobaan yang kuat.
4. Versi debug membatasi optimasi ART. Perintah kompilasi khusus preview menghasilkan status `verify` dan tidak membuktikan kinerja build teroptimasi. Tidak ada bukti perangkat mempertahankan 120 fps. Perbandingan dengan versi lama memerlukan APK pembanding atau rekaman metrik lama yang setara.

## 1 · Catatan sesi yang sedang berjalan sebelum intervensi

| Metrik Android | Hasil |
| --- | ---: |
| Frame terlambat | 820 / 1.998 (41,04%) |
| P50 / P90 / P95 / P99 | 30 / 73 / 93 / 300 ms |
| P50 / P95 GPU | 6 / 10 ms |
| Slow UI thread | 770 |
| Slow issue draw commands | 758 |
| Slow bitmap uploads | 25 |
| Missed Vsync | 567 |

Log proses aplikasi juga memuat peringatan Choreographer tentang 42, 34 dan 37 frame yang terlewat. Penghitung penyebab bisa saling tumpang tindih. Tidak tepat menjumlahkannya. PSS sesaat sekitar 180 MiB. Tidak ada bukti cukup untuk menyimpulkan kebocoran memori atau menyingkirkan jeda GC.

Batas penyegaran terbaca 120 Hz, penghemat daya mati dan status termal 0 pada sampel yang diperiksa. Interval VSync umumnya 8,3 ms saat geser dan bervariasi selama transisi. Anggaran satu penyegaran 120 Hz sekitar 8,33 ms. Android dapat menumpangtindihkan pekerjaan beberapa frame. Waktu total dibagi satu detik bukan cara mengukur FPS aktual. Skala animator sistem 0,5× memperpendek gerakan berbasis waktu. Misalnya kurva 680 ms dapat berjalan sekitar 340 ms pada skala ini. Mengubah skala tidak mengatasi pekerjaan CPU yang melewati tenggat. Setelan HP tidak diubah.

## 2 · Membuka ulang dan menguji kode ART

| Tahap | Sebelum perintah kompilasi | Sesudah perintah |
| --- | ---: | ---: |
| Status pada perangkat | run-from-apk | verify |
| Android am start -W, proses baru | 1.001 ms | 490 ms |
| Masuk ke contoh, frame terlambat | 11 / 20 | 11 / 19 |
| Geser Dasbor 6 kali, frame terlambat | 98 / 397 (24,7%) | 92 / 403 (22,8%) |
| P95 sesi sampai akhir 6 geseran | 48 ms | 48 ms |
| Seluruh sesi sampai titik yang sama | 116 / 449 (25,84%) | 112 / 459 (24,40%) |

Perintah `adb shell cmd package compile -m speed -f id.lajur.lab.preview` selesai dalam 2,525 detik. Android memberi respons Success lalu dua kali melaporkan `[status=verify] [reason=cmdline]`. [Kode ART Android 15](https://android.googlesource.com/platform/art/+/refs/heads/android15-release/libartservice/service/java/com/android/server/art/Dexopter.java#378) menurunkan filter untuk paket debuggable, termasuk permintaan ADB. Selisih 1.001 → 490 ms adalah dua observasi tunggal berurutan. Verifikasi DEX, cache OS, suhu dan penjadwalan dapat memengaruhi waktu. Tidak sah menyebutnya percepatan 51% dari AOT. Data tidak menunjukkan perbaikan P95 sesi.

Pembukaan proses baru berbeda dari pemasangan ulang. Sesi awal yang sudah berjalan bukan rekaman detik pertama instalasi. APK tidak dipasang ulang, profil tidak dihapus dan data tidak direset. Percobaan pendahuluan memperoleh 1.100 ms untuk buka awal. Tiga gestur saat itu tidak menghasilkan frame baru karena layar sudah menunjukkan detail transaksi sehingga tidak digunakan untuk perbandingan geser.

## 3 · Pola pemanasan

Pada dua sesi dengan proses baru, jumlah gabungan frame di atas 50 ms saat menggulir Dasbor turun dari **15 pada pasangan geser pertama**, menjadi **5 pada pasangan kedua**, lalu **4 pada pasangan ketiga**. P95 tiap arah pada pasangan pertama berkisar 51–61,7 ms. Pada pasangan ketiga menjadi 32,5–42,1 ms. Ada pemanasan nyata dan masih ada biaya yang terus berulang.

| Transisi pertama | Frame terlambat sebelum / sesudah perintah | Median total sebelum / sesudah | Median pengiriman perintah gambar sebelum / sesudah |
| --- | --- | --- | --- |
| Akun | 15/16 · 14/15 | 88,2 · 94,0 ms | 30,0 · 30,6 ms |
| Jurnal | 16/19 · 15/19 | 54,9 · 51,1 ms | 5,4 · 5,5 ms |
| Analisis | 17/22 · 15/22 | 49,7 · 44,9 ms | 3,2 · 3,3 ms |
| Kembali ke Dasbor | 15/24 · 16/23 | 40,5 · 41,6 ms | 4,6 · 4,7 ms |

Pengujian berulang berguna untuk menemukan kemacetan. Sampel perpindahan tab kecil dan jumlah frame per transisi turun saat terjadi macet, jadi jangan menafsirkan beda beberapa persen sebagai hasil statistik yang stabil.

## 4 · Kaca aktif → mati → aktif kembali

| Skenario | Aktif awal | Mati | Aktif kembali |
| --- | ---: | ---: | ---: |
| Geser Dasbor, 6 gestur per kondisi | 81/457 (17,7%) | 56/500 (11,2%) | 58/498 (11,6%) |
| Median dari median pengiriman perintah per gestur Dasbor | 4,30 ms | 2,55 ms | 4,30 ms |
| Geser Jurnal, turun lalu kembali | 50/137 (36,5%) | 32/169 (18,9%) | 34/162 (21,0%) |
| Pengiriman perintah Jurnal, median turun / kembali | 3,9 / 6,4 ms | 1,7 / 3,1 ms | 3,8 / 6,1 ms |
| Buka Akun | 16/17 | 17/18 | 15/17 |
| Pengiriman perintah Akun, median | 27,4 ms | 26,0 ms | 28,3 ms |

Perbandingan yang paling meyakinkan adalah biaya pengiriman perintah, yang turun lalu naik kembali. Persentase terlambat tidak sepenuhnya kembali ke awal. Menyebut kaca menyebabkan seluruh selisih akan melebih-lebihkan perannya. Tombol kaca mengubah beberapa jalur visual sekaligus. Tes ini tidak memisahkan biaya shader, tepi, perekaman layer, dan animasi ikon. Kaca sudah diaktifkan kembali.

## 5 · Temuan paling kuat, Akun mode daftar

Dengan kaca aktif, proses yang sama dan buku contoh yang sama, saya membandingkan dua cara melihat Akun dari Dasbor. Setelah setiap pergantian mode, saya kembali ke Dasbor lalu mengetuk Akun lagi.

| Masuk ke Akun | Terlambat | Di atas 50 ms | Total P50 | Tahap perintah gambar P50 |
| --- | ---: | ---: | ---: | ---: |
| Daftar awal | 16/17 (94,1%) | 17 | 80,6 ms | 27,9 ms |
| Tumpukan kartu | 5/31 (16,1%) | 2 | 30,9 ms | 6,4 ms |
| Daftar kembali | 17/18 (94,4%) | 18 | 80,6 ms | 27,0 ms |

Perubahan di dalam tab juga memperlihatkan pola yang sama. Saat beralih ke tumpukan, 2 dari 33 frame terlambat. Saat kembali ke daftar, 16 dari 16 terlambat. Hasil ini mengisolasi **jalur tampilan daftar beserta hero-nya**. Kedua mode mengganti hero dan isi sekaligus, jadi angka ini belum menunjukkan satu fungsi yang pasti bersalah.

## 6 · Audit kode dan urutan perbaikan

Lokasi relatif terhadap `apps/android/app/src/lab/kotlin/id/lajur/lab`. Semua baris mengacu pada kode lokal saat audit.

1. **Akun.** `Workspace.kt:152–218` memilih antara hero portofolio dengan daftar rekening dan saldo ringkas dengan tumpukan kartu. `AccountPortfolio.kt:43–59,141–164` menyimpan geometri anyaman diagonal di cache, tetapi masih menggambar path ketika lapisan digambar. Ada hingga empat kartu dengan transformasi, bayangan, dan pemotongan. Pada HEAD, AccountLayers masih digambar dalam satu Canvas. Uji pertama yang paling informatif adalah mempertahankan semua baris daftar, menonaktifkan hanya anyaman, lalu hanya bayangan kartu dan terakhir mengganti hanya hero dengan placeholder berukuran sama. Ukur median tahap issue dan rasio frame terlambat pada urutan daftar–tumpukan–daftar. Jika tetap tinggi, isolasi ikon dan baris rekening di `Workspace.kt:405` dan `ui/financial/IdentityMarks.kt:55`. Jangan menghapus desain kartu berdasarkan dugaan.
2. **Jurnal dan komposisi awal.** `Workspace.kt:38–40`, `JournalQuery.kt:103`, `Ledger.kt:108` mengevaluasi ringkasan pertama saat komposisi. Hasil tanpa filter memakai lazy cache. `Session.kt:447` sudah membaca dan mengurai data contoh di dispatcher IO. Ukur secara terpisah waktu ringkasan, komposisi baris dan tata letak teks sebelum memindah kerja. Gunakan kunci buku dan filter yang tepat, batalkan hasil lama, hindari data atau saldo basi. `Foundation.kt:24` dan `designsystem/motion/Entrance.kt` juga memasang efek masuk pada banyak label. Uji animasi berbasis kelompok dengan rupa akhir tetap.
3. **Kaca saat menggulir.** `MainActivity.kt:265`, `Workspace.kt:71`, `GlassMaterial.kt:58–65,119–156,214–238`, `designsystem/material/ControlFaces.kt:79–116`. Ada lapisan sumber utama dan sumber toolbar, kemudian lensa menggambar ulang sumber dalam area kontrol. Sampel sudah separuh resolusi per dimensi dan program shader disimpan per komponen. Jangan menyimpulkan ada tangkapan bitmap layar setiap frame. Uji memisahkan lensa toolbar dan dock, lalu pertahankan bingkai statis selama fling dan aktifkan pembiasan lagi saat berhenti. Ukur ulang Jurnal dan Dasbor pada urutan dibalik.
4. **Gambar.** WebP kantong 1.074 × 666 dan Mandiri 1.011 × 638 masing-masing membutuhkan sekitar 2,73 dan 2,46 MiB jika didekode ARGB 8888 penuh. `CardArtwork.kt:78–83` memakai painterResource. Ukur decode dan unggah tekstur sebelum mengubah ukuran. Penghitung unggah bitmap lambat nol dalam kedua sesi cold terkontrol walaupun tetap ada jank.
5. **Paket uji.** `apps/android/app/build.gradle.kts` membedakan debug dengan profile yang dioptimasi. APK debug ini tidak memuat assets/dexopt/baseline.prof. Dengan persetujuan terpisah, bandingkan artefak uji yang tidak debuggable, terisolasi, bertanda tangan sesuai prosedur, dengan R8 dan skenario Macrobenchmark yang sama. Ukur proses baru dan kondisi hangat secara terpisah. Baseline Profile untuk startup → data contoh → tiap tab → geser Jurnal layak diuji pada target yang mendukungnya. Jangan mengganti aturan verifikasi preview yang sekarang mewajibkan debug.
6. **Verifikasi akar masalah.** Ambil Perfetto FrameTimeline dan irisan trace untuk UI, RenderThread, scheduling, GC, JIT, komposisi dan upload. Lakukan beberapa pengulangan dengan urutan diacak dan kendalikan suhu serta refresh rate. Audit ini memakai framestats, bukan trace per metode. Belum ada perbandingan dengan APK lama dan tidak ada bukti bahwa mengubah durasi animasi saja akan menyelesaikan masalah.

## Metode, batasan dan data

- Hanya aplikasi preview melalui ADB di HP dengan izin pemilik. Uji membuka ulang menghentikan proses serta memulai ulang sesi contoh sementara. Kaca dan mode daftar dikembalikan, layar terakhir di Dasbor. Tidak ada instalasi baru, penghapusan data, perubahan pengaturan HP atau modifikasi sumber repo. Cache ART paket preview berubah sesuai izin.
- Pengukuran terkontrol memakai `dumpsys gfxinfo id.lajur.lab.preview framestats`. Ambil penanda waktu terakhir sebelum aksi. Hitung baris baru berflag 0, memiliki deadline valid dan durasi positif di bawah 5 detik. Kriteria terlambat adalah FrameCompleted > FrameDeadline. Ring buffer terbatas, sehingga gestur utama diukur satu per satu. Enam gestur terdiri atas tiga kali turun dan kembali, masing-masing antara (348,1245) dan (348,514) selama 520 ms. Kontrol arah dan jeda relatif sama. Injeksi ADB, kueri aksesibilitas antarskenario, dan mode refresh adaptif bisa berpengaruh.
- Angka dari ringkasan Android dan dari irisan gestur memiliki batas waktu berbeda. Jangan menjumlahkan kedua sumber. Rata-rata FPS tidak diestimasi dari P50. Hasil persentase ditimbang berdasarkan jumlah frame, bukan rata-rata persen sesi.
- [CSV pengukuran](Lajur-framestats.csv) memuat agregat tiap jendela. Sufiks 95 menandakan P95 dalam jendela tersebut, tanpa sufiks berarti P50 untuk durasi. n = jumlah frame, late = terlambat, gt50 = lebih dari 50 ms, span = selisih IntendedVsync terakhir dan pertama dalam ms. total = FrameCompleted − IntendedVsync, ui = SyncQueued − HandleInputStart, issue = SwapBuffers − IssueDrawCommandsStart, queue = SyncStart − SyncQueued, lateStart = HandleInputStart − IntendedVsync, over = FrameCompleted − FrameDeadline. gpuTail adalah sisa waktu dari SwapBuffers sampai GpuCompleted, bukan durasi GPU penuh. interval adalah interval VSync yang teramati. Semua durasi dalam ms. P95 pada sampel kecil sensitif terhadap satu frame.
- A11–A13 = kaca awal. Off dan On = kaca mati dan aktif kembali. Cold dan Art = sebelum dan sesudah perintah kompilasi. Pre dan Post = lintasan tab pertama tiap proses. W1, Flat, W2 = lintasan tab berulang dengan dan tanpa kaca. ListEntry, DeckEntry dan ListReentry = pembandingan mode Akun.

## Sumber teknis

- [Jetpack Compose Performance](https://developer.android.com/develop/ui/compose/performance) dan [praktik performa Compose](https://developer.android.com/develop/ui/compose/performance/bestpractices)
- [Android Vitals · Slow rendering](https://developer.android.com/topic/performance/vitals/render), [tahap perintah gambar](https://developer.android.com/topic/performance/rendering/profile-gpu) dan [dumpsys](https://developer.android.com/tools/dumpsys)
- [ART JIT](https://source.android.com/docs/core/runtime/jit-compiler), [filter kompilasi ART](https://source.android.com/docs/core/runtime/configure) dan [kode Android 15](https://android.googlesource.com/platform/art/+/refs/heads/android15-release/libartservice/service/java/com/android/server/art/Dexopter.java#378)
- [Startup](https://developer.android.com/topic/performance/vitals/launch-time), [analisis startup](https://developer.android.com/topic/performance/appstartup/analysis-optimization), [Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview) dan [verifikasi profil](https://developer.android.com/topic/performance/baselineprofiles/debug-baseline-profiles)
- [Pengujian Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview), [metrik](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics), [system tracing](https://developer.android.com/topic/performance/tracing) dan [optimasi gambar](https://developer.android.com/develop/ui/compose/graphics/images/optimization)
