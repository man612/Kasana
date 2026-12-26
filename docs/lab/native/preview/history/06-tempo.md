# Lajur. · Tempo animasi Android

Basis kode `51eab03f4922eae711220a1545d975bf68b80681` dengan perubahan lokal. Preview native `labDebug`. Usulan perubahan kontrak gerak LL-04, pengelolaan interaksi LL-07A. Persetujuan visual pemilik dan hasil ukur HP masih terbuka. Desain akhir, urutan menu, isi kartu, gestur dan aturan pencatatan tetap. Tidak ada dependensi baru.

## Yang berubah

Di versi sebelumnya, panel memakai kurva masuk yang cepat lalu sisa jarak dikuadratkan. Perjalanan selesai hampir seluruhnya di awal, walau durasi nominalnya 520 ms. Versi ini menghitung jarak langsung dari satu kurva. Bingkai dan area baca mencapai kontras penuh lebih cepat daripada akhir perjalanan. Menutup di tengah pembukaan melanjutkan dari posisi saat itu. Durasi kembali mengikuti jarak yang tersisa.

| Gerak | Sebelumnya | Revisi |
| --- | ---: | ---: |
| Respons tekan | 115 ms | 120 ms |
| Pemilih | 315 ms | 420 ms |
| Perluas bagian | 375 ms | 495 ms |
| Pindah halaman | 445 ms | 610 ms |
| Buka panel | 520 ms | 680 ms |
| Tutup panel dari posisi terbuka | 310 ms | 380 ms |
| Pemilih dalam panel dan konfirmasi | 320 ms | 490 ms |
| Kemunculan bertahap kelompok isi | 560 ms | 730 ms |
| Kartu dompet | 500 ms | 720 ms |
| Grafik utama | 560 ms | 820 ms |
| Digit saat mengetik | 235 ms | 320 ms |
| Digit saldo | 340 ms | 495 ms |

### Waktu yang terasa

Perkiraan dari persamaan kurva dengan durasi sistem 1×, dibulatkan ke milidetik pertama yang mencapai posisi. Nilai ini tidak mengukur GPU, sentuhan, atau jumlah frame HP.

| Perjalanan | 50% sebelumnya → revisi | 90% sebelumnya → revisi |
| --- | --- | --- |
| Pergeseran panel dari bawah | 39 → 197 ms | 117 → 416 ms |
| Perpindahan halaman | 63 → 177 ms | 197 → 373 ms |
| Kelompok isi pertama | 73 → 160 ms | 124 → 300 ms |

Pantulan awal isi turun dari sekitar 11,7% menjadi 3,6%. Deret angka memakai posisi glif sekarang dengan jejak mengikuti kecepatan. Kursor, nilai, pengambilan keputusan, dan tindakan penyimpanan tetap langsung. Mode ringan dan setelan animasi mati tetap memotong perjalanan efek. Saat digeser, kartu, penunjuk grafik, dan navigasi tetap mengikuti jari.

### Acuan

- [Apple · Animate with springs](https://developer.apple.com/videos/play/wwdc2023/10158/) membedakan durasi yang terlihat dan waktu hingga pegas benar-benar diam. Perbandingan menggunakan waktu mencapai 90% perjalanan.
- [AndroidX Material 3 · MotionScheme](https://github.com/androidx/androidx/blob/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/MotionScheme.kt) memisahkan gerak posisi dari perubahan efek visual. Lajur membatasi pantulan pada geometri.
- [Compose · Penyesuaian animasi](https://developer.android.com/develop/ui/compose/animation/customize) dan [animasi nilai](https://developer.android.com/develop/ui/compose/animation/value-based) menjadi acuan untuk pegas yang dapat diinterupsi, pembatalan tekan dan perubahan tujuan.
- [Compose · Panduan animasi](https://developer.android.com/develop/ui/compose/animation/quick-guide) mendasari pembacaan perubahan posisi dan efek di lapisan gambar tanpa membuat satu timer per baris.

## Keluarga dan cerita terkait

Pemetaan sesuai registri. Cakupan uji aktual tercantum terpisah.

| Keluarga | Cerita |
| --- | --- |
| `ds.confirmation` | enter, reverse, busy, large-type |
| `ds.motion-click` | pressed, cancel-scroll, reduced-motion |
| `ds.motion-icon-click` | direction, cancel, disabled |
| `ds.motion-select` | retarget, disabled, semantics |
| `ds.motion-checkbox` | multi-select, reorder, reduced-motion |
| `ds.reveal-item` | phase, interrupt, narrow |
| `ds.motion-visibility` | expand, reverse, reduced-motion |
| `ds.sheet-face` | header-backdrop, body-solid, fallback |
| `ds.kind-track` | retarget, narrow, busy |
| `ds.editor` | entry-sequence, draft, validation, ime, busy |
| `ds.picker` | open, select, cancel, return-focus |
| `ds.amount-input` | rapid-input, long-amount, cursor, privacy |
| `ds.remember-digit-roll` | retarget, sign, format, privacy |
| `ds.fitted-rolling-money` | long, retarget, negative, privacy |
| `ds.journal-header` | collapse, search, filter-empty, large-type |
| `ds.activity-map` | day-select, zero, out-of-period |
| `ds.account-layers` | positive, liability, zero |
| `ds.wallet-deck` | swipe, cancel, reorder, privacy |
| `ds.ratio-rail` | zero, ratio, retarget |
| `ds.trend` | flat, scrub, partial, privacy |
| `ds.cash-flow` | period, transfer-exclusion, drill-down |
| `ds.meter` | zero, overflow, retarget |
| `ds.dock` | backdrop-over-content, scrub, cancel, fallback |
| `ds.book-workspace` | nav-swipe, cancel, account-switch |
| `ds.book-period-rail` | month-step, boundary, picker |
| `ds.overlay` | open-sequence, drag-cancel, dirty-guard, exit |
| `ds.section-tabs` | retarget, restore, disabled |
| `ds.directory-panel` | search, empty, access |

## Bukti host

62 pengujian terarah lolos di host, termasuk dua skenario render sementara. Delapan uji penjaga desain, pemeriksaan kontrak, identitas, batas Compose, dokumentasi dan `git diff --check` juga lolos. Rangkaian ini tidak mencakup setiap kombinasi menu dan perangkat.

[Perbandingan animasi](Tempo-Lajur.mp4) memakai dua render Android Robolectric dengan 799 frame per versi pada interval virtual 16 ms. Sisi kiri memakai kode sebelum perubahan tempo, sisi kanan memakai revisi pada layar 390 × 844. Waktu pemutaran mengikuti jam simulasi 1×. Tidak ada perlambatan atau interpolasi tambahan.

- 0,32 detik — buka Akun dan komposisi saldo
- 1,98 detik — buka Jurnal, lalu pilih pengeluaran
- 3,63 detik — buka Analisis, lalu ganti bulan
- 5,50 detik — buka dan tutup menu
- 6,99 detik — tambah transaksi dan ganti jenis
- 9,76 detik — ketik nominal, lalu tutup dan kembali ke draf

120 Hz berarti anggaran sekitar 8,33 ms per frame. Video ini tidak mengukur kinerja HP. Di perangkat yang mendukung, menu Desain → Waktu render dapat mencatat P95, P99 dan jumlah frame yang melewati tenggat.

## Uji yang dijalankan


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
- `sheetRetargetsHeightAndCaptureIncludesUnderlyingApp`
- `outsideWalletReviewCanBeCancelledAndUndone`
- `closingCleanEditorRetainsNoActionableDraft`
- `filterPlansAndPreviewBillsWithoutRecordingThem`
- `actualDockRetargetsBeforeFirstTravelSettles`
- `amountRunStaysCenteredAsDigitsGrow`
- `chooseBarPairAndInspectOnlyItsExpenseOrIncomeEntries`
- `namedJournalFiltersLoadIntoADraftAndRequireDeletionConfirmation`
- `actualDockSnapsWhenAndroidAnimatorScaleIsZero`
- `dockTouchPressDoesNotChangeSelectionUntilRelease`
- `dockScrubMovesBeforeReleaseWithoutPrematureNavigation`
- `sampleEditorPickersOptionsAndDiscard`
- `switchWalletOpenFirstCardAndRecordWithThatAccount`
- `manualAccountCanUpdateCreditDetailsAndInspectBothConventions`
- `journalAmountShowsOnlyTheCurrentValueMidTransition`
- `walletPrivacyRemovesAmountsAndActionsAndPreservesCardOrder`
- `swapTransferRetainsDraftAndPostsExactlyTwoOppositeLegs`
- `linkRefundReopenChangeFromCreditAndConfirmRemoval`
- `expandAccountCompositionAndTraceItsOwnJournal`

### MotionPacingTest

- `travelIsVisibleBeyondTheFirstFrames`
- `sheetBecomesLegibleBeforeSettlingAndCanReverseEarly`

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

### RevealMotionTest

- `revealAlphaIsMonotoneWhileGeometryHasBoundedElasticRebound`

### RouteInteractionTest

- `upcomingDashboardEntryOpensPlannedReceiptWithoutPosting`
- `journalWeeklyGroupingPreservesSearchAndAccountScope`

### TempoDemoTest

- `motion`

### ThemeContrastTest

- `customMonogramsKeepHueWhenReadableAndPassContrastWhenDark`
- `nativeTypeHasDistinctHeadingBodyAndExactMoneyRoles`
- `canonicalMobileSurfacesAndSemanticTextStayReadable`

### U0RenderTest

- `firstEncryptedBookCanBeCreatedByTouchWithExactOpeningCash`
- `twoFingerFanPullAndCashAreTemporary`
- `flowSplitUsesTheLargerBaseAndHandlesAnEmptyMonth`
- `expandAndReverseAccountBreakdownWithoutChangingTheBook`
- `walletSwipeMovesOnlyPresentationAndNeverCreatesARecord`
- `accountTransferStartsFromTheRealSelectedAccountAndDoesNotPostOnCancel`
- `exactPostedAmountAtEveryClockSampleIncludingRapidRetarget`
- `emptyTemporaryBookOpensByTouchWithoutWriting`
- `inspectAndFlipCardsInBothDecksWithoutChangingTheBook`
- `demoAndWorkspaceTouchJourneyKeepsTheSameLedger`
- `balancePocketKeepsThePeriodAndOpensOnlyTheChosenAccount`
- `hideBalancesRemovesAllFinancialViewsUntilExplicitReveal`

## Verifikasi APK

```json
{
  "apk": "app-lab-debug.apk",
  "bytes": 17421933,
  "sha256": "d3811f4f4e91048bf84ad97ce9cd3f348a0439c0eab86551687a5d3132516187",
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
