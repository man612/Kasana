# LAJUR · Studi dompet Flutter

Eksperimen lokal di cabang `design/flutter-studio`. Bahasa aplikasi Indonesia, empat halaman, alur Catat → Periksa → Simpan. Seluruh angka adalah data sintetis dalam memori. Sesi dimulai 18 Januari 2027 WIB. Periode Agustus sampai Desember hanya punya agregat arus kas. Analisis kategori memakai Januari dan jurnal menunjukkan semua catatan sesi. Memilih bulan hanya mengubah arus kas. Formulir memakai tanggal tetap dan rekening terakhir yang dipilih.

## Menjalankan studi

Diuji memakai Flutter 3.50.4, Dart 3.14.4, Inter Variable (OFL di assets), Material UI dan Flutter Lucide dengan versi di pubspec.lock. Dari folder ini jalankan:

```sh
flutter pub get --enforce-lockfile
dart run rive_native:setup --platform linux
flutter analyze --no-pub
flutter test --no-pub
flutter build bundle --debug --target-platform android-arm64 --no-pub
bash tool/evidence.sh
```

Perintah terakhir memerlukan FFmpeg. Ia mencetak lokasi sementara hasil render widget. Untuk membuat host Android terpisah di luar repo, jalankan `bash tool/host.sh`. Skrip memakai templat resmi Flutter dan ID uji `id.lajur.lab.lajur_studio`. Di host tersebut `flutter run` memerlukan SDK Android dan perangkat uji tersambung. Tidak perlu menjalankan server. Tidak ada migrasi Expo, penyimpanan permanen atau sinkronisasi akun.

## Pipit · penguin 2,5D

Pipit nama kerja. Kepala, paruh, bulu, mata dan sirip berasal dari satu model di [Blender](tool/pipit.py). Sembilan pose WebP lokal 252 × 224 menyimpan pencahayaan dan perspektif. Proses menggambar di HP hanya melakukan perpindahan, rotasi dan pilihan pose 2D. Kontrol dashboard dapat menyembunyikan karakter. Tidak ada gerak berulang saat diam. Mode kurangi gerak langsung memilih pose akhir.

- **Rive** adalah eksperimen di folder ini. [Pembuat file](tool/pack_rive.py) mengemas tujuh klip dalam satu file .riv. [Pemutar](lib/actor.dart) memakai rive 0.14.7, rive_native 0.1.7, Factory.flutter dan klip per kejadian. Pemilihan status di Dart. Tidak ada state machine buatan editor. Versi 0.15.0 yang dicoba terlebih dahulu membutuhkan GLIBC 2.43 di pengujian Linux ini. SDK sistem menyediakan 2.41. Instruksi setup Linux di atas berlaku untuk host pengujian Linux.
- **Lite** adalah rekomendasi untuk evaluasi Android ringan. Jalankan `bash tool/lite.sh` di folder ini. Skrip membuat salinan mandiri di folder sementara dan menampilkan lokasinya. Salinan memakai Flutter AnimationController, sembilan WebP dan data gerak yang sama. Salinan tidak memuat plugin Rive. Dari salinan, jalankan `flutter test --no-pub`, `bash tool/evidence.sh` atau `bash tool/host.sh`. Uji perbandingan memakai viewport dan data identik.
- **Pembuatan ulang** dari direktori ini dengan `blender -b -t 4 -P tool/pipit.py`, `python3 tool/pack_rive.py` dan `cp build/sprites/* tool/lite/sprites/`. Generator Rive mengikuti field runtime versi 7.0. Kode model untuk produksi aset lokal saja.
- **Interaksi** meliputi kedipan masuk, lirik saat kartu diganti, tidur saat privasi, menunduk saat mengetik, senyum ketika memeriksa dan lambaian setelah simpan atau sentuh. Pemutar menerima jenis kejadian, arahnya dan penghitung. Angka dan teks tidak masuk ke pemutar. Status transaksi tetap dapat dipahami tanpa karakter.

## Alat dan keputusan

- **Blender 4.3.2 dan Cycles.** [Sumber model](tool/wallet.py) membangun gusset, bibir melengkung, jahitan, kulit bertekstur, logo logam dan kancing dari geometri. `blender -b -t 4 -P tool/wallet.py` membuat ulang dua lapisan transparan 512 × 512. Berkas PNG berjumlah sekitar 597 KiB, estimasi buffer RGBA dasar 2 MiB sebelum salinan atau cache lain. Blender hanya dipakai saat produksi aset.
- **[SpringSimulation](https://docs.flutter.dev/cookbook/animation/physics-simulation)** di [wallet.dart](lib/wallet.dart) mengembalikan kemiringan mengikuti kecepatan lepas. Kartu berganti urutan di balik bibir selama siklus 620 ms. Artwork bank sama byte demi byte dengan apps/mobile/assets/cards. Area bawah gambar contoh ditutup di widget. Jangan membagikan aset mentah sebagai bukti layar.
- **[CustomPainter](https://api.flutter.dev/flutter/rendering/CustomPainter-class.html)** di [reports.dart](lib/reports.dart) menggambar batang dan cincin sesuai data sesi. Puncak tiap seri menentukan skalanya. Untuk membandingkan Masuk dan Keluar gunakan nominal berdampingan. Bulan aktif memakai arsiran dan label putih. Setiap bulan memiliki bidang sentuh minimal 48 dp di kedua viewport uji.
- **[Rive](https://rive.app/docs/runtimes/flutter/flutter)** mengatur pose versi standar. **[Fragment shader](https://docs.flutter.dev/ui/design/graphics/fragment-shaders)** di [tide.frag](shaders/tide.frag) menggambar dua bidang biru dan pinggir bergelombang di kedua varian. Impulsnya 680 ms. Tidak ada efek cahaya atau blur kontinu. Lottie tidak diperlukan.
- **Tanda selesai dan gerak struk.** [entry.dart](lib/entry.dart) menampilkan struk bergerigi dari atas. Simpan memperbarui saldo dan mengganti ikon tambah sebentar menjadi centang. Saat gerak dikurangi, perubahan ukuran formulir langsung diterapkan. Uji Back memastikan nominal tetap ada saat kembali dari periksa.

Pemberitahuan modifikasi LAJUR atas repo turunan MoneyMatter. Lisensi AGPL-3.0-only mengikuti LICENSE dan docs/upstream/CLA.md di root. Studi ini belum disetujui sebagai desain produk, belum melalui uji TalkBack, IME fisik, kinerja, memori, atau integrasi data produksi.
