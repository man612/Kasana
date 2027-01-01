# LAJUR · Studi dompet Flutter

Eksperimen lokal di cabang `design/flutter-studio`. Bahasa aplikasi Indonesia, empat halaman, alur Catat → Periksa → Simpan. Seluruh angka adalah data sintetis dalam memori. Sesi dimulai 18 Januari 2027 WIB. Periode Agustus sampai Desember hanya punya agregat arus kas. Analisis kategori memakai Januari dan jurnal menunjukkan semua catatan sesi. Memilih bulan hanya mengubah arus kas. Formulir memakai tanggal tetap dan rekening terakhir yang dipilih.

## Menjalankan studi

Diuji memakai Flutter 3.50.4, Dart 3.14.4, Inter Variable (OFL di assets), Material UI dan Flutter Lucide dengan versi di pubspec.lock. Dari folder ini jalankan:

```sh
flutter pub get --enforce-lockfile
flutter analyze --no-pub
flutter test --no-pub
flutter build bundle --debug --target-platform android-arm64 --no-pub
bash tool/evidence.sh
```

Perintah terakhir memerlukan FFmpeg. Ia mencetak lokasi sementara hasil render widget. Untuk membuat host Android terpisah di luar repo, jalankan `bash tool/host.sh`. Skrip memakai templat resmi Flutter dan ID uji `id.lajur.lab.lajur_studio`. Di host tersebut `flutter run` memerlukan SDK Android dan perangkat uji tersambung. Tidak perlu menjalankan server. Tidak ada migrasi Expo, penyimpanan permanen atau sinkronisasi akun.

## Alat dan keputusan

- **Blender 4.3.2 dan Cycles.** [Sumber model](tool/wallet.py) membangun gusset, bibir melengkung, jahitan, kulit bertekstur, logo logam dan kancing dari geometri. `blender -b -t 4 -P tool/wallet.py` membuat ulang dua lapisan transparan 512 × 512. Berkas PNG berjumlah sekitar 597 KiB, estimasi buffer RGBA dasar 2 MiB sebelum salinan atau cache lain. Blender hanya dipakai saat produksi aset.
- **[SpringSimulation](https://docs.flutter.dev/cookbook/animation/physics-simulation)** di [wallet.dart](lib/wallet.dart) mengembalikan kemiringan mengikuti kecepatan lepas. Kartu berganti urutan di balik bibir selama siklus 620 ms. Artwork bank sama byte demi byte dengan apps/mobile/assets/cards. Area bawah gambar contoh ditutup di widget. Jangan membagikan aset mentah sebagai bukti layar.
- **[CustomPainter](https://api.flutter.dev/flutter/rendering/CustomPainter-class.html)** di [reports.dart](lib/reports.dart) menggambar batang dan cincin sesuai data sesi. Puncak tiap seri menentukan skalanya. Untuk membandingkan Masuk dan Keluar gunakan nominal berdampingan. Bulan aktif memakai arsiran dan label putih. Setiap bulan memiliki bidang sentuh minimal 48 dp di kedua viewport uji.
- **[Rive](https://rive.app/docs/runtimes/flutter/flutter)** mendukung state machine dan data binding, cocok untuk karakter berpose yang bereaksi terhadap beberapa kejadian. Perlu artboard dan rig yang matang. **[Lottie](https://pub.dev/packages/lottie)** memutar komposisi After Effects, cocok untuk klip satu arah. **[Fragment shaders](https://docs.flutter.dev/ui/design/graphics/fragment-shaders)** mengatur piksel melalui program dan uniform, misalnya pantulan logam yang berubah mengikuti sentuhan. Ketiganya diteliti sebagai alternatif, tidak ditambahkan ke aplikasi. Belum ada profil GPU pada perangkat sasaran.
- **Tanda selesai dan gerak struk.** [entry.dart](lib/entry.dart) menampilkan struk bergerigi dari atas. Simpan memperbarui saldo dan mengganti ikon tambah sebentar menjadi centang. Saat gerak dikurangi, perubahan ukuran formulir langsung diterapkan. Uji Back memastikan nominal tetap ada saat kembali dari periksa.

Pemberitahuan modifikasi LAJUR atas repo turunan MoneyMatter. Lisensi AGPL-3.0-only mengikuti LICENSE dan docs/upstream/CLA.md di root. Studi ini belum disetujui sebagai desain produk, belum melalui uji TalkBack, IME fisik, kinerja, memori, atau integrasi data produksi.
