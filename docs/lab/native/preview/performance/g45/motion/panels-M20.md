# Motion 20 · Peta pengujian antarmuka Android

Pengujian host pada `3175373a1` dengan data contoh, 350 [tes lulus](host-M20.txt). Gunakan [panduan audit](../../../../../../../scripts/lab/native-preview/cloud/README.md) dengan opsi `--panels` untuk mengulang pengujian.

Empat tab, 31 fitur dan 9 laporan diuji melalui navigasi. Beberapa tujuan membuka panel yang sama. Daftar ini juga memuat nama internal agar mudah dicari di kode.

Sebanyak 148 panel mencapai tahap sebelum penggambaran dalam skenario tes yang lulus. Untuk 30 sisanya, tes menampilkan panel secara langsung dengan kondisi contoh. Cakupan ini belum memastikan setiap interaksi, kualitas visual, atau performa di perangkat fisik.

Kontrak komponen bersama dan variasi yang perlu diperiksa ada di [katalog desain](../../../../../../design-system/components.md).

## Tab (4)

| Tampilan | ID          |
| -------- | ----------- |
| Dasbor   | `Dashboard` |
| Akun     | `Accounts`  |
| Jurnal   | `Journal`   |
| Analisis | `Analysis`  |

## Fitur (31)

| Tampilan            | ID               |
| ------------------- | ---------------- |
| Daftar akun         | `AccountList`    |
| Pinjaman            | `Loans`          |
| Inventaris          | `Inventory`      |
| Investasi           | `Investments`    |
| Venture             | `Venture`        |
| Jurnal              | `Journal`        |
| Grup transaksi      | `Groups`         |
| Optimasi            | `Optimizations`  |
| Otomasi             | `Automations`    |
| Sampah              | `Trash`          |
| Anggaran            | `Budget`         |
| Tujuan              | `Goals`          |
| Pelacak             | `Trackers`       |
| Biaya berulang      | `Subscriptions`  |
| Terencana           | `Planned`        |
| Tampilan            | `Appearance`     |
| Bahasa              | `Language`       |
| Umum                | `General`        |
| Keamanan            | `Security`       |
| Langganan Lajur     | `Billing`        |
| Mata uang           | `Currencies`     |
| Kategori            | `Categories`     |
| Tag                 | `Tags`           |
| Penerima / pengirim | `Payees`         |
| Grup akun           | `AccountGroups`  |
| Impor / ekspor      | `ImportExport`   |
| AI                  | `Ai`             |
| Koneksi             | `Connected`      |
| Berbagi             | `Sharing`        |
| Rumah tangga        | `Household`      |
| Administrasi        | `Administration` |

## Laporan (9)

| Tampilan             | ID                     |
| -------------------- | ---------------------- |
| Pengeluaran          | `Spending`             |
| Tren                 | `Trends`               |
| Arus kas             | `CashFlow`             |
| Kekayaan bersih      | `NetWorth`             |
| Pivot                | `Pivot`                |
| Penggerak            | `Drivers`              |
| Kontribusi investasi | `Contributions`        |
| Kalkulator investasi | `InvestmentCalculator` |
| FIRE                 | `Fire`                 |

## Panel dalam skenario (148)

| Tampilan                   | ID                      | Contoh tes yang lulus                                                                   |
| -------------------------- | ----------------------- | --------------------------------------------------------------------------------------- |
| Penyesuaian saldo          | `AccountAdjust`         | `LabRenderTest.accountCreateEditSortAndReconciliationPreserveHistory`                   |
| Tambah akun                | `AccountCreate`         | `LabRenderTest.accountCreateEditSortAndReconciliationPreserveHistory`                   |
| Detail akun                | `AccountDetail`         | `LabRenderTest.accountCreateEditSortAndReconciliationPreserveHistory`                   |
| Ubah akun                  | `AccountEdit`           | `LabRenderTest.accountCreateEditSortAndReconciliationPreserveHistory`                   |
| Tambah grup akun           | `AccountGroupCreate`    | `LabRenderTest.accountGroupsAreNavigableAndDoNotMoveBalances`                           |
| Hapus grup akun?           | `AccountGroupDelete`    | `LabRenderTest.accountGroupsAreNavigableAndDoNotMoveBalances`                           |
| Detail grup akun           | `AccountGroupDetail`    | `LabRenderTest.accountGroupsAreNavigableAndDoNotMoveBalances`                           |
| Tambahkan akun             | `AccountGroupLink`      | `LabRenderTest.accountGroupsAreNavigableAndDoNotMoveBalances`                           |
| Pindahkan grup             | `AccountGroupMove`      | `LabRenderTest.accountGroupsAreNavigableAndDoNotMoveBalances`                           |
| Grup akun                  | `AccountGroups`         | `LabRenderTest.accountGroupsAreNavigableAndDoNotMoveBalances`                           |
| Urutkan akun               | `AccountSort`           | `LabRenderTest.accountCreateEditSortAndReconciliationPreserveHistory`                   |
| Administrasi               | `Administration`        | `LabRenderTest.adminPreviewNeverGrantsAuthorityOrSends`                                 |
| Kategorisasi AI            | `AiCategorization`      | `LabRenderTest.aiCategorizationReviewsRealLocalCandidatesWithoutDispatch`               |
| Aplikasi terhubung         | `AiConnectedApps`       | `LabRenderTest.consentSelectionGrantsOnlyChosenSyntheticScopesThenRevokes`              |
| Fitur AI                   | `AiFeatures`            | `LabRenderTest.aiAutomaticNeverShowsServerFallbackForInvalidPrivateConnection`          |
| Model AI                   | `AiModels`              | `LabRenderTest.aiConfigurationResolvesPrivateProfilesAndClearsDeletedPins`              |
| Pengaturan AI              | `AiSettings`            | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Tampilan                   | `Appearance`            | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Aturan otomasi             | `AutomationEditor`      | `LabRenderTest.automationRuleEditorAndHistoryAreInteractive`                            |
| Terapkan ke riwayat        | `AutomationHistory`     | `LabRenderTest.automationRuleEditorAndHistoryAreInteractive`                            |
| Otomasi                    | `Automations`           | `LabRenderTest.automationRuleEditorAndHistoryAreInteractive`                            |
| Detail koneksi             | `BankConnectionDetail`  | `LabRenderTest.sampleBankConnectionRenameExpireDisconnectPreservesLedger`               |
| Koneksi rekening           | `BankConnections`       | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Edit beberapa transaksi    | `Batch`                 | `LabRenderTest.accessibleGroupConfirmationPreservesBalancesAndUndo`                     |
| Tambah biaya berulang      | `BillCreate`            | `LabRenderTest.recurringScheduleDetailAndMarkOnlyDoNotMoveMoney`                        |
| Hapus jadwal?              | `BillDelete`            | `LabRenderTest.recurringScheduleDetailAndMarkOnlyDoNotMoveMoney`                        |
| Detail biaya berulang      | `BillDetail`            | `LabRenderTest.android16PaymentPreviewBackAndPostAreSeparate`                           |
| Tandai lunas               | `BillPay`               | `LabRenderTest.android16PaymentPreviewBackAndPostAreSeparate`                           |
| Paket & tagihan            | `Billing`               | `LabRenderTest.betaShowsFreeStatusBlocksDocumentLaunchAndKeepsCsvAndManualTools`        |
| Jadwal pembayaran          | `Bills`                 | `LabRenderTest.bothPlannedDetailsReturnToTheirListBeforeTraversingTabHistory`           |
| Anggaran                   | `Budget`                | `LabRenderTest.budgetDetailAssignmentAndCreationPreserveCash`                           |
| Atur nominal               | `BudgetAssign`          | `LabRenderTest.budgetDetailAssignmentAndCreationPreserveCash`                           |
| Tambah alokasi             | `BudgetLineCreate`      | `LabRenderTest.budgetDetailAssignmentAndCreationPreserveCash`                           |
| Hapus alokasi?             | `BudgetLineDelete`      | `LabRenderTest.budgetDetailAssignmentAndCreationPreserveCash`                           |
| Detail alokasi             | `BudgetLineDetail`      | `LabRenderTest.budgetDetailAssignmentAndCreationPreserveCash`                           |
| Kategori                   | `Categories`            | `LabRenderTest.categoryCreateHierarchyEditDeleteAndInlineDraftPreserveBalances`         |
| Kategori                   | `Category`              | `LabRenderTest.categoryCreateHierarchyEditDeleteAndInlineDraftPreserveBalances`         |
| Tambah kategori            | `CategoryCreate`        | `LabRenderTest.categoryCreateHierarchyEditDeleteAndInlineDraftPreserveBalances`         |
| Hapus kategori?            | `CategoryDelete`        | `LabRenderTest.categoryCreateHierarchyEditDeleteAndInlineDraftPreserveBalances`         |
| Detail kategori            | `CategoryDetail`        | `LabRenderTest.categoryCreateHierarchyEditDeleteAndInlineDraftPreserveBalances`         |
| Ubah kategori              | `CategoryEdit`          | `LabRenderTest.categoryCreateHierarchyEditDeleteAndInlineDraftPreserveBalances`         |
| Hapus batch impor?         | `CsvBatchDelete`        | `LabRenderTest.importHistoryDeletesOnlyItsBatchAndRestoresOpeningOffset`                |
| Detail batch               | `CsvBatchDetail`        | `LabRenderTest.importHistoryDeletesOnlyItsBatchAndRestoresOpeningOffset`                |
| Riwayat impor              | `CsvHistory`            | `LabRenderTest.emptyCollectionsNeverSupplyFakeFiguresOrPostDuringNavigation`            |
| Impor CSV                  | `CsvImport`             | `LabRenderTest.bankDateExampleUsesTheSelectedColumnAndResetsWhenItChanges`              |
| Mata uang                  | `Currencies`            | `LabRenderTest.baseCurrencyDisplaysUsageAndExplainsTheIdrLockInBothLanguages`           |
| Ekspor data                | `DataExport`            | `LabRenderTest.android16ExportScopeWithLargeTextAndBack`                                |
| Atur ekspor                | `DataExportConfigure`   | `LabRenderTest.adjustableReportRangeAcrossSixScreensOpensMatchingJournalAndExport`      |
| Impor data                 | `DataImport`            | `LabRenderTest.betaShowsFreeStatusBlocksDocumentLaunchAndKeepsCsvAndManualTools`        |
| Pengelolaan data           | `DataManagement`        | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Tanggal transaksi          | `DatePicker`            | `LabRenderTest.clockAcceptsDigitsAndPastedTimesWithoutMovingTheDraftUntilApply`         |
| Tujuan                     | `Destination`           | `LabRenderTest.swapTransferRetainsDraftAndPostsExactlyTwoOppositeLegs`                  |
| Lajur.                     | `Directory`             | `LabRenderTest.actualDestinationsAndTheme`                                              |
| Buang draf?                | `Discard`               | `LabRenderTest.sampleEditorPickersOptionsAndDiscard`                                    |
| Duplikat transaksi?        | `Duplicate`             | `LabRenderTest.duplicateReceiptAndUnsavedEditsCreateNewDatedDraftOnlyAfterConfirmation` |
| Tambah transaksi           | `Editor`                | `LabRenderTest.actualDockRetargetsBeforeFirstTravelSettles`                             |
| Filter jurnal              | `Filters`               | `LabRenderTest.drillThroughUsesTheExactPivotScopeAndExportClosesToTheSameResult`        |
| Pengaturan umum            | `General`               | `LabRenderTest.balanceInspectionIsReadOnly`                                             |
| Tambah tujuan              | `GoalCreate`            | `LabRenderTest.goalCreateEditArchiveRestoreAndDeleteNeverMovesMoney`                    |
| Hapus tujuan?              | `GoalDelete`            | `LabRenderTest.goalCreateEditArchiveRestoreAndDeleteNeverMovesMoney`                    |
| Detail tujuan              | `GoalDetail`            | `LabRenderTest.aSavingsSimulationOnlyAppliesOnConfirmation`                             |
| Ubah tujuan                | `GoalEdit`              | `LabRenderTest.goalCreateEditArchiveRestoreAndDeleteNeverMovesMoney`                    |
| Tujuan                     | `Goals`                 | `LabRenderTest.aSavingsSimulationOnlyAppliesOnConfirmation`                             |
| Buat grup                  | `GroupCreate`           | `LabRenderTest.transactionGroupCreateEditAndDissolveKeepLedgerUnchanged`                |
| Detail grup                | `GroupDetail`           | `LabRenderTest.transactionGroupCreateEditAndDissolveKeepLedgerUnchanged`                |
| Ubah grup                  | `GroupEdit`             | `LabRenderTest.transactionGroupCreateEditAndDissolveKeepLedgerUnchanged`                |
| Keluarkan transaksi?       | `GroupRemove`           | `LabRenderTest.transactionGroupCreateEditAndDissolveKeepLedgerUnchanged`                |
| Grup transaksi             | `Groups`                | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Rumah tangga               | `Household`             | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Inventaris kendaraan       | `Inventory`             | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Investasi                  | `Investments`           | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Laboratorium desain        | `Lab`                   | `LabRenderTest.keyboardCanCheckReceiptAndDismissWithoutMutatingLedger`                  |
| Bahasa                     | `Language`              | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Tambah pinjaman            | `LoanCreate`            | `LabRenderTest.loanCreationAndPaymentUseNativeLedger`                                   |
| Detail pinjaman            | `LoanDetail`            | `LabRenderTest.debtReviewCancellationAndSavedPlanAreSeparatedFromPayments`              |
| Tautkan pembayaran         | `LoanLink`              | `LabRenderTest.linkedLoanPaymentCanBeRestoredFromNativeReceipt`                         |
| Catat pembayaran           | `LoanPay`               | `LabRenderTest.loanCreationAndPaymentUseNativeLedger`                                   |
| Hapus pembayaran?          | `LoanPaymentDelete`     | `LabRenderTest.loanCreationAndPaymentUseNativeLedger`                                   |
| Detail pembayaran          | `LoanPaymentDetail`     | `LabRenderTest.linkedLoanPaymentCanBeRestoredFromNativeReceipt`                         |
| Lepas tautan pembayaran?   | `LoanUnlink`            | `LabRenderTest.linkedLoanPaymentCanBeRestoredFromNativeReceipt`                         |
| Pinjaman                   | `Loans`                 | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Hapus data?                | `MetadataDelete`        | `LabRenderTest.payeeManagementUsesNativeFormAndConfirmation`                            |
| Kelola data                | `MetadataEditor`        | `LabRenderTest.inlineMetadataCreationPreservesTransactionDraftAndBalances`              |
| Microsoft Money            | `MoneyImport`           | `LabRenderTest.moneyPreflightCannotPretendToDecodeOrImport`                             |
| Rute tidak tersedia        | `NotFound`              | `LabRenderTest.everyMissingRecordOffersItsRealParentOnSmallScreens`                     |
| Callback OAuth             | `OAuthCallbackLab`      | `LabRenderTest.languageIsScopedToEachAuthChildIncludingCallbackAndConsent`              |
| Persetujuan akses          | `OAuthConsent`          | `LabRenderTest.consentSelectionGrantsOnlyChosenSyntheticScopesThenRevokes`              |
| Optimasi                   | `Optimizations`         | `LabRenderTest.aiCategorizationReviewsRealLocalCandidatesWithoutDispatch`               |
| Hapus rincian draf?        | `OptionalDraftRemove`   | `LabRenderTest.optionalDraftClearConfirmsAndInvalidLinkIsVisibleBeforeSave`             |
| Penerima / pengirim        | `Payee`                 | `LabRenderTest.inlineMetadataCreationPreservesTransactionDraftAndBalances`              |
| Detail penerima / pengirim | `PayeeDetail`           | `LabRenderTest.entityDetailsRemainReachableAndBackRestoresList`                         |
| Penerima / pengirim        | `PayeeDirectory`        | `LabRenderTest.changeSelectedPayeeModeViaReviewKeepsOthersAndPostedBalances`            |
| Pengaturan penerima        | `PayeeSettings`         | `LabRenderTest.expandedSettingsShowEveryAllowedDestinationAndRespectTabGroups`          |
| Pembayaran                 | `Payment`               | `LabRenderTest.pickerChoicesKeepDraftAndDoNotRepeatSearchForThreePaymentTypes`          |
| Pilih periode              | `Period`                | `LabRenderTest.changingPeriodClearsOnlyConflictingDateScopesAndChipsRemoveOneRule`      |
| Jadwal transaksi           | `Planned`               | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Detail portofolio          | `PortfolioDetail`       | `LabRenderTest.manualPriceCompletesPositionWithoutTouchingAccountBalances`              |
| Atur portofolio            | `PortfolioEditor`       | `LabRenderTest.portfolioCreatesAndRecordsCashWithoutChangingJournal`                    |
| Catat investasi            | `PortfolioEventEditor`  | `LabRenderTest.manualPriceCompletesPositionWithoutTouchingAccountBalances`              |
| Impor investasi            | `PortfolioImport`       | `LabRenderTest.deselectUnaffordableBuyAndRejectStaleReviewWhenRestored`                 |
| Detail transaksi           | `Receipt`               | `LabRenderTest.dailyReceiptsShareOneDashboardSheetAndKeepPicksIndependent`              |
| Periksa pilihan            | `ReconcileConfirm`      | `LabRenderTest.optimizationReconciliationRequiresSurvivorAndRestoresBalance`            |
| Pulihkan transaksi?        | `ReconcileRestore`      | `LabRenderTest.optimizationReconciliationRequiresSurvivorAndRestoresBalance`            |
| Rekonsiliasi               | `Reconciliation`        | `LabRenderTest.optimizationReconciliationRequiresSurvivorAndRestoresBalance`            |
| Impor register             | `RegisterImport`        | `LabRenderTest.ambiguousRegisterExplainsHowToCorrectTheExactPastedRow`                  |
| Laporan                    | `Report`                | `LabRenderTest.adjustableReportRangeAcrossSixScreensOpensMatchingJournalAndExport`      |
| Uji navigasi               | `RouteCheck`            | `LabRenderTest.billingReviewDropsHeldResultsOnRoleChangeExitAndRecreation`              |
| Keamanan                   | `Security`              | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Zona berbahaya             | `SecurityDanger`        | `LabRenderTest.dangerZoneRequiresExactTextAndSharingAcknowledgementButNeverDeletes`     |
| Metode masuk               | `SecurityMethods`       | `LabRenderTest.compactSettingsAreReachableFromSearchAndBackReturnsToTheIndex`           |
| Kata sandi                 | `SecurityPassword`      | `LabRenderTest.largeSectionChoicesRemainReadableWithConnectionWarning`                  |
| Sesi aktif                 | `SecuritySessions`      | `LabRenderTest.compactSettingsAreReachableFromSearchAndBackReturnsToTheIndex`           |
| Berbagi dengan saya        | `SharedWithMe`          | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Pilih rekening             | `Source`                | `LabRenderTest.pickerChoicesKeepDraftAndDoNotRepeatSearchForThreePaymentTypes`          |
| Pecah kategori             | `Split`                 | `LabRenderTest.groupedPasteCancelSplitAndSaveAnotherOnlyOnce`                           |
| Impor mutasi               | `StatementImport`       | `LabRenderTest.statementModeSwitchKeepsTextAndRequiresExplicitMapping`                  |
| Detail tag                 | `TagDetail`             | `LabRenderTest.tagAlertsAllowPreviewPauseEditAndConfirmedRemoval`                       |
| Tag transaksi              | `TagDirectory`          | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Pilih tag                  | `Tags`                  | `LabRenderTest.groupedPasteCancelSplitAndSaveAnotherOnlyOnce`                           |
| Ganti isi draf?            | `TemplateApply`         | `LabRenderTest.templateApplyRequiresConfirmationBeforeDroppingSplitsAndPreservesPlan`   |
| Hapus template?            | `TemplateDelete`        | `LabRenderTest.transactionTemplateLifecycleLeavesLedgerUntouchedUntilActualSave`        |
| Buang perubahan template?  | `TemplateDiscard`       | `LabRenderTest.transactionTemplateLifecycleLeavesLedgerUntouchedUntilActualSave`        |
| Atur template              | `TemplateEditor`        | `LabRenderTest.transactionTemplateLifecycleLeavesLedgerUntouchedUntilActualSave`        |
| Template transaksi         | `Templates`             | `LabRenderTest.templateApplyRequiresConfirmationBeforeDroppingSplitsAndPreservesPlan`   |
| Tambah pelacak             | `TrackerCreate`         | `LabRenderTest.trackerCreatesLinksRejectsAndDeletesWithoutChangingTransactions`         |
| Hapus pelacak?             | `TrackerDelete`         | `LabRenderTest.trackerCreatesLinksRejectsAndDeletesWithoutChangingTransactions`         |
| Detail pelacak             | `TrackerDetail`         | `LabRenderTest.entityDetailsRemainReachableAndBackRestoresList`                         |
| Tambah transaksi           | `TrackerLink`           | `LabRenderTest.trackerCreatesLinksRejectsAndDeletesWithoutChangingTransactions`         |
| Lepas transaksi?           | `TrackerUnlink`         | `LabRenderTest.trackerCreatesLinksRejectsAndDeletesWithoutChangingTransactions`         |
| Pelacak                    | `Trackers`              | `LabRenderTest.bothPlannedDetailsReturnToTheirListBeforeTraversingTabHistory`           |
| Sampah                     | `Trash`                 | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Detail di sampah           | `TrashDetail`           | `LabRenderTest.trashDetailRestoreAndPermanentDeleteUseAtomicBatches`                    |
| Kosongkan sampah?          | `TrashPurgeAll`         | `LabRenderTest.trashDetailRestoreAndPermanentDeleteUseAtomicBatches`                    |
| Pulihkan semua?            | `TrashRestoreAll`       | `LabRenderTest.trashDetailRestoreAndPermanentDeleteUseAtomicBatches`                    |
| Tren saldo                 | `Trend`                 | `LabRenderTest.dashboardReadingOrderPreservesPeriodTrendAndJournal`                     |
| Simulasi saldo             | `Trial`                 | `LabRenderTest.localizedPracticeSheetRetainsTheRealBalance`                             |
| Tambah kendaraan           | `VehicleCreate`         | `LabRenderTest.vehicleInventoryAndValuationUseNativeLedger`                             |
| Hapus kendaraan?           | `VehicleDelete`         | `LabRenderTest.vehicleInventoryAndValuationUseNativeLedger`                             |
| Detail kendaraan           | `VehicleDetail`         | `LabRenderTest.vehicleInventoryAndValuationUseNativeLedger`                             |
| Ubah kendaraan             | `VehicleEdit`           | `LabRenderTest.vehicleInventoryAndValuationUseNativeLedger`                             |
| Sesuaikan nilai            | `VehicleOverride`       | `LabRenderTest.vehicleInventoryAndValuationUseNativeLedger`                             |
| Venture                    | `Venture`               | `LabRenderTest.cloudDirectoryVisitsEveryFeatureAndReport`                               |
| Detail venture             | `VentureDealDetail`     | `LabRenderTest.ventureCreatesPlatformDealAndInitialEvent`                               |
| Atur venture               | `VentureDealEditor`     | `LabRenderTest.ventureCreatesPlatformDealAndInitialEvent`                               |
| Catat aktivitas            | `VentureEventEditor`    | `LabRenderTest.ventureCreatesPlatformDealAndInitialEvent`                               |
| Atur platform              | `VenturePlatformEditor` | `LabRenderTest.ventureCreatesPlatformDealAndInitialEvent`                               |
| Platform venture           | `VenturePlatforms`      | `LabRenderTest.ventureCreatesPlatformDealAndInitialEvent`                               |
| Atur dasbor                | `WidgetLayout`          | `LabRenderTest.customizePreviewKeepsNativeTilesAndCancelsUnsavedReorder`                |

## Panel yang diuji langsung (30)

| Tampilan                    | ID                      | Contoh tes yang lulus                      |
| --------------------------- | ----------------------- | ------------------------------------------ |
| Ubah grup akun              | `AccountGroupEdit`      | `LabRenderTest.cloudDependentPanelLayouts` |
| Lepas akun?                 | `AccountGroupUnlink`    | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus aturan?               | `AutomationDelete`      | `LabRenderTest.cloudDependentPanelLayouts` |
| Buang perubahan?            | `AutomationDiscard`     | `LabRenderTest.cloudDependentPanelLayouts` |
| Ubah biaya berulang         | `BillEdit`              | `LabRenderTest.cloudDependentPanelLayouts` |
| Lewati periode?             | `BillSkip`              | `LabRenderTest.cloudDependentPanelLayouts` |
| Ubah alokasi                | `BudgetLineEdit`        | `LabRenderTest.cloudDependentPanelLayouts` |
| Ubah nama anggaran          | `BudgetRename`          | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus transaksi?            | `Delete`                | `LabRenderTest.cloudDependentPanelLayouts` |
| Menu                        | `Feature`               | `LabRenderTest.cloudDependentPanelLayouts` |
| Tambah anggota              | `GroupAdd`              | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus grup?                 | `GroupDelete`           | `LabRenderTest.cloudDependentPanelLayouts` |
| Koreksi saldo pinjaman      | `LoanCorrect`           | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus pinjaman?             | `LoanDelete`            | `LabRenderTest.cloudDependentPanelLayouts` |
| Ubah pinjaman               | `LoanEdit`              | `LabRenderTest.cloudDependentPanelLayouts` |
| Tambah catatan              | `LoanNote`              | `LabRenderTest.cloudDependentPanelLayouts` |
| Kelola alias                | `MetadataAlias`         | `LabRenderTest.cloudDependentPanelLayouts` |
| Gabungkan penerima          | `MetadataMerge`         | `LabRenderTest.cloudDependentPanelLayouts` |
| Terapkan ke semua penerima? | `PayeeBulkConfirm`      | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus portofolio?           | `PortfolioDelete`       | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus catatan?              | `PortfolioEventDelete`  | `LabRenderTest.cloudDependentPanelLayouts` |
| Pilih detail template       | `TemplateField`         | `LabRenderTest.cloudDependentPanelLayouts` |
| Ubah pelacak                | `TrackerEdit`           | `LabRenderTest.cloudDependentPanelLayouts` |
| Tautkan transfer?           | `TransferConfirm`       | `LabRenderTest.cloudDependentPanelLayouts` |
| Deteksi transfer            | `TransferScan`          | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus permanen?             | `TrashPurge`            | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus venture?              | `VentureDealDelete`     | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus aktivitas?            | `VentureEventDelete`    | `LabRenderTest.cloudDependentPanelLayouts` |
| Hapus platform?             | `VenturePlatformDelete` | `LabRenderTest.cloudDependentPanelLayouts` |
| Detail widget               | `WidgetDetail`          | `LabRenderTest.cloudDependentPanelLayouts` |
