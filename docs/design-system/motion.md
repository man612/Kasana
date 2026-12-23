# Motion & interaction — LL-04, LL-07A

**Hidup tanpa ramai.** Setiap keluarga [komponen](components.md) punya sifat saat perubahan yang relevan, bukan setiap leaf menganimasi terus. State domain segera berlaku; animasi mengkomunikasikan yang benar. Reduced motion mempertahankan feedback statis, fungsi, fokus, input dan semantics. Tidak idle shimmer, infinite decorative motion, atau delay save/validation demi choreography.

| Karakter | Sasaran |
| --- | --- |
| Precise | Teks per kelompok baca, digit, ikon/glyph, indikator, data mark; cepat merespons, tenang sesudahnya |
| Tactile | Tombol/ikon mendapat press/release/cancel; teks solid dangkal, ikon rim/arah tekan; haptic sesuai makna |
| Fluid | Sheet/nav/dock/scroll/swipe mengikuti jari, reversible, velocity dan target terkini |
| Heavy | Wallet/kantong/hero/objek punya massa, depth, offset, gerak masuk sekali; pasif tidak pura-pura klik |

## Waktu dan urutan

Baseline source: press 115 ms, spring release, selection 315, expansion 375, page 445, sheet 520/310, chart 560, digit input/display 245/360 ms; `Motion.kt`, `Entrance.kt`, `Press.kt`, `SharedEditor.kt`. Batas kelompok 5/slot anak 12; fase anak .027 clock baseline (~14 ms/520). Baseline bukan target akhir, bisa terasa terlalu cepat/datar. Kandidat LL-04 berikut untuk pengujian fisik, **bukan implementasi baru**.

| Transisi | Rentang kandidat ms |
| --- | --- |
| Press / release | 90–120 / 250–350 (spring retarget) |
| Stroke ikon / teks timbul | 180–260 / 180–280 |
| Input digit / saldo | 220–280 / 320–420 |
| Pemilih/toggle / expansion | 220–340 / 300–400 |
| Page / sheet enter–exit | 340–440 / 450–520, 280–340 |
| Wallet / grafik | 350–500 / 450–600 |

Respons state pada frame terdekat yang tersedia. Spring tidak menjamin durasi tetap. Sheet contoh: surface t0 (~460ms); title/close 60; kind 110; amount 145; account 190; category 230; note 265; action 300; anak ~210 ms overlap; total ~510–520. Urutan baca, bukan stagger mekanis tiap huruf. Keluar dan reversal mulai dari posisi sekarang; interupsi tidak restart. Bentuk, opacity dan transform lokal ringan; hit area/domain tidak ditahan. Jangan memperpanjang hanya karena "mewah".

- Digit: hanya glyph berubah mengikuti arah nilai, prefix/separator/unchanged glyph stabil, tnum dan lebar terukur; state, cursor, selection, money exact/semantik langsung; tidak ada nominal perantara/outgoing data lama. Trail glyph kini rendah opacity, tidak blur GPU per digit. Rapid retarget, sign/format, out-of-range dan privacy harus aman.
- Icons/logos: stroke reveal/checkmark, chevron disclosure, toggle thumb/selection island; logo proporsional tidak terdistorsi. Text/title mendahului content, reveal per kelompok. Cancel press saat scroll; tidak haptic per frame/row/dekorasi. Haptic ringan pada detent/pilihan, sukses setelah hasil terverifikasi, warning yang relevan; hormati OS/hardware dan keypad native.
- Scroll edge: gerakkan item terlihat hanya dekat keluar viewport; kompresi mengikuti posisi, masuk/keluar reversible. Baseline edge scale .965 horizontal/.975 vertical sebagai pembanding; kandidat lebih bermakna tanpa hide dini, target/focus/logical position tetap, no per-row timer/blur. Stable key per transaction ID, insert/remove/reorder tepat; refund/undo operasi domain bukan video reversed.
- Gesture ownership: system Back di tepi, header sheet dismiss, chart scrub, lazy list vertical, wallet deck, dock scrub, workspace horizontal. Anak memiliki prioritas; alternatif tap/menu/accessibility. Baseline WorkspaceSwipe guard 62/24dp, preview setelah 12dp (36% dx clamp ±20% width), commit >100dp rasio horizontal 1.8×; Overlay header cap 124dp, dismiss >=64dp atau >=24dp dan vel >=900dp/s ke bawah, vel >−900dp/s; cancel spring home; Dock release commit. Nilai tersebut hanya baseline, predictive Back kandidat perlu integrasi dengan guard; jangan mengklaim BackHandler sudah predictive. Dirty guard menjaga draft.
- Grafik: bar dari baseline, line dari data actual, ratio/donut hanya part-to-whole valid, marker mengikuti jari tepat; data kosong/nol/negative/overbudget benar. Empty illustration sekali, loading lokal, error terarah, pinned action/IME aman.

## Performance budget

120 Hz interval 8.33ms, sasaran awal >=99% frame memenuhi deadline pada skenario utama. [Pengukuran G45 dan pencegahan regresi](../lab/native/preview/performance/g45/pacing/PENCEGAHAN.md) mencakup sebagian jalur. Target belum terpenuhi. Koordinator/clock per surface, transform/draw state read, stable keys/contentType, cache dan sampling region; jangan ledger recompute/allocations/compile shader per frame, jangan blur per row atau nested alpha/capture. State baru retarget dan cancel aman. [Acceptance](acceptance.md) menentukan metrik bukti, bukan janji performa universal.

Rujukan [Android animation](https://developer.android.com/develop/ui/compose/animation/customize), [performance](https://developer.android.com/develop/ui/compose/performance), [gestures](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/understand-gestures), [predictive back](https://developer.android.com/develop/ui/compose/system/predictive-back), [haptics](https://developer.android.com/develop/ui/views/haptics/haptics-principles), [Apple motion](https://developer.apple.com/design/human-interface-guidelines/motion).
