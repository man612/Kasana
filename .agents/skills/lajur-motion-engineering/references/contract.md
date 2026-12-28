# Pemilik perilaku

`Motion.kt` menyimpan waktu desain dan pegas. `MotionEnvironment` memasang satu skala melalui induk Compose milik Activity.
Quick memakai 0,5 pada animator Android nonnol. System memakai faktor animator. Reduced, mode ringan dan animator nol mengakhiri gerak.
Waktu sentuhan, IME, kursor, batas undo dan validasi tetap waktu asli. Gunakan `motionDeltaMillis` hanya pada integrator manual.

| Keluarga                                        | Jalur yang dipakai                                                                                                                              |
| ----------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| Tombol, ikon, pilihan, checkbox, switch, slider | `Press`, `ChoiceMotion`, `MotionSlider`. Pertahankan area sentuh, semantik, fokus dan pembatalan.                                               |
| Layout, tab, halaman, sheet, modal              | `Motion.layoutSpring()`, `Motion.surfaceTime(compact)`, `rememberReveal`, `MotionVisibility`, `Motion.exitTime`. Jangan gandakan konten keluar. |
| Input, nominal, saldo, perubahan label          | `Field`, `AmountInput`, `rememberDigitRoll`, `changePhase`. Nilai final dan privasi berlaku segera.                                             |
| Deck, scrub, swipe, daftar dan grafik           | `MotionVelocity`, `DragOffset`, `ListMotion`, `ReceiptArrivals`. Gunakan satu pemilik gestur dan kunci data stabil.                             |
| Objek, lensa, pantulan                          | `SharedArtwork` menerima geometri asal, tanpa bitmap keluar. Periksa `LocalMotionEffects`, sumber aman, penghemat daya dan fallback solid.      |

## Uji dampak

Dari root, jalankan pemeriksaan dan tes di workflow `.github/workflows/android-pacing.yml`.
Untuk perbandingan, gunakan `motion.py --root <checkout-lama> --out <folder>` dengan scanner yang sama.
Legacy dan Missing menggagalkan CI. Exception menandai jalur khusus seperti scrim, IME, batas gestur atau integrator yang perlu ditinjau.
Intentional static mencakup konten yang mengikuti induk, fokus native dan timer fungsional. Inventaris leksikal tidak membuktikan tampilan.

Dari `apps/android`, gunakan JDK 17, launcher tes 21, SDK 35/36 dan Node sesuai `.nvmrc`.

```sh
./gradlew -I ../../scripts/lab/native-preview/preview-only.gradle :app:testLabDebugUnitTest --tests '*Motion*Test' --tests '*DockGeometryTest' --tests '*RouteCoverageTest' :shared:testAndroidHostTest
```

Pilih tes integrasi terkait di `LabRenderTest` dan `GarageIntegratedTest`. Gunakan data sintetis, portrait gelap, font normal.
Di debug buka Desain → Studio gerak. Balik arah saat bergerak, seret, ubah kecepatan, buka contoh, kembali dan periksa pemulihan.
Uji privasi, pembatalan, keyboard dan lifecycle. Matriks faktor Android ada di `UniversalMotionTest`.
Untuk FPS, ukur Profile fisik sesuai `docs/lab/native/preview/performance/g45/pacing/PENCEGAHAN.md`.
