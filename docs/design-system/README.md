# Lajur. Android — Living Ledger design system

**LL-00–09 · 23 Desember 2026 WIB.** Satu kontrak Android aktif, hasil arah desain yang diterima pemilik. "Living Ledger" adalah nama sistem, bukan nama aplikasi. Tahap ini adalah integrasi governance; implementasi UI, kalibrasi pixel/physics, pembuktian perangkat dan acceptance pemilik masih terbuka. Jangan gunakan status dokumen sebagai bukti kualitas APK.

## Mulai di sini

| Kebutuhan | Sumber kanonik |
| --- | --- |
| Arah, kewenangan, keputusan yang superseded | [Decision register](decisions.md), [governance](governance.md) |
| Warna: jangan ubah | [Palette](palette.md) |
| Grid, bentuk, density, huruf, ikon | [Foundations](foundations.md) |
| Lima material dan batas optik | [Materials](materials.md) |
| Sifat, gesture, timing, sequence, 120 Hz | [Motion](motion.md) |
| 61 keluarga, simbol Compose, states, story IDs | [Components](components.md) |
| Halaman, flow, data visualization, state domain | [Patterns](patterns.md) |
| Artwork, logo, provenance | [Assets](assets.md) |
| Native Design Lab, bukti dan CI | [Acceptance](acceptance.md) |
| Baseline penahan drift, bukan nilai editable kedua | [Contract lock](contract-lock.json) |

**Hierarki:** instruksi/izin terbaru pemilik dan invariant finansial, privacy, keamanan, accessibility; lalu kontrak aktif dan decision ID; source Kotlin untuk apa yang sungguh berjalan; roadmap untuk prioritas dan cakupan; eksperimen lama untuk riwayat saja. Konflik dicatat dan diselesaikan, tidak dihapus dengan mengganti referensi. [Roadmap](../lab/native/DELIVERY-ROADMAP-20261222.md) dan [mandat](../lab/native/EXECUTION-MANDATE.md) mempertahankan gate finansial dan release; [riwayat](../lab/native/DESIGN-CONTRACT.md) bukan default visual.

## Filosofi LL-01

Tactile: benda punya massa, kedalaman, identitas. Editorial: ruang, urutan baca, tipografi, fokus. Precision: uang, waktu, status, dan feedback yang benar. Hidup tetapi tenang, ekspresif tanpa ramai, minimalis tanpa polos. Material dan motion punya fungsi. Tidak menyalin UI/aset proprietary Apple atau Worthful. Tidak ada gradient/glow dekoratif, badge filler, ikon tempelan, glass di seluruh layar, atau loop idle tanpa tujuan.

## Peta kode aktual

Semua package lab berada di `id.lajur.lab`. Pertahankan app/shared, internal identifier, protected R8 symbols dan route graph. Jangan modularisasi Gradle besar tanpa kebutuhan terukur.

| Lokasi | Kepemilikan |
| --- | --- |
| designsystem/theme, DisplayPreferences.kt | Style, spacing, type, locale, accent |
| designsystem/components, Foundation.kt | Aksi, ikon, field, konfirmasi, label, card |
| designsystem/material, GlassMaterial.kt | ControlRole, effect, source, cache rim/shader |
| designsystem/motion, Motion.kt | Clock, press, timing, spring, reveal |
| ui/financial, BookPresentation.kt, SharedEditor.kt | Amount, identity, account, row, receipt, input |
| ui/charts, ui/dashboard | Grafik, eksplorasi, saldo, aktivitas |
| ui/navigation, Dock.kt | Toolbar, periode, panel title, empat tab + Add |
| designlab | Katalog asli dan konfigurasi sintetis sementara |
| Workspace.kt, Overlay.kt | Komposisi halaman dan siklus panel |
| Session.kt, MainActivity.kt, ledger/domain | Authority state/data, access, save; bukan primitive |

Aliran dependensi: theme/material/motion -> primitives -> financial UI -> composition. Domain/session memasok state dan menerima intent, bukan logika bisnis dipindah ke modifier. Lab memakai simbol yang sama dengan app. Tidak membuat tema/implementasi khusus hanya untuk demo.

## Verifikasi praktis

Dari root, `python3 -B scripts/design-system/check.py` lalu `python3 -B scripts/design-system/test_check.py`. Tidak butuh Gradle atau jaringan. Cek diff dan pemicu workflow sebelum publish. Gate existing tidak berubah; hanya jalankan penerimaan penuh saat kandidat diizinkan. [Acceptance](acceptance.md) membedakan host, APK, device dan persetujuan.

## Rujukan metode (bukan dependensi baru)

- [Primer primitives and token authoring](https://github.com/primer/primitives/blob/main/contributor-docs/agents/token-authoring.md): semantic role dan satu sumber token.
- [DTCG format 2025.10](https://w3c.github.io/cg-reports/design-tokens/CG-FINAL-format-20251028/): typed value, alias dan metadata; tidak memaksa format lintas platform sekarang.
- [Now in Android](https://github.com/android/nowinandroid), [Showkase](https://github.com/airbnb/Showkase): design system terpisah dari domain dan katalog Compose; tidak memaksa modul/dependency baru.
- [GOV.UK contribution criteria](https://design-system.service.gov.uk/community/contribution-criteria/): komponen unik, berguna, dapat dipakai.
- [Compose Lints](https://github.com/slackhq/compose-lints/blob/main/docs/rules.md): pola guard struktural; AST lint hanya bila diperlukan.
- [AGENTS.md](https://agents.md/): instruksi berlapis. [GitHub CODEOWNERS](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/about-code-owners): review independen memerlukan konfigurasi yang benar.
