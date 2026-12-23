# Lajur Android · Dompet interaktif

Basis kode `51eab03f4922eae711220a1545d975bf68b80681` dengan perubahan lokal. Varian `labDebug`, kode versi 1. Sufiks `.preview` diterapkan melalui `androidComponents.finalizeDsl` hanya untuk debug di skrip Gradle sementara. Tidak ada perubahan pada manifest, konfigurasi profil atau rilis.

## Cara mencoba

1. Di Dasbor, tarik kartu tengah ke atas lalu lepaskan. Geser mendatar untuk memilih kartu lain. Buka dua jari di atas kartu dan putar untuk melihat kipas kartu. Saat dilepas, pegas mengembalikan posisi. Gestur ini tidak mencatat transaksi.
2. Tekan lama kartu depan, lalu geser diagonal di tampilan besar. Ketuk untuk membaliknya. Panah di kiri dan kanan berpindah rekening. BCA memakai pantulan spektrum, Mandiri memakai alur logam, Jago menggeser lapisan, DANA membuat riak dan GoPay menggeser lambang. Di Tunai, tekan **Kembangkan uang** untuk membuka lembarannya.
3. Di Akun, gunakan ikon kartu di samping **Urutkan**, lalu gunakan dua jari di tumpukan. Tampilan rekening juga tetap dapat dibuka dengan satu jari. Mode gerak terbatas mematikan efek kipas. Sensor gerak ditunda.
4. Di Dasbor, buka saldo untuk memilih hari lewat grafik atau panah. Coba tautan transaksi hari tersebut. **7 hari ke depan** meringkas jadwal terdekat. Rencana belum masuk saldo aktual.
5. Di Jurnal, pilih jenis, cari dengan ikon kaca pembesar atau buka filter. Ketuk baris untuk melihat nota. Coba tutup draf yang telah diisi untuk melihat konfirmasi dengan area baca solid.
6. Di Analisis, pilih bulan di deret bawah. Bulan surplus membagi pemasukan menjadi pengeluaran dan sisa. Bulan defisit membagi pengeluaran menjadi bagian yang ditutup pemasukan dan kekurangan. Ketuk masing-masing nominal untuk membuka jurnal terfilter. Grafik pembanding enam bulan ada di laporan Arus kas.

## Pemetaan ke sistem desain

Keluarga dan cerita terkait menurut registri. Cakupan yang benar-benar diuji ada di daftar hasil uji terpisah.

- `ds.intent-action` — pressed,cancel,disabled,busy
- `ds.confirmation` — enter,reverse,busy,large-type
- `ds.scrollable-form-with-pinned-action` — ime,end-scroll,busy
- `ds.lensed-glass` — edge-refraction,contrast,fallback
- `ds.account-mark` — issuer,ratio,fallback
- `ds.entry-line` — open,refund,split,stable-key
- `ds.journal-day-heading` — filter,transfer,subset
- `ds.journal-header` — collapse,search,filter-empty,large-type
- `ds.wallet-deck` — swipe,cancel,reorder,privacy
- `ds.wallet-visibility` — toggle,immediate-redaction,semantics
- `ds.trend` — flat,scrub,partial,privacy
- `ds.cash-flow` — period,transfer-exclusion,drill-down

## Acuan desain dan keputusan teknis

- [Compose multitouch](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/multi-touch) dan [propagasi gestur](https://developer.android.com/develop/ui/compose/touch-input/pointer-input/understand-gestures) mendasari pengambilan zoom dan rotasi, pembatalan ketuk saat kontak kedua masuk dan pengujian pelepasan. [WCAG untuk gestur](https://www.w3.org/WAI/WCAG22/Understanding/pointer-gestures.html) mendasari akses lewat ketukan ke detail dan perpindahan kartu.
- [Fase Compose](https://developer.android.com/develop/ui/compose/performance/phases) mendasari pembacaan nilai gerak di lapisan transformasi dan gambar. Geometri tekstur disimpan saat ukuran belum berubah. Bukaan dompet masih membutuhkan pengukuran celah untuk menggeser saldo. Target 120 Hz memberi anggaran sekitar 8,33 ms per frame. Hasil render host tidak mengukur GPU atau laju frame HP.
- [Meet Liquid Glass](https://developer.apple.com/videos/play/wwdc2025/219/), [dialog Compose](https://developer.android.com/develop/ui/compose/components/dialog) dan [kontras teks](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html) mendasari pemisahan bingkai kaca dari judul, konsekuensi dan tindakan. Saat efek optik tidak tersedia, bingkai memakai tampilan cadangan.
- [Design an effective chart](https://developer.apple.com/videos/play/wwdc2022/110340/) dan [Design app experiences with charts](https://developer.apple.com/videos/play/wwdc2022/110342/) mendasari pemilihan periode, label langsung, pembagian yang proporsional dan tautan dari metrik ke catatan sumber.

Render host memakai data sintetis. Tampilan optik, rasa gestur, persetujuan visual dan target laju frame masih perlu dicek di HP.

## Hasil uji host


### DarkRenderTest

- `surfaces`

### DesignContractTest

- `onlySiblingsCanSampleAndFlatAlwaysWins`
- `localDefaultsFlowToTheWorkspaceAndPrivacyWins`

### GlassBlendTest

- `opticalRimTransmitsMoreBackdropThanReadableCenter`

### LabRenderTest

- `inspectByTapDragAndDayButtonsThenOpenOnlyThatJournalDay`
- `localizedWorkspacesKeepToolsAndEditorInReach`
- `outsideWalletReviewCanBeCancelledAndUndone`
- `filterPlansAndPreviewBillsWithoutRecordingThem`
- `chooseBarPairAndInspectOnlyItsExpenseOrIncomeEntries`
- `namedJournalFiltersLoadIntoADraftAndRequireDeletionConfirmation`
- `switchWalletOpenFirstCardAndRecordWithThatAccount`
- `manualAccountCanUpdateCreditDetailsAndInspectBothConventions`
- `walletPrivacyRemovesAmountsAndActionsAndPreservesCardOrder`
- `linkRefundReopenChangeFromCreditAndConfirmRemoval`
- `expandAccountCompositionAndTraceItsOwnJournal`

### MotionSequenceTest

- `componentPhasesOverlapBoundAndSettle`
- `workspaceGesturePreviewIsBoundedAndDoesNotClaimEdgeOrVerticalInput`
- `controlsSettleBeforePanelsAndCharts`
- `u0PressAndReleaseKeepTheirIntendedMotionFamilies`
- `opticalCaptureIsExplicitAndOpaqueAlwaysWins`
- `deckGestureCommitsOnlyAfterDistanceOrVelocityThreshold`
- `quickReleaseRetainsFeedbackButCancelledScrollNeverAddsLight`
- `lateLazyRowsShareBoundedStagger`
- `revealIsBoundedOrderedAndMonotone`
- `scrubbingIsContinuousAndClampedAcrossWidths`
- `sheetVelocityDoesNotDismissOnIncidentalOrUpwardTravel`

### PreviewNarrowTest

- `narrowLocalizedShellKeepsEachDestinationAndDirectAdd`
- `narrowPortfolioSeparatesEqualPositiveAndNegativeSubtotals`
- `compactMenuAndClockKeepDistinctTouchTargets`
- `enlargedTextKeepsEditorChoicesAndFooterSeparate`
- `longRowsStackBeforeSqueezingNamesOrLosingDigits`

### RouteInteractionTest

- `upcomingDashboardEntryOpensPlannedReceiptWithoutPosting`
- `journalWeeklyGroupingPreservesSearchAndAccountScope`

### ThemeContrastTest

- `customMonogramsKeepHueWhenReadableAndPassContrastWhenDark`
- `nativeTypeHasDistinctHeadingBodyAndExactMoneyRoles`
- `canonicalMobileSurfacesAndSemanticTextStayReadable`

### U0RenderTest

- `flowSplitUsesTheLargerBaseAndHandlesAnEmptyMonth`

- `firstEncryptedBookCanBeCreatedByTouchWithExactOpeningCash`
- `twoFingerFanPullAndCashAreTemporary`
- `expandAndReverseAccountBreakdownWithoutChangingTheBook`
- `walletSwipeMovesOnlyPresentationAndNeverCreatesARecord`
- `accountTransferStartsFromTheRealSelectedAccountAndDoesNotPostOnCancel`
- `exactPostedAmountAtEveryClockSampleIncludingRapidRetarget`
- `emptyTemporaryBookOpensByTouchWithoutWriting`
- `inspectAndFlipCardsInBothDecksWithoutChangingTheBook`
- `demoAndWorkspaceTouchJourneyKeepsTheSameLedger`
- `balancePocketKeepsThePeriodAndOpensOnlyTheChosenAccount`
- `hideBalancesRemovesAllFinancialViewsUntilExplicitReveal`

48 pengujian host lolos, termasuk render tambahan untuk peninjauan. Pemeriksaan kontrak desain, delapan uji penjaga desain, batas Compose, identitas, tautan dokumentasi dan spasi diff juga lolos.

## Verifikasi APK

```json
{
  "apk": "app-lab-debug.apk",
  "bytes": 17421933,
  "sha256": "2374ae14818aeb845d24bff340ba5f10259c0f98f9cc3aebbdac5cb102722290",
  "package": "id.lajur.lab.preview",
  "variant": "labDebug",
  "version_code": 1,
  "debuggable": true,
  "internet_permission": false,
  "debug_signature_verified": true,
  "synthetic_accounts": 6,
  "synthetic_transactions": 572
}
```

## Gerak dan pengukuran

Video simulasi host berdurasi 25,6 detik. Sebanyak 800 gambar dari tampilan Android asli dirender dengan interval waktu simulasi 32 ms. Dalam satu sampel geser mendatar, penghitung perubahan komposisi bertahan di angka 4 selama 10 langkah setelah gestur aktif. Ini hanya menguji jalur pembaruan Compose untuk sampel tersebut.

Untuk mengukur di perangkat Android 12 ke atas, buka menu Lajur → Desain → Waktu render → Mulai pengukuran. Kembali ke dompet, putar tumpukan dan buka kartu. Buka lagi Desain → Berhenti dan lihat hasil untuk membaca refresh rate, P95, P99 dan jumlah frame yang melewati tenggat. Frekuensi tampilan yang dilaporkan tidak menjamin semua frame selesai pada waktunya.
