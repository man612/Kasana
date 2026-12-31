# Menjalankan Lajur.

Gunakan Git, Node sesuai .nvmrc, npm, Bash, Python 3, OpenSSL, Docker, JDK 17 dan Android SDK 37. Fokus saat ini Android. Pengujian iOS ditunda sampai tersedia Mac dengan Xcode. Gunakan dua terminal dari root. Tidak memerlukan EAS.

```sh
bash patches/runtime-dependencies/stage-ci.sh
npm ci
bash scripts/mobile-dev.sh
```

Skrip membuat kredensial acak lokal di .expo-lajur/env dan memulai kontainer berlabel khusus PostgreSQL 16 di 127.0.0.1:55439 dan Redis 7 di 127.0.0.1:6379. Keduanya harus tersedia saat pertama kali dijalankan. Data tetap di kontainer. Migrasi berjalan sebelum API di 127.0.0.1:8090. Hentikan API dengan Ctrl+C. Hentikan layanan dengan `docker stop lajur-expo-dev-pg lajur-expo-dev-redis`. Jangan gunakan ulang layanan bersama.

```sh
adb devices -l
adb reverse --no-rebind tcp:8090 tcp:8090
adb reverse --no-rebind tcp:8091 tcp:8091
npm -w apps/mobile run android
```

Gunakan satu perangkat uji terotorisasi. Build biasa memakai id.lajur.mobile.dev. Untuk iterasi berikutnya gunakan `npm -w apps/mobile start -- --localhost` dan buka development client. Perubahan modul native atau konfigurasi memerlukan build ulang. Expo Go tidak mencakup seluruh dependensi. Chromium di loopback hanya untuk uji komponen Expo. Web Vue lama tidak menjadi bagian alur produk Android. Penyimpanan SecureStore hanya tersedia pada native.

Aplikasi menggunakan Better Auth 1.7.27, jalur /api/v1/auth, scheme lajur-dev dan awalan cookie bt_auth. Origin HTTP hanya diizinkan untuk loopback dalam development. Untuk server pengembangan lain tetapkan EXPO_PUBLIC_API_ORIGIN ke origin HTTPS tepercaya, cocokkan BETTER_AUTH_URL dan gunakan akun sintetis. Jangan masukkan rahasia dalam EXPO_PUBLIC. Scheme uji hanya dipercaya backend development. Tidak ada konfigurasi rilis produksi.

### Uji online di Android melalui Windows

Gunakan satu HP yang sudah mengizinkan USB debugging. Untuk Moto G45 buka **Downloads → Hubungkan-Lajur-Moto.cmd** di Windows saat perlu memulai sesi baru. Jika koneksi masih berjalan, tidak perlu membuka lagi. APK uji tanpa jaringan tetap terpasang dan tidak mengirim data lokal. Gunakan akun sintetis. Koneksi hanya untuk pengembangan dan memerlukan Cloud aktif, server, Metro, Windows dengan internet, dan kabel USB.

1. Pastikan layanan berjalan sesuai panduan di atas. Dari Cloud verifikasi portal SSH aktif dan ID environment aktual. Buat peluncur di luar Git dengan `node scripts/mobile-windows.mjs "$ENV_ID" "$(id -un)" /workspace/Hubungkan-Lajur.cmd`. Ganti ENV_ID dengan ID dari status Cloud. Generator hanya membaca kunci publik host. Buat ulang jika identitas atau kunci host berganti.
2. Di komputer Windows pribadi gunakan aplikasi Codex yang sudah masuk (diuji dengan CLI bawaan 0.180.0-alpha.5.1), Codex CLI dengan dukungan `tcp-tunnel --environment-id` atau buat profil bernama `lajur` dari rincian environment Codex melalui **Set up SSH**. Windows memerlukan OpenSSH Client, curl dan ADB. Peluncur mencari adb.exe di PATH dan lokasi umum platform-tools.
3. Sambungkan satu HP via USB dan jalankan berkas CMD. Peluncur memverifikasi identitas host, meneruskan port 8090 dan 8091 melalui SSH di loopback, memeriksa layanan, lalu menggunakan ADB reverse tanpa menimpa penerusan yang ada. Peluncur hanya membuka aplikasi Android `id.lajur.mobile.dev`. Jika belum terpasang, pasang klien development terlebih dahulu. Argumen `check` memeriksa ADB, paket serta kedua layanan melalui SSH tanpa membuat penerusan USB. Jangan menambahkan izin internet ke slot offline.
4. Biarkan kedua jendela terbuka selama pengujian. Selesai menguji, tekan tombol di jendela pertama untuk melepas penerusan USB, lalu tutup jendela SSH. Jika port sudah terpakai dan koneksi berfungsi, gunakan sesi yang sudah berjalan. Jika jendela sudah tertutup tetapi penerusan USB tertinggal, cabut dan sambungkan kembali kabel HP uji. Jangan membuka port ADB atau Metro ke jaringan umum dan jangan membagikan token.

### Pemeriksaan perangkat setelah pemasangan

1. Pastikan aplikasi menunjukkan **SERVER UJI** sesudah masuk. Gunakan akun sintetis kosong. Jangan mengetik data keuangan pribadi. Jika terbaca **UJI OFFLINE**, itu buku uji terpisah.
2. Buat Dompet Rp500.000. Catat makan siang Rp12.500. Di jurnal buka transaksi lalu kembalikan Rp3.000. Saldo Dompet seharusnya Rp490.500.
3. Buat Saku Rp1.000. Transfer Rp20.000 dari Dompet ke Saku. Periksa saldo Rp470.500 serta Rp21.000 dan total Rp491.500.
4. Khusus ponsel uji dengan penerusan milik sesi ini, hentikan sementara API dengan `adb -d reverse --remove tcp:8090`. Biarkan Metro berjalan. Catat parkir Rp2.500 dari Dompet. Setelah indikator antrean muncul, tutup proses klien uji, pulihkan dengan `adb -d reverse --no-rebind tcp:8090 tcp:8090` lalu buka lagi klien. Jangan hapus data. Di iOS Simulator lakukan gangguan setara hanya pada API lokal yang terisolasi.
5. Cek bahwa sesi pulih, antrean kosong, jurnal hanya memuat satu parkir dan total Rp489.000. Cocokkan saldo di API. Untuk Fast Refresh ubah teks yang terlihat dan pastikan layar serta state bertahan. Catat platform, revisi dan hasil di handoff.

### Slot uji Android Windows

Slot id.lajur.lab.preview menerima APK offline saja. Aplikasi memakai layar produk yang sama, berlabel UJI OFFLINE. SQLite menyimpan rekening, transaksi, transfer, refund dan jadwal di perangkat. Buku uji tidak ditautkan ke pengguna server dan tidak pernah diunggah. Gunakan data sintetis. Hanya build terhubung menyediakan login, akses server, pengelolaan anggaran, pinjaman, Garasi dan portofolio.

Gunakan direktori native hasil generator dengan kunci debug uji lama di ANDROID_USER_HOME. Template Android dibuat ulang saat identitas berubah. Simpan perubahan native dalam plugin Expo. Konfigurasi preview.gradle mengubah varian release menjadi APK uji debuggable dengan bundel Hermes bawaan dan kunci debug. Varian ini khusus pengujian lokal di perangkat ARM64. Tidak ada publikasi.

```sh
cd apps/mobile
export LAJUR_PREVIEW_SLOT=1 EXPO_PUBLIC_LOCAL_BOOK=1
npx expo prebuild --platform android --no-install
cd android
NODE_ENV=production ./gradlew --init-script ../preview.gradle :app:assembleRelease -PreactNativeArchitectures=arm64-v8a --max-workers=3
cd ../../..
bash scripts/check-mobile-preview.sh
unset LAJUR_PREVIEW_SLOT EXPO_PUBLIC_LOCAL_BOOK
```

Cocokkan sertifikat dengan APK uji sebelumnya dan periksa status bridge sebelum memasang. Jangan hapus instalasi atau data. Ketika kembali ke development client, jalankan ulang prebuild dengan kedua variabel kosong. Periksa ID id.lajur.mobile.dev sebelum memasang. Backend dan Metro harus terjangkau di sisi ADB. Gunakan koneksi privat terautentikasi untuk dua port jika berada di komputer terpisah. Jangan membuka ADB ke internet.

### Verifikasi

```sh
npm -w apps/mobile test
bash scripts/mobile-integration.sh
npm -w apps/mobile run test:flow
# Uji tambahan Expo saat Metro aktif dan Chromium Playwright terpasang.
npm -w apps/mobile run test:web
npm run typecheck
npm run lint
git diff --check
cd apps/mobile
npx expo install --check
EXPO_PUBLIC_FOLDER=public-native npx expo export --dev --platform android
```

Untuk pengembangan, `npm -w apps/mobile start -- --localhost` menjalankan `setup-skia-web public` dari dependensi terpasang. Chromium memakai CanvasKit lokal. Jika memulai Metro secara langsung, jalankan `npx --no-install setup-skia-web public` dari `apps/mobile` sebelum pengujian web. Ekspor Android di atas melewati direktori publik web agar berkas WASM tidak ikut tersalin. Skia memerlukan development client Android yang dibangun ulang sejak dependensi ini ditambahkan.

Jika Chromium sudah tersedia di Linux, gunakan `CHROMIUM_PATH=/usr/bin/chromium npm -w apps/mobile run test:web`. Saat iOS dilanjutkan, gunakan `npm -w apps/mobile run ios` di Mac. Ulangi alur perangkat pada simulator.

Skrip integrasi membuat database template baru dan satu database pekerja di kontainer uji, memakai provider tiruan dan mempertahankan database pengembangan.

test:flow membuat akun sintetis di loopback dan memasukkan data permanen di database pengembangan. Uji transaksi menggunakan ulang UUID yang sama, mencocokkan saldo, bukti transfer, refund serta akses pengguna lain. Pada native satu transaksi yang sudah dikonfirmasi disimpan sebelum pengiriman di SecureStore. Kirim ulang hanya memakai UUID dan payload yang sama. Ketika server menolak saldo lama, muat ulang dan periksa jurnal. Cache Query tidak menyediakan pencatatan offline penuh.

### Alat

Expo 58.1.5, React Native 0.88.2 dan Uniwind 1.14.1 dipin dengan npm. Gunakan ast-grep 0.51.4 dari workspace. Agent Device 0.22.21 dapat dijalankan dengan `npx --yes agent-device@0.22.21 devices`. Gunakan DevTools dari Metro saat klien tersambung. Simpan log lokal, tampilkan bagian relevan dan pertahankan exit code. Tidak ada hook tambahan.

Referensi yang diperiksa di luar bundle mencakup expo/skills 759923e (expo-native-ui, expo-dev-client), callstackincubator/agent-skills 59e9d17 (react-native-best-practices) dan vercel-labs/agent-skills 18e8440 (react-native-skills). Gunakan instruksi MIT yang relevan saja. Kinetik UI menjadi referensi motion. Aplikasi menggunakan Reanimated langsung. Tidak ada layanan berbayar yang diperlukan.

### Antrean native terhubung

Setelah masuk dan memuat rekening, pengguna dapat mengantrekan hingga 24 transaksi saat koneksi terganggu. Setiap perintah dan urutan ID disimpan terpisah di SecureStore menurut server dan akun Better Auth. Antrean dibaca kembali setelah pengguna yang sama masuk. Tanpa sesi yang terverifikasi aplikasi tidak membuka rekening server. Di web antrean hanya hidup di tab aktif. Buku uji lokal di slot Windows tetap terpisah.

Beranda memuat saldo terkonfirmasi. Form berikutnya memakai proyeksi antrean. Pengiriman memakai UUID dan isi yang telah diperiksa, satu per satu, dan berhenti pada konflik. Ketika tersambung kembali tekan **Kirim ulang** atau buka kembali aplikasi. Saat aplikasi aktif koneksi yang putus dicoba lagi setelah 30 detik. Buka **Lihat antrean** untuk menyelesaikan perintah pertama yang ditolak. Pembatalan disimpan sebelum permintaan ke server. Server mengunci nomor perintah atau mengembalikan bukti yang sudah tercatat. Jangan menghapus data aplikasi untuk menyelesaikan konflik.

### Pengujian native tanpa KVM

Pada Linux x86_64 dengan Android SDK dan ruang cukup gunakan emulator resmi dengan system image x86_64 API 30. SDK Manager 24 memakai nama paket `system-images/android-30/default/x86_64`. Buat AVD terpisah dengan avdmanager, pilih satu serial emulator di ADB dan jalankan tanpa snapshot atau reset. Pada emulator 37.3.10 hanya untuk mesin tanpa KVM gunakan opsi resmi `ANDROID_I_WANT_MY_TCG=yes emulator -avd lajur_api30 -no-window -no-audio -no-snapshot -no-boot-anim -no-metrics -gpu swiftshader_indirect -accel off -cores 2 -memory 2048`. Startup dapat memerlukan beberapa menit. Tunggu `adb -s emulator-5554 shell getprop sys.boot_completed` menghasilkan 1. Gunakan prebuild biasa tanpa variabel slot offline, development build x86_64, dan penerusan ADB untuk kedua port. Pilih serial yang benar sebelum menjalankan perintah.

### Statistik dan saldo

Di jurnal, buka transaksi biasa, pilih **Keluarkan dari statistik**, lalu konfirmasi. Gunakan **Sertakan dalam statistik** untuk membatalkan. Untuk pengembalian dana, ubah transaksi pengeluaran asal. Pasangannya mengikuti di ringkasan dan kategori. Saldo dan riwayat transaksi tetap mencerminkan uang yang berpindah. Perintah memakai versi transaksi dan saldo yang dilihat sebelum konfirmasi. Filter grup diadaptasi dari MoneyMatter 7ab3a6dc53 (AGPL-3.0-only) dengan alias SQL terbatas dan validasi perintah Lajur.

### Rekening dan pinjaman

Buka **Rekening**, pilih rekening lalu **Riwayat saldo**. Saldo harian mengikuti zona waktu jurnal. Di **Rencana → Pinjaman**, pilih **Bayar pokok**, periksa nominal dan rekening sumber, lalu konfirmasi setelah pembayaran terjadi. Pencatatan tidak mengirim uang ke bank. Bunga dan biaya dicatat sebagai pengeluaran terpisah. Server memeriksa sisa pokok, kedua saldo dan dua sisi transfer. Penolakan atas kelebihan bayar tidak memotong saldo.

### Anggaran bulanan

Di **Rencana**, buat satu anggaran aktif untuk rekening pilihan. Zona jurnal saat pembuatan menjadi zona tetap anggaran. Anggaran IDR pengembangan yang dibuat sebelum pemilihan zona menggunakan WIB. **Kelola anggaran** membuka periode berjalan beserta pengeluaran yang belum memiliki pos. Pilih kategori, tambahkan pos, lalu atur batas khusus bulan itu atau batas rutin mulai bulan itu. Batas khusus memiliki prioritas. Nilai tersisa berasal dari perhitungan backend.

### Investasi dengan harga manual

Pilih **Rencana → Investasi**, buka portofolio IDR, lalu pilih **Lihat aset**. Isi kode yang unik di portofolio, jumlah unit hingga enam angka desimal, modal total, dan harga satu unit dalam rupiah. **Perbarui harga** mencatat penilaian baru. Perubahan nilai tidak mendebit rekening atau kas portofolio. Catatan ini untuk kepemilikan yang sudah ada. Hindari memasukkan aset yang juga tercatat di daftar efek bursa.

Server mengunci portofolio pemilik, memeriksa versi sebelumnya dan mendeteksi pengiriman ulang dengan ID yang sama. Perhitungan menggunakan unit dalam sepersejuta, harga bulat IDR dan pembulatan sekali ke rupiah terdekat. Ringkasan portofolio memperhitungkan harga terakhir pada saat yang diminta. Pemisahan aset privat dan harga manual mengacu pada MoneyMatter f3f04c61 (AGPL-3.0-only). Lajur menyimpan riwayat terpisah dari katalog efek bersama.

### Tagihan berulang

Pada buku terhubung, buka Rencana → Tagihan. Atur rekening, nominal rupiah, frekuensi dan tanggal pertama. Tinjau jadwal sebelum mencatat pembayaran yang benar-benar dilakukan. Server mengunci periode dan menolak perubahan saldo, nominal atau jadwal sejak peninjauan. Tidak ada pengiriman uang maupun autodebit. Jika sambungan terputus, muat ulang daftar dan jurnal sebelum mencoba lagi.

### Impor mutasi yang ditinjau

Di Jurnal → Impor mutasi pada buku terhubung, pilih satu rekening. Tempel 1–20 baris sintetis tanpa judul dengan pemisah tab atau titik koma. Contoh `R001;2025-04-21 08:15;-12500;Sarapan`. Gunakan referensi unik dari sumber, tanggal dan jam lokal sesuai zona aktif, rupiah bulat tanpa pemisah ribuan dan catatan. Nilai negatif untuk pengeluaran dan positif untuk pemasukan. Transfer atau refund harus melalui alur masing-masing. Periksa kategori, lewati baris yang tidak diinginkan dan cocokkan saldo sebelum menyimpan.

Satu kelompok disimpan dalam satu transaksi PostgreSQL. Server memeriksa saldo yang ditinjau dan mengunci rekening. ID perintah digunakan ulang jika respons hilang. Setiap referensi hanya dapat dipakai satu kali per rekening dan pengguna, termasuk saat menempel ulang dengan ID perintah baru. Nomor referensi hanya disimpan sebagai hash bersama ID rekening. Konfirmasi impor memerlukan jaringan.

### Kalender dan arus kas

Pengaturan → Zona waktu jurnal disimpan di akun melalui PATCH /user/settings untuk buku terhubung. Buku lokal menyimpan pilihan di perangkat. WIB menjadi pilihan awal. Di Beranda → Analisis pengeluaran → Arus kas, sentuh salah satu dari enam bulan untuk melihat nilai bersih. Batas bulan dihitung menurut zona akun. API laporan menerima X-Timezone untuk WIB, WITA atau WIT dan nama zona IANA masing-masing. Rentang instan UTC yang diberikan secara eksplisit tidak digeser ulang. Perubahan ini mengadaptasi MoneyMatter a5ae725f61 dan e6427a4163 untuk cakupan Indonesia.

### Kekayaan bersih

Di Beranda → Analisis pengeluaran → Kekayaan bersih, pilih bulan. Tampilan memakai hari ini untuk bulan berjalan dan hari terakhir untuk bulan yang sudah lewat. Aset dan kewajiban ditampilkan terpisah. Harga manual mengikuti catatan terakhir sampai tanggal tersebut untuk setiap instrumen pada portofolio aktif milik pengguna. Aset manual tidak menambah saldo kas.

## Melanjutkan di Cloud dari akun lain

Akun yang memiliki akses GitHub sendiri dapat membuka branch produk pada environment baru. Ponsel boleh mati. Git menyimpan sumber, aset, lockfile dan panduan. Sesi Cloud, SSH, Windows, database uji, Metro, pairing ADB dan kunci debug tetap lokal. Jangan pindahkan token atau berkas rahasia. Hentikan penulis sebelumnya sebelum akun baru mengubah branch.

Setelah instalasi di atas, `bash scripts/design-skills.sh` memasang referensi Markdown opsional di .agents/skills dari SHA di scripts/design-skills.lock. Tidak ada hook atau skrip dari repository sumber yang dijalankan. Baca sesuai kebutuhan. Dari root, tanpa HP atau server, jalankan perintah berikut.

```sh
npm -w apps/mobile run typecheck
npm -w apps/mobile run lint
npm -w apps/mobile test
```

Dengan backend uji aktif jalankan `npm -w apps/mobile run test:flow`. Mulai Metro melalui `npm -w apps/mobile start -- --localhost`. Bila Chromium ada di PATH gunakan `CHROMIUM_PATH="$(command -v chromium)" npm -w apps/mobile run test:web`. Ini pengujian tambahan antarmuka Expo. Metro dan server tetap di loopback. Bila lingkungan tidak memiliki Docker, gunakan environment dengan Docker untuk skrip server. Jangan gunakan database bersama.

Build ulang klien Android sekali jika memakai APK sebelum pembaruan expo-blur dan expo-haptics. Periksa ID dan penanda tangan sebelum memperbarui. Jika tanda tangan berbeda jangan copot aplikasi atau hapus data. Gunakan environment penandatangan awal atau emulator terisolasi. Setelah klien cocok, perubahan TSX cukup Fast Refresh. Mengganti environment memerlukan koneksi Windows baru sesuai bagian di atas.
