package id.lajur.lab

// Describes the active Session. No navigator, ledger copy or persistent UI stack.
internal enum class PrimaryAction { Browse, Inspect, Save, Review, Complete, Choose, Apply, Confirm, System }
internal enum class ScrollOwner { Host, Content }
internal enum class PresentationRole(val page: Boolean, val action: PrimaryAction) {
    WorkspacePage(true, PrimaryAction.Browse), DetailPage(true, PrimaryAction.Inspect),
    FormPage(true, PrimaryAction.Save), FlowPage(true, PrimaryAction.Review),
    TaskSheet(false, PrimaryAction.Complete), PickerSheet(false, PrimaryAction.Choose),
    FilterSheet(false, PrimaryAction.Apply), Confirmation(false, PrimaryAction.Confirm), System(false, PrimaryAction.System)
}

// Content owns scrolling for pinned actions, nested lists and calendars.
// Destructive reviews with their own forms are pages, never cramped alerts.
internal fun Panel.presentation(report: ReportKind): Pair<PresentationRole, ScrollOwner> = when (this) {
    Panel.Report -> report.presentation()
    Panel.Bills, Panel.Planned, Panel.Budget,
    Panel.Goals, Panel.Trackers, Panel.Groups, Panel.PayeeDirectory,
    Panel.TagDirectory, Panel.Categories, Panel.Currencies, Panel.Appearance,
    Panel.Trash, Panel.Language, Panel.Loans, Panel.AccountGroups,
    Panel.Inventory, Panel.General, Panel.DataManagement, Panel.DataExport,
    Panel.DataImport, Panel.CsvHistory, Panel.Automations, Panel.Optimizations,
    Panel.Investments, Panel.PayeeSettings, Panel.Venture, Panel.VenturePlatforms,
    Panel.Security, Panel.SecurityMethods, Panel.SecuritySessions, Panel.SecurityDanger,
    Panel.AiSettings, Panel.AiConnectedApps, Panel.SharedWithMe, Panel.Household,
    Panel.AiModels, Panel.AiFeatures, Panel.BankConnections, Panel.Billing,
    Panel.Administration ->
        PresentationRole.WorkspacePage to ScrollOwner.Host
    Panel.Directory, Panel.AutomationHistory, Panel.Reconciliation, Panel.TransferScan, Panel.AiCategorization ->
        PresentationRole.WorkspacePage to ScrollOwner.Content
    Panel.Trend, Panel.GoalDetail, Panel.TrackerDetail, Panel.PayeeDetail,
    Panel.TagDetail, Panel.GroupDetail, Panel.CategoryDetail, Panel.TrashDetail,
    Panel.BillDetail, Panel.BudgetLineDetail, Panel.LoanDetail, Panel.LoanPaymentDetail,
    Panel.AccountGroupDetail, Panel.VehicleDetail, Panel.CsvBatchDetail, Panel.PortfolioDetail,
    Panel.VentureDealDetail, Panel.BankConnectionDetail ->
        PresentationRole.DetailPage to ScrollOwner.Host
    Panel.AccountDetail ->
        PresentationRole.DetailPage to ScrollOwner.Content
    Panel.SecurityPassword ->
        PresentationRole.FormPage to ScrollOwner.Host
    Panel.TemplateEditor, Panel.AccountCreate, Panel.MetadataEditor, Panel.AccountEdit,
    Panel.GroupCreate, Panel.GroupEdit, Panel.CategoryCreate, Panel.CategoryEdit,
    Panel.GoalCreate, Panel.GoalEdit, Panel.TrackerCreate, Panel.TrackerEdit,
    Panel.BillCreate, Panel.BillEdit, Panel.BillPay, Panel.BudgetLineCreate,
    Panel.BudgetLineEdit, Panel.LoanCreate, Panel.LoanEdit, Panel.LoanPay,
    Panel.AccountGroupCreate, Panel.AccountGroupEdit, Panel.VehicleCreate, Panel.VehicleEdit,
    Panel.AutomationEditor, Panel.PortfolioEditor, Panel.VenturePlatformEditor, Panel.VentureDealEditor,
    Panel.VentureEventEditor ->
        PresentationRole.FormPage to ScrollOwner.Content
    Panel.MetadataMerge, Panel.OAuthConsent, Panel.OAuthCallbackLab, Panel.StatementImport,
    Panel.MoneyImport, Panel.RouteCheck ->
        PresentationRole.FlowPage to ScrollOwner.Host
    Panel.Split, Panel.Batch, Panel.CategoryDelete, Panel.DataExportConfigure,
    Panel.CsvImport, Panel.ReconcileConfirm, Panel.PortfolioEventEditor, Panel.PortfolioImport,
    Panel.RegisterImport ->
        PresentationRole.FlowPage to ScrollOwner.Content
    Panel.Receipt, Panel.Editor, Panel.WidgetDetail, Panel.MetadataAlias,
    Panel.BudgetAssign, Panel.BudgetRename, Panel.LoanCorrect, Panel.LoanNote,
    Panel.VehicleOverride ->
        PresentationRole.TaskSheet to ScrollOwner.Host
    Panel.Templates, Panel.WidgetLayout, Panel.AccountAdjust ->
        PresentationRole.TaskSheet to ScrollOwner.Content
    Panel.Payee, Panel.Tags, Panel.Period, Panel.AccountSort ->
        PresentationRole.PickerSheet to ScrollOwner.Host
    Panel.Source, Panel.Destination, Panel.Category, Panel.Payment,
    Panel.TemplateField, Panel.DatePicker, Panel.GroupAdd, Panel.TrackerLink,
    Panel.LoanLink, Panel.AccountGroupMove, Panel.AccountGroupLink ->
        PresentationRole.PickerSheet to ScrollOwner.Content
    Panel.Filters ->
        PresentationRole.FilterSheet to ScrollOwner.Content
    Panel.TemplateDiscard, Panel.TemplateDelete, Panel.TemplateApply, Panel.Duplicate,
    Panel.OptionalDraftRemove, Panel.Discard, Panel.Delete, Panel.MetadataDelete,
    Panel.GroupRemove, Panel.GroupDelete, Panel.GoalDelete, Panel.TrackerDelete,
    Panel.TrackerUnlink, Panel.TrashPurge, Panel.TrashRestoreAll, Panel.TrashPurgeAll,
    Panel.BillSkip, Panel.BillDelete, Panel.BudgetLineDelete, Panel.LoanPaymentDelete,
    Panel.LoanDelete, Panel.LoanUnlink, Panel.AccountGroupUnlink, Panel.AccountGroupDelete,
    Panel.VehicleDelete, Panel.CsvBatchDelete, Panel.AutomationDiscard, Panel.AutomationDelete,
    Panel.ReconcileRestore, Panel.TransferConfirm, Panel.PortfolioDelete, Panel.PortfolioEventDelete,
    Panel.PayeeBulkConfirm, Panel.VenturePlatformDelete, Panel.VentureDealDelete, Panel.VentureEventDelete ->
        PresentationRole.Confirmation to ScrollOwner.Host
    Panel.Lab, Panel.Feature, Panel.NotFound ->
        PresentationRole.System to ScrollOwner.Host
    Panel.Trial ->
        PresentationRole.System to ScrollOwner.Content
}

internal fun ReportKind.presentation() = when (this) {
    ReportKind.Spending, ReportKind.Trends, ReportKind.CashFlow, ReportKind.NetWorth,
    ReportKind.Pivot, ReportKind.Drivers, ReportKind.Contributions ->
        PresentationRole.WorkspacePage to if (hasRangePage()) ScrollOwner.Content else ScrollOwner.Host
    ReportKind.InvestmentCalculator, ReportKind.Fire -> PresentationRole.FormPage to ScrollOwner.Content
}

internal enum class EntryFocus { Reset, RestoreEditor }
internal enum class ExitRisk { UnsavedForm, SessionDraft, Confirmation, NoCommit }
internal enum class StateOwner { Session, LocalForm, FilterDraft }
internal enum class ParentResolver { SessionOrigin, SectionHistory }

internal data class PresentationPolicy(
    val panel: Panel, val role: PresentationRole, val scroll: ScrollOwner, val limit: BetaLimit?,
    val risk: ExitRisk, val parent: ParentResolver
) {
    val page get() = role.page && limit == null
    val action get() = if (limit == null) role.action else PrimaryAction.Complete
    val focus get() = if (panel == Panel.Editor) EntryFocus.RestoreEditor else EntryFocus.Reset
    val owner get() = when {
        risk == ExitRisk.UnsavedForm -> StateOwner.LocalForm
        panel == Panel.Filters -> StateOwner.FilterDraft
        else -> StateOwner.Session
    }
}

internal val editableTasks = setOf(Panel.BudgetAssign, Panel.BudgetRename, Panel.LoanCorrect,
    Panel.LoanNote, Panel.VehicleOverride, Panel.AccountAdjust, Panel.MetadataAlias)

internal fun Session.presentationPolicy(): PresentationPolicy {
    val current = requireNotNull(panel)
    val (role, scroll) = current.presentation(report)
    val limit = betaLimit()
    val risk = when {
        limit != null -> ExitRisk.NoCommit
        role == PresentationRole.Confirmation -> ExitRisk.Confirmation
        current == Panel.Report -> ExitRisk.NoCommit
        current == Panel.TemplateEditor || current == Panel.AutomationEditor || current == Panel.Editor ||
            draft != null -> ExitRisk.SessionDraft
        role == PresentationRole.FormPage || current == Panel.PortfolioEventEditor ||
            current in editableTasks -> ExitRisk.UnsavedForm
        else -> ExitRisk.NoCommit
    }
    val parent = if (limit == null && sectionLinks(current).isNotEmpty()) ParentResolver.SectionHistory
        else ParentResolver.SessionOrigin
    return PresentationPolicy(current, role, if (limit != null) ScrollOwner.Host else scroll, limit, risk, parent)
}

internal fun PresentationPolicy.title(session: Session, s: Style, exercise: Boolean = false): String {
    val directory = panel == Panel.Directory
    val review = session.similar.takeIf { panel == Panel.Editor }
    return when {
        limit != null -> s("Beta gratis", "Free beta")
        directory && session.settingsIndex -> s("Pengaturan","Settings")
        exercise -> s("Simulasi transfer","Transfer exercise")
        review?.draft?.kind==Kind.Transfer -> s("Transfer serupa","Similar transfer")
        review != null -> s("Transaksi serupa", "Similar entry")
        panel == Panel.MetadataEditor && session.metadata != null -> {
            val entity = if (session.metadata.kind == MetadataKind.Payee) s("penerima / pengirim", "payee") else s("tag", "tag")
            (if (session.metadata.id == null) s("Tambah ", "Add ") else s("Ubah ", "Edit ")) + entity
        }
        panel==Panel.RegisterImport -> when {
            session.register.result!=null -> if(session.startedEmpty)s("Hasil impor","Import result") else s("Impor selesai","Import complete")
            session.register.inspecting -> s("Rincian transaksi","Entry details")
            session.register.preview!=null -> s("Tinjau impor","Review import")
            session.register.format==RegisterFormat.Ynab -> s("Impor dari YNAB","Import from YNAB")
            else -> s("Impor dari Wallet","Import from Wallet")
        }
        panel==Panel.CsvImport&&session.csv.format==ImportFormat.Ofx -> s("Impor OFX","Import OFX")
        panel == Panel.Report -> s.reportName(session.report)
        panel == Panel.Editor && session.draft?.editingId != null -> s("Ubah transaksi", "Edit transaction")
        panel == Panel.WidgetDetail && session.widgetDetail != null -> s.widgetName(session.widgetDetail)
        else -> s.title(panel)
    }
}

// Alias routing stays with openFeature, including its initialization and beta checks.
internal fun FeatureRoute.rootTab(): Tab? = when (this) {
    FeatureRoute.AccountList -> Tab.Accounts
    FeatureRoute.Journal -> Tab.Journal
    FeatureRoute.Loans, FeatureRoute.Inventory, FeatureRoute.Investments,
    FeatureRoute.Venture, FeatureRoute.Groups, FeatureRoute.Optimizations,
    FeatureRoute.Automations, FeatureRoute.Trash, FeatureRoute.Budget,
    FeatureRoute.Goals, FeatureRoute.Trackers, FeatureRoute.Subscriptions,
    FeatureRoute.Planned, FeatureRoute.Appearance, FeatureRoute.Language,
    FeatureRoute.General, FeatureRoute.Security, FeatureRoute.Billing,
    FeatureRoute.Currencies, FeatureRoute.Categories, FeatureRoute.Tags,
    FeatureRoute.Payees, FeatureRoute.AccountGroups, FeatureRoute.ImportExport,
    FeatureRoute.Ai, FeatureRoute.Connected, FeatureRoute.Sharing,
    FeatureRoute.Household, FeatureRoute.Administration -> { requireNotNull(target); null }
}

internal fun Session.showPage(): Boolean =
    panel?.presentation(report)?.first?.page == true && betaLimit() == null

// Resolve parent from the actual origin, including group, report, schedule,
// search and nested settings. Neither the header nor system Back may skip a guard.
internal fun Session.navigateUp(from: Panel, expected: Ledger, filteredMenu: Boolean): Session {
    if (panel != from || ledger !== expected || saving || documentBusy) return this
    val next = when (presentationPolicy().parent) {
        ParentResolver.SessionOrigin -> back()
        ParentResolver.SectionHistory -> sectionSystemBack(expected)
    }
    return if (filteredMenu && !settingsIndex && directoryReturn == null &&
        feature?.target == from && sectionReady() && next.panel == null)
        next.copy(panel = Panel.Directory, feature = null) else next
}
