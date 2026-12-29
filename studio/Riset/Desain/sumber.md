# Rujukan Lajur · 29 Desember 2026 WIB

Sumber primer dan contoh implementasi yang ditelaah. Rekomendasi tetap mengikuti batas proyek. Panduan vendor dapat berubah.

1. [Android · Custom design systems](https://developer.android.com/develop/ui/compose/designsystems/custom) — Gunakan sistem tema kustom, ganti bagian yang perlu saja. Sembunyikan ketergantungan pada vendor di komponen publik.
2. [Android · CompositionLocal](https://developer.android.com/develop/ui/compose/compositionlocal) — Lingkup nilai tema dan biaya dependensi implisit. State transaksi tetap eksplisit.
3. [Now in Android · NiaTheme](https://github.com/android/nowinandroid/blob/main/core/designsystem/src/main/kotlin/com/google/samples/apps/nowinandroid/core/designsystem/theme/Theme.kt) — Contoh nyata membungkus MaterialTheme dan menyediakan nilai tambahan lewat CompositionLocal.
4. [Android · Grids and units](https://developer.android.com/design/ui/mobile/guides/layout-and-content/grids-and-units) — Grid 4/8, gunakan dp untuk ukuran dan sp untuk teks.
5. [Android · Window size classes](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes) — Ukur jendela saat ini. Batas compact di bawah 600 dp, medium mulai 600 dan expanded mulai 840.
6. [IBM Carbon · Spacing](https://carbondesignsystem.com/elements/spacing/overview/) — Bedakan ruang dalam komponen dan jarak antarkelompok melalui skala kecil.
7. [Adobe Spectrum · Spacing](https://spectrum.adobe.com/page/spacing/) — Kedekatan memberi arti. Jarak antarkelompok berbeda dari jarak bagian yang berkaitan.
8. [IBM Carbon · Typography](https://carbondesignsystem.com/elements/typography/type-sets/) — Gunakan hierarki berbeda untuk layar kerja padat dan tampilan ekspresif.
9. [USWDS · Typesetting](https://designsystem.digital.gov/design-tokens/typesetting/overview/) — Ukuran optis berbeda antarfont pada angka yang sama. Periksa line height dengan data asli yang disintesis.
10. [Android · Paragraph styles](https://developer.android.com/develop/ui/compose/text/style-paragraph) — Line height dan includeFontPadding mengubah baseline. Ukur, jangan menambal dengan offset per halaman.
11. [Android 14 · Nonlinear font scaling](https://developer.android.com/about/versions/14/features) — Uji skala 200% di Android. Pengali manual bukan pengganti pengukuran teks.
12. [Inter · Type features](https://rsms.me/inter/) — Tabular numbers tersedia. Inter hanya kandidat pembanding setelah evaluasi font bawaan.
13. [Android · Accessibility defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults) — Target interaktif minimal 48 dp. Perluas tanpa menimpa target tetangga.
14. [Android · Accessibility principles](https://developer.android.com/guide/topics/ui/accessibility/apps) — Rasio teks dan latar untuk keterbacaan. Warna perlu didampingi makna atau tanda.
15. [W3C · WCAG 2.2](https://www.w3.org/TR/WCAG22/) — Rujukan hitung kontras 1.4.3 dan 1.4.11. Kriteria web tidak menggantikan ukuran target Android.
16. [Android · Semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics) — Uji pohon aksesibilitas, gabungkan label dan aksi secara tepat. Hapus angka tersembunyi dari semantik.
17. [Android · Accessibility testing](https://developer.android.com/develop/ui/compose/accessibility/testing) — Compose 1.8+ menyediakan integrasi pemeriksaan otomatis. Tetap perlu uji manual.
18. [Android · Test accessibility](https://developer.android.com/guide/topics/ui/accessibility/testing) — Tambahkan TalkBack dan navigasi alternatif pada perangkat.
19. [GOV.UK · Contribution criteria](https://design-system.service.gov.uk/community/contribution-criteria/) — Buktikan manfaat dan keunikan sebelum menambah keluarga baru.
20. [Design Tokens Community Group · Format 2025.10](https://www.designtokens.org/tr/2025.10/format/) — Tipe, alias dan metadata untuk interoperabilitas. Jangan jadikan JSON sumber nilai kedua.
21. [DTCG · Resolver 2025.10](https://www.designtokens.org/tr/2025.10/resolver/) — Pisahkan variasi berdasarkan konteks seperti mode gelap atau terang bila perlu lintas alat.
22. [Style Dictionary · DTCG](https://styledictionary.com/info/dtcg/) — Evaluasi konversi satu arah. Verifikasi unit, alias dan dukungan versi sebelum memakai.
23. [Android · Compose Previews](https://developer.android.com/develop/ui/compose/tooling/previews) — Multipreview untuk konfigurasi terpilih. Kombinasi anotasi tidak otomatis menguji seluruh perkalian konfigurasi.
24. [Android · Screenshot testing](https://developer.android.com/training/testing/ui-tests/screenshot) — Bandingkan dengan gambar yang telah disetujui dan teliti perbedaan lingkungan.
25. [Android · Compose screenshot testing](https://developer.android.com/studio/preview/compose-screenshot-testing) — Dokumentasi yang diakses menandai plugin mandiri tidak lagi dipelihara dan menyarankan AGP test suites 9.5+.
26. [Roborazzi · Native graphics](https://github.com/takahirom/roborazzi) — Kandidat pembanding jika butuh diff gambar yang terhubung ke Robolectric.
27. [Paparazzi · JVM snapshots](https://cashapp.github.io/paparazzi/) — Alternatif render host. Tidak perlu memasang dua mesin screenshot.
28. [Showkase · Catalog](https://github.com/airbnb/Showkase) — Katalog otomatis berbasis anotasi. Evaluasi jika katalog internal menjadi sulit dikelola.
29. [Compose Unstyled · Library](https://github.com/composablehorizons/compose-unstyled) — Kandidat perilaku tanpa gaya untuk gap terukur. Perlu uji semantik dan KMP sendiri.
30. [Slack · Compose Lints](https://slackhq.github.io/compose-lints/rules/) — Contoh aturan Compose generik. Aturan token Lajur memerlukan pengecekan khusus.
31. [Android · Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview) — Gunakan build profileable mendekati rilis untuk mengukur perjalanan nyata.
32. [Android CLI · Overview](https://developer.android.com/tools/agents/android-cli) — Pembuatan preview, pengelolaan perangkat, pemeriksaan dan profiling dari terminal. Cek versi dan ketentuan sebelum adopsi.
33. [Android CLI · Skills](https://developer.android.com/tools/agents/android-cli/commands/skills) — Pilih per agen dan per proyek. Hindari memasang semua skill sekaligus.
34. [Google · adaptive](https://github.com/android/skills/blob/main/jetpack-compose/adaptive/SKILL.md) — Usulan pendamping ketika mengerjakan reflow lintas ukuran jendela.
35. [Google · testing-setup](https://github.com/android/skills/blob/main/testing/testing-setup/SKILL.md) — Tinjau panduan strategi uji, jangan biarkan mengubah build otomatis.
36. [Google · jetpack-compose-performance](https://github.com/android/skills/blob/main/jetpack-compose/jetpack-compose-performance/SKILL.md) — Aktifkan setelah alur dan masalah performa terukur.
37. [OpenAI · Agent skills](https://developers.openai.com/codex/skills/) — Pisahkan prosedur berulang dari konteks proyek. Muat seperlunya.
38. [Figma · MCP Server Guide](https://github.com/figma/mcp-server-guide) — Konteks desain dari berkas Figma dan batas pemakaian. Periksa paket dan akses tim.
39. [Figma · Code Connect](https://github.com/figma/code-connect) — README memperingatkan bahwa parser spesifik framework tidak lagi didukung. Utamakan template bila dibutuhkan.
40. [Context7 · Documentation](https://context7.com/docs/overview) — Ambil referensi versi tertentu saat dokumentasi dan contoh lokal tidak cukup.
41. [JetBrains · MCP Server](https://www.jetbrains.com/help/idea/mcp-server.html) — Dukungan IntelliJ IDEA tidak membuktikan ketersediaan pada build Android Studio tertentu.
42. [Android · ADB](https://developer.android.com/tools/adb) — Koneksi dan kontrol perangkat uji. Cukup untuk kebutuhan dasar saat ini.
