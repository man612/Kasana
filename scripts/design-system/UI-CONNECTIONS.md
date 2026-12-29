# Hubungan komponen Lajur di Compose Multiplatform

Lihat `apps/android/shared/src/commonMain/kotlin/id/lajur/mobile/LajurUi.kt`. Satu instance bawaan melayani pemakai di commonMain dan Android Lab. Komponen lama tetap menyediakan tampilan awal. Untuk mencoba satu pustaka dalam lingkup terbatas, sediakan adapter di atas komposisi yang dipilih.

```kotlin
val preview = remember { LajurUi(metrics = UiMetrics(fieldHeight = 60.dp)) }
CompositionLocalProvider(LocalLajurUi provides preview) {
    // Letakkan contoh dari dua fitur berbeda di sini.
}
```

Untuk mengubah laju animasi seluruh aplikasi, pasang provider di atas LabApp sebelum MotionEnvironment membaca skala. Jangan mengalikan durasi setiap animasi lagi. Di iOS, pengaturan jam window Android tidak berlaku. Host iOS saat ini menampilkan BalanceTrial.

## Pilih batas yang sesuai

| Kebutuhan | Pemilik | Hal yang harus dijaga |
|---|---|---|
| Menukar tombol utama, sekunder, hapus, ringkas atau Garasi | LajurUi.Action, ButtonIntent, ButtonVariant | Pasang modifier asli dan satu penerima onClick. Gunakan callback hanya saat aktif. Jalur original sudah memiliki perilaku tekan. |
| Mengganti kartu atau tab | LajurUi.Card, LajurUi.Segments | Pertahankan isi, label, tag, pilihan aktif dan fungsi select. Untuk kasus khusus seperti label pembaca layar atau status privat, gunakan original hingga adapter mendukungnya. |
| Mengurutkan judul, isi dan aksi pada form tetap | LajurUi.Form, FormVariant | Area gulir, IME, batas sentuh, header seret dan fokus dimiliki slot. Kerangka yang sama dipakai oleh form umum dan form kendaraan dengan varian berbeda. |
| Jarak dan ukuran | UiSpacing, UiMetrics | Ukuran gambar, koordinat grafik, area sistem, ukuran minimum sentuh dan skala teks tidak mengikuti faktor jarak. |
| Warna dan huruf | LajurTheme.kt, Style, lajurType, LajurUi.typography | Pertahankan kondisi kedua tema, font angka, warna finansial serta privasi. |
| Keluarga visual lain | LajurSlot dan LajurUi.Content dengan UiPart | Slot dapat mengatur tema atau membungkus isi. Pertahankan satu salinan aktif. Menambah pembungkus layout dapat mengubah weight, z-order atau koordinat. |
| Tekan, transisi, nominal, dan efek Garasi | UiMotion, MotionClock, Motion.kt, GarageMotion.kt | Jangan tunda transaksi atau input. Penonaktifan animasi sistem tetap berlaku. allowBackdrop hanya boleh memperketat izin efek. |

**Batas penggantian otomatis.** Adapter bertipe menerima parameter untuk mengganti implementasi. Slot umum menerima peran dan isi. Bila library memerlukan data baru atau akses khusus, perlu adapter tambahan pada pemilik komponennya. Misalnya editor nilai tetap mengurus seleksi, pengetikan dan nominal privat. Teks, urutan kolom khusus, perilaku transaksi dan animasi khusus grafik tetap menjadi tanggung jawab fitur. Mengganti dependency atau mengedit satu layar saja tidak otomatis memigrasikan halaman lain.

## Pemeriksaan

- `python3 -B scripts/design-system/ui_connections.py --csv /tmp/lajur-ui.csv` memeriksa jalur di pemilik 61 keluarga dan beberapa varian khusus. Cek ini berbasis pola teks dan tidak membuktikan perilaku runtime.
- `python3 -B scripts/design-system/test_ui_connections.py` menguji bahwa jalur yang sengaja diputus pada salinan di memori terdeteksi.
- Jalankan juga pemeriksaan check.py, interaction.py, motion.py, dan check-pacing.py yang sudah ada.
- LajurUiTest memeriksa penggantian dua keluarga tombol dalam satu scope, pengiriman klik, kontrol nonaktif, ukuran dua editor dan skala gerak. ComponentSheetTest merender contoh memakai ledger sintetis. Keduanya ada pada testLab.
- Untuk uji lintas versi, jalankan tes render di lingkungan SDK, bahasa, ukuran, data contoh dan skala huruf yang sama. Bandingkan keluaran tanpa mengubah gambar referensi. Kinerja dan perilaku pada perangkat memerlukan pengujian terpisah.
