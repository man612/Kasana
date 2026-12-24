# Lajur Preview Android

[Lanjutkan dari sini — serah terima Moto G45, CMD dan CSV](LANJUT.md)

[Pengukuran awal Profile B dan C di Moto G45](performance/g45/pacing/Profile-120.md) · [Preview A dan B](performance/g45/pacing/README.md)

[CSV awal Profile empat tab dan 16 geseran di Moto G45](performance/Profile-G45.md)

[Waktu frame empat tab dan prosedur Profile](performance/UI-thread.md)

[Hasil optimasi anyaman daftar Akun](performance/Akun-weave.md) · [CSV 20 transisi](performance/Akun-weave.csv)

Mulai dari [rekaman Tempo](history/Tempo-Lajur.mp4) untuk melihat interaksi pada iterasi Tempo atau [audit perangkat](performance/Audit-Lajur.md) untuk menelusuri patah-patah. [Status Android](../STATUS.md) dan [kontrak desain](../DESIGN-CONTRACT.md) tetap menjadi acuan penerimaan. Arsip ini tidak mengubah baseline maupun persetujuan rilis.

## Jejak desain

Setiap catatan berlaku pada tahap pengujiannya. Video merekam skenario Compose dengan data sintetis di host. Gunakan metrik perangkat untuk menilai kelancaran.

| Tahap                                   | Fokus                              | Rekaman                            |
| --------------------------------------- | ---------------------------------- | ---------------------------------- |
| [01 Dompet](history/01-dompet.md)       | Material dan susunan kartu saldo   | [MP4](history/Lajur-Dompet.mp4)    |
| [02 Dark](history/02-dark.md)           | Tipografi, kontras dan hierarki    | [MP4](history/Lajur-Dark.mp4)      |
| [03 Fluid](history/03-fluid.md)         | Navigasi, panel dan gerak          | [MP4](history/Lajur-Fluid.mp4)     |
| [04 Prism](history/04-prism.md)         | Pembiasan kaca dan keterbacaan     | [MP4](history/Lajur-Prism.mp4)     |
| [05 Interaksi](history/05-interaksi.md) | Karakter kartu dan gestur dua jari | [MP4](history/Lajur-interaksi.mp4) |
| [06 Tempo](history/06-tempo.md)         | Durasi transisi dan uji regresi    | [MP4](history/Tempo-Lajur.mp4)     |

Sensor gerak ditunda. Pada tahap Tempo, 62 pengujian terarah di host lulus, termasuk dua skenario render sementara. [Skenario rekaman](../../../../scripts/lab/native-preview/replays/) diarsipkan di luar rangkaian tes reguler. Untuk memutar ulang, masukkan skenario yang sesuai ke source set tes host tahap tersebut dan arahkan properti JVM `lajur.previews` ke folder kosong terpisah per skenario agar nomor frame tidak bertabrakan.

[Sumber tekstur dan ilustrasi](../../../../scripts/lab/native-preview/art/) disimpan untuk penelusuran desain. Gunakan direktori kerja kosong untuk generator kulit. Jalankan skrip Blender hanya dalam proses terpisah dengan `--background --factory-startup` karena skrip membersihkan objek adegan.

## Bukti pengujian

[Enam respons Bridge yang diringkas](history/deployments.json) mencakup pengiriman ulang awal dan lima iterasi dengan bukti tersimpan. Tidak ada respons terpisah yang terverifikasi untuk Dark. Tempo mencatat `installed=true` dan `launched=true` untuk `id.lajur.lab.preview` versi 1, offline, debuggable, 6 akun dan 572 transaksi sintetis.

APK Tempo dibangun dari basis `51eab03f4` beserta perubahan lokal sebelum kode dibukukan di `2ca039926`. Kolom commit Bridge kosong. Cocokkan artefak lama melalui SHA-256 berikut.

```text
d3811f4f4e91048bf84ad97ce9cd3f348a0439c0eab86551687a5d3132516187
```

### Audit Moto G45 5G · Android 15

[Laporan](performance/Audit-Lajur.md) · [Grafik interaktif untuk dibuka lokal](performance/Audit-Lajur.html) · [Data agregat CSV](performance/Lajur-framestats.csv)

Pada pengukuran awal, 820 dari 1.998 frame terlambat. Saat masuk Akun dalam satu proses dengan kaca aktif, hasilnya berubah dari 16/17 terlambat pada daftar menjadi 5/31 pada tumpukan kartu, lalu 17/18 saat kembali ke daftar. Perbedaan ini layak diuji lagi dengan memisahkan biaya menggambar baris, tekstur dan bayangan. Belum ada bukti satu efek tertentu menjadi penyebab tunggal.

Uji kompilasi ART berakhir pada status `verify`. Target 120 fps belum terbukti. Untuk perbandingan berikutnya, pertahankan perangkat, skala animasi, data dan urutan gestur yang sama. Pisahkan pembukaan pertama setelah pemasangan, proses baru dan pengulangan dalam proses yang sama.

## Membangun dan memeriksa preview

Jalankan dari akar repo dengan Android SDK, cmdline-tools 24.0, build-tools 35.0.0 dan dependensi Gradle yang sudah tersedia. Skrip init hanya memberi akhiran ID pada debug selama pemanggilan ini. Direktori sementara memisahkan hasil APK dari build biasa.

```bash
set -e
tmp=$(mktemp -d)
cp scripts/lab/native-preview/preview.init.gradle "$tmp/"
(cd apps/android && ./gradlew --offline --project-cache-dir "$tmp/cache" \
  -I "$tmp/preview.init.gradle" :app:assembleLabDebug -PlabVersionCode=1)
python3 -B scripts/lab/native-preview/verify-apk.py "$tmp" "$ANDROID_HOME"
```

Hentikan proses jika verifikasi gagal. Hanya untuk pengiriman yang diizinkan, tetapkan origin Bridge tujuan di sesi yang sama lalu jalankan [helper](../../../../scripts/lab/native/lajur-preview.sh) setelah verifikasi berhasil.

```bash
scripts/lab/native/lajur-preview.sh "${LAJUR_BRIDGE_ORIGIN:?}" \
  "$tmp/app-build/outputs/apk/lab/debug/app-lab-debug.apk"
```

Pastikan respons memuat `installed=true` dan `launched=true`. Simpan APK, kunci, log mentah perangkat dan cache di luar Git.
