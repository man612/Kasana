package id.lajur.lab

internal fun Style.title(panel: Panel): String = when (panel) {
    Panel.Directory -> "Lajur."
    Panel.Security -> invoke("Keamanan","Security")
    Panel.SecurityMethods -> invoke("Metode masuk","Login methods")
    Panel.SecuritySessions -> invoke("Sesi aktif","Active sessions")
    Panel.SecurityPassword -> invoke("Kata sandi","Password")
    Panel.SecurityDanger -> invoke("Zona berbahaya","Danger zone")
    Panel.AiSettings -> invoke("Pengaturan AI","AI settings")
    Panel.AiModels -> invoke("Model AI","AI models")
    Panel.AiFeatures -> invoke("Fitur AI","AI features")
    Panel.AiCategorization -> invoke("Kategorisasi AI","AI categorization")
    Panel.AiConnectedApps -> invoke("Aplikasi terhubung","Connected apps")
    Panel.OAuthConsent -> invoke("Persetujuan akses","Access consent")
    Panel.OAuthCallbackLab -> invoke("Callback OAuth","OAuth callback")
    Panel.SharedWithMe -> invoke("Berbagi dengan saya","Shared with me")
    Panel.Household -> invoke("Rumah tangga","Household")
    Panel.Trend -> invoke("Tren saldo", "Balance trend")
    Panel.Bills -> invoke("Jadwal pembayaran", "Payment schedule")
    Panel.BillDetail -> invoke("Detail biaya berulang","Recurring payment details")
    Panel.BillCreate -> invoke("Tambah biaya berulang","Add recurring payment")
    Panel.BillEdit -> invoke("Ubah biaya berulang","Edit recurring payment")
    Panel.BillPay -> invoke("Tandai lunas","Mark paid")
    Panel.BillSkip -> invoke("Lewati periode?","Skip period?")
    Panel.BillDelete -> invoke("Hapus jadwal?","Delete schedule?")
    Panel.Receipt -> invoke("Detail transaksi", "Transaction details")
    Panel.Editor -> invoke("Tambah transaksi", "Add transaction")
    Panel.Templates -> invoke("Template transaksi","Transaction templates")
    Panel.TemplateEditor -> invoke("Atur template","Manage template")
    Panel.TemplateField -> invoke("Pilih detail template","Choose template detail")
    Panel.TemplateDiscard -> invoke("Buang perubahan template?","Discard template changes?")
    Panel.TemplateDelete -> invoke("Hapus template?","Delete template?")
    Panel.TemplateApply -> invoke("Ganti isi draf?","Replace draft fields?")
    Panel.Duplicate -> invoke("Duplikat transaksi?","Duplicate transaction?")
    Panel.OptionalDraftRemove -> invoke("Hapus rincian draf?","Remove draft detail?")
    Panel.Source -> invoke("Pilih rekening", "Account")
    Panel.Destination -> invoke("Tujuan", "Destination")
    Panel.Category -> invoke("Kategori", "Category")
    Panel.Payment -> invoke("Pembayaran", "Payment")
    Panel.Discard -> invoke("Buang draf?", "Discard draft?")
    Panel.Lab -> invoke("Laboratorium desain", "Design Lab")
    Panel.Trial -> invoke("Simulasi saldo", "Balance trial")
    Panel.DatePicker -> invoke("Tanggal transaksi", "Transaction date")
    Panel.Payee -> invoke("Penerima / pengirim", "Payee / payer")
    Panel.Tags -> invoke("Pilih tag", "Select tags")
    Panel.Split -> invoke("Pecah kategori", "Split categories")
    Panel.Delete -> invoke("Hapus transaksi?", "Delete transaction?")
    Panel.Batch -> invoke("Edit beberapa transaksi","Edit transactions")
    Panel.Filters -> invoke("Filter jurnal", "Journal filters")
    Panel.Planned -> invoke("Jadwal transaksi", "Scheduled entries")
    Panel.CsvHistory -> invoke("Riwayat impor","Import history")
    Panel.CsvBatchDetail -> invoke("Detail batch","Batch detail")
    Panel.CsvBatchDelete -> invoke("Hapus batch impor?","Delete import batch?")
    Panel.DataImport -> invoke("Impor data","Import data")
    Panel.StatementImport -> invoke("Impor mutasi","Import statement")
    Panel.MoneyImport -> invoke("Microsoft Money","Microsoft Money")
    Panel.BankConnections -> invoke("Koneksi rekening","Bank connections")
    Panel.BankConnectionDetail -> invoke("Detail koneksi","Connection details")
    Panel.Billing -> invoke("Paket & tagihan","Plan & billing")
    Panel.Administration -> invoke("Administrasi","Administration")
    Panel.RouteCheck -> invoke("Uji navigasi","Route check")
    Panel.NotFound -> invoke("Rute tidak tersedia","Route unavailable")
    Panel.Investments -> invoke("Investasi","Investments")
    Panel.Venture -> invoke("Venture","Venture")
    Panel.VenturePlatforms -> invoke("Platform venture","Venture platforms")
    Panel.VenturePlatformEditor -> invoke("Atur platform","Manage platform")
    Panel.VenturePlatformDelete -> invoke("Hapus platform?","Delete platform?")
    Panel.VentureDealDetail -> invoke("Detail venture","Venture details")
    Panel.VentureDealEditor -> invoke("Atur venture","Manage venture deal")
    Panel.VentureDealDelete -> invoke("Hapus venture?","Delete venture deal?")
    Panel.VentureEventEditor -> invoke("Catat aktivitas","Record activity")
    Panel.VentureEventDelete -> invoke("Hapus aktivitas?","Delete activity?")
    Panel.PayeeSettings -> invoke("Pengaturan penerima","Payee settings")
    Panel.PayeeBulkConfirm -> invoke("Terapkan ke semua penerima?","Apply to all payees?")
    Panel.RegisterImport -> invoke("Impor register","Import register")
    Panel.PortfolioImport -> invoke("Impor investasi","Import investments")
    Panel.PortfolioDetail -> invoke("Detail portofolio","Portfolio details")
    Panel.PortfolioEditor -> invoke("Atur portofolio","Manage portfolio")
    Panel.PortfolioDelete -> invoke("Hapus portofolio?","Delete portfolio?")
    Panel.PortfolioEventEditor -> invoke("Catat investasi","Record investment")
    Panel.PortfolioEventDelete -> invoke("Hapus catatan?","Delete record?")
    Panel.Optimizations -> invoke("Optimasi","Optimizations")
    Panel.Reconciliation -> invoke("Rekonsiliasi","Reconciliation")
    Panel.ReconcileConfirm -> invoke("Periksa pilihan","Review selection")
    Panel.ReconcileRestore -> invoke("Pulihkan transaksi?","Restore records?")
    Panel.TransferScan -> invoke("Deteksi transfer","Transfer detection")
    Panel.TransferConfirm -> invoke("Tautkan transfer?","Link transfer?")
    Panel.Automations -> invoke("Otomasi","Automations")
    Panel.AutomationEditor -> invoke("Aturan otomasi","Automation rule")
    Panel.AutomationDiscard -> invoke("Buang perubahan?","Discard changes?")
    Panel.AutomationDelete -> invoke("Hapus aturan?","Delete rule?")
    Panel.AutomationHistory -> invoke("Terapkan ke riwayat","Apply to history")
    Panel.CsvImport -> invoke("Impor CSV","Import CSV")
    Panel.DataManagement -> invoke("Pengelolaan data","Data management")
    Panel.DataExport -> invoke("Ekspor data","Export data")
    Panel.DataExportConfigure -> invoke("Atur ekspor","Configure export")
    Panel.General -> invoke("Pengaturan umum","General settings")
    Panel.Inventory -> invoke("Inventaris kendaraan","Vehicle inventory")
    Panel.VehicleDetail -> invoke("Detail kendaraan","Vehicle detail")
    Panel.VehicleCreate -> invoke("Tambah kendaraan","Add vehicle")
    Panel.VehicleEdit -> invoke("Ubah kendaraan","Edit vehicle")
    Panel.VehicleOverride -> invoke("Sesuaikan nilai","Adjust value")
    Panel.VehicleDelete -> invoke("Hapus kendaraan?","Delete vehicle?")
    Panel.Loans -> invoke("Pinjaman","Loans")
    Panel.LoanDetail -> invoke("Detail pinjaman","Loan detail")
    Panel.LoanCreate -> invoke("Tambah pinjaman","Add loan")
    Panel.LoanEdit -> invoke("Ubah pinjaman","Edit loan")
    Panel.LoanPay -> invoke("Catat pembayaran","Record payment")
    Panel.LoanPaymentDetail -> invoke("Detail pembayaran","Payment detail")
    Panel.LoanPaymentDelete -> invoke("Hapus pembayaran?","Delete payment?")
    Panel.LoanCorrect -> invoke("Koreksi saldo pinjaman","Correct loan balance")
    Panel.LoanDelete -> invoke("Hapus pinjaman?","Delete loan?")
    Panel.LoanNote -> invoke("Tambah catatan","Add note")
    Panel.LoanLink -> invoke("Tautkan pembayaran","Link payments")
    Panel.LoanUnlink -> invoke("Lepas tautan pembayaran?","Unlink payment?")
    Panel.Budget -> invoke("Anggaran", "Budget")
    Panel.BudgetLineDetail -> invoke("Detail alokasi","Allocation detail")
    Panel.BudgetLineCreate -> invoke("Tambah alokasi","Add allocation")
    Panel.BudgetLineEdit -> invoke("Ubah alokasi","Edit allocation")
    Panel.BudgetAssign -> invoke("Atur nominal","Set allocation")
    Panel.BudgetLineDelete -> invoke("Hapus alokasi?","Delete allocation?")
    Panel.BudgetRename -> invoke("Ubah nama anggaran","Rename budget")
    Panel.Goals -> invoke("Tujuan", "Goals")
    Panel.GoalCreate -> invoke("Tambah tujuan", "Create goal")
    Panel.GoalEdit -> invoke("Ubah tujuan", "Edit goal")
    Panel.GoalDelete -> invoke("Hapus tujuan?", "Delete goal?")
    Panel.GoalDetail -> invoke("Detail tujuan", "Goal details")
    Panel.TrackerCreate -> invoke("Tambah pelacak", "Create tracker")
    Panel.TrackerEdit -> invoke("Ubah pelacak", "Edit tracker")
    Panel.TrackerDelete -> invoke("Hapus pelacak?", "Delete tracker?")
    Panel.TrackerLink -> invoke("Tambah transaksi", "Attach transactions")
    Panel.TrackerUnlink -> invoke("Lepas transaksi?", "Unlink transaction?")
    Panel.TrackerDetail -> invoke("Detail pelacak", "Tracker details")
    Panel.PayeeDetail -> invoke("Detail penerima / pengirim", "Payee details")
    Panel.TagDetail -> invoke("Detail tag", "Tag details")
    Panel.MetadataEditor -> invoke("Kelola data", "Manage data")
    Panel.MetadataDelete -> invoke("Hapus data?", "Delete data?")
    Panel.MetadataMerge -> invoke("Gabungkan penerima", "Merge payees")
    Panel.MetadataAlias -> invoke("Kelola alias", "Manage aliases")
    Panel.Trackers -> invoke("Pelacak", "Trackers")
    Panel.Groups -> invoke("Grup transaksi", "Transaction groups")
    Panel.GroupCreate -> invoke("Buat grup", "Create group")
    Panel.GroupDetail -> invoke("Detail grup", "Group details")
    Panel.GroupEdit -> invoke("Ubah grup", "Edit group")
    Panel.GroupAdd -> invoke("Tambah anggota", "Add members")
    Panel.GroupRemove -> invoke("Keluarkan transaksi?", "Remove transaction?")
    Panel.GroupDelete -> invoke("Hapus grup?", "Delete group?")
    Panel.PayeeDirectory -> invoke("Penerima / pengirim", "Payees")
    Panel.TagDirectory -> invoke("Tag transaksi", "Transaction tags")
    Panel.WidgetLayout -> invoke("Atur dasbor", "Customize dashboard")
    Panel.WidgetDetail -> invoke("Detail widget", "Widget details")
    Panel.Period -> invoke("Pilih periode", "Select period")
    Panel.Report -> invoke("Laporan", "Report")
    Panel.AccountGroups -> invoke("Grup akun","Account groups")
    Panel.AccountGroupDetail -> invoke("Detail grup akun","Account group details")
    Panel.AccountGroupCreate -> invoke("Tambah grup akun","Add account group")
    Panel.AccountGroupEdit -> invoke("Ubah grup akun","Edit account group")
    Panel.AccountGroupMove -> invoke("Pindahkan grup","Move group")
    Panel.AccountGroupLink -> invoke("Tambahkan akun","Add accounts")
    Panel.AccountGroupUnlink -> invoke("Lepas akun?","Remove account?")
    Panel.AccountGroupDelete -> invoke("Hapus grup akun?","Delete account group?")
    Panel.AccountDetail -> invoke("Detail akun", "Account details")
    Panel.AccountCreate -> invoke("Tambah akun", "Add account")
    Panel.AccountEdit -> invoke("Ubah akun", "Edit account")
    Panel.AccountAdjust -> invoke("Penyesuaian saldo", "Balance adjustment")
    Panel.AccountSort -> invoke("Urutkan akun", "Sort accounts")
    Panel.Categories -> invoke("Kategori", "Categories")
    Panel.CategoryCreate -> invoke("Tambah kategori", "Add category")
    Panel.CategoryEdit -> invoke("Ubah kategori", "Edit category")
    Panel.CategoryDetail -> invoke("Detail kategori", "Category details")
    Panel.CategoryDelete -> invoke("Hapus kategori?", "Delete category?")
    Panel.Currencies -> invoke("Mata uang", "Currencies")
    Panel.Appearance -> invoke("Tampilan", "Appearance")
    Panel.Language -> invoke("Bahasa", "Language")
    Panel.Trash -> invoke("Sampah", "Trash")
    Panel.TrashDetail -> invoke("Detail di sampah", "Trash details")
    Panel.TrashPurge -> invoke("Hapus permanen?", "Delete permanently?")
    Panel.TrashRestoreAll -> invoke("Pulihkan semua?", "Restore all?")
    Panel.TrashPurgeAll -> invoke("Kosongkan sampah?", "Empty trash?")
    Panel.Feature -> invoke("Menu", "Menu")
}

// No fallback for new routes. Directory and sheet use the same family mark.
internal fun Panel.headerGlyph(report:ReportKind, feature:FeatureRoute?):LajurGlyph = when(this) {
    Panel.Report -> report.glyph()
    Panel.Feature -> feature?.glyph() ?: LajurGlyph.Tiles
    Panel.Directory, Panel.Category, Panel.Categories, Panel.CategoryCreate,
    Panel.CategoryDetail, Panel.CategoryEdit, Panel.CategoryDelete -> LajurGlyph.Tiles
    Panel.Trend, Panel.Investments, Panel.PortfolioDetail, Panel.PortfolioEditor,
    Panel.PortfolioDelete, Panel.PortfolioEventEditor, Panel.PortfolioEventDelete, Panel.PortfolioImport -> LajurGlyph.Chart
    Panel.Bills, Panel.BillDetail, Panel.BillCreate, Panel.BillEdit,
    Panel.BillPay, Panel.BillSkip, Panel.BillDelete -> LajurGlyph.Repeat
    Panel.Receipt, Panel.LoanNote -> LajurGlyph.List
    Panel.Editor -> LajurGlyph.Plus
    Panel.Source, Panel.Destination, Panel.AccountCreate, Panel.AccountDetail,
    Panel.Currencies, Panel.AccountEdit, Panel.AccountAdjust, Panel.AccountSort -> LajurGlyph.Wallet
    Panel.Payment -> LajurGlyph.Banknote
    Panel.Templates, Panel.TemplateEditor, Panel.TemplateField, Panel.TemplateDiscard,
    Panel.TemplateDelete, Panel.TemplateApply, Panel.Duplicate, Panel.Groups,
    Panel.GroupCreate, Panel.GroupDetail, Panel.GroupEdit, Panel.GroupAdd,
    Panel.GroupRemove, Panel.GroupDelete -> LajurGlyph.Layers
    Panel.OptionalDraftRemove, Panel.Discard, Panel.Security, Panel.SecurityMethods,
    Panel.SecuritySessions, Panel.SecurityPassword, Panel.SecurityDanger -> LajurGlyph.Shield
    Panel.Lab, Panel.General, Panel.Appearance, Panel.Administration -> LajurGlyph.Gear
    Panel.Trial -> LajurGlyph.Activity
    Panel.Automations, Panel.AutomationEditor, Panel.AutomationDiscard,
    Panel.AutomationDelete, Panel.AutomationHistory -> LajurGlyph.Spark
    Panel.DatePicker, Panel.Period -> LajurGlyph.Calendar
    Panel.Payee, Panel.PayeeDirectory, Panel.PayeeDetail, Panel.PayeeSettings,
    Panel.PayeeBulkConfirm -> LajurGlyph.Person
    Panel.Tags, Panel.TagDirectory, Panel.TagDetail, Panel.MetadataEditor,
    Panel.MetadataDelete, Panel.MetadataMerge, Panel.MetadataAlias -> LajurGlyph.Tag
    Panel.Split, Panel.DataImport, Panel.CsvImport, Panel.CsvHistory,
    Panel.CsvBatchDetail, Panel.CsvBatchDelete, Panel.TransferScan, Panel.TransferConfirm,
    Panel.RegisterImport, Panel.StatementImport, Panel.MoneyImport -> LajurGlyph.Transfer
    Panel.Delete, Panel.Trash, Panel.TrashDetail, Panel.TrashPurge,
    Panel.TrashRestoreAll, Panel.TrashPurgeAll -> LajurGlyph.Trash
    Panel.Filters, Panel.WidgetLayout, Panel.WidgetDetail, Panel.Optimizations -> LajurGlyph.Sliders
    Panel.Batch, Panel.Reconciliation, Panel.ReconcileConfirm, Panel.ReconcileRestore,
    Panel.RouteCheck -> LajurGlyph.Checklist
    Panel.Planned -> LajurGlyph.Clock
    Panel.Budget, Panel.BudgetLineDetail, Panel.BudgetLineCreate, Panel.BudgetLineEdit,
    Panel.BudgetAssign, Panel.BudgetLineDelete, Panel.BudgetRename -> LajurGlyph.Dial
    Panel.Goals, Panel.GoalDetail, Panel.GoalCreate, Panel.GoalEdit,
    Panel.GoalDelete -> LajurGlyph.Target
    Panel.Trackers, Panel.TrackerDetail, Panel.TrackerCreate, Panel.TrackerEdit,
    Panel.TrackerDelete, Panel.TrackerLink, Panel.TrackerUnlink -> LajurGlyph.Gauge
    Panel.AiSettings, Panel.AiConnectedApps, Panel.AiModels,
    Panel.AiFeatures, Panel.AiCategorization -> LajurGlyph.Spark
    Panel.Language -> LajurGlyph.Globe
    Panel.Loans, Panel.LoanDetail, Panel.LoanCreate, Panel.LoanEdit,
    Panel.LoanPay, Panel.LoanPaymentDetail, Panel.LoanPaymentDelete, Panel.LoanCorrect,
    Panel.LoanDelete, Panel.LoanLink, Panel.LoanUnlink -> LajurGlyph.Loan
    Panel.AccountGroups, Panel.AccountGroupDetail, Panel.AccountGroupCreate, Panel.AccountGroupEdit,
    Panel.AccountGroupMove, Panel.AccountGroupLink, Panel.AccountGroupUnlink, Panel.AccountGroupDelete,
    Panel.SharedWithMe -> LajurGlyph.Group
    Panel.Inventory, Panel.VehicleDetail, Panel.VehicleCreate, Panel.VehicleEdit,
    Panel.VehicleOverride, Panel.VehicleDelete -> LajurGlyph.Vehicle
    Panel.DataManagement -> LajurGlyph.Transfer
    Panel.Venture, Panel.VenturePlatforms, Panel.VenturePlatformEditor,
    Panel.VenturePlatformDelete, Panel.VentureDealDetail, Panel.VentureDealEditor, Panel.VentureDealDelete,
    Panel.VentureEventEditor, Panel.VentureEventDelete -> LajurGlyph.Box
    Panel.DataExport, Panel.DataExportConfigure -> LajurGlyph.Export
    Panel.OAuthConsent, Panel.OAuthCallbackLab, Panel.BankConnections, Panel.BankConnectionDetail -> LajurGlyph.Link
    Panel.Household -> LajurGlyph.Home
    Panel.Billing -> LajurGlyph.Cards
    Panel.NotFound -> LajurGlyph.Search
}
