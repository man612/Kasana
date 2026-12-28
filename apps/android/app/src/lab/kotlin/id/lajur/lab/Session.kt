package id.lajur.lab

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal enum class Tab { Dashboard, Accounts, Journal, Analysis }
internal enum class Panel {
    Directory, Trend, Bills, Receipt, Editor, Source, Destination, Category, Payment,
    Templates, TemplateEditor, TemplateField, TemplateDiscard, TemplateDelete, TemplateApply, Duplicate, OptionalDraftRemove,
    Discard, Lab, Trial, DatePicker, Payee, Tags, Split, Delete, Filters, Batch, Planned,
    Budget, Goals, Trackers, Groups, PayeeDirectory, TagDirectory, WidgetLayout, WidgetDetail,
    Period, Report, AccountCreate, AccountDetail, Categories, Currencies, Appearance, Feature, Trash, Language, GoalDetail, TrackerDetail, PayeeDetail, TagDetail, MetadataEditor, MetadataDelete, MetadataMerge, MetadataAlias, AccountEdit, AccountAdjust, AccountSort, GroupCreate, GroupDetail, GroupEdit, GroupAdd, GroupRemove, GroupDelete, CategoryCreate, CategoryDetail, CategoryEdit, CategoryDelete, GoalCreate, GoalEdit, GoalDelete, TrackerCreate, TrackerEdit, TrackerDelete, TrackerLink, TrackerUnlink, TrashDetail, TrashPurge, TrashRestoreAll, TrashPurgeAll, BillDetail, BillCreate, BillEdit, BillPay, BillSkip, BillDelete, BudgetLineDetail, BudgetLineCreate, BudgetLineEdit, BudgetAssign, BudgetLineDelete, BudgetRename, Loans, LoanDetail, LoanCreate, LoanEdit, LoanPay, LoanPaymentDetail, LoanPaymentDelete, LoanCorrect, LoanDelete, LoanNote, LoanLink, LoanUnlink, AccountGroups, AccountGroupDetail, AccountGroupCreate, AccountGroupEdit, AccountGroupMove, AccountGroupLink, AccountGroupUnlink, AccountGroupDelete, Inventory, VehicleDetail, VehicleCreate, VehicleEdit, VehicleOverride, VehicleDelete, General, DataManagement, DataExport, DataExportConfigure, DataImport, CsvImport, CsvHistory, CsvBatchDetail, CsvBatchDelete, Automations, AutomationEditor, AutomationDiscard, AutomationDelete, AutomationHistory, Optimizations, Reconciliation, ReconcileConfirm, ReconcileRestore, TransferScan, TransferConfirm, Investments, PortfolioDetail, PortfolioEditor, PortfolioDelete, PortfolioEventEditor, PortfolioEventDelete, PortfolioImport, RegisterImport, PayeeSettings, PayeeBulkConfirm, Venture, VenturePlatforms, VenturePlatformEditor, VenturePlatformDelete, VentureDealDetail, VentureDealEditor, VentureDealDelete, VentureEventEditor, VentureEventDelete, Security, SecurityMethods, SecuritySessions, SecurityPassword, SecurityDanger, AiSettings, AiConnectedApps, OAuthConsent, OAuthCallbackLab, SharedWithMe, Household, AiModels, AiFeatures, AiCategorization, StatementImport, MoneyImport, BankConnections, BankConnectionDetail, Billing, Administration, RouteCheck, NotFound
}

@kotlinx.serialization.Serializable
internal data class Tuning(val opacity: Int = 92, val radius: Int = 28, val blur: Int = 4, val solid: Boolean = false) {
    init { require(opacity in 86..100 && radius in 20..32 && blur in 0..6) }
    fun encode() = """{"version":1,"opacity":$opacity,"radius":$radius,"blur":$blur,"solid":$solid}"""
    companion object {
        fun decode(text: String): Tuning {
            // Accept our own canonical schema only, never expressions, URLs or unknown properties.
            require(text.length <= 256)
            val value = JSONObject(text)
            val tuning = Tuning(value.getInt("opacity"), value.getInt("radius"), value.getInt("blur"), value.getBoolean("solid"))
            require(text.trim() == tuning.encode())
            return tuning
        }
    }
}

internal data class Session(
    val ledger: Ledger? = null, val failed: Boolean = false, val tab: Tab = Tab.Dashboard,
    val panel: Panel? = null, val draft: Draft? = null, val original: Draft? = null,
    val receipt: Entry? = null, val filter: String = "", val offset: Int = 0,
    val dark: Boolean? = null, val tuning: Tuning = Tuning(), val saving: Boolean = false,
    val saveFailed: Boolean = false, val saved: Boolean = false,
    val createMore: Boolean = false, val undoLedger: Ledger? = null, val receiptOrigin: Panel? = null,
    val pivotBookmarks:List<PivotBookmark> = emptyList(),
    val journalViews:List<JournalView> = emptyList(),
    val reportReturn:ReportOrigin? = null,
    val filters: JournalFilter = JournalFilter(), val widgets: List<WidgetPlacement> = defaultWidgets,
    val widgetDraft: List<WidgetPlacement>? = null, val widgetDetail: WidgetId? = null,
    val principalDraft:Pair<String,Long>?=null,
    val selectedAccountId: String? = null, val report: ReportKind = ReportKind.Spending,
    val feature: FeatureRoute? = null, val english: Boolean? = false, val selectedEntityId: String? = null,
    val metadata: MetadataContext? = null, val metadataIssue: MetadataIssue? = null,
    val walletMode: Boolean = false, val walletHidden: Boolean = false, val accountSort: AccountSort = AccountSort.Auto, val correctionUndoAccountId: String? = null,
    val selectedGroupId: String? = null, val selectedGroupMemberId: String? = null, val groupIssue: GroupIssue? = null,
    val categoryIssue: CategoryIssue? = null, val categoryParentId:String?=null, val categoryOrigin:Panel?=null, val goalIssue:GoalIssue?=null, val trackerIssue:TrackerIssue?=null, val selectedTrackerRow:String?=null, val selectedTrashId:String?=null, val trashFailed:Boolean=false, val selectedBillId:String?=null, val billIssue:BillIssue?=null,
    val historyPlanId:String?=null,
    val selectedBudgetLineId:String?=null,val budgetIssue:BudgetIssue?=null,
    val selectedLoanId:String?=null,val selectedLoanPaymentId:String?=null,val loanIssue:LoanIssue?=null,
    val selectedAccountGroupId:String?=null,val accountGroupParentId:String?=null,val selectedAccountGroupMember:String?=null,val accountGroupIssue:AccountGroupIssue?=null,val groupReturnId:String?=null,
    val selectedVehicleId:String?=null,val vehicleIssue:VehicleIssue?=null,
    val general:GeneralPrefs=GeneralPrefs(),val journalExport:Boolean=false,val exportRequest:ExportRequest?=null,val exportStatus:ExportStatus?=null,val lastExportSpec:ExportSpec?=null,
    val payeeModeDraft:PayeeCategoryMode=PayeeCategoryMode.Enforce,val payeeSettingsError:Boolean=false,
    val register:RegisterWizard=RegisterWizard(),val registerDateOrder:CsvDateOrder=CsvDateOrder.DayFirst,val registerConsent:RegisterConsent?=null,
    val importRequest:ImportRequest?=null,
    val readingImport:ImportRequest?=null,
    val documentBusy:Boolean=false,val documentTimedOut:Boolean=false,
    val csv:CsvWizard=CsvWizard(),val selectedCsvBatchId:String?=null,val csvHistoryError:Boolean=false,
    val pickingHistory:Boolean=false,val autoAppliedBook:Ledger?=null,
    val autoDraft:AutoRule?=null,val autoOriginal:AutoRule?=null,val autoId:String?=null,
    val autoPreview:AutoPreview?=null,val autoSelected:Set<String> = emptySet(),val autoResult:Pair<Int,Int>?=null,val autoError:Boolean=false, val fireDraft:FireDraft?=null,
    val optimizeSelection:Set<String> = emptySet(),val optimizeKeep:String?=null,val optimizeMerge:Boolean=false,val optimizeEvent:String?=null,
    val optimizeTab:Int=0,val optimizeQuery:String="",val optimizeError:Boolean=false,val optimizeScan:TransferScanResult?=null,
    val reportFromInvestments:Boolean=false,
    val holdingAction:HoldingAction?=null,
    val portfolioId:String?=null,val portfolioEventId:String?=null,val portfolioError:Boolean=false, val portfolioImport:PortfolioImportWizard=PortfolioImportWizard(),
    val ventureDealId:String?=null,val venturePlatformId:String?=null,val ventureEventId:String?=null,val ventureError:Boolean=false,
    val identityLab:id.lajur.mobile.IdentityFlow?=null,
    val securityLab:id.lajur.mobile.SecurityContract=sampleSecurity(),
    val sampleApps:List<SampleAppGrant> = emptyList(),
    val sharingLab:SharingLab=sampleSharing(),
    val aiConfiguration:id.lajur.mobile.AiConfiguration=id.lajur.mobile.AiConfiguration(),
    val aiReturnToCategorization:Boolean=false,
    val sourceFiles:List<id.lajur.mobile.PreflightFile> = emptyList(),
    val sourceIssue:id.lajur.mobile.PreflightIssue?=null,val csvFromStatement:Boolean=false,
    val bankConnection:id.lajur.mobile.SampleBankConnection?=null,val bankConnectionId:String?=null,val notFoundFromCheck:Boolean=false,
    val templates:List<TransactionTemplate> = emptyList(),val appliedTemplateId:String?=null,
    val templateEdit:TemplateEdit?=null,val templateField:TemplateField?=null,val pendingTemplateId:String?=null,
    val pickerBaseline: Draft? = null, val directoryReturn: Panel? = null, val entryOrigin: Panel? = null, val accountGoalId: String? = null,
    val duplicateOrigin:Panel?=null,val pendingOptionalField:OptionalDraftField?=null,
    val similar: SimilarEntry? = null,
    val firstRun: Boolean = false, val startedEmpty: Boolean = false,
    val creationFailed: Boolean = false, val clockConflict: Boolean = false,
    val settingsPreview:RouteProfile?=null, val settingsIndex: Boolean = false, val settingsRailCollapsed:Boolean=false,
    val reportRailCollapsed:Boolean=false,
    val sectionKeyboardFocus: Panel? = null,
    // Only links opened from Scheduled entries own this return destination.
    val fromSchedule: Boolean = false,
    val sectionTrail: List<Panel> = emptyList(),
    val missingRoute: MissingDestination? = null,
    val resourceInvites:List<id.lajur.mobile.ShareInvite> = emptyList(),
    val tagAlerts:List<TagAlert> = emptyList(),
    val noticeMarks:List<NoticeMark> = emptyList(),
    val guideVisited:Set<StartTask> = emptySet(),
    val identityReturn: Panel? = null, val identityEnglish: Boolean? = null,
    val previewBeta: Boolean = false,
    // Local display preference only. Solid mode takes precedence over glass.
    val opticalPreview: Boolean = true
) {
    fun back(): Session = when {
        saving -> this
        fromSchedule && draft==null && panel in scheduleDestinations && (panel!=Panel.Budget || historyPlanId==null) ->
            copy(panel=Panel.Planned,fromSchedule=false,feature=FeatureRoute.Planned,sectionTrail=emptyList(),
                sectionKeyboardFocus=null,selectedEntityId=null,budgetIssue=null,billIssue=null,trackerIssue=null,goalIssue=null)
        betaLimit() != null -> copy(panel = if (directoryReturn != null) Panel.Directory else null,
            settingsIndex = false, settingsPreview = null, feature = null, bankConnectionId = null,
            directoryReturn = null, sectionTrail = emptyList(), sectionKeyboardFocus = null,
            aiReturnToCategorization = false, csvFromStatement = false, sourceFiles = emptyList(),
            csv = CsvWizard(), register = RegisterWizard(), registerConsent = null,
            portfolioImport = PortfolioImportWizard(), importRequest = null, portfolioId = null)
        settingsIndex && panel==Panel.Directory -> copy(settingsIndex=false,settingsPreview=null,panel=null,feature=null,directoryReturn=null)
        panel != null && panel == directoryReturn && panel != Panel.AutomationEditor && draft == null ->
            copy(panel = Panel.Directory, directoryReturn = null, feature = null,
                journalExport=false,exportStatus=null,lastExportSpec=null,exportRequest=null,
                optimizeSelection=emptySet(),optimizeScan=null,optimizeQuery="",optimizeKeep=null,optimizeEvent=null,
                optimizeMerge=false,optimizeError=false,optimizeTab=0,payeeSettingsError=false)
        panel in setOf(Panel.Split, Panel.Tags) && pickerBaseline != null && pickerBaseline.key == draft?.key ->
            copy(panel = Panel.Editor, draft = pickerBaseline, pickerBaseline = null)
        panel==Panel.Duplicate -> copy(panel=duplicateOrigin?:Panel.Receipt,duplicateOrigin=null)
        panel==Panel.OptionalDraftRemove -> copy(panel=Panel.Editor,pendingOptionalField=null)
        panel==Panel.TemplateField -> copy(panel=Panel.TemplateEditor,templateField=null)
        panel in setOf(Panel.TemplateDiscard,Panel.TemplateDelete) -> copy(panel=Panel.TemplateEditor)
        panel==Panel.TemplateEditor -> if(templateEdit?.dirty==true)copy(panel=Panel.TemplateDiscard)else closeTemplateEdit()
        panel==Panel.TemplateApply -> copy(panel=Panel.Templates,pendingTemplateId=null)
        panel==Panel.Templates -> copy(panel=Panel.Editor)
        panel==Panel.BankConnectionDetail -> copy(panel=Panel.BankConnections,bankConnectionId=null)
        panel==Panel.Budget && historyPlanId!=null -> copy(historyPlanId=null)
        panel==Panel.RouteCheck -> copy(panel=Panel.Directory)
        panel==Panel.NotFound -> leaveMissing()
        panel==Panel.OAuthConsent -> copy(panel=Panel.AiConnectedApps)
        panel in setOf(Panel.AiModels,Panel.AiConnectedApps)&&aiReturnToCategorization -> copy(panel=Panel.AiFeatures)
        panel==Panel.AiFeatures&&aiReturnToCategorization -> copy(panel=Panel.AiCategorization,aiReturnToCategorization=false)
        panel in setOf(Panel.AiConnectedApps,Panel.AiModels,Panel.AiFeatures) -> copy(panel=Panel.AiSettings,aiReturnToCategorization=false)
        panel==Panel.AiCategorization -> copy(panel=Panel.Optimizations,aiReturnToCategorization=false)
        panel==Panel.OAuthCallbackLab -> copy(panel=Panel.Security)
        panel in setOf(Panel.SecurityMethods,Panel.SecuritySessions,Panel.SecurityPassword,Panel.SecurityDanger) -> copy(panel=Panel.Security)
        panel==Panel.VenturePlatforms -> copy(panel=Panel.Venture,venturePlatformId=null,ventureError=false)
        panel in setOf(Panel.VenturePlatformEditor,Panel.VenturePlatformDelete) -> copy(panel=Panel.VenturePlatforms,venturePlatformId=null,ventureError=false)
        panel==Panel.VentureDealDetail -> copy(panel=if(venturePlatformId!=null)Panel.VenturePlatforms else Panel.Venture,
            venturePlatformId=null,ventureDealId=null,ventureEventId=null,ventureError=false)
        panel==Panel.VentureDealEditor -> copy(panel=if(ventureDealId==null)Panel.Venture else Panel.VentureDealDetail,ventureError=false)
        panel in setOf(Panel.VentureDealDelete,Panel.VentureEventEditor,Panel.VentureEventDelete) -> copy(panel=Panel.VentureDealDetail,ventureEventId=null,ventureError=false)
        panel==Panel.PayeeSettings -> copy(panel=Panel.PayeeDirectory,payeeSettingsError=false)
        panel==Panel.PayeeBulkConfirm -> copy(panel=Panel.PayeeSettings,payeeSettingsError=false)
        panel==Panel.RegisterImport && register.inspecting ->
            copy(register=register.copy(inspecting=false),registerConsent=null)
        panel==Panel.RegisterImport -> if(register.preview!=null&&register.result==null)copy(register=RegisterWizard(register.format),registerConsent=null)else copy(panel=Panel.DataImport,register=RegisterWizard(),importRequest=null,registerConsent=null)
        panel==Panel.Report && reportFromInvestments -> copy(panel=Panel.Investments,reportFromInvestments=false)
        panel==Panel.PortfolioImport -> when(portfolioImport.stage){
            CsvStage.Upload,CsvStage.Done->copy(panel=Panel.PortfolioDetail,portfolioImport=PortfolioImportWizard(),importRequest=null)
            CsvStage.Map->copy(portfolioImport=PortfolioImportWizard(),importRequest=null)
            CsvStage.Review->copy(portfolioImport=portfolioImport.copy(stage=CsvStage.Map,preview=null,selected=emptySet(),issue=null,review=null))
        }
        panel==Panel.PortfolioDetail -> copy(panel=Panel.Investments,portfolioId=null,portfolioEventId=null,portfolioError=false)
        panel==Panel.PortfolioEditor -> copy(panel=if(portfolioId==null)Panel.Investments else Panel.PortfolioDetail,portfolioError=false)
        panel in setOf(Panel.PortfolioDelete,Panel.PortfolioEventEditor,Panel.PortfolioEventDelete) -> copy(panel=Panel.PortfolioDetail,portfolioEventId=null,portfolioError=false)
        panel in setOf(Panel.ReconcileConfirm,Panel.ReconcileRestore) -> copy(panel=Panel.Reconciliation,optimizeError=false,optimizeEvent=null,optimizeKeep=null,optimizeMerge=false)
        panel==Panel.TransferConfirm -> copy(panel=Panel.TransferScan,optimizeSelection=emptySet(),
            optimizeScan=if (optimizeError) null else optimizeScan,optimizeError=false)
        panel in setOf(Panel.Reconciliation,Panel.TransferScan) -> copy(panel=Panel.Optimizations,optimizeSelection=emptySet(),optimizeKeep=null,optimizeEvent=null,optimizeQuery="",optimizeTab=0,optimizeScan=null,optimizeError=false)
        panel==Panel.Optimizations && pickingHistory -> copy(pickingHistory=false)
        panel==Panel.AutomationHistory && pickingHistory -> closeAutomationDetail().copy(panel=Panel.Optimizations)
        panel==Panel.Automations&&feature==FeatureRoute.Optimizations -> copy(panel=Panel.Optimizations,autoResult=null,autoAppliedBook=null,pickingHistory=false)
        panel==Panel.AutomationDiscard -> copy(panel=Panel.AutomationEditor)
        panel==Panel.AutomationEditor && autoDraft!=autoOriginal -> copy(panel=Panel.AutomationDiscard)
        panel in setOf(Panel.AutomationEditor,Panel.AutomationDelete,Panel.AutomationHistory) -> closeAutomationDetail()
        panel == Panel.AccountDetail && accountGoalId != null ->
            copy(panel = if (ledger?.catalog?.goals?.any { it.id == accountGoalId } == true) Panel.GoalDetail else Panel.Goals,
                selectedEntityId = accountGoalId, selectedAccountId = null, accountGoalId = null)
        panel in setOf(Panel.AccountDetail,Panel.LoanDetail,Panel.VehicleDetail)&&groupReturnId!=null -> copy(panel=Panel.AccountGroupDetail,
            selectedAccountGroupId=groupReturnId,groupReturnId=null,selectedAccountId=null,selectedLoanId=null,selectedLoanPaymentId=null,selectedVehicleId=null)
        panel==Panel.AccountGroupCreate -> copy(panel=if(accountGroupParentId==null)Panel.AccountGroups else Panel.AccountGroupDetail,
            selectedAccountGroupId=accountGroupParentId,accountGroupParentId=null,accountGroupIssue=null)
        panel==Panel.AccountGroupDetail -> {
            val parent=ledger?.accountGroup(selectedAccountGroupId)?.parentId
            copy(panel=if(parent==null) Panel.AccountGroups else Panel.AccountGroupDetail,
                selectedAccountGroupId=parent,accountGroupIssue=null)
        }
        panel in setOf(Panel.AccountGroupEdit,Panel.AccountGroupMove,Panel.AccountGroupLink,Panel.AccountGroupUnlink,Panel.AccountGroupDelete) ->
            copy(panel=Panel.AccountGroupDetail,selectedAccountGroupMember=null,accountGroupIssue=null)
        panel==Panel.CsvBatchDelete -> copy(panel=Panel.CsvBatchDetail,csvHistoryError=false)
        panel==Panel.CsvBatchDetail -> copy(panel=Panel.CsvHistory,selectedCsvBatchId=null,csvHistoryError=false)
        panel==Panel.CsvHistory -> copy(panel=Panel.DataImport,selectedCsvBatchId=null,csvHistoryError=false)
        panel==Panel.CsvImport -> when(csv.stage){
            CsvStage.Upload,CsvStage.Done->copy(panel=if(csvFromStatement)Panel.StatementImport else Panel.DataImport,csv=CsvWizard(),importRequest=null,csvFromStatement=false)
            CsvStage.Map->copy(csv=CsvWizard(format=csv.format),importRequest=null)
            CsvStage.Review->if(csv.consent!=null)copy(csv=csv.copy(consent=null))
                else copy(csv=csv.copy(stage=CsvStage.Map,issue=null,preview=null,selected=emptySet()))
        }
        panel in setOf(Panel.StatementImport,Panel.MoneyImport) -> copy(panel=Panel.DataImport,sourceFiles=emptyList(),sourceIssue=null,importRequest=null,csvFromStatement=false)
        panel==Panel.DataImport -> copy(panel=Panel.DataManagement,csv=CsvWizard(),importRequest=null,csvFromStatement=false)
        panel==Panel.DataExportConfigure && journalExport -> copy(panel=null,journalExport=false,exportRequest=null,exportStatus=null,lastExportSpec=null)
        panel==Panel.DataExportConfigure -> copy(panel=Panel.DataExport,exportRequest=null,exportStatus=null,lastExportSpec=null)
        panel==Panel.DataExport -> copy(panel=Panel.DataManagement,exportRequest=null,exportStatus=null,lastExportSpec=null)
        panel in setOf(Panel.VehicleDetail,Panel.VehicleCreate) -> copy(panel=Panel.Inventory,selectedVehicleId=null,vehicleIssue=null)
        panel in setOf(Panel.VehicleEdit,Panel.VehicleOverride,Panel.VehicleDelete) -> copy(panel=Panel.VehicleDetail,vehicleIssue=null)
        panel in setOf(Panel.LoanDetail,Panel.LoanCreate) -> copy(panel=Panel.Loans,selectedLoanId=null,selectedLoanPaymentId=null,loanIssue=null)
        panel==Panel.LoanPay && selectedLoanPaymentId!=null -> copy(panel=Panel.LoanPaymentDetail,loanIssue=null)
        panel in setOf(Panel.LoanPaymentDelete,Panel.LoanUnlink) -> copy(panel=Panel.LoanPaymentDetail,loanIssue=null)
        panel in setOf(Panel.LoanEdit,Panel.LoanPay,Panel.LoanPaymentDetail,Panel.LoanCorrect,Panel.LoanDelete,Panel.LoanNote,Panel.LoanLink) ->
            copy(panel=Panel.LoanDetail,selectedLoanPaymentId=null,loanIssue=null,principalDraft=null)
        panel in setOf(Panel.BudgetLineDetail,Panel.BudgetLineCreate,Panel.BudgetRename) -> copy(panel=Panel.Budget,selectedBudgetLineId=null,budgetIssue=null)
        panel in setOf(Panel.BudgetLineEdit,Panel.BudgetAssign,Panel.BudgetLineDelete) -> copy(panel=Panel.BudgetLineDetail,budgetIssue=null)
        panel in setOf(Panel.BillDetail,Panel.BillCreate) -> copy(panel=Panel.Bills,selectedBillId=null,billIssue=null)
        panel in setOf(Panel.BillEdit,Panel.BillPay,Panel.BillSkip,Panel.BillDelete) -> copy(panel=Panel.BillDetail,billIssue=null)
        panel==Panel.TrashDetail -> copy(panel=Panel.Trash,selectedTrashId=null,trashFailed=false)
        panel==Panel.TrashPurge -> copy(panel=Panel.TrashDetail,trashFailed=false)
        panel in setOf(Panel.TrashRestoreAll,Panel.TrashPurgeAll) -> copy(panel=Panel.Trash,selectedTrashId=null,trashFailed=false)
        panel == Panel.TrackerCreate -> copy(panel=Panel.Trackers,selectedEntityId=null,trackerIssue=null)
        panel in setOf(Panel.TrackerEdit,Panel.TrackerDelete,Panel.TrackerLink,Panel.TrackerUnlink) -> copy(panel=Panel.TrackerDetail,trackerIssue=null,selectedTrackerRow=null)
        panel == Panel.GoalCreate -> copy(panel=Panel.Goals,goalIssue=null,selectedEntityId=null)
        panel in setOf(Panel.GoalEdit,Panel.GoalDelete) -> copy(panel=Panel.GoalDetail,goalIssue=null)
        panel == Panel.CategoryCreate -> copy(panel=categoryOrigin ?: Panel.Categories,categoryIssue=null,categoryParentId=null,categoryOrigin=null)
        panel == Panel.CategoryDetail -> copy(panel=Panel.Categories,selectedEntityId=null,categoryIssue=null)
        panel in setOf(Panel.CategoryEdit,Panel.CategoryDelete) -> copy(panel=Panel.CategoryDetail,categoryIssue=null)
        panel == Panel.GroupCreate -> copy(panel=Panel.Groups,groupIssue=null)
        panel == Panel.GroupDetail -> copy(panel=Panel.Groups,selectedGroupId=null,groupIssue=null)
        panel in setOf(Panel.GroupEdit,Panel.GroupAdd,Panel.GroupRemove,Panel.GroupDelete) ->
            copy(panel=Panel.GroupDetail,selectedGroupMemberId=null,groupIssue=null)
        panel in setOf(Panel.AccountEdit, Panel.AccountAdjust) -> copy(panel = Panel.AccountDetail, saveFailed = false)
        metadata != null && panel in setOf(Panel.MetadataEditor, Panel.MetadataDelete, Panel.MetadataMerge, Panel.MetadataAlias) ->
            copy(panel = metadata.origin, metadata = null, metadataIssue = null)
        panel == Panel.Editor && similar != null -> copy(similar = null)
        panel == Panel.Editor && draft?.contentOnly() != original?.contentOnly() -> copy(panel = Panel.Discard)
        panel == Panel.Editor -> cancelDraft()
        draft != null -> copy(panel = Panel.Editor)
        panel == Panel.Batch -> copy(panel=null,saveFailed=false)
        panel == Panel.Delete -> copy(panel = Panel.Receipt)
        panel == Panel.Receipt -> copy(panel = receiptOrigin, receipt = null, receiptOrigin = null, saveFailed = false)
        panel == Panel.GoalDetail -> copy(panel = Panel.Goals, selectedEntityId = null)
        panel == Panel.TrackerDetail -> copy(panel = Panel.Trackers, selectedEntityId = null)
        panel == Panel.PayeeDetail -> copy(panel = Panel.PayeeDirectory, selectedEntityId = null)
        panel == Panel.TagDetail -> copy(panel = Panel.TagDirectory, selectedEntityId = null)
        panel == Panel.WidgetLayout -> copy(panel = null, widgetDraft = null)
        panel != null -> copy(panel = null, receipt = null, receiptOrigin = null,groupReturnId=null)
        reportReturn!=null && reportReturn.valid(this) -> reportReturn.returnTo(this)
        tab != Tab.Dashboard -> copy(tab = Tab.Dashboard,reportReturn=null)
        else -> this
    }
    fun historyStillCurrent(): Boolean {
        val review=autoPreview?.review ?: return false
        return panel==Panel.AutomationHistory && review.source===ledger && review.ruleId==autoId &&
            autoSelected.isNotEmpty() && review.proposed.keys.containsAll(autoSelected)
    }
    fun revertHistory(): Session {
        val previous=undoLedger ?: return this
        if (saving || panel!=Panel.Automations || autoResult==null || ledger!==autoAppliedBook) return this
        return copy(ledger=previous,undoLedger=null,autoResult=null,autoAppliedBook=null,saved=false)
    }
    fun closeAutomationDetail(): Session {
        val returnToSearch = directoryReturn == Panel.AutomationEditor
        return copy(panel = if (returnToSearch) Panel.Directory else Panel.Automations,
            feature = if (returnToSearch) null else feature, directoryReturn = null,
            autoDraft = null, autoOriginal = null, autoId = null, autoPreview = null, autoSelected = emptySet(), autoError = false)
    }
    fun editAutomation(r:AutoRule)=copy(panel=Panel.AutomationEditor,autoDraft=r,autoOriginal=r,autoId=r.id,autoPreview=null,autoResult=null,autoError=false)
    fun openGroupedAccount(account:Account,groupId:String,loan:Boolean)=
        if(ledger?.vehicle(account.id)!=null)copy(panel=Panel.VehicleDetail,selectedVehicleId=account.id,groupReturnId=groupId,vehicleIssue=null)
        else if(loan)copy(panel=Panel.LoanDetail,selectedLoanId=account.id,selectedLoanPaymentId=null,groupReturnId=groupId,loanIssue=null)
        else copy(panel=Panel.AccountDetail,selectedAccountId=account.id,groupReturnId=groupId,saveFailed=false)
    fun cancelDraft() = copy(panel = if (draft?.editingId != null && receipt != null) Panel.Receipt else entryOrigin,
        entryOrigin = null, draft = null, original = null, saveFailed = false, createMore = false, appliedTemplateId=null,
        templateEdit=null,templateField=null,pendingTemplateId=null,duplicateOrigin=null,pendingOptionalField=null)
}

// No sample assets, dates, aliases or opening postings enter this path.
internal fun firstCashAmount(text: String): Long? = when {
    text.isEmpty() -> 0L
    text.wholeInput() -> parseAccountAmount(text)
    else -> null
}

// Opening cash is a starting balance, never an income or an adjustment.
internal fun emptySession(now: java.time.LocalDateTime, opening: Long = 0L): Session {
    require(opening in 0L..ACCOUNT_INPUT_LIMIT)
    val cash = Account(java.util.UUID.randomUUID().toString(), "Tunai", "#32775f", "TN", opening,
        if (opening == 0L) null else now.toLocalDate())
    val types = listOf(
        Category("other", "Lainnya", "#6986bf", "wallet-20-filled"),
        Category("food", "Makan & minum", "#dd8646", "food-20-filled"),
        Category("income", "Pemasukan", "#339369", "money-20-filled"),
        Category("transfer", "Transfer", "#6885c0", "arrow-swap-20-filled", type = "internal")
    )
    return Session(ledger = Ledger(now.toLocalDate(), listOf(cash), types,
        emptyList(), emptyList(), emptyList(),
        catalog = Catalog(accounts = mapOf(cash.id to AccountInfo("cash", 0L, "cash"))),
        asOfTime = now.toLocalTime().withSecond(0).withNano(0), defaultCategoryId = types.first().id),
        startedEmpty = true, sharingLab = emptySharing())
}

// A cached observation date is not a posting. A corrected clock may move
// it back, but never strand an opening, posting or restorable row in the future.
private fun Ledger.canObserve(day: java.time.LocalDate): Boolean = day >= asOf ||
    (accounts.none { it.openingDate?.isAfter(day) == true } &&
        postedByDay.keys.none { it > day } &&
        deleted.none { batch -> !batch.planned && batch.entries.any { it.date > day } })

internal fun Session.atLocalTime(now: java.time.LocalDateTime): Session {
    val book = ledger ?: return this
    if (!startedEmpty || saving || panel != null || draft != null) return this
    val date = now.toLocalDate()
    val time = now.toLocalTime().withSecond(0).withNano(0)
    if (!book.canObserve(date) || undoLedger?.canObserve(date) == false)
        return copy(clockConflict = true)
    if (book.asOf == date && book.asOfTime == time && !clockConflict) return this
    val months = java.time.temporal.ChronoUnit.MONTHS.between(
        java.time.YearMonth.from(book.asOf), java.time.YearMonth.from(date))
    val position = if (offset == 0) 0 else (offset + months).coerceIn(0L, 11L).toInt()
    return copy(ledger = book.copy(asOf = date, asOfTime = time),
        undoLedger = undoLedger?.copy(asOf = date, asOfTime = time), offset = position, clockConflict = false)
}

// Only committed synthetic data may leave memory after explicit local opt-in.
internal class LabModel(application: Application, device: BookStore,
    private val awaitDocumentLimit:suspend ()->Unit={ kotlinx.coroutines.delay(30_000L) }
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, DeviceBook(application))
    private val mutable = MutableStateFlow(Session())
    val state = mutable.asStateFlow()
    private var generation = 0
    val garageMedia = GarageMedia()
    // Installed only by an isolated host. The offline build contains no network endpoint.
    private val directoryOwner = MutableStateFlow<DirectorySession?>(null)
    val directorySession = directoryOwner.asStateFlow()
    fun connectDirectory(transport: BookTransport?) {
        directoryOwner.value?.close()
        directoryOwner.value = transport?.let { DirectorySession(it, viewModelScope) }
    }

    private val isolatedOwner = MutableStateFlow<ServerAccess?>(null)
    val isolatedAccess = isolatedOwner.asStateFlow()
    fun installIsolatedAccess(create: () -> SessionChannel) {
        check(directoryOwner.value == null && isolatedOwner.value == null)
        isolatedOwner.value = ServerAccess(create, viewModelScope)
    }

    // One calendar for all projections. No local ledger or identity crosses into a server book.
    private val observedCalendar = MutableStateFlow(BookCalendar(java.time.LocalDate.now(), java.time.ZoneId.systemDefault()))
    val bookCalendar = observedCalendar.asStateFlow()
    val storage = BookPersistence(device)
    internal var reviewSnapshot:ReviewSnapshot?=null
    internal var reportMemory:java.lang.ref.WeakReference<ReviewMemory>?=null

    init {
        storage.start(viewModelScope, state)
        viewModelScope.launch {
            state.collect { session ->
                if (pendingClock && !session.saving && session.draft == null && session.panel == null)
                    refreshClock()
            }
        }
        load()
    }
    private var pendingClock = false

    fun refreshClock(now: java.time.LocalDateTime = java.time.LocalDateTime.now()) {
        observedCalendar.value = BookCalendar(now.toLocalDate(), java.time.ZoneId.systemDefault())
        val current = mutable.value
        if (!current.startedEmpty) return
        // This read-only panel can cross midnight. Invalidate a stale review
        // before its old confirmation can archive the wrong period. Do not
        // advance the clock underneath an allocation editor or a pending save.
        if (current.panel == Panel.Budget && !current.saving && current.draft == null &&
            (current.ledger?.asOf != now.toLocalDate() || current.clockConflict)) {
            pendingClock = false
            mutable.value = current.copy(panel=null).atLocalTime(now).copy(panel=Panel.Budget,budgetIssue=null)
            return
        }
        pendingClock = current.saving || current.draft != null || current.panel != null
        if (!pendingClock) mutable.value = current.atLocalTime(now)
    }

    fun load() {
        if (mutable.value.ledger != null || (generation > 0 && !mutable.value.failed)) return
        connectDirectory(null)
        val ticket = ++generation
        garageMedia.clearBook()
        mutable.value = Session()
        viewModelScope.launch {
            val local = storage.open()
            if (ticket != generation) return@launch
            if (local != null) {
                mutable.value = local
                storage.resumeRestored()
                return@launch
            }
            if (storage.state.value == DiskStatus.ReadFailed) {
                // Never silently substitute sample balances for an unreadable book.
                mutable.value = Session(failed = true)
                return@launch
            }
            mutable.value = Session(firstRun = true)
        }
    }

    // Keep first-use edits only in this ViewModel. Rotation can reattach,
    // but activity saved state and LocalBook never receive an unfinished value.
    private val openingDraft = MutableStateFlow<String?>(null)
    val cashSetup = openingDraft.asStateFlow()

    fun editCashSetup(text: String?) {
        val current = mutable.value
        if (current.firstRun && current.identityLab == null && storage.state.value == DiskStatus.Off)
            openingDraft.value = text?.take(65)
    }

    fun chooseBook(saveOnDevice: Boolean) {
        val opening = firstCashAmount(openingDraft.value.orEmpty()) ?: return
        if (!mutable.value.firstRun || mutable.value.identityLab != null || storage.state.value != DiskStatus.Off) return
        connectDirectory(null)
        val ticket = ++generation
        garageMedia.clearBook()
        mutable.value = Session()
        openingDraft.value = null
        val initial = emptySession(java.time.LocalDateTime.now(), opening)
        if (!saveOnDevice) {
            mutable.value = initial
            return
        }
        viewModelScope.launch {
            val ok = storage.create(initial)
            if (ticket != generation) return@launch
            if (ok) {
                mutable.value = initial
                storage.resumeRestored()
            } else mutable.value = Session(failed = true, creationFailed = true)
        }
    }

    fun exploreSample(includeExamples:Boolean=true) {
        if (!mutable.value.firstRun || mutable.value.identityLab != null || storage.state.value != DiskStatus.Off) return
        openingDraft.value = null
        connectDirectory(null)
        val ticket = ++generation
        garageMedia.clearBook()
        mutable.value = Session()
        viewModelScope.launch { loadSample(ticket,includeExamples) }
    }

    fun leaveTemporarySample(expected: Ledger) {
        val current = mutable.value
        if (current.panel != Panel.General || current.ledger !== expected || current.startedEmpty ||
            current.saving || storage.state.value != DiskStatus.Off) return
        // Re-read under BookGate: another owner may have saved in the meantime.
        // Drop search, draft, account picks, undo and identity together.
        mutable.value = Session(failed = true)
        load()
    }

    fun temporarySample() {
        if (!mutable.value.failed || mutable.value.ledger != null || storage.state.value != DiskStatus.ReadFailed) return
        connectDirectory(null)
        val ticket = ++generation
        garageMedia.clearBook()
        mutable.value = Session()
        viewModelScope.launch { loadSample(ticket) }
    }

    private suspend fun loadSample(ticket: Int,includeExamples:Boolean=true) {
        val sample = withContext(Dispatchers.IO) {
            runCatching {
                getApplication<Application>().assets.open("ledger.json").bufferedReader().use { parseLedger(it.readText()) }
                    .let { if(includeExamples)it.exampleSession() else Session(ledger=it) }
                    .also { session ->
                        val book=requireNotNull(session.ledger)
                        book.activeAccountsByName
                        book.allJournalRows
                    }
            }.getOrNull()
        }
        if (ticket == generation) mutable.value = sample ?: Session(failed=true)
    }
    fun update(block: Session.() -> Session) {
        val current = mutable.value
        if (!current.saving) {
            val changed = current.block()
            val proposal = if((current.documentBusy || current.documentTimedOut) && changed.panel!=current.panel)changed.copy(documentBusy=false,documentTimedOut=false) else changed
            val next = if (current.similar != null && (proposal.panel != Panel.Editor ||
                proposal.draft !== current.draft || proposal.ledger !== current.ledger)) proposal.copy(similar = null)
                else proposal
            val clean = if (next.panel == null && (next.directoryReturn != null || next.accountGoalId != null || next.fromSchedule))
                next.copy(directoryReturn = null, accountGoalId = null,fromSchedule=false) else next
            val cleared=if(clean.principalDraft!=null && (clean.panel!=Panel.LoanPay ||
                clean.selectedLoanId!=clean.principalDraft.first || clean.selectedLoanPaymentId!=null))clean.copy(principalDraft=null)else clean
            val scoped=if(cleared.holdingAction!=null && (cleared.holdingAction.portfolioId!=cleared.portfolioId ||
                cleared.panel !in setOf(Panel.PortfolioDetail,Panel.PortfolioEventEditor) || cleared.ledger!==current.ledger))
                cleared.copy(holdingAction=null) else cleared
            val trimmed = (if(scoped.reportFromInvestments && scoped.panel!=Panel.Report)
                scoped.copy(reportFromInvestments=false) else scoped).trimSectionHistory()
            val link=trimmed.reportReturn
            val origin=current.reportReturn
            val result=when {
                link==null -> trimmed
                !link.valid(trimmed) || trimmed.panel==Panel.Directory || trimmed.panel==Panel.Report ||
                    trimmed.panel==Panel.Trend || trimmed.draft!=null -> trimmed.copy(reportReturn=null)
                link!==origin -> trimmed.copy(reportReturn=link.copy(choices=reportMemory?.get()?.reportChoices().orEmpty()))
                else -> trimmed
            }
            if(origin!=null && current.panel==null && origin.valid(current) && changed.reportReturn==null &&
                result.panel==origin.panel && result==origin.returnTo(current)){
                reportMemory?.get()?.restore(ReviewSnapshot(result,origin.choices),result)
            }
            mutable.value = when {
                result.settingsIndex && result.panel==null -> result.copy(settingsIndex=false,settingsPreview=null)
                result.settingsPreview!=null && !result.settingsIndex -> result.copy(settingsPreview=null)
                else -> result
            }
        }
    }
    fun changeVenture(change:Ledger.()->Ledger,target:Panel,dealId:String?=null,platformId:String?=null){
        val current=mutable.value;val ledger=current.ledger?:return
        if(current.saving||current.panel !in setOf(Panel.VenturePlatformEditor,Panel.VenturePlatformDelete,Panel.VentureDealEditor,Panel.VentureDealDelete,Panel.VentureEventEditor,Panel.VentureEventDelete))return
        val ticket=generation;mutable.value=current.copy(saving=true,ventureError=false)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.change()}}
            if(ticket!=generation||mutable.value.panel!=current.panel)return@launch
            mutable.value=result.fold(onSuccess={current.copy(ledger=it,panel=target,ventureDealId=dealId,venturePlatformId=platformId,ventureEventId=null,
                ventureError=false,saving=false,undoLedger=null,saved=false)},onFailure={current.copy(saving=false,ventureError=true)})
        }
    }
    fun changePayeeSettings(change:Ledger.()->Ledger,target:Panel=Panel.PayeeSettings){
        val c=mutable.value;val ledger=c.ledger?:return
        if(c.panel !in setOf(Panel.PayeeSettings,Panel.PayeeBulkConfirm)||c.saving)return
        val ticket=generation;mutable.value=c.copy(saving=true,payeeSettingsError=false)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.change() to c.undoLedger?.change()}}
            if(ticket!=generation||mutable.value.panel!=c.panel)return@launch
            mutable.value=result.fold(onSuccess={(next,undo)->c.copy(ledger=next,undoLedger=undo,saving=false,panel=target,payeeSettingsError=false)},
                onFailure={c.copy(saving=false,payeeSettingsError=true)})
        }
    }
    fun pasteRegister(text:String){
        val c=mutable.value;val ledger=c.ledger?:return
        if(c.panel!=Panel.RegisterImport||c.saving||c.register.preview!=null||c.register.result!=null)return
        val ticket=generation;mutable.value=c.copy(saving=true,registerConsent=null,register=c.register.copy(issue=null))
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{require(text.length<=TRADE_PASTE_LIMIT);ledger.reviewRegister(text,c.register.format,c.registerDateOrder)}}
            if(ticket!=generation||mutable.value.panel!=Panel.RegisterImport)return@launch
            mutable.value=result.fold(onSuccess={wizard->c.copy(saving=false,register=wizard)},onFailure={c.copy(saving=false,register=c.register.copy(issue=CsvIssue.Format))})
        }
    }
    fun switchRegisterDates(expected:RegisterWizard)=update {
        val p=expected.preview?:return@update this
        val other=expected.alternate?:return@update this
        if(register!==expected || !p.applies(this) || p.book!==other.book || p.format!=RegisterFormat.Ynab ||
            other.format!=p.format || other.order==p.order || p.replay)return@update this
        copy(registerDateOrder=other.order,registerConsent=null,
            register=expected.copy(preview=other,alternate=p,issue=null))
    }
    fun inspectRegister(preview:RegisterPreview)=update {
        if(!preview.ready || !preview.applies(this))this
        else copy(register=register.copy(inspecting=true),registerConsent=null)
    }
    fun confirmRegister(preview:RegisterPreview,previous:RegisterConsent?){
        val c=mutable.value
        if(c.saving || c.registerConsent!==previous || !preview.applies(c) || !preview.ready)return
        mutable.value=c.copy(registerConsent=if(previous==null)RegisterConsent(preview) else null)
    }
    fun commitRegister(consent:RegisterConsent){
        if (mutable.value.betaLimit() != null) return
        val current=mutable.value
        val p=consent.preview
        if(current.saving || current.registerConsent!==consent || !p.applies(current) || !p.ready)return
        val ledger=p.book
        val c=current.copy(registerConsent=null)
        val ticket=generation;mutable.value=c.copy(saving=true,registerConsent=null,register=c.register.copy(issue=null))
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.importRegister(p,true,java.util.UUID.randomUUID().toString())}}
            if(ticket!=generation||mutable.value.panel!=Panel.RegisterImport)return@launch
            mutable.value=result.fold(onSuccess={(next,r)->c.copy(ledger=next,saving=false,undoLedger=ledger,saved=true,correctionUndoAccountId=null,
                register=RegisterWizard(format=c.register.format,result=r,undo=RegisterUndo(ledger,next)))},onFailure={c.copy(saving=false,register=c.register.copy(issue=CsvIssue.Commit))})
        }
    }
    // One state transition. A delayed tap from a prior result cannot
    // close another panel or undo an unrelated edit.
    fun finishRegister(expected:RegisterWizard,undoImport:Boolean)=update {
        if(panel!=Panel.RegisterImport || register!==expected || expected.result==null)return@update this
        val change=expected.undo?:return@update this
        if(ledger!==change.after || undoLedger!==change.before)return@update this
        val closed=copy(panel=null,register=RegisterWizard(),registerConsent=null)
        if(undoImport)closed.copy(ledger=change.before,undoLedger=null,correctionUndoAccountId=null,saved=false)
        else closed.copy(tab=Tab.Accounts)
    }
    fun pastePortfolioCsv(text:String){
        val c=mutable.value
        if(c.panel!=Panel.PortfolioImport||c.portfolioImport.stage!=CsvStage.Upload||c.saving)return
        val ticket=generation;mutable.value=c.copy(saving=true,portfolioImport=c.portfolioImport.copy(issue=null))
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{require(text.length<=TRADE_PASTE_LIMIT);parseCsv(text)}}
            if(ticket!=generation||mutable.value.panel!=Panel.PortfolioImport)return@launch
            mutable.value=result.fold(onSuccess={t->c.copy(saving=false,portfolioImport=PortfolioImportWizard(CsvStage.Map,t,defaultPortfolioImportMap(t)))},
                onFailure={c.copy(saving=false,portfolioImport=PortfolioImportWizard(issue=CsvIssue.Format))})
        }
    }
    fun reviewPortfolioImport(){
        val c=mutable.value;val ledger=c.ledger?:return;val id=c.portfolioId?:return
        val t=c.portfolioImport.table?:return;val m=c.portfolioImport.mapping?:return
        if(c.panel!=Panel.PortfolioImport||c.saving||c.portfolioImport.stage!=CsvStage.Map||!m.valid(t))return
        val ticket=generation;mutable.value=c.copy(saving=true,portfolioImport=c.portfolioImport.copy(issue=null))
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{
                val preview=ledger.previewPortfolioImport(id,t,m)
                val w=c.portfolioImport.copy(stage=CsvStage.Review,preview=preview,selected=preview.recommended,issue=null)
                w.copy(review=ledger.projectTrades(id,w))
            }}
            if(ticket!=generation||mutable.value.panel!=Panel.PortfolioImport)return@launch
            mutable.value=result.fold(onSuccess={w->c.copy(saving=false,portfolioImport=w)},
                onFailure={c.copy(saving=false,portfolioImport=c.portfolioImport.copy(issue=CsvIssue.Mapping))})
        }
    }
    private var projectionJob:kotlinx.coroutines.Job?=null
    fun selectTrades(expected:PortfolioImportWizard,selection:Set<Int>){
        val c=mutable.value
        val ledger=c.ledger?:return
        val id=c.portfolioId?:return
        val preview=expected.preview?:return
        if(c.saving||c.panel!=Panel.PortfolioImport||expected!==c.portfolioImport||
            expected.stage!=CsvStage.Review||selection==expected.selected||!preview.recommended.containsAll(selection))return
        val next=expected.copy(selected=selection.toSet(),issue=null,review=null)
        projectionJob?.cancel()
        mutable.value=c.copy(portfolioImport=next)
        projectionJob=viewModelScope.launch{
            val review=withContext(Dispatchers.Default){runCatching{ledger.projectTrades(id,next)}.getOrNull()}
            val live=mutable.value
            if(live.panel!=Panel.PortfolioImport||live.portfolioImport!==next||live.ledger!==ledger||live.portfolioId!=id)return@launch
            mutable.value=live.copy(portfolioImport=next.copy(review=review,issue=if(review==null)CsvIssue.Commit else null))
        }
    }

    fun commitPortfolioImport(review:TradeReview){
        if (mutable.value.betaLimit() != null) return
        val c=mutable.value;val ledger=c.ledger?:return;val id=c.portfolioId?:return
        val t=c.portfolioImport.table?:return;val m=c.portfolioImport.mapping?:return
        if(c.panel!=Panel.PortfolioImport||c.saving||c.portfolioImport.stage!=CsvStage.Review||c.portfolioImport.selected.isEmpty())return
        if(c.portfolioImport.review!==review||review.after==null||!review.matches(ledger,id,c.portfolioImport))return
        val ticket=generation;mutable.value=c.copy(saving=true,portfolioImport=c.portfolioImport.copy(issue=null))
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.importPortfolioTrades(id,t,m,c.portfolioImport.selected,java.util.UUID.randomUUID().toString(),review)}}
            if(ticket!=generation||mutable.value.panel!=Panel.PortfolioImport)return@launch
            mutable.value=result.fold(onSuccess={(next,r)->c.copy(ledger=next,saving=false,undoLedger=null,saved=false,
                portfolioImport=PortfolioImportWizard(stage=CsvStage.Done,result=r))},
                onFailure={c.copy(saving=false,portfolioImport=c.portfolioImport.copy(issue=CsvIssue.Commit))})
        }
    }
    fun changePortfolio(change:Ledger.()->Ledger,target:Panel,id:String?,expected:Session){
        val current=mutable.value;val ledger=current.ledger?:return
        if(current!==expected||current.saving||current.panel !in setOf(Panel.PortfolioEditor,Panel.PortfolioDelete,Panel.PortfolioEventEditor,Panel.PortfolioEventDelete))return
        val ticket=generation;mutable.value=current.copy(saving=true,portfolioError=false)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.change()}}
            if(ticket!=generation||mutable.value.panel!=current.panel)return@launch
            mutable.value=result.fold(onSuccess={current.copy(ledger=it,panel=target,portfolioId=id,portfolioEventId=null,
                portfolioError=false,saving=false,undoLedger=null,saved=false)},onFailure={current.copy(saving=false,portfolioError=true)})
        }
    }
    fun scanTransfers(source:String?=null,destination:String?=null,from:java.time.LocalDate?=null,through:java.time.LocalDate?=null){
        val current=mutable.value;val ledger=current.ledger?:return
        if(current.saving||current.panel!=Panel.TransferScan)return
        val ticket=generation;mutable.value=current.copy(saving=true,optimizeScan=null,optimizeError=false)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.transferCandidates(source,destination,from,through)}}
            if(ticket!=generation||mutable.value.panel!=Panel.TransferScan)return@launch
            mutable.value=result.fold(onSuccess={current.copy(saving=false,
                optimizeScan=TransferScanResult(it, source, destination, from, through))},onFailure={current.copy(saving=false,optimizeError=true)})
        }
    }
    fun commitOptimization(){
        val current=mutable.value;val ledger=current.ledger?:return
        val panel=current.panel
        if(current.saving||panel !in setOf(Panel.ReconcileConfirm,Panel.ReconcileRestore,Panel.TransferConfirm)||
            (panel==Panel.ReconcileConfirm&&current.optimizeMerge&&current.optimizeKeep==null))return
        val ticket=generation;mutable.value=current.copy(saving=true,optimizeError=false)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{
                when(panel){
                    Panel.ReconcileConfirm->ledger.reconcileRows(current.optimizeSelection,current.optimizeKeep,java.util.UUID.randomUUID().toString())
                    Panel.ReconcileRestore->ledger.restoreReconcile(requireNotNull(current.optimizeEvent))
                    Panel.TransferConfirm->{
                        val candidate = requireNotNull(current.optimizeScan?.selected(current.optimizeSelection))
                        ledger.linkTransfer(candidate.outgoing.id, candidate.incoming.id, candidate)
                    }
                    else->error("Unsupported action")
                }
            }}
            if(ticket!=generation||mutable.value.panel!=panel)return@launch
            mutable.value=result.fold(onSuccess={current.copy(ledger=it,undoLedger=ledger,saved=true,saving=false,
                panel=if(panel==Panel.TransferConfirm)Panel.TransferScan else Panel.Reconciliation,
                optimizeSelection=emptySet(),optimizeKeep=null,optimizeMerge=false,optimizeEvent=null,optimizeError=false,optimizeScan=null)},
                onFailure={current.copy(saving=false,optimizeError=true)})
        }
    }
    fun previewAutomation(history:Boolean){
        val current=mutable.value
        val ledger=current.ledger?:return
        val rule=if(history)ledger.rule(current.autoId) else current.autoDraft
        if(current.saving||rule==null||current.panel!=(if(history)Panel.AutomationHistory else Panel.AutomationEditor))return
        val ticket=generation
        mutable.value=current.copy(saving=true,autoError=false,autoPreview=null,autoSelected=emptySet())
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.previewRule(rule,history)}}
            if(ticket!=generation||mutable.value.panel!=current.panel)return@launch
            mutable.value=result.fold(onSuccess={preview->current.copy(saving=false,autoPreview=preview,
                autoSelected=if(history)preview.matches.map{it.id}.toSet() else emptySet(),autoError=false)},
                onFailure={current.copy(saving=false,autoError=true)})
        }
    }
    fun undoAutomationHistory()=update{revertHistory()}
    fun reviewHistory(source:Ledger,origin:Panel,id:String){
        val current=mutable.value
        if(current.saving || current.panel!=origin || source!==current.ledger ||
            !(origin==Panel.Automations || origin==Panel.Optimizations && current.pickingHistory) ||
            source.rule(id)?.let{source.validRule(it)}!=true) return
        update{copy(panel=Panel.AutomationHistory,autoId=id,autoPreview=null,autoSelected=emptySet(),
            autoResult=null,autoAppliedBook=null,autoError=false,pickingHistory=origin==Panel.Optimizations)}
        previewAutomation(true)
    }
    fun applyAutomationHistory(){
        val current=mutable.value
        val ledger=current.ledger?:return
        val id=current.autoId?:return
        if(current.saving || !current.historyStillCurrent())return
        val ticket=generation
        mutable.value=current.copy(saving=true,autoError=false)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.applyHistory(id,current.autoSelected)}}
            if(ticket!=generation||mutable.value.panel!=current.panel)return@launch
            mutable.value=result.fold(onSuccess={current.closeAutomationDetail().copy(ledger=it.ledger,saving=false,
                autoResult=it.applied to it.skipped,undoLedger=if(it.applied>0)ledger else null,
                autoAppliedBook=if(it.applied>0)it.ledger else null,pickingHistory=false,
                correctionUndoAccountId=null,saved=it.applied>0)},
                onFailure={current.copy(saving=false,autoError=true)})
        }
    }
    fun openMetadata(kind: MetadataKind, target: Panel = Panel.MetadataEditor, id: String? = null, seed: String = "") = update {
        val origin = panel ?: return@update this
        // Creating an entity in a transaction picker is permitted; existing edits and destructive
        // actions live in the directory/detail flow so no in-flight draft loses references.
        if (draft != null && (target != Panel.MetadataEditor || id != null ||
                origin !in setOf(Panel.Payee, Panel.Tags))) return@update this
        if (kind == MetadataKind.Payee && origin !in setOf(Panel.Payee, Panel.PayeeDirectory, Panel.PayeeDetail) ||
            kind == MetadataKind.Tag && origin !in setOf(Panel.Tags, Panel.TagDirectory, Panel.TagDetail)) return@update this
        copy(panel = target, metadata = MetadataContext(kind, origin, id, seed), metadataIssue = null)
    }

    fun applyMetadata(change: MetadataChange) {
        val current = mutable.value
        val context = current.metadata ?: return
        val ledger = current.ledger ?: return
        if (current.saving) return
        val allowed = when (change) {
            is MetadataChange.SavePayee -> context.kind == MetadataKind.Payee && current.panel == Panel.MetadataEditor &&
                (if (change.create) context.id == null else context.id == change.id)
            is MetadataChange.SaveTag -> context.kind == MetadataKind.Tag && current.panel == Panel.MetadataEditor &&
                (if (change.create) context.id == null else context.id == change.id)
            is MetadataChange.DeletePayee -> context.kind == MetadataKind.Payee && current.panel == Panel.MetadataDelete && context.id == change.id
            is MetadataChange.DeleteTag -> context.kind == MetadataKind.Tag && current.panel == Panel.MetadataDelete && context.id == change.id
            is MetadataChange.MergePayee -> context.kind == MetadataKind.Payee && current.panel == Panel.MetadataMerge && context.id == change.source
            is MetadataChange.AddAlias -> context.kind == MetadataKind.Payee && current.panel == Panel.MetadataAlias && context.id == change.id
            is MetadataChange.DeleteAlias -> context.kind == MetadataKind.Payee && current.panel == Panel.MetadataAlias && context.id == change.id
        }
        if (!allowed) return
        val ticket = generation
        mutable.value = current.copy(saving = true, metadataIssue = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching { ledger.changeMetadata(change) to current.undoLedger?.changeMetadata(change) }
            }
            if (generation != ticket || mutable.value.metadata != context) return@launch
            mutable.value = result.fold(
                onSuccess = { (next, undo) ->
                    val base = current.copy(ledger = next, undoLedger = undo, metadata = null, metadataIssue = null, saving = false)
                    when (change) {
                        is MetadataChange.SavePayee -> if (context.origin == Panel.Payee)
                            base.copy(panel = Panel.Editor, draft = base.draft?.choosePayee(next.catalog.payee(change.id),next))
                        else base.copy(panel = Panel.PayeeDetail, selectedEntityId = change.id)
                        is MetadataChange.SaveTag -> if (context.origin == Panel.Tags)
                            base.copy(panel = Panel.Tags, draft = base.draft?.let { it.copy(tagIds = it.tagIds + change.id) })
                        else base.copy(panel = Panel.TagDetail, selectedEntityId = change.id)
                        is MetadataChange.DeletePayee -> base.copy(panel = Panel.PayeeDirectory, selectedEntityId = null,
                            filters = if (base.filters.payeeId == change.id) base.filters.copy(payeeId = null) else base.filters)
                        is MetadataChange.DeleteTag -> base.copy(panel = Panel.TagDirectory, selectedEntityId = null,
                            tagAlerts=base.tagAlerts.filterNot{it.tag==change.id},
                            noticeMarks=base.noticeMarks.filterNot{it.id.kind==NoticeKind.Tag && it.id.owner==change.id},
                            filters = if (base.filters.tagId == change.id) base.filters.copy(tagId = null) else base.filters)
                        is MetadataChange.MergePayee -> base.copy(panel = Panel.PayeeDetail, selectedEntityId = change.target,
                            filters = if (base.filters.payeeId == change.source) base.filters.copy(payeeId = change.target) else base.filters)
                        is MetadataChange.AddAlias, is MetadataChange.DeleteAlias -> base.copy(panel = Panel.PayeeDetail, selectedEntityId = context.id)
                    }
                },
                onFailure = { current.copy(saving = false, metadataIssue = (it as? MetadataFailure)?.issue ?: MetadataIssue.Invalid) }
            )
        }
    }
    fun submitAccountRevision(book:Ledger,id:String,change:AccountRevision){
        val current=mutable.value
        if(!current.sectionReady() || current.panel!=Panel.AccountDetail ||
            current.selectedAccountId!=id || current.ledger!==book)return
        val ticket=generation
        val busy=current.copy(saving=true,saveFailed=false)
        mutable.value=busy
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default){current.reviewAccount(book,id,change)}
            if(generation==ticket && mutable.value===busy)mutable.value=result
        }
    }

    fun applyAccount(change: AccountChange) {
        val current=mutable.value
        val ledger=current.ledger ?: return
        if(current.saving || current.draft!=null) return
        val allowed=when(change) {
            is AccountChange.Create -> current.panel==Panel.AccountCreate
            is AccountChange.Edit -> current.panel==Panel.AccountEdit && current.selectedAccountId==change.id
            is AccountChange.Adjust -> current.panel==Panel.AccountAdjust && current.selectedAccountId==change.id
        }
        if(!allowed) return
        val ticket=generation
        mutable.value=current.copy(saving=true,saveFailed=false)
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default) {
                runCatching {
                    val next=ledger.changeAccount(change)
                    val undo=if(change is AccountChange.Adjust) { if(next === ledger) current.undoLedger else ledger } else current.undoLedger?.changeAccount(change)
                    next to undo
                }
            }
            if(generation!=ticket || mutable.value.panel!=current.panel) return@launch
            mutable.value=result.fold(onSuccess={ (next,undo) ->
                current.copy(ledger=next,undoLedger=undo,selectedAccountId=change.id,panel=Panel.AccountDetail,
                    saving=false,saveFailed=false,saved=if(change is AccountChange.Adjust && next!==ledger) true else current.saved,
                    correctionUndoAccountId=if(change is AccountChange.Adjust && next!==ledger) change.id else current.correctionUndoAccountId)
            },onFailure={current.copy(saving=false,saveFailed=true)})
        }
    }
    fun undoAccountCorrection() = update {
        val previous=undoLedger ?: return@update this
        if(panel!=Panel.AccountDetail || correctionUndoAccountId==null || selectedAccountId!=correctionUndoAccountId) this
        else copy(ledger=previous,undoLedger=null,correctionUndoAccountId=null,saved=false)
    }
    fun applyAccountGroup(change:AccountGroupChange){
        val current=mutable.value
        val ledger=current.ledger?:return
        if(current.saving||current.draft!=null)return
        val expected=when(change){
            is AccountGroupChange.Create->Panel.AccountGroupCreate
            is AccountGroupChange.Edit->Panel.AccountGroupEdit
            is AccountGroupChange.Move->Panel.AccountGroupMove
            is AccountGroupChange.Link->Panel.AccountGroupLink
            is AccountGroupChange.Unlink->Panel.AccountGroupUnlink
            is AccountGroupChange.Delete->Panel.AccountGroupDelete
        }
        if(current.panel!=expected||(expected!=Panel.AccountGroupCreate&&current.selectedAccountGroupId!=change.id))return
        if(change is AccountGroupChange.Create&&change.parentId!=current.accountGroupParentId)return
        if(change is AccountGroupChange.Unlink&&change.accountIds!=setOf(current.selectedAccountGroupMember))return
        val ticket=generation
        mutable.value=current.copy(saving=true,accountGroupIssue=null)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.changeAccountGroup(change)}}
            if(generation!=ticket||mutable.value.panel!=expected)return@launch
            mutable.value=result.fold(onSuccess={next->
                val deleted=change is AccountGroupChange.Delete
                current.copy(ledger=next,panel=if(deleted)Panel.AccountGroups else Panel.AccountGroupDetail,
                    selectedAccountGroupId=change.id.takeUnless{deleted},accountGroupParentId=null,selectedAccountGroupMember=null,
                    accountGroupIssue=null,saving=false,undoLedger=null,correctionUndoAccountId=null,saved=false)
            },onFailure={current.copy(saving=false,accountGroupIssue=(it as? AccountGroupFailure)?.issue?:AccountGroupIssue.Invalid)})
        }
    }

    fun deleteCsvBatch(){
        val current=mutable.value
        val ledger=current.ledger?:return
        val id=current.selectedCsvBatchId?:return
        if(current.panel!=Panel.CsvBatchDelete||current.saving)return
        val ticket=generation
        mutable.value=current.copy(saving=true,csvHistoryError=false)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.removeCsvBatch(id)}}
            if(generation!=ticket||mutable.value.panel!=Panel.CsvBatchDelete)return@launch
            mutable.value=result.fold(onSuccess={next->current.copy(ledger=next,saving=false,panel=Panel.CsvHistory,
                selectedCsvBatchId=null,csvHistoryError=false,undoLedger=ledger,correctionUndoAccountId=null,saved=true)},
                onFailure={current.copy(saving=false,csvHistoryError=true)})
        }
    }

    private fun Session.sourceType():id.lajur.mobile.ImportSource?=when(panel){
        Panel.StatementImport->id.lajur.mobile.ImportSource.Statement
        Panel.MoneyImport->id.lajur.mobile.ImportSource.Money
        else->null
    }
    // A provider can swallow interrupt indefinitely. Bound those workers
    // across model replacements while allowing another selection to proceed.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private companion object {
        val documentSlots=java.util.concurrent.Semaphore(2)
        // Do not queue a close behind the very reads it needs to unblock.
        val documentClosers=Dispatchers.IO.limitedParallelism(2).asExecutor()
    }
    private var documentRead:kotlinx.coroutines.Job?=null
    private var documentTimer:kotlinx.coroutines.Job?=null
    private var openDocument:DocumentStream?=null

    private fun stopDocumentWorker(){
        val work=documentRead
        val stream=openDocument
        documentRead=null
        openDocument=null
        documentTimer?.cancel()
        documentTimer=null
        stream?.closeAsync(documentClosers)
        work?.cancel()
    }

    override fun onCleared(){
        isolatedOwner.value?.close()
        connectDirectory(null)
        stopDocumentWorker()
        super.onCleared()
    }

    fun cancelDocumentRead(request:ImportRequest)=retireDocument(request,false)

    private fun retireDocument(request:ImportRequest,timedOut:Boolean){
        val c=mutable.value
        if(!c.saving || c.readingImport!==request)return
        // Retire the result first, even if the provider ignores interruption.
        mutable.value=c.copy(saving=false,readingImport=null,documentTimedOut=timedOut)
        stopDocumentWorker()
    }

    fun prepareImport(expected:Panel?):Boolean{
        val c=mutable.value
        val book=c.ledger?:return false
        val panel=c.panel?:return false
        if(panel!=expected || c.saving || c.importRequest!=null || c.betaLimit()!=null)return false
        val next=when(panel){
            Panel.CsvImport -> {
                if(c.csv.stage!=CsvStage.Upload)return false
                c.copy(csv=c.csv.copy(issue=null,ofxProblem=null))
            }
            Panel.RegisterImport -> {
                if(c.register.preview!=null || c.register.result!=null)return false
                c.copy(registerConsent=null,register=c.register.copy(issue=null))
            }
            Panel.PortfolioImport -> {
                if(c.portfolioImport.stage!=CsvStage.Upload || book.portfolio(c.portfolioId)?.enabled!=true)return false
                c.copy(portfolioImport=c.portfolioImport.copy(issue=null))
            }
            Panel.StatementImport,Panel.MoneyImport -> {
                val cap=if(panel==Panel.MoneyImport)1 else id.lajur.mobile.STATEMENT_LAB_MAX_FILES
                if(c.sourceFiles.size>=cap)return false
                c.copy(sourceIssue=null)
            }
            else->return false
        }
        mutable.value=next.copy(saving=true,documentBusy=false,documentTimedOut=false,importRequest=ImportRequest(panel,book,c))
        return true
    }

    fun completeImport(request:ImportRequest,uri:android.net.Uri?,launchFailed:Boolean=false){
        val c=mutable.value
        if(!c.saving || c.importRequest!==request)return
        val base=c.copy(saving=false,importRequest=null)
        fun failure(issue:CsvIssue)=when(c.panel){
            Panel.RegisterImport->base.copy(register=c.register.copy(issue=issue))
            Panel.PortfolioImport->base.copy(portfolioImport=c.portfolioImport.copy(issue=issue))
            Panel.CsvImport->base.copy(csv=c.csv.copy(issue=issue))
            Panel.StatementImport,Panel.MoneyImport->base.copy(sourceIssue=id.lajur.mobile.PreflightIssue.Unreadable)
            else->base
        }
        if(launchFailed || !request.matches(c) || (uri!=null && !uri.documentUri())){
            mutable.value=failure(CsvIssue.File)
            return
        }
        if(uri==null){mutable.value=base;return}
        val ticket=generation
        // Consume before dispatch. There is no URI in Session or saved state.
        // Test capacity before dispatch. Even obtaining an IO worker may
        // block behind two uncooperative providers on a constrained host.
        if(!documentSlots.tryAcquire()){
            mutable.value=base.copy(documentBusy=true)
            return
        }
        val processing=c.copy(importRequest=null,readingImport=request)
        mutable.value=processing
        val handle=DocumentStream{documentSlots.release()}
        openDocument=handle
        // Sibling deadline, not a child of the blocking worker. Timing out
        // the UI must not wait for an uncooperative provider to return.
        documentTimer=viewModelScope.launch(Dispatchers.Default){
            awaitDocumentLimit()
            withContext(Dispatchers.Main.immediate){retireDocument(request,true)}
        }
        documentRead=viewModelScope.launch{
            val job=coroutineContext[kotlinx.coroutines.Job]!!
            val result=kotlinx.coroutines.runInterruptible(Dispatchers.IO){
                try {
                    val app=getApplication<Application>()
                    val source=c.sourceType()
                    if(source!=null){
                        when(val check=readSourcePreflight(app,uri,source,handle){job.ensureActive()}){
                            is id.lajur.mobile.PreflightResult.Accepted->base.copy(sourceFiles=c.sourceFiles+check.file)
                            is id.lajur.mobile.PreflightResult.Rejected->base.copy(sourceIssue=check.issue)
                        }
                    }else{
                        val resolver=app.contentResolver
                        val size=resolver.documentSize(uri,handle.signal)
                        job.ensureActive()
                        if(size!=null && size !in 0L..CSV_MAX_BYTES.toLong())throw java.io.IOException()
                        val stream=resolver.openInputStream(uri)?:throw java.io.IOException()
                        val text=handle.consume(stream){readCsv(it,size){job.ensureActive()}}
                        job.ensureActive()
                        when(request.panel){
                            Panel.CsvImport->{
                                val table=if(request.format==ImportFormat.Ofx)parseOfx(text)else parseCsv(text)
                                base.copy(csv=CsvWizard(CsvStage.Map,table,defaultCsvMap(table,request.book,c.general),format=table.format))
                            }
                            Panel.PortfolioImport->{
                                val table=parseCsv(text)
                                base.copy(portfolioImport=PortfolioImportWizard(CsvStage.Map,table,defaultPortfolioImportMap(table)))
                            }
                            Panel.RegisterImport->base.copy(register=request.book.reviewRegister(text,c.register.format,c.registerDateOrder))
                            else->failure(CsvIssue.File)
                        }
                    }
                }catch(e:UnsupportedOfx){
                    base.copy(csv=c.csv.copy(issue=CsvIssue.Format,ofxProblem=e.reason))
                }catch(e:Exception){
                    failure(if(e is java.io.IOException || e is SecurityException || e is InterruptedException ||
                        e is java.util.concurrent.CancellationException)
                        CsvIssue.File else CsvIssue.Format)
                }
            }
            if(ticket==generation && mutable.value===processing){
                documentRead=null
                openDocument=null
                documentTimer?.cancel()
                documentTimer=null
                mutable.value=result
            }
        }.also{work->
            // A cancelled job only finishes after the blocking operation exits.
            // Completion also covers cancellation before the worker starts.
            work.invokeOnCompletion{handle.workerFinished()}
        }
    }

    internal fun idleDocumentReaders()=documentSlots.availablePermits()==2

    fun mapStatementText(text:String){
        val c=mutable.value;val ledger=c.ledger?:return
        if(c.panel!=Panel.StatementImport||c.saving||text.isBlank()||text.length>STATEMENT_PASTE_LIMIT)return
        val ticket=generation
        mutable.value=c.copy(saving=true,sourceIssue=null)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{parseCsv(text)}}
            if(ticket!=generation||mutable.value.panel!=Panel.StatementImport)return@launch
            mutable.value=result.fold(onSuccess={table->c.copy(saving=false,panel=Panel.CsvImport,csvFromStatement=true,
                sourceFiles=emptyList(),sourceIssue=null,csv=CsvWizard(CsvStage.Map,table,defaultCsvMap(table,ledger,c.general),format=table.format))},
                onFailure={c.copy(saving=false,sourceIssue=id.lajur.mobile.PreflightIssue.Header)})
        }
    }
    fun reviewCsv(){
        val current=mutable.value
        val ledger=current.ledger?:return;val t=current.csv.table?:return;val map=current.csv.mapping?:return
        if(current.panel!=Panel.CsvImport||current.csv.stage!=CsvStage.Map||current.saving||!map.valid(t,ledger))return
        val ticket=generation
        mutable.value=current.copy(saving=true,csv=current.csv.copy(issue=null))
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.previewCsv(t,map)}}
            if(generation!=ticket||mutable.value.panel!=Panel.CsvImport)return@launch
            mutable.value=result.fold(onSuccess={preview->current.copy(saving=false,csv=current.csv.copy(stage=CsvStage.Review,
                preview=preview,selected=preview.recommended,issue=null))},
                onFailure={current.copy(saving=false,csv=current.csv.copy(issue=CsvIssue.Mapping))})
        }
    }
    fun commitCsv(consent:CsvConsent?=null){
        if (mutable.value.betaLimit() != null) return
        val current=mutable.value
        val ledger=current.ledger?:return;val t=current.csv.table?:return;val map=current.csv.mapping?:return
        if(current.panel!=Panel.CsvImport||current.csv.stage!=CsvStage.Review||current.saving||current.csv.selected.isEmpty())return
        val wizard=current.csv
        val preview=wizard.preview?:return
        if(consent!==wizard.consent)return
        if(consent!=null && !consent.matches(ledger,wizard)){
            mutable.value=current.copy(csv=wizard.copy(consent=null,issue=CsvIssue.Commit))
            return
        }
        if(consent==null && preview.rows.any{it.duplicate && it.index in wizard.selected}){
            mutable.value=current.copy(csv=wizard.copy(issue=null,
                consent=CsvConsent(ledger,t,map,preview,wizard.selected.toSet())))
            return
        }
        val ticket=generation
        val batchId=java.util.UUID.randomUUID().toString()
        mutable.value=current.copy(saving=true,csv=current.csv.copy(issue=null))
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{ledger.importCsv(t,map,current.csv.selected,batchId,consent,preview)}}
            if(generation!=ticket||mutable.value.panel!=Panel.CsvImport)return@launch
            mutable.value=result.fold(onSuccess={(next,batch)->current.copy(ledger=next,saving=false,undoLedger=ledger,correctionUndoAccountId=null,
                saved=true,csv=current.csv.copy(consent=null,stage=CsvStage.Done,table=null,mapping=null,preview=null,selected=emptySet(),result=batch,issue=null))},
                onFailure={current.copy(saving=false,csv=current.csv.copy(consent=null,issue=CsvIssue.Commit))})
        }
    }

    fun prepareExport(spec:ExportSpec):Boolean{
        val current=mutable.value
        val ledger=current.ledger?:return false
        if(current.panel!=Panel.DataExportConfigure||current.saving||!spec.valid(ledger))return false
        if(current.journalExport != (spec.journal != null))return false
        if(current.journalExport && spec.journal != current.journalQuery(ledger))return false
        val request=ExportRequest(ledger,spec)
        mutable.value=current.copy(saving=true,exportRequest=request,exportStatus=null,lastExportSpec=request.spec)
        return true
    }
    fun failExport(request:ExportRequest){
        val current=mutable.value
        if(current.panel==Panel.DataExportConfigure && current.exportRequest===request)
            mutable.value=current.copy(saving=false,exportRequest=null,exportStatus=ExportStatus.Failed)
    }
    fun completeExport(request:ExportRequest,uri:android.net.Uri?){
        val current=mutable.value
        if(current.panel!=Panel.DataExportConfigure || !current.saving || current.exportRequest!==request)return
        if(uri==null){
            mutable.value=current.copy(exportRequest=null,saving=false,exportStatus=ExportStatus.Cancelled)
            return
        }
        val spec=request.spec
        val ledger=request.book
        if(!uri.documentUri() || current.ledger!==ledger ||
            current.journalExport!=(spec.journal!=null) || (spec.journal!=null && spec.journal!=current.journalQuery(ledger))){
            failExport(request)
            return
        }
        // Consume exactly once before dispatch, including on a slow provider.
        mutable.value=current.copy(exportRequest=null)
        val ticket=generation
        viewModelScope.launch{
            val status=withContext(Dispatchers.IO){
                try{
                    val bundle=ledger.exportBundle(spec)
                    val resolver=getApplication<Application>().contentResolver
                    verifiedExport(bundle,spec.format,{resolver.openOutputStream(uri,"wt")},{resolver.openInputStream(uri)})
                }catch(e:Exception){
                    if(e is java.util.concurrent.CancellationException)throw e
                    ExportStatus.Failed
                }
            }
            if(generation!=ticket || mutable.value.panel!=Panel.DataExportConfigure || mutable.value.ledger!==ledger)return@launch
            mutable.value=mutable.value.copy(saving=false,exportRequest=null,exportStatus=status)
        }
    }

    fun applyVehicle(change:VehicleChange, initialValue:Long?=null, initialPhoto:android.graphics.Bitmap?=null, replacePhoto:Boolean=false,
                     onAdjusted: ((GarageUndo) -> Unit)? = null){
        val current=mutable.value
        val ledger=current.ledger?:return
        if(current.saving||current.draft!=null)return
        val expected=when(change){
            is VehicleChange.Save->if(change.create)Panel.VehicleCreate else Panel.VehicleEdit
            is VehicleChange.Override->Panel.VehicleOverride
            is VehicleChange.Delete->Panel.VehicleDelete
        }
        if(current.panel!=expected||(expected!=Panel.VehicleCreate&&current.selectedVehicleId!=change.id))return
        val ticket=generation
        mutable.value=current.copy(saving=true,vehicleIssue=null)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{
                val next=ledger.changeVehicle(change)
                if(change is VehicleChange.Save && change.create && initialValue!=null)
                    next.changeVehicle(VehicleChange.Override(change.id,initialValue,java.util.UUID.randomUUID().toString()))
                else next
            }}
            if(generation!=ticket||mutable.value.panel!=expected)return@launch
            mutable.value=result.fold(onSuccess={next->
                val deleted=change is VehicleChange.Delete
                if(next!==ledger && (change is VehicleChange.Override || deleted))
                    onAdjusted?.invoke(GarageUndo(ledger,next,change.id,garageMedia.photos[change.id],garageMedia.tones[change.id]))
                if(change is VehicleChange.Save && (change.create || replacePhoto)){
                    if(initialPhoto!=null)garageMedia.photos[change.id]=initialPhoto else garageMedia.photos.remove(change.id)
                }
                if(deleted){garageMedia.photos.remove(change.id);garageMedia.tones.remove(change.id)}
                val group=current.groupReturnId?.takeIf{deleted&&next.accountGroup(it)!=null}
                current.copy(ledger=next,panel=if(deleted){if(group==null)Panel.Inventory else Panel.AccountGroupDetail}else Panel.VehicleDetail,
                    selectedVehicleId=change.id.takeUnless{deleted},selectedAccountGroupId=group?:current.selectedAccountGroupId,
                    groupReturnId=if(deleted)null else current.groupReturnId,saving=false,vehicleIssue=null,
                    undoLedger=null,correctionUndoAccountId=null,saved=false)
            },onFailure={current.copy(saving=false,vehicleIssue=(it as? VehicleFailure)?.issue?:VehicleIssue.Invalid)})
        }
    }

    fun applyLoan(change:LoanChange,expectedBook:Ledger?=null){
        val current=mutable.value
        if(change is LoanChange.Plan && (current.ledger!==expectedBook || !current.sectionReady()))return
        val ledger=current.ledger?:return
        if(current.saving||current.draft!=null)return
        val expected=when(change){
            is LoanChange.Save->if(change.create)Panel.LoanCreate else Panel.LoanEdit
            is LoanChange.Pay->Panel.LoanPay
            is LoanChange.DeletePayment->Panel.LoanPaymentDelete
            is LoanChange.Correct->Panel.LoanCorrect
            is LoanChange.Archive,is LoanChange.Plan->Panel.LoanDetail
            is LoanChange.Delete->Panel.LoanDelete
            is LoanChange.Note->Panel.LoanNote
            is LoanChange.Link->Panel.LoanLink
            is LoanChange.Unlink->Panel.LoanUnlink
        }
        if(current.panel!=expected||(expected!=Panel.LoanCreate&&current.selectedLoanId!=change.id))return
        if(change is LoanChange.Pay&&change.editingId!=current.selectedLoanPaymentId)return
        if(change is LoanChange.DeletePayment&&change.paymentId!=current.selectedLoanPaymentId)return
        if(change is LoanChange.Unlink&&change.paymentId!=current.selectedLoanPaymentId)return
        val ticket=generation
        mutable.value=current.copy(saving=true,loanIssue=null)
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default){runCatching{ledger.changeLoan(change)}}
            if(generation!=ticket||mutable.value.panel!=expected)return@launch
            mutable.value=result.fold(onSuccess={next->
                val deleted=change is LoanChange.Delete
                val returnGroup=current.groupReturnId?.takeIf{deleted&&next.accountGroup(it)!=null}
                current.copy(ledger=next,panel=if(deleted){if(returnGroup==null)Panel.Loans else Panel.AccountGroupDetail}else Panel.LoanDetail,
                    selectedAccountGroupId=returnGroup?:current.selectedAccountGroupId,groupReturnId=if(deleted)null else current.groupReturnId,
                    selectedLoanId=change.id.takeUnless{deleted},selectedLoanPaymentId=null,principalDraft=null,saving=false,loanIssue=null,
                    undoLedger=null,correctionUndoAccountId=null,saved=false)
            },onFailure={current.copy(saving=false,loanIssue=(it as? LoanFailure)?.issue?:LoanIssue.Invalid)})
        }
    }

    fun applyBudget(change:BudgetChange, expectedBook:Ledger?=null){
        val current=mutable.value
        val ledger=current.ledger?:return
        if(current.saving||current.draft!=null)return
        if(current.clockConflict || current.identityLab!=null || (expectedBook!=null && ledger!==expectedBook))return
        if (current.startedEmpty && ledger.catalog.budget?.start?.isAfter(ledger.asOf)==true) return
        val expected=when(change){
            is BudgetChange.Layout->{
                if(expectedBook==null || current.historyPlanId!=null || !current.sectionReady())return
                Panel.Budget
            }
            is BudgetChange.NextMonth->{
                if (!current.startedEmpty || expectedBook==null) return
                Panel.Budget
            }
            is BudgetChange.Rename->Panel.BudgetRename
            is BudgetChange.SaveLine->if(change.create)Panel.BudgetLineCreate else Panel.BudgetLineEdit
            is BudgetChange.Assign->Panel.BudgetAssign
            is BudgetChange.DeleteLine->Panel.BudgetLineDelete
        }
        val lineId=when(change){
            is BudgetChange.SaveLine->change.id
            is BudgetChange.Assign->change.id
            is BudgetChange.DeleteLine->change.id
            is BudgetChange.Rename, is BudgetChange.NextMonth, is BudgetChange.Layout->null
        }
        // A cancelled allocation and the next editor can share the very same ledger.
        // Require the live editor ID as well as the period and source book.
        if(current.panel!=expected || (lineId!=null && current.selectedBudgetLineId!=lineId))return
        val ticket=generation
        mutable.value=current.copy(saving=true,budgetIssue=null)
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default){runCatching{ledger.changeBudget(change)}}
            if(generation!=ticket||mutable.value.panel!=expected)return@launch
            mutable.value=result.fold(onSuccess={next->
                val list=change is BudgetChange.Layout||change is BudgetChange.DeleteLine||change is BudgetChange.Rename||change is BudgetChange.NextMonth
                current.copy(ledger=next,panel=if(list)Panel.Budget else Panel.BudgetLineDetail,
                    selectedBudgetLineId=if(list)null else lineId,saving=false,budgetIssue=null,
                    undoLedger=null,correctionUndoAccountId=null,saved=false)
            },onFailure={current.copy(saving=false,budgetIssue=(it as? BudgetFailure)?.issue?:BudgetIssue.Invalid)})
        }
    }

    fun confirmPayments(expected:Ledger,choices:List<BillChange.Match>){
        val current=mutable.value
        if(!current.sectionReady() || current.panel!=Panel.Bills || current.ledger!==expected)return
        val ticket=generation
        val reviewed=choices.toList()
        mutable.value=current.copy(saving=true,billIssue=null)
        viewModelScope.launch{
            val result=withContext(Dispatchers.Default){runCatching{expected.matchPayments(reviewed)}}
            if(ticket!=generation || mutable.value.panel!=Panel.Bills || mutable.value.ledger!==expected)return@launch
            mutable.value=result.fold(onSuccess={next->
                current.copy(ledger=next,saving=false,billIssue=null,undoLedger=null,correctionUndoAccountId=null,saved=false)
            },onFailure={current.copy(saving=false,billIssue=BillIssue.Record)})
        }
    }

    fun applyBill(change:BillChange,expectedBook:Ledger) {
        val current=mutable.value
        if(current.ledger!==expectedBook || !current.sectionReady())return
        val ledger=current.ledger?:return
        if(current.saving||current.draft!=null)return
        val expected=when(change){
            is BillChange.Match, is BillChange.Reopen, is BillChange.Unlink, is BillChange.Reverse->Panel.BillDetail
            is BillChange.Save->if(change.create)Panel.BillCreate else Panel.BillEdit
            is BillChange.Toggle,is BillChange.Postpone,is BillChange.Stop->Panel.BillDetail
            is BillChange.Pay->Panel.BillPay
            is BillChange.Skip->Panel.BillSkip
            is BillChange.Delete->Panel.BillDelete
        }
        if(current.panel!=expected||(expected!=Panel.BillCreate&&current.selectedBillId!=change.id))return
        val ticket=generation
        mutable.value=current.copy(saving=true,billIssue=null)
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default){runCatching{ledger.changeBill(change)}}
            if(generation!=ticket||mutable.value.panel!=current.panel)return@launch
            mutable.value=result.fold(onSuccess={next->
                current.copy(ledger=next,panel=if(change is BillChange.Delete)Panel.Bills else Panel.BillDetail,
                    selectedBillId=if(change is BillChange.Delete)null else change.id,billIssue=null,saving=false,
                    undoLedger=null,correctionUndoAccountId=null,saved=false)
            },onFailure={current.copy(saving=false,billIssue=(it as? BillFailure)?.issue?:BillIssue.Invalid)})
        }
    }

    fun applyTrash(change:TrashChange,expectedBook:Ledger) {
        val current=mutable.value
        val ledger=current.ledger?:return
        // A delayed confirmation must never affect another revision of the book.
        if(expectedBook!==ledger || !current.sectionReady())return
        val expected=when(change.action){
            TrashAction.RestoreSelected,TrashAction.PurgeSelected->Panel.Trash
            TrashAction.Restore->Panel.TrashDetail
            TrashAction.Purge->Panel.TrashPurge
            TrashAction.RestoreAll->Panel.TrashRestoreAll
            TrashAction.PurgeAll->Panel.TrashPurgeAll
        }
        if(current.panel!=expected|| (change.id!=null&&change.id!=current.selectedTrashId))return
        val ticket=generation
        mutable.value=current.copy(saving=true,trashFailed=false)
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default){runCatching{ledger.changeTrash(change)}}
            if(generation!=ticket||mutable.value.panel!=current.panel||mutable.value.ledger!==ledger)return@launch
            mutable.value=result.fold(onSuccess={next->
                current.copy(ledger=next,panel=Panel.Trash,selectedTrashId=null,saving=false,trashFailed=false,
                    saved=false,undoLedger=null,correctionUndoAccountId=null)
            },onFailure={current.copy(saving=false,trashFailed=true)})
        }
    }

    fun applyTracker(change:TrackerChange,expectedBook:Ledger?=null) {
        val current=mutable.value
        if((change is TrackerChange.Lines || change is TrackerChange.AllowAgain || change is TrackerChange.DismissArchive)
            && (current.ledger!==expectedBook || !current.sectionReady()))return
        val ledger=current.ledger ?: return
        if(current.saving||current.draft!=null)return
        val expected=when(change){
            is TrackerChange.Lines, is TrackerChange.AllowAgain, is TrackerChange.DismissArchive -> Panel.TrackerDetail
            is TrackerChange.Save -> if(change.create)Panel.TrackerCreate else Panel.TrackerEdit
            is TrackerChange.Status, is TrackerChange.Duplicate -> Panel.TrackerDetail
            is TrackerChange.Link -> Panel.TrackerLink
            is TrackerChange.Unlink -> Panel.TrackerUnlink
            is TrackerChange.Delete -> Panel.TrackerDelete
        }
        if(current.panel!=expected||(expected!=Panel.TrackerCreate&&current.selectedEntityId!=change.id))return
        if(change is TrackerChange.Unlink&&change.rows!=setOf(current.selectedTrackerRow))return
        val ticket=generation
        mutable.value=current.copy(saving=true,trackerIssue=null)
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default){runCatching{ledger.changeTracker(change)}}
            if(generation!=ticket||mutable.value.panel!=current.panel)return@launch
            mutable.value=result.fold(onSuccess={next->
                // A prior transaction snapshot could resurrect a removed tracker
                // membership. Clear it explicitly rather than reverting new metadata.
                current.copy(ledger=next,undoLedger=null,saved=false,correctionUndoAccountId=null,saving=false,
                    trackerIssue=null,selectedTrackerRow=null,
                    panel=if(change is TrackerChange.Delete)Panel.Trackers else Panel.TrackerDetail,
                    selectedEntityId=when(change){is TrackerChange.Delete->null;is TrackerChange.Duplicate->change.copyId;else->change.id})
            },onFailure={current.copy(saving=false,trackerIssue=(it as? TrackerFailure)?.issue ?: TrackerIssue.Invalid)})
        }
    }

    fun applyGoal(change:GoalChange,expectedBook:Ledger?=null) {
        val current=mutable.value
        if((change is GoalChange.Monthly) && (current.ledger!==expectedBook || !current.sectionReady()))return
        val ledger=current.ledger ?: return
        if(current.saving||current.draft!=null)return
        val expected=when(change){
            is GoalChange.Monthly -> Panel.GoalDetail
            is GoalChange.Save -> if(change.create)Panel.GoalCreate else Panel.GoalEdit
            is GoalChange.Status -> Panel.GoalDetail
            is GoalChange.Delete -> Panel.GoalDelete
        }
        if(current.panel!=expected||(expected!=Panel.GoalCreate&&current.selectedEntityId!=change.id))return
        val ticket=generation
        mutable.value=current.copy(saving=true,goalIssue=null)
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default){runCatching{ledger.changeGoal(change) to current.undoLedger?.changeGoal(change)}}
            if(generation!=ticket||mutable.value.panel!=current.panel)return@launch
            mutable.value=result.fold(onSuccess={ (next,undo)->
                current.copy(ledger=next,undoLedger=undo,saving=false,goalIssue=null,
                    panel=if(change is GoalChange.Delete)Panel.Goals else Panel.GoalDetail,
                    selectedEntityId=if(change is GoalChange.Delete)null else change.id)
            },onFailure={current.copy(saving=false,goalIssue=(it as? GoalFailure)?.issue ?: GoalIssue.Invalid)})
        }
    }

    fun applyCategory(change: CategoryChange) {
        val current=mutable.value
        val ledger=current.ledger ?: return
        if(current.saving) return
        val expected=when(change) {
            is CategoryChange.Save -> if(change.create) Panel.CategoryCreate else Panel.CategoryEdit
            is CategoryChange.Delete -> Panel.CategoryDelete
        }
        val inline=current.categoryOrigin==Panel.Category
        if(current.panel!=expected || (current.draft!=null && (!inline || expected!=Panel.CategoryCreate))) return
        if(expected!=Panel.CategoryCreate && current.selectedEntityId!=change.id) return
        val ticket=generation
        mutable.value=current.copy(saving=true,categoryIssue=null)
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default) {
                runCatching { ledger.changeCategory(change) to current.undoLedger?.changeCategory(change) }
            }
            if(generation!=ticket || mutable.value.panel!=current.panel) return@launch
            mutable.value=result.fold(onSuccess={ (next,undo)->
                val base=current.copy(ledger=next,undoLedger=undo,saving=false,categoryIssue=null,categoryOrigin=null,categoryParentId=null)
                when(change) {
                    is CategoryChange.Save -> if(inline) base.copy(panel=Panel.Editor,
                        draft=base.draft?.chooseCategory(next.categories.single{it.id==change.id})?.copy(categoryUserTouched=true))
                    else base.copy(panel=Panel.CategoryDetail,selectedEntityId=change.id)
                    is CategoryChange.Delete -> base.copy(panel=Panel.Categories,selectedEntityId=null,
                        filters=if(base.filters.categoryId==change.id)base.filters.copy(categoryId=change.replacementId)else base.filters)
                }
            },onFailure={current.copy(saving=false,categoryIssue=(it as? CategoryFailure)?.issue ?: CategoryIssue.Invalid)})
        }
    }

    fun applyGroup(change: GroupChange) {
        val current=mutable.value
        val ledger=current.ledger ?: return
        if(current.saving || current.draft!=null) return
        val expected=when(change) {
            is GroupChange.Create -> Panel.GroupCreate
            is GroupChange.Edit -> Panel.GroupEdit
            is GroupChange.Add -> Panel.GroupAdd
            is GroupChange.Remove -> Panel.GroupRemove
            is GroupChange.Delete -> Panel.GroupDelete
        }
        if(current.panel!=expected || (change !is GroupChange.Create && current.selectedGroupId!=change.id)) return
        if(change is GroupChange.Remove && change.members!=setOf(current.selectedGroupMemberId)) return
        val ticket=generation
        mutable.value=current.copy(saving=true,groupIssue=null)
        viewModelScope.launch {
            val result=withContext(Dispatchers.Default) { runCatching { ledger.changeGroup(change) } }
            if(generation!=ticket || mutable.value.panel!=current.panel) return@launch
            mutable.value=result.fold(onSuccess={next->
                val remains=next.catalog.groups.any{it.id==change.id}
                // A snapshot from before a group mutation could undo unrelated membership
                // metadata or refer to a row that did not exist then. Invalidate it explicitly.
                current.copy(ledger=next,panel=if(remains) Panel.GroupDetail else Panel.Groups,
                    selectedGroupId=change.id.takeIf{remains},selectedGroupMemberId=null,
                    groupIssue=null,saving=false,undoLedger=null,correctionUndoAccountId=null,saved=false)
            },onFailure={current.copy(saving=false,groupIssue=(it as? GroupFailure)?.issue ?: GroupIssue.Invalid)})
        }
    }
    fun openEditor() = update {
        if (panel != null || ledger == null) return@update this
        val live = atLocalTime(java.time.LocalDateTime.now())
        if (live.clockConflict) return@update live
        val new = general.draft(requireNotNull(live.ledger))
        live.copy(panel = Panel.Editor, draft = new, original = new, saved = false, saveFailed = false, createMore = false, appliedTemplateId=null)
    }
    fun saveRefund(expected: Ledger, receiptId: String, previous: RefundShare?, next: RefundShare?) {
        val current = mutable.value
        if (current.saving || current.panel != Panel.Receipt || current.ledger !== expected ||
            current.receipt?.id != receiptId) return
        val link = previous ?: next ?: return
        if (receiptId != link.original && receiptId != link.refund) return
        val ticket = generation
        mutable.value = current.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching { expected.replaceRefund(previous, next) }
            }
            val live = mutable.value
            if (ticket != generation || live.panel != Panel.Receipt || live.receipt?.id != receiptId ||
                live.ledger !== expected) return@launch
            mutable.value = result.fold(
                onSuccess = { current.copy(ledger = it, undoLedger = expected, correctionUndoAccountId = null,
                    saving = false, saved = true, saveFailed = false) },
                onFailure = { current.copy(saving = false, saveFailed = true) }
            )
        }
    }

    fun editReceipt() = update {
        if (panel != Panel.Receipt || ledger == null || receipt == null || ledger.refundIndex.linked(receipt.id) || receipt.balanceAdjustment || receipt.outsideWallet || ledger.isLinkedLoanPayment(receipt) || ledger.paymentLoan(receipt)?.archived==true) return@update this
        val new = ledger.edit(receipt)
        copy(panel = Panel.Editor, draft = new, original = new, saveFailed = false, createMore = false, appliedTemplateId=null)
    }
    fun duplicateReceipt() = update { requestDuplicate() }
    fun commitJournalBatch(expected: Ledger, change: JournalChange) {
        val current = mutable.value
        if (current.saving || current.tab != Tab.Journal || current.panel != Panel.Batch || current.ledger !== expected) return
        val ticket = generation
        mutable.value = current.copy(saving=true,saveFailed=false)
        viewModelScope.launch {
            val next = withContext(Dispatchers.Default) {
                runCatching {
                    val visible = expected.journalResult(current.journalQuery(expected))
                    require(change.ids.all { it in visible.contributions })
                    expected.applyJournalChange(change)
                }.getOrNull()
            }
            if (ticket != generation || mutable.value.ledger !== expected) return@launch
            mutable.value = if (next == null) current.copy(saveFailed=true) else current.copy(
                ledger=next, panel=null, undoLedger=expected, correctionUndoAccountId=null, saved=true, saveFailed=false)
        }
    }

    fun deleteReceipt() {
        val current = mutable.value
        val id = current.receipt?.id ?: return
        val ledger = current.ledger ?: return
        if (current.panel != Panel.Delete || current.saving) return
        val ticket = generation
        mutable.value = current.copy(saving = true)
        viewModelScope.launch {
            val next = withContext(Dispatchers.Default) { runCatching { ledger.trash(id) }.getOrNull() }
            if (generation != ticket || mutable.value.receipt?.id != id) return@launch
            mutable.value = if (next == null) current.copy(saveFailed = true) else current.copy(
                ledger = next, undoLedger = ledger, correctionUndoAccountId = null, panel = null, receipt = null, receiptOrigin = null,
                tab = Tab.Journal, offset = 0, saved = true, saveFailed = false)
        }
    }
    fun undo() = update {
        val previous = undoLedger ?: return@update this
        if (panel != null) this else copy(ledger = previous, undoLedger = null, correctionUndoAccountId = null, saved = false)
    }
    fun save() = submitEntry(null)
    fun confirmSimilar(review: SimilarEntry) = submitEntry(review)

    private fun submitEntry(review: SimilarEntry?) {
        val current = mutable.value
        val draft = current.draft ?: return
        if (current.panel != Panel.Editor || current.saving) return
        val ledger = current.ledger ?: return
        // A stale click on Save cannot act as consent. Bind the second
        // action to this exact review instance and unchanged draft.
        if (current.similar !== review || (review != null && review.draft !== draft)) return
        if (!ledger.accepts(draft)) return
        // Decide on a review before publishing a saving state or starting
        // any write. Only the immutable candidate from this ledger can pass.
        val matches = ledger.similarEntries(draft)
        val candidate = matches.firstOrNull()
        if (candidate != null && (review == null || !review.covers(matches))) {
            mutable.value = current.copy(similar = SimilarEntry(draft, candidate, matches), saveFailed = false)
            return
        }
        if (review != null && candidate == null) {
            mutable.value = current.copy(similar = null)
            return
        }
        val ticket = generation
        mutable.value = current.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            val next = withContext(Dispatchers.Default) { runCatching { ledger.simulate(draft) }.getOrNull() }
            val live = mutable.value
            if (generation != ticket || live.panel != Panel.Editor || !live.saving ||
                live.ledger !== ledger || live.draft !== draft) return@launch
            // Replaying a used key is a no-op in Ledger. Keep the draft visible
            // instead of acknowledging a write that did not happen.
            mutable.value = if (next == null || next === ledger)
                current.copy(saved = false, saveFailed = true, similar = null)
            else {
                val base = current.copy(ledger = next, similar = null, undoLedger = ledger, correctionUndoAccountId = null, panel = null,
                    entryOrigin = null, directoryReturn = null, accountGoalId = null,
                    draft = null, original = null, receipt = null, receiptOrigin = null, saved = true, appliedTemplateId=null,
                    tab = Tab.Journal, offset = 0, filter = "", filters = JournalFilter(), saveFailed = false)
                if (current.createMore && draft.editingId == null) {
                    val fresh = next.createMore(draft)
                    base.copy(panel = Panel.Editor, draft = fresh, original = fresh)
                } else base.copy(panel = Panel.Planned.takeIf { draft.isPlanned }, createMore = false)
            }
        }
    }
}
