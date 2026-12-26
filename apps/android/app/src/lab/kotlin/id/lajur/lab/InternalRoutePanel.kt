package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import id.lajur.mobile.*

// Allow navigation only from the workspace, directory or explicit path tester.
// Resolve against the current book. Never retain the path or the record itself.
internal fun Session.openInternalPath(path:String,expected:Ledger?=ledger):Session {
    if(ledger==null && !isPlainInternalPath(path))return this
    return openResolved(resolveCompatibilityPath(path),expected)
}

internal fun Session.openResolved(requested:CompatibilityRoute,expected:Ledger?,
                                  profile:RouteProfile?=null):Session {
    if(expected!==ledger || documentBusy || saving || failed || clockConflict || creationFailed ||
        draft!=null || identityLab!=null || readingImport!=null || importRequest!=null ||
        exportRequest!=null || panel!=null && panel!=Panel.RouteCheck && panel!=Panel.Directory)return this
    val book=ledger
    if(book==null){
        if(!firstRun || panel!=null)return this
        if(requested==CompatibilityRoute.Unknown)
            return copy(identityLab=IdentityFlow().navigate(IdentityPage.NotFound),identityReturn=null,identityEnglish=null)
        val screen=requested.forIdentity(IdentityAccess.Guest)
        return copy(identityReturn=null,identityEnglish=null,identityLab=IdentityFlow().navigate((screen as? CompatibilityRoute.Screen)?.page?.identity() ?: IdentityPage.SignIn))
    }
    if(firstRun)return this
    // A checked sample route can narrow what this exercise renders. Neither
    // the plain path checker nor this optional simulation authorizes a user.
    val destination=profile?.destination(requested) ?: requested
    val flow=when {
        profile==RouteProfile.Currency && destination==CompatibilityRoute.Screen(InternalPage.Welcome) ->
            IdentityFlow(access=IdentityAccess.NeedsCurrency)
        else -> IdentityFlow()
    }
    // A local book is not an online login. Explicit identity screens use
    // a fresh simulation, never a valid reset or a server session.
    val identity=(destination as? CompatibilityRoute.Screen)?.page?.identity()
    if(identity!=null || destination==CompatibilityRoute.SignIn)
        return copy(panel=null,identityLab=flow.navigate(identity ?: IdentityPage.SignIn),directoryReturn=null,
            identityReturn=panel,identityEnglish=null,sectionTrail=emptyList(),sectionKeyboardFocus=null)
    val base=copy(panel=null,feature=null,settingsIndex=false,settingsPreview=null,notFoundFromCheck=false,missingRoute=null,directoryReturn=null,
        sectionTrail=emptyList(),sectionKeyboardFocus=null,identityReturn=null,identityEnglish=null,
        receipt=null,receiptOrigin=null,selectedEntityId=null,selectedAccountId=null,accountGoalId=null,
        selectedVehicleId=null,selectedLoanId=null,selectedLoanPaymentId=null,groupReturnId=null,
        selectedBillId=null,selectedBudgetLineId=null,historyPlanId=null,selectedTrackerRow=null,
        portfolioId=null,portfolioEventId=null,ventureDealId=null,ventureEventId=null,
        aiReturnToCategorization=false,pickingHistory=false,autoAppliedBook=null,autoDraft=null,autoOriginal=null,autoId=null,autoPreview=null,
        autoSelected=emptySet(),autoResult=null,autoError=false,saveFailed=false,billIssue=null,
        goalIssue=null,trackerIssue=null,loanIssue=null,vehicleIssue=null,portfolioError=false,
        ventureError=false,budgetIssue=null,bankConnectionId=null)
    fun missing()=base.copy(panel=Panel.NotFound,notFoundFromCheck=panel==Panel.RouteCheck,
        missingRoute=MissingDestination(panel,requested.missingHint()))
    return with(base){
        when(val route=destination.forIdentity(IdentityAccess.Ready,canSeeBilling=true)){
            CompatibilityRoute.Dashboard->copy(tab=Tab.Dashboard)
            CompatibilityRoute.Accounts->copy(tab=Tab.Accounts)
            CompatibilityRoute.Bills->copy(panel=Panel.Bills)
            is CompatibilityRoute.Bill->if(book.bills.singleOrNull{it.id==route.id}!=null)
                copy(panel=Panel.BillDetail,selectedBillId=route.id)else missing()
            is CompatibilityRoute.BankConnection->{
                if (freeBeta) return copy(panel = Panel.BankConnections, bankConnection = null, bankConnectionId = null)
                val connection=bankConnection?:sampleBank(book)
                if(connection.id==route.id && !connection.disconnected)
                    copy(panel=Panel.BankConnectionDetail,bankConnection=connection,bankConnectionId=route.id)else missing()
            }
            CompatibilityRoute.AiModels->copy(panel=Panel.AiModels)
            CompatibilityRoute.AiFeatures->copy(panel=Panel.AiFeatures)
            CompatibilityRoute.ConnectedApps->copy(panel=Panel.AiConnectedApps)
            CompatibilityRoute.AiCategorization->copy(panel=Panel.AiCategorization)
            CompatibilityRoute.Billing->copy(panel=Panel.Billing)
            CompatibilityRoute.Statement->copy(panel=Panel.StatementImport,sourceFiles=emptyList(),sourceIssue=null)
            CompatibilityRoute.Money->copy(panel=Panel.MoneyImport,sourceFiles=emptyList(),sourceIssue=null)
            CompatibilityRoute.Admin->copy(panel=Panel.Administration)
            is CompatibilityRoute.Screen->if(route.page==InternalPage.Directory)
                openPage(route.page).copy(settingsPreview=profile?.takeIf{it==RouteProfile.Admin || it==RouteProfile.Billing})
                else openPage(route.page)
            is CompatibilityRoute.Record->openRecord(book,route.type,route.id)?:missing()
            CompatibilityRoute.SignIn,CompatibilityRoute.Unknown->missing()
        }
    }
}

private fun InternalPage.identity()=when(this){
    InternalPage.SignUp->IdentityPage.SignUp
    InternalPage.Verify->IdentityPage.Verify
    InternalPage.Forgot->IdentityPage.Forgot
    InternalPage.Reset->IdentityPage.Reset
    InternalPage.Welcome->IdentityPage.Welcome
    else->null
}

private fun Session.openPage(page:InternalPage):Session=when(page){
    InternalPage.Inventory->copy(panel=Panel.Inventory)
    InternalPage.Loans->copy(panel=Panel.Loans)
    InternalPage.Investments->copy(panel=Panel.Investments)
    InternalPage.Venture->copy(panel=Panel.Venture)
    InternalPage.VenturePlatforms->copy(panel=Panel.VenturePlatforms)
    InternalPage.Analysis->copy(tab=Tab.Analysis)
    InternalPage.Trends->copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Trends)
    InternalPage.CashFlow->copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.CashFlow)
    InternalPage.NetWorth->copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.NetWorth)
    InternalPage.Fire->copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Fire)
    InternalPage.Drivers->copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Drivers)
    InternalPage.Contributions->copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Contributions)
    InternalPage.Pivot->copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.Pivot)
    InternalPage.InvestmentCalculator->copy(tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.InvestmentCalculator)
    InternalPage.Budget->copy(panel=Panel.Budget)
    InternalPage.Trackers->copy(panel=Panel.Trackers)
    InternalPage.Goals->copy(panel=Panel.Goals)
    InternalPage.Journal->openJournal(JournalFilter())
    InternalPage.Trash->copy(panel=Panel.Trash,selectedTrashId=null,trashFailed=false)
    InternalPage.Groups->copy(panel=Panel.Groups)
    InternalPage.Optimizations->copy(panel=Panel.Optimizations,optimizeSelection=emptySet(),
        optimizeKeep=null,optimizeMerge=false,optimizeEvent=null,optimizeQuery="",optimizeTab=0,optimizeScan=null,optimizeError=false)
    InternalPage.TransferScan->copy(panel=Panel.TransferScan,optimizeSelection=emptySet(),
        optimizeKeep=null,optimizeMerge=false,optimizeEvent=null,optimizeQuery="",optimizeTab=0,optimizeScan=null,optimizeError=false)
    InternalPage.Reconciliation->copy(panel=Panel.Reconciliation,optimizeSelection=emptySet(),
        optimizeKeep=null,optimizeMerge=false,optimizeEvent=null,optimizeQuery="",optimizeTab=0,optimizeScan=null,optimizeError=false)
    InternalPage.Automations->copy(panel=Panel.Automations)
    InternalPage.NewAutomation->editAutomation(AutoRule(java.util.UUID.randomUUID().toString()))
    InternalPage.Directory->copy(panel=Panel.Directory,settingsIndex=true)
    InternalPage.Categories->copy(panel=Panel.Categories)
    InternalPage.TagDirectory->copy(panel=Panel.TagDirectory)
    InternalPage.PayeeDirectory->copy(panel=Panel.PayeeDirectory)
    InternalPage.PayeeSettings->copy(panel=Panel.PayeeSettings,payeeSettingsError=false)
    InternalPage.Currencies->copy(panel=Panel.Currencies)
    InternalPage.AccountGroups->copy(panel=Panel.AccountGroups)
    InternalPage.DataImport->copy(panel=Panel.DataImport)
    InternalPage.DataExport->copy(panel=Panel.DataExport,exportStatus=null,lastExportSpec=null)
    InternalPage.DataExportConfigure->copy(panel=Panel.DataExportConfigure,journalExport=false,exportStatus=null,lastExportSpec=null)
    InternalPage.Csv->copy(panel=Panel.CsvImport,csv=CsvWizard(format=ImportFormat.Csv),csvFromStatement=false)
    InternalPage.Ynab->copy(panel=Panel.RegisterImport,register=RegisterWizard(RegisterFormat.Ynab),registerConsent=null)
    InternalPage.Wallet->copy(panel=Panel.RegisterImport,register=RegisterWizard(RegisterFormat.Wallet),registerConsent=null)
    InternalPage.Ofx->copy(panel=Panel.CsvImport,csv=CsvWizard(format=ImportFormat.Ofx),csvFromStatement=false)
    InternalPage.CsvHistory->copy(panel=Panel.CsvHistory,selectedCsvBatchId=null,csvHistoryError=false)
    InternalPage.Appearance->copy(panel=Panel.Appearance)
    InternalPage.Language->copy(panel=Panel.Language)
    InternalPage.General->copy(panel=Panel.General)
    InternalPage.SecurityMethods->copy(panel=Panel.SecurityMethods)
    InternalPage.SecuritySessions->copy(panel=Panel.SecuritySessions)
    InternalPage.SecurityPassword->copy(panel=Panel.SecurityPassword)
    InternalPage.SecurityDanger->copy(panel=Panel.SecurityDanger)
    InternalPage.SharedWithMe->copy(panel=Panel.SharedWithMe)
    InternalPage.Household->copy(panel=Panel.Household)
    InternalPage.Callback->copy(panel=Panel.OAuthCallbackLab)
    InternalPage.Consent->copy(panel=Panel.OAuthConsent)
    InternalPage.SignUp,InternalPage.Verify,InternalPage.Forgot,InternalPage.Reset,InternalPage.Welcome->
        copy(identityLab=IdentityFlow().navigate(requireNotNull(page.identity())))
}

private fun Session.openRecord(book:Ledger,type:InternalRecord,id:String):Session? {
    val c=book.catalog
    return when(type){
        InternalRecord.Account->when {
            book.accounts.singleOrNull{it.id==id}==null -> null
            book.loan(id)!=null -> copy(panel=Panel.LoanDetail,selectedLoanId=id)
            book.vehicle(id)!=null -> copy(panel=Panel.VehicleDetail,selectedVehicleId=id)
            else -> copy(panel=Panel.AccountDetail,selectedAccountId=id)
        }
        InternalRecord.Loan->book.loan(id)?.let{copy(panel=Panel.LoanDetail,selectedLoanId=id)}
        InternalRecord.Vehicle->book.vehicle(id)?.let{copy(panel=Panel.VehicleDetail,selectedVehicleId=id)}
        InternalRecord.Portfolio->book.portfolio(id)?.let{copy(panel=Panel.PortfolioDetail,portfolioId=id)}
        InternalRecord.Trades->book.portfolio(id)?.let{copy(panel=Panel.PortfolioImport,portfolioId=id,portfolioImport=PortfolioImportWizard())}
        InternalRecord.Deal->book.ventureDeal(id)?.let{copy(panel=Panel.VentureDealDetail,ventureDealId=id)}
        InternalRecord.Automation->book.rule(id)?.let{editAutomation(it)}
        InternalRecord.Budget->c.periods().singleOrNull{it.id==id}?.let{
            copy(panel=Panel.Budget,historyPlanId=id.takeIf{it!=c.budget?.id})
        }
        InternalRecord.Tracker->c.trackers.singleOrNull{it.id==id}?.let{copy(panel=Panel.TrackerDetail,selectedEntityId=id)}
        InternalRecord.Goal->c.goals.singleOrNull{it.id==id}?.let{copy(panel=Panel.GoalDetail,selectedEntityId=id)}
        InternalRecord.Payee->c.payees.singleOrNull{it.id==id}?.let{copy(panel=Panel.PayeeDetail,selectedEntityId=id)}
    }
}
@Composable internal fun RouteCheckPanel(model:LabModel){
    val s=style
    val expected=remember{model.state.value.ledger}
    var path by remember{mutableStateOf("")}
    var review by remember{mutableStateOf<RouteReview?>(null)}
    val pending=review
    if(pending!=null){
        AccessReviewPanel(pending,model,{ if(review===pending)review=it },{ if(review===pending)review=null },{ review })
        return
    }
    Card{
        PanelHeading(LajurGlyph.Link,s("Uji rute internal","Test internal route"))
        Label(s("Pemeriksaan rute kompatibilitas lab, bukan deep link Android. Jangan masukkan URL atau kredensial.","Lab compatibility path check, not an Android deep link. Do not enter URLs or credentials."),13,color=s.muted)
        Field(path,"/settings/ai/keys","route-check-value"){path=it.take(257)}
        Action(s("Buka rute uji","Open test route"),Modifier.fillMaxWidth().testTag("route-check-open"),primary=true,enabled=path.isNotBlank()){model.update{if(panel==Panel.RouteCheck)openInternalPath(path,expected)else this}}
        Action(s("Uji perubahan akses","Review access changes"),Modifier.fillMaxWidth().testTag("route-review"),enabled=path.isNotBlank()){
            val current=model.state.value
            if(current.panel==Panel.RouteCheck && current.ledger===expected && current.sectionReady()){
                review=RouteReview(current,resolveCompatibilityPath(path))
                path=""
            }
        }
    }
    Label(s("Pintasan uji","Test shortcuts"),14,true,s.muted)
    CatalogGroup{
        listOf("/accounts/integrations","/planned/subscriptions","/settings/ai/keys","/settings/ai/endpoints","/settings/ai-integrations","/auth").forEachIndexed{i,value->
            if(i>0)SheetRule()
            CatalogRow(value,glyph=when(i){0->LajurGlyph.Cards;1->LajurGlyph.Calendar;5->LajurGlyph.Shield;else->LajurGlyph.Spark},modifier=Modifier.testTag("route-example-"+i),open={model.update{if(panel==Panel.RouteCheck)openInternalPath(value,expected)else this}})
        }
    }
}
// Do not retain or echo the submitted path. Use only trusted route templates.
// This includes validly shaped keys which may identify a private record.
internal data class MissingDestination(val origin:Panel?,val hint:MissingHint?)
internal data class MissingHint(val pattern:String,val listPath:String)
private fun CompatibilityRoute.missingHint():MissingHint? = when(this){
    is CompatibilityRoute.Bill -> MissingHint("/planned/recurring-payments/:id","/planned/recurring-payments")
    is CompatibilityRoute.BankConnection -> MissingHint("/accounts/integrations/:id","/accounts")
    is CompatibilityRoute.Record -> {
        val list=when(type){
            InternalRecord.Account -> "/accounts"
            InternalRecord.Vehicle -> "/accounts/inventory"
            InternalRecord.Loan -> "/loans"
            InternalRecord.Portfolio,InternalRecord.Trades -> "/investments"
            InternalRecord.Deal -> "/venture"
            InternalRecord.Automation -> "/transactions/automations"
            InternalRecord.Budget -> "/budget"
            InternalRecord.Tracker -> "/planned/trackers"
            InternalRecord.Goal -> "/goals"
            InternalRecord.Payee -> "/settings/payees"
        }
        MissingHint(type.prefix+":id"+type.suffix,list)
    }
    else -> null
}

internal fun Session.leaveMissing(home:Boolean=false, list:Boolean=false):Session {
    if(panel!=Panel.NotFound || !sectionReady())return this
    val previous=missingRoute?.origin?.takeIf{it==Panel.RouteCheck || it==Panel.Directory}
    val cleared=copy(panel=null,notFoundFromCheck=false,missingRoute=null)
    return when{
        home -> cleared.copy(tab=Tab.Dashboard)
        list -> missingRoute?.hint?.let{cleared.openInternalPath(it.listPath)} ?: this
        else -> cleared.copy(panel=previous)
    }
}

@Composable internal fun NotFoundPanel(session:Session,model:LabModel){
    val s=style
    val issue=session.missingRoute
    val hint=issue?.hint
    fun leave(home:Boolean=false,list:Boolean=false)=model.update{
        if(ledger!==session.ledger || missingRoute!==issue)this else leaveMissing(home,list)
    }
    Card{
        Label("404",36,true,color=s.blue)
        Label(if(hint==null)s("Halaman tidak ditemukan","Page not found") else s("Data tidak ditemukan","Record not found"),
            21,true,modifier=Modifier.semantics{heading()})
        Label(if(hint==null)s("Periksa kembali alamat halaman. Data di buku ini tetap aman.",
            "Check the page address. Your book is unchanged.")
            else s("Data ini tidak tersedia di buku yang sedang dibuka.",
                "This record is unavailable in the current book."),14,color=s.muted)
        if(hint!=null){
            Label(hint.pattern,13,true,s.muted,Modifier.testTag("route-notfound-hint"))
            Action(s("Buka daftar","View list"),Modifier.fillMaxWidth().testTag("route-notfound-list")){leave(list=true)}
        }
        if(issue?.origin!=null)Action(if(session.notFoundFromCheck)s("Kembali ke pengujian","Back to route check")
            else s("Kembali ke menu","Back to menu"),Modifier.fillMaxWidth().testTag("route-notfound-back")){leave()}
        Action(s("Ke dasbor","Home"),Modifier.fillMaxWidth().testTag("route-notfound-home"),primary=true){leave(home=true)}
    }
}
