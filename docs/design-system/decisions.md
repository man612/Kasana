# Decision register — Living Ledger

23 Desember 2026 WIB. Basis integrasi: source `4521fd9e778a2c32aae49755df63c94aef7cf668`. Pemilik meminta "lest go tahap 2 sambil ttp riset mendalam" setelah rincian LL-09 dan urutan tahap 2 (merapikan/mengunci repo), 3 (implementasi UI), 4 (optimasi), 5 (APK). Arah LL-00–09 berlaku untuk tahap ini, bukan persetujuan setiap pixel atau setiap angka kandidat. Permission hanya governance design branch; bukan merge, deploy, build, release, perubahan main, modifikasi desain UI atau pengeluaran.

<!-- prettier-ignore -->
| ID | Status arah | Ketetapan dan alasan | Kontrak |
| --- | --- | --- | --- |
| LL-00 | LOCKED | Palet lama dipertahankan utuh, termasuk light/dark dan aksen. Warna institusi tidak ditint global. | [Palette](palette.md) |
| LL-01 | DIRECTION_APPROVED | Living Ledger: tactile, editorial, precision, hidup tenang. Referensi kualitas bukan clone. | [Index](README.md) |
| LL-02 | DIRECTION_APPROVED | Grid/shape/composition, density per peran, alignment, ruang baca, target sentuh minimal; detail kalibrasi kandidat. | [Foundations](foundations.md) |
| LL-03 | DIRECTION_APPROVED | Lima material; true optics hanya pada role mengambang, isi data dan aksi teks solid; cache dan fallback. | [Materials](materials.md) |
| LL-04 | DIRECTION_APPROVED | Sifat setiap elemen, choreography, retarget, scroll edge, digit; tidak bergerak terus; tuning fisik tertunda. | [Motion](motion.md) |
| LL-05 | DIRECTION_APPROVED | Native sans baseline, tabular digits, logo asli berizin, financial artwork original; Inter kandidat evaluasi bukan migrasi. | [Foundations](foundations.md), [Assets](assets.md) |
| LL-06 | DIRECTION_APPROVED | Data visual mengikuti pertanyaan; populated dan empty; angka aktual, transfer netral, drill-down. | [Patterns](patterns.md) |
| LL-07 | DIRECTION_APPROVED | Tujuh arketipe/nine surfaces, jurnal fokus daftar, features tetap terjangkau. | [Patterns](patterns.md), [Components](components.md) |
| LL-07A | DIRECTION_APPROVED | Gesture ownership, interrupt, haptic semantik, state/domain/persistence, privacy. | [Motion](motion.md), [Patterns](patterns.md) |
| LL-08 | DIRECTION_APPROVED | Native Design Lab memakai simbol produksi, bukti per story, physical deadline target, CI proporsional. | [Acceptance](acceptance.md) |
| LL-09 | DIRECTION_APPROVED | Tahap 2: authority, rules, registry, lock, evidence, handoff kompatibel AI. | [Governance](governance.md) |

## Supersession dan kalibrasi

- LL-00–09 menggantikan default tampilan/gerak yang berlawanan di [DESIGN-CONTRACT lama](../lab/native/DESIGN-CONTRACT.md) dan uraian visual [roadmap U0](../lab/native/DELIVERY-ROADMAP-20261222.md). Jangan hapus alasan/evidence historis. Roadmap, D039/D040, route acceptance, X1, financial/security/auth dan release gates tetap berlaku.
- Angka yang diberi label baseline adalah yang terbaca pada source awal (bukan bukti actual render semua caller). Angka kandidat adalah usulan yang akan dikalibrasi ketika implementasi diizinkan; jangan mengarang approval. Jika keduanya berbeda, jangan mengubah baseline dalam tahap governance.
- Semua story baru NOT_RUN; penerimaan owner aktual dan device metrics belum diukur. Tidak menyebut U0 selesai, route verified, public release ready, atau 120 FPS hanya karena dokumen ini.
- Perubahan lanjut: tambah decision ID/revisi, tanggal WIB, issuer/approval scope, keputusan sebelumnya, alasan, touched families/stories, evidence, owner receipt, rollback path. Perubahan lock/guard/golden canonical memerlukan review tersendiri oleh pemilik; tidak copy persetujuan lama ke visual baru.

## M21-A–E · 26 Desember 2026 WIB

**Contract change.** Pemilik meminta [paket Motion 21](../lab/native/preview/MOTION21.md) pada `lajur/motion-g45`. Arah ini menggantikan garis dekoratif dan ikon judul M20. Fokus nominal dan akses Tren menggantikan grafik pada dompet. Pekat dan Kaca menjadi nilai awal bila preferensi kosong. Pilihan Air tetap tersedia. Contoh HTML hanya memperlihatkan hierarki dan perbedaan efek. LL-00, ID komponen, daftar skenario dan ambang audit tetap. Lihat [bukti, batas dan titik pulih](../lab/native/preview/HASIL-M21.md).

## M22 · 26 Desember 2026 WIB

**Contract change.** Koreksi pemilik G45 mempersempit penyederhanaan M21 ke panah beralas lingkaran. Pulihkan kilau ikon, kaca header dan tombol tutup. Perjelas Kaca bawaan dan tambah tinggi badan dompet. Pertahankan pilihan Air, judul tanpa ornamen kiri, perlindungan nominal dan akses Tren. Lihat [komponen, skenario, bukti dan batas M22](../lab/native/preview/MOTION22.md). Persetujuan hasil visual dan pengukuran perangkat masih terbuka. Titik pulih awal `checkpoint/m22-cp0`.

## M23 · Lajur G45

**Contract change.** Pemilik meminta Kyant Backdrop untuk kontrol mengambang, ikon dan pita header. [Motion 23](../lab/native/preview/MOTION23.md) memperbarui [LL-03](materials.md) pada keluarga yang sama. Hanya geometri aman boleh menjadi masukan. Pertahankan identitas, palet, artwork, mode Kaca, Air dan Solid serta pembatalan gestur. Uji perangkat dan persetujuan optik pemilik masih terbuka.
