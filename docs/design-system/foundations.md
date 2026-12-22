# Foundations — LL-02 & LL-05

LL-00 [palet](palette.md) terkunci. Lajur. tetap grafit premium, bukan warna baru. Semantik role lebih penting daripada literal. Style.card/field/sheetCard/text/muted dan accent yang ada digunakan oleh pemanggil; jangan mengubah nama/peran atau mengimpor source UI lain. Warna tersimpan untuk akun/kategori/issuer tidak ditimpa, sesuaikan keterbacaan permukaan tanpa mengubah nilai tersimpan.

## Geometry

Native unit dp untuk geometri dan sp untuk teks; target sentuh >=48×48 dp (ikon visual 20–24, face 42 baseline). Grid 4; spacing 4 mikro, 8 terkait, 12 antaritem, 16 inset/margin layar, 24 kelompok, 32 ruang fokus (kandidat). Inset permukaan hanya sekali, hindari card-dalam-card/border berlapis. Pada lebar 390 dp dengan margin 16 dan gap 12, dua tile 173 dp; reflow bila konten/font tidak muat. Hormati safe-area, dock, IME dan landscape.

| Peran | Target arah / kandidat |
| --- | --- |
| Badge, identity container | Radius 8, 12 |
| Field, tombol teks | 16, 18; tinggi minimal 52 / 52–56 |
| Card, group | 22–24; surface-specific, bukan semua bertumpuk |
| Sheet | 28–32; radius konsisten dengan ukuran |
| Row transaksi, settings | 60–68 / 56–64; baseline LajurSpacing.rowHeight 64 |
| Header/hero | Lapang; bukan banner generik, tidak penuh kontrol |
| Journal/history | Padat terukur, baris sejajar dan grouped dates |

Baseline `LajurSpacing` memiliki caption=4, related=8, item=12, inset=16, section=24, cardRadius=24, fieldRadius=16, buttonRadius=18, iconFace=42, rowHeight=64, touchTarget=48, groupRadius=22, transactionIndent=52 dp. Pertahankan token tersebut sampai ada implementasi/tuning yang disetujui. Chart position/artwork/data geometry bukan token spacing baru.

## Typography

Baseline `lajurType` native SansSerif, typeSize remap, tnum, Normal/SemiBold/Bold. Kandidat Inter OFL 400/500/600/700 hanya untuk pembanding; belum izin bundling/migrasi dan tidak mengambil font APK lain. Sistem font, locale ID/EN, RTL, 200% scale, font metrics dan accessibility harus diuji. Nominal exact, separator dan tanda sesuai locale, tabular numbers, prefix dan tanda tidak melompat; ukur lebar dan reflow/tumpuk sebelum memperkecil, tidak ellipsize nominal, semantik tunggal. Nama panjang bisa membungkus sesuai peran tanpa memotong jumlah.

| Role | Target sp / line-height sp (kandidat) | Weight |
| --- | --- | --- |
| Editor amount | 44–48 / 56 | 600 |
| Balance | 34–38 / 44 | 600–700 |
| Page title | 26–28 / 34 | 700 |
| Card title/value | 20–24 / 30 | 600 |
| Section heading | 18 / 24 | 600 |
| Transaction name / amount | 15 / 21 | 500 / 600 |
| Supporting | 13 / 18 | 400 |
| Chart | 12 / 16 | 400–500 |

Ini rentang usulan, bukan nilai Kotlin baru. Baca utama: nominal, judul, rincian, tindakan. Hindari filler, badge dekoratif dan label yang menduplikasi konteks.

## Symbols

Tiga keluarga: interface (monokrom, semantic role, stroke LajurGlyph baseline 1.8), financial symbols (kategori/makna pada palet atau pilihan user), entity identity (logo institusi proporsional dan berizin). Nama ikon semantik bukan bentuk visual. Interface label akses, hit area, focus/pressed/selected/disabled/cancel; decorative child tidak menjadi fokus ganda. Logo tidak ditint global, tidak dipipihkan, fallback cash/initials hanya jika sumber tidak valid. [Assets](assets.md) dan [registry](components.md).

Referensi: [Android grid](https://developer.android.com/design/ui/mobile/guides/layout-and-content/grids-and-units), [Compose accessibility](https://developer.android.com/develop/ui/compose/accessibility/api-defaults), [Apple typography](https://developer.apple.com/design/human-interface-guidelines/typography), [Lucide design principles](https://lucide.dev/contribute/icons/design-principles), [Inter](https://rsms.me/inter/).
