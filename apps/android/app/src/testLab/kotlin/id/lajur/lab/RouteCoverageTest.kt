package id.lajur.lab

import id.lajur.mobile.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

// Exercise the checked-in inventory against the live lab reducer. A route
// count is not a product equivalence claim or a substitute for device tests.
class RouteCoverageTest {
    private val fixture=RouteBooks()
    private val book get()=fixture.book
    private val sample get()=fixture.sample
    private val session get()=Session(ledger=book,panel=Panel.RouteCheck,tab=Tab.Journal)
    private val inventory get()=fixture.inventory
    private fun concrete(path:String)=fixture.concrete(path)
    private fun Session.key():String = when {
        identityLab!=null -> "Identity-"+identityLab.page.name
        panel==null -> "Tab-"+tab.name
        panel==Panel.Report -> report.name
        panel==Panel.CsvImport -> csv.format.name
        panel==Panel.RegisterImport -> register.format.name
        else -> panel.name
    }

    @Test fun freeBetaOnlyLimitsTheFourteenDecisionsAndTheirStructuralAliases() {
        val limited = setOf(8, 13, 42, 49, 62, 63, 64, 65, 66, 71, 73, 74, 75, 94)
        val aliases = setOf(72, 76, 77, 83)
        for ((i, path) in inventory.withIndex()) {
            val next = session.copy(previewBeta = true).openInternalPath(concrete(path))
            val expected = (i + 1) in limited || (i + 1) in aliases
            assertEquals(path, expected, next.betaLimit() != null)
            assertSame(path, book, next.ledger)
            assertNull(path, next.importRequest)
            if (expected) {
                assertNull(path, next.bankConnection)
                assertNull(path, next.back().betaLimit())
                assertSame(path, book, next.back().ledger)
            }
        }
    }

    @Test fun everyRouterRecordSelectsTheExpectedDestinationAndPreservesTheBook(){
        val targets="""
            Tab-Dashboard Tab-Dashboard Tab-Accounts AccountDetail Inventory VehicleDetail Tab-Accounts BankConnectionDetail
            Loans LoanDetail Investments PortfolioDetail PortfolioImport Venture VenturePlatforms VentureDealDetail
            Tab-Analysis Trends CashFlow NetWorth Fire Drivers Contributions Pivot InvestmentCalculator
            Budget Budget Bills Bills BillDetail Trackers TrackerDetail Goals GoalDetail Bills BillDetail
            Tab-Journal Trash Groups Optimizations TransferScan AiCategorization Reconciliation Automations AutomationEditor AutomationEditor
            Directory Categories Billing TagDirectory PayeeDirectory PayeeDirectory PayeeSettings PayeeDetail Currencies AccountGroups
            DataImport DataImport DataExport DataExportConfigure Csv StatementImport Ynab Wallet MoneyImport Ofx CsvHistory
            Appearance Language General Administration AiFeatures AiFeatures AiModels AiConnectedApps AiModels AiModels
            SecurityMethods SecurityMethods SecuritySessions SecurityPassword SecurityDanger AiConnectedApps SharedWithMe Household
            Identity-SignIn Identity-SignIn Identity-SignUp Identity-SignUp Identity-Forgot Identity-Reset Identity-SignIn
            OAuthCallbackLab OAuthConsent Tab-Dashboard NotFound
        """.trim().split(Regex("\\s+"))
        assertEquals(96,inventory.size)
        assertEquals(96,targets.size)
        for((i,path) in inventory.withIndex()){
            val next=session.openInternalPath(concrete(path))
            assertEquals(path,targets[i],next.key())
            assertSame(path,book,next.ledger)
            assertNull(path,next.draft)
            assertFalse(path,next.saving)
            assertNull(path,next.importRequest)
            assertNull(path,next.exportRequest)
            assertFalse(path,next.identityLab?.resetAuthorized==true)
        }
    }

    @Test fun allRecordIdentifiersResolveOrReturnToPathCheckWithoutRetainingStaleSelection(){
        val dynamic=inventory.filter{it.contains("/:") && !it.contains("*")}
        assertEquals(14,dynamic.size)
        for(pattern in dynamic){
            val path=concrete(pattern)
            val destination=session.openInternalPath(path)
            val id=when(destination.panel){
                Panel.AccountDetail->destination.selectedAccountId
                Panel.LoanDetail->destination.selectedLoanId
                Panel.VehicleDetail->destination.selectedVehicleId
                Panel.BankConnectionDetail->destination.bankConnectionId
                Panel.PortfolioDetail,Panel.PortfolioImport->destination.portfolioId
                Panel.VentureDealDetail->destination.ventureDealId
                Panel.Budget->destination.ledger?.catalog?.budget?.id
                Panel.BillDetail->destination.selectedBillId
                Panel.AutomationEditor->destination.autoDraft?.id
                else->destination.selectedEntityId
            }
            assertEquals(pattern,path,pattern.replace(Regex(":[A-Za-z]+"),requireNotNull(id)))
            for(bad in listOf("missing", "x/y", ".", "..", "a?b", "a#b","x%2fy", "x".repeat(129))){
                val attempt=destination.copy(panel=Panel.RouteCheck).openInternalPath(pattern.replace(Regex(":[A-Za-z]+"),bad))
                assertEquals(pattern,Panel.NotFound,attempt.panel)
                assertNull(attempt.selectedEntityId)
                assertNull(attempt.selectedBillId)
                assertNull(attempt.autoDraft)
                assertEquals(Panel.RouteCheck,attempt.back().panel)
            }
        }
    }

    @Test fun aliasesMatchCanonicalDestinationsIncludingBackAndMissingTargets(){
        val aliases=mapOf(0 to 1,6 to 2,34 to 28,35 to 29,75 to 73,76 to 73,82 to 74,85 to 86,94 to 1,
            27 to 28,50 to 51,56 to 57,71 to 72,77 to 78)
        val initial=session
        for((a,b) in aliases){
            val x=initial.openInternalPath(concrete(inventory[a]))
            val y=initial.openInternalPath(concrete(inventory[b]))
            assertEquals(inventory[a],x,y)
            assertEquals(inventory[a],x.back(),y.back())
        }
        assertEquals(Panel.Bills,initial.openInternalPath(concrete(inventory[35])).back().panel)
        assertEquals(Panel.AiSettings,initial.openInternalPath("/settings/ai/keys").back().panel)
        assertEquals(Panel.NotFound,initial.openInternalPath("/planned/subscriptions/gone").panel)
    }

    @Test fun suspendedWorkAndReplacedBooksCannotBeDisplacedByAnyRoute(){
        val original=session
        val locked=listOf(original.copy(saving=true),original.copy(clockConflict=true),original.copy(identityLab=IdentityFlow()),
            original.copy(draft=book.begin()),original.copy(panel=Panel.AutomationEditor),original.copy(panel=Panel.AccountEdit))
        val stale=book.copy()
        for(path in inventory.map(::concrete)){
            for(state in locked)assertSame(path,state,state.openInternalPath(path))
            assertSame(path,original,original.openInternalPath(path,stale))
        }
    }

    @Test fun detailsPreferTypedBooksAndReservedChildrenOverDynamicIds(){
        assertEquals(Panel.VehicleDetail,session.openInternalPath("/account/vehicle").panel)
        assertEquals(Panel.LoanDetail,session.openInternalPath("/account/loan").panel)
        assertEquals(Panel.NotFound,session.openInternalPath("/loans/vehicle").panel)
        assertEquals(Panel.NotFound,session.openInternalPath("/accounts/vehicles/loan").panel)
        assertEquals(Panel.PayeeSettings,session.openInternalPath("/settings/payees/settings").panel)
        val created=session.openInternalPath("/transactions/automations/new")
        assertNotEquals("rule",created.autoDraft!!.id)
        assertEquals(Panel.Automations,created.back().panel)
        assertEquals(Panel.NotFound,session.openInternalPath("/portfolios/portfolio/import-transactions/extra").panel)
    }

    @Test fun archivedBudgetIsReadOnlyAndBackReturnsToCurrentPlan(){
        val old=sample.catalog.budget!!.copy(id="archive",lines=emptyList())
        val l=sample.copy(catalog=sample.catalog.copy(budgetHistory=listOf(old)))
        val archive=Session(ledger=l).openInternalPath("/budget/archive")
        assertEquals("archive",archive.historyPlanId)
        assertEquals(Panel.Budget,archive.panel)
        assertNull(archive.back().historyPlanId)
        assertSame(l,archive.back().ledger)
        assertNull(archive.back().back().panel)
    }

    @Test fun firstUseNeverExposesWorkspaceOrCreatesAnIdentityGrant(){
        val initial=Session(firstRun=true)
        for(path in inventory.take(85).map(::concrete)+"/"){
            val next=initial.openInternalPath(path)
            assertEquals(path,IdentityPage.SignIn,next.identityLab?.page)
            assertNull(next.ledger)
            assertNull(next.panel)
        }
        val reset=initial.openInternalPath("/reset-password").identityLab!!
        assertEquals(IdentityIssue.InvalidLink,reset.issue)
        assertFalse(reset.resetAuthorized)
        assertSame(initial,initial.openInternalPath("/reset-password?token=invalid"))
    }

    @Test fun sectionHostsMatchOriginalTabsInOrderAndResolveEveryChildFromItsPath(){
        val fixture=File(requireNotNull(System.getProperty("lajur.transferContract"))).canonicalFile
        val root=generateSequence(fixture.parentFile){it.parentFile}
            .map{it.resolve("packages/frontend/src/pages")}.first{it.isDirectory}
        val groups=mapOf(
            "payees" to listOf("settingsPayeesManage","settingsPayeesSettings"),
            "data-management" to listOf("settingsDataManagementImport","settingsDataManagementExport"),
            "ai" to listOf("settingsAiFeatures","settingsAiModels","settingsAiConnectedApps"),
            "security" to listOf("settingsSecurityLoginMethods","settingsSecuritySessions","settingsSecurityPassword","settingsSecurityDanger")
        )
        val records=generateSequence(fixture.parentFile){it.parentFile}
            .map{it.resolve("docs/lab/native/route-reconstruction.json")}.first{it.isFile}.readText()
        val names=Regex(""""name":\s*(?:"([^"]*)"|null)""").findAll(records).map{it.groupValues[1]}.toList()
        assertEquals(inventory.size,names.size)
        for((group,expected) in groups){
            val vue=root.resolve("settings/subpages/$group/index.vue").readText()
            val values=Regex("""value:\s*ROUTES_NAMES\.(\w+)""").findAll(vue).map{it.groupValues[1]}.toList()
            assertEquals(expected,values)
            val first=session.openInternalPath("/settings/$group")
            val children=values.map{session.openInternalPath(inventory[names.indexOf(it)]).panel!!}
            assertEquals(children.first(),first.panel)
            assertEquals(children,sectionLinks(first.panel).map{it.target})
            for(from in children) for(to in children){
                val current=first.copy(panel=from,directoryReturn=from)
                val next=current.switchSection(from,to,book)
                assertEquals(to,next.panel)
                assertSame(book,next.ledger)
                assertEquals(Panel.Directory,next.back().panel)
            }
        }
        val planned=root.resolve("planned/index.vue").readText()
        val parents=Regex("""parent:\s*\{ name: ROUTES_NAMES\.(\w+)""").findAll(planned).map{it.groupValues[1]}.toList()
        assertEquals(listOf("plannedSubscriptions","plannedTrackers"),parents)
        assertEquals(sectionLinks(Panel.Bills).map{it.target},parents.map{session.openInternalPath(inventory[names.indexOf(it)]).panel})
    }

    @Test fun staleRepeatedAndCrossGroupTabActionsDoNotChangeActiveWork(){
        val from=Panel.Bills
        val to=Panel.Trackers
        val live=session.copy(panel=from)
        for(blocked in listOf(live.copy(saving=true),live.copy(documentBusy=true),live.copy(clockConflict=true),
            live.copy(draft=book.begin()),live.copy(panel=Panel.BillCreate),live.copy(ledger=book.copy()))){
            assertSame(blocked,blocked.switchSection(from,to,book))
        }
        assertSame(live,live.switchSection(from,Panel.SecurityDanger,book))
        val next=live.switchSection(from,to,book)
        assertSame(next,next.switchSection(from,to,book))
        assertSame(next,next.switchSection(to,to,book))
        val apps=live.copy(panel=Panel.AiFeatures,aiReturnToCategorization=true)
            .switchSection(Panel.AiFeatures,Panel.AiConnectedApps,book)
        assertEquals(Panel.AiCategorization,apps.back().back().panel)
    }

    @Test fun systemHistoryIsLocalToOneSectionBoundedAndReversible(){
        for(path in listOf("/planned","/settings/ai","/settings/security","/settings/payees","/settings/data-management")){
            val start=session.openInternalPath(path)
            val links=sectionLinks(start.panel)
            var state=start.copy(directoryReturn=start.panel)
            val order=mutableListOf<Panel>()
            repeat(42){step->
                val previous=requireNotNull(state.panel)
                val target=links[(step+1)%links.size].target
                state=state.switchSection(previous,target,book)
                order+=previous
                assertEquals(target,state.panel)
                assertEquals(order.takeLast(32),state.sectionTrail)
                assertSame(state,state.switchSection(target,target,book))
            }
            val locked=state.copy(documentBusy=true)
            assertSame(locked,locked.sectionSystemBack(book))
            assertSame(state,state.sectionSystemBack(book.copy()))
            assertTrue(state.copy(panel=Panel.Directory).trimSectionHistory().sectionTrail.isEmpty())
            assertTrue(state.copy(panel=null).openInternalPath(path).sectionTrail.isEmpty())
            for(expected in order.takeLast(32).asReversed()){
                state=state.sectionSystemBack(book)
                assertEquals(expected,state.panel)
                assertEquals(expected,state.directoryReturn)
                assertSame(book,state.ledger)
            }
            assertEquals(Panel.Directory,state.sectionSystemBack(book).panel)
        }
    }

    @Test fun missingRecordsRecoverToKnownListsWithoutRetainingKeys(){
        val expected=mapOf(3 to null,5 to Panel.Inventory,7 to null,
            9 to Panel.Loans,11 to Panel.Investments,12 to Panel.Investments,15 to Panel.Venture,
            26 to Panel.Budget,29 to Panel.Bills,31 to Panel.Trackers,33 to Panel.Goals,
            35 to Panel.Bills,45 to Panel.Automations,53 to Panel.PayeeDirectory)
        for((index,list) in expected){
            val raw=inventory[index].replace(Regex(":[A-Za-z]+"),"missingPrivateKey")
            val error=session.openInternalPath(raw)
            assertEquals(raw,Panel.NotFound,error.panel)
            assertFalse(error.missingRoute.toString().contains("missingPrivateKey"))
            val result=error.leaveMissing(list=true)
            assertNull(result.missingRoute)
            assertEquals(raw,list,result.panel)
            if(list==null)assertEquals(Tab.Accounts,result.tab)
            assertSame(book,result.ledger)
            assertEquals(Panel.RouteCheck,error.back().panel)
            assertEquals(Tab.Dashboard,error.leaveMissing(home=true).tab)
        }
        for(raw in listOf("/not-a-route","/sign-in?email=test","/unknown#anything","//example.invalid","/budget/abc%20")){
            val broken=session.copy(panel=Panel.Directory).openInternalPath(raw)
            assertNull(broken.missingRoute!!.hint)
            assertSame(broken,broken.leaveMissing(list=true))
            assertEquals(Panel.Directory,broken.back().panel)
            assertNull(broken.back().missingRoute)
        }
    }

    @Test fun accessLayoutsAreIsolatedOnFirstUseAndWhenOperationsArePending(){
        for(path in inventory.map(::concrete)){
            for(busy in listOf(session.copy(documentBusy=true),session.copy(creationFailed=true)))
                assertSame(busy,busy.openInternalPath(path))
        }
        for(origin in listOf(Panel.RouteCheck,Panel.Directory)){
            val auth=session.copy(panel=origin).openInternalPath("/auth")
            val flow=requireNotNull(auth.identityLab)
            assertSame(auth,auth.leaveIdentity(IdentityFlow()))
            assertSame(auth,auth.openInternalPath("/app"))
            val returned=auth.copy(identityEnglish=true).leaveIdentity(flow)
            assertEquals(origin,returned.panel)
            assertNull(returned.identityLab)
            assertNull(returned.identityEnglish)
            assertSame(book,returned.ledger)
        }
        val first=Session(firstRun=true).openInternalPath("/app")
        assertEquals(IdentityPage.SignIn,first.identityLab?.page)
        val back=first.leaveIdentity(requireNotNull(first.identityLab))
        assertTrue(back.firstRun)
        assertNull(back.panel)
        assertNull(back.ledger)
    }

    @Test fun settingsAndReportTargetsMatchTheSourceAndGateRestrictedItems(){
        val fixture=File(requireNotNull(System.getProperty("lajur.transferContract"))).canonicalFile
        val root=generateSequence(fixture.parentFile){it.parentFile}
            .map{it.resolve("packages/frontend/src/pages")}.first{it.isDirectory}
        val settings=root.resolve("settings/settings.vue").readText()
        val analytics=root.resolve("analytics/index.vue").readText()
        val destinations=Regex("""to:\s*\{\s*name:\s*ROUTES_NAMES\.(\w+)""")
        val records=generateSequence(fixture.parentFile){it.parentFile}
            .map{it.resolve("docs/lab/native/route-reconstruction.json")}.first{it.isFile}.readText()
        val routeNames=Regex(""""name":\s*(?:"([^"]*)"|null)""").findAll(records).map{it.groupValues[1]}.toList()
        fun paths(source:String)=destinations.findAll(source).map{inventory[routeNames.indexOf(it.groupValues[1])]}.toList()
        assertEquals(paths(settings),settingsLinks(true,true).map{"/settings/"+it.suffix})
        val start=session.openInternalPath("/settings")
        assertTrue(start.settingsIndex)
        for(link in settingsLinks(true,true)){
            val next=start.visitSetting(Panel.Directory,book,link)
            if(link.page in setOf(Panel.Administration,Panel.Billing)) {
                assertSame(start,next)
                assertFalse(link in settingsLinks())
            }else{
                assertEquals(link.page,next.panel)
                assertEquals(link,next.settingsPage())
                assertSame(book,next.ledger)
                assertSame(next,next.visitSetting(link.page,book,link))
                assertEquals(start,next.back())
            }
        }
        assertEquals(8,paths(analytics).size)
        assertEquals(originalReports,paths(analytics).map{session.openInternalPath(it).report})
        assertTrue(analytics.contains("router.replace({ name: ROUTES_NAMES.analyticsTrendsComparison"))
        assertTrue(settings.contains("router.replace({ name: ROUTES_NAMES.settingsAppearance"))
    }

    @Test fun railCommandsCannotDisplaceDraftOrSwitchAnOldBook(){
        assertFalse(twoPaneSize(839,740,1f))
        assertFalse(twoPaneSize(940,479,1f))
        assertFalse(twoPaneSize(960,740,2f))
        assertTrue(twoPaneSize(840,480,1f))
        val menu=session.openInternalPath("/settings")
        val appearance=settingsLinks().first()
        for(locked in listOf(menu.copy(documentBusy=true),menu.copy(saving=true),menu.copy(clockConflict=true),
            menu.copy(draft=book.begin()),menu.copy(panel=Panel.AccountEdit),menu.copy(ledger=book.copy()))){
            assertSame(locked,locked.visitSetting(Panel.Directory,book,appearance))
        }
        val trends=session.openInternalPath("/analytics/trends-comparison")
        val flow=trends.switchReport(book,ReportKind.Trends,ReportKind.CashFlow)
        assertEquals(ReportKind.CashFlow,flow.report)
        assertSame(flow,flow.switchReport(book,ReportKind.Trends,ReportKind.NetWorth))
        assertSame(flow,flow.switchReport(book.copy(),ReportKind.CashFlow,ReportKind.NetWorth))
        val busy=flow.copy(saving=true)
        assertSame(busy,busy.switchReport(book,ReportKind.CashFlow,ReportKind.NetWorth))
    }

    @Test fun guestFallbackOnlyAcceptsPlainInternalPathsAndNeverReplaysInput(){
        val guest=Session(firstRun=true)
        for(path in listOf("","https://example.invalid","//x","/x#private","/x?secret","/x%2f","/x\\y","/x y","/x\n","/"+"x".repeat(256)))
            assertSame(guest,guest.openInternalPath(path))
        val unknown=guest.openInternalPath("/no-such-route/privateRecord")
        assertEquals(IdentityPage.NotFound,unknown.identityLab?.page)
        assertFalse(unknown.toString().contains("privateRecord"))
        assertEquals(guest,unknown.leaveIdentity(requireNotNull(unknown.identityLab)))
        assertNull(unknown.committedBook())
    }

    @Test fun protectedRecordsAlwaysWaitForTheCorrectGuestOrCurrencyScreen(){
        val start=session
        for(profile in RouteProfile.entries) for(path in inventory.take(85).map(::concrete)+listOf("/","/auth","/sign-in","/sign-up")){
            val request=resolveCompatibilityPath(path)
            assertNotEquals(path,CompatibilityRoute.Unknown,request)
            val review=RouteReview(start,request).select(profile)
            assertSame(start,review.deliver(start,review))
            val ticket=review.hold()
            val next=ticket.deliver(start,ticket)
            assertSame(book,next.ledger)
            when(profile){
                RouteProfile.Guest,RouteProfile.Pending,RouteProfile.Currency->{
                    val expected=when {
                        profile==RouteProfile.Currency->IdentityPage.Welcome
                        path=="/sign-up"->IdentityPage.SignUp
                        else->IdentityPage.SignIn
                    }
                    assertEquals(path,expected,next.identityLab?.page)
                    assertNull(next.panel)
                    assertFalse(next.identityLab!!.canComplete)
                    assertEquals(Panel.RouteCheck,next.leaveIdentity(next.identityLab).panel)
                }
                else->{
                    assertNull(next.identityLab)
                    when(request){
                        CompatibilityRoute.SignIn,CompatibilityRoute.Screen(InternalPage.SignUp),
                        CompatibilityRoute.Dashboard -> assertEquals("Tab-Dashboard",next.key())
                        CompatibilityRoute.Billing -> assertEquals(if(profile==RouteProfile.Billing)Panel.Billing else Panel.Directory,next.panel)
                        CompatibilityRoute.Admin -> assertEquals(if(profile==RouteProfile.Admin)Panel.Administration else Panel.Directory,next.panel)
                        else -> assertEquals(path,start.openInternalPath(path).key(),next.key())
                    }
                }
            }
        }
    }

    @Test fun expiredRoleResponsesCannotWinAfterReselectingTheSameProfileOrBook(){
        val start=session
        for(from in RouteProfile.entries)for(to in RouteProfile.entries){
            if(from==to)continue
            val old=RouteReview(start,CompatibilityRoute.Billing).select(from).hold()
            val changed=old.select(to)
            assertTrue(changed.changed)
            assertSame(start,changed.deliver(start,old))
            val replacement=changed.select(from).hold()
            assertSame(start,replacement.deliver(start,old))
            for(stale in listOf(start.copy(),start.copy(ledger=sample),start.copy(saving=true),
                start.copy(panel=null),start.copy(documentBusy=true),start.copy(firstRun=true),start.copy(clockConflict=true))){
                assertSame(stale,old.deliver(stale,old))
                val blocked=RouteReview(stale,CompatibilityRoute.Dashboard).hold()
                if(!stale.sectionReady() || stale.panel!=Panel.RouteCheck)assertSame(stale,blocked.deliver(stale,blocked))
            }
            val current=changed.hold()
            assertEquals(to==RouteProfile.Billing,current.deliver(start,current).panel==Panel.Billing)
        }
    }

    @Test fun resetAndRecoveryRemainAvailableAcrossAllSampleAccessStates(){
        val start=session
        for(profile in RouteProfile.entries){
            fun resolve(path:String):Session{
                val ticket=RouteReview(start,resolveCompatibilityPath(path)).select(profile).hold()
                return ticket.deliver(start,ticket)
            }
            val reset=requireNotNull(resolve("/reset-password").identityLab)
            assertEquals(IdentityIssue.InvalidLink,reset.issue)
            assertFalse(reset.resetAuthorized)
            assertEquals(IdentityPage.Forgot,resolve("/forgot-password").identityLab?.page)
            assertEquals(Panel.NotFound,resolve("/reset-password?token=private").panel)
            assertEquals(Panel.NotFound,resolve("/unknown").panel)
        }
    }

    @Test fun previewMenusDoNotShareGrantsOrSurviveEndingTheExercise(){
        val start=session
        for(profile in listOf(RouteProfile.Member,RouteProfile.Admin,RouteProfile.Billing)){
            val ticket=RouteReview(start,resolveCompatibilityPath("/settings")).select(profile).hold()
            val index=ticket.deliver(start,ticket)
            val expected=settingsLinks(admin=profile==RouteProfile.Admin,billing=profile==RouteProfile.Billing)
            assertEquals(expected,index.indexLinks())
            assertEquals(start.committedBook(),index.committedBook())
            for(link in settingsLinks(true,true)){
                val entered=index.visitSetting(Panel.Directory,book,link)
                if(link !in expected){
                    assertSame(index,entered)
                    continue
                }
                assertEquals(link,entered.settingsPage())
                assertEquals(index,entered.back())
                assertNull(entered.back().back().settingsPreview)
                if(profile!=RouteProfile.Member){
                    assertSame(entered,entered.endSettingsPreview(book.copy(),profile))
                    val ended=entered.endSettingsPreview(book,profile)
                    assertNull(ended.settingsPreview)
                    assertEquals(settingsLinks(),ended.indexLinks())
                    assertEquals(Panel.Directory,ended.panel)
                    if(link !in settingsLinks())assertSame(ended,ended.visitSetting(Panel.Directory,book,link))
                }
            }
        }
    }

    @Test fun primarySwipeRequiresOneDeliberateMovementClearOfBackEdges(){
        for(tab in Tab.entries){
            assertEquals(Tab.entries.getOrNull(tab.ordinal+1),tab.swipeTarget(360f,270f,-126f,70f))
            assertEquals(Tab.entries.getOrNull(tab.ordinal-1),tab.swipeTarget(360f,90f,126f,70f))
            assertNull(tab.swipeTarget(360f,62f,200f,0f))
            assertNull(tab.swipeTarget(360f,337f,-200f,0f))
            assertNull(tab.swipeTarget(360f,180f,100f,0f))
            assertNull(tab.swipeTarget(360f,180f,-126f,71f))
            assertNull(tab.swipeTarget(360f,180f,Float.NaN,0f))
        }
    }

    @Test fun allGuideTasksKeepSeparateVisitAndBookEvidence(){
        val start=session.copy(panel=Panel.Directory)
        assertEquals(20,StartTask.entries.map{it.code}.toSet().size)
        val before=start.guideEvidence(book)
        assertTrue(StartTask.Entry in before)
        assertFalse(StartTask.Flow in before)
        for(task in StartTask.entries){
            val opened=start.startTask(book,task)
            assertEquals(task.code,setOf(task),opened.guideVisited)
            assertNotEquals(task.code,Panel.NotFound,opened.panel)
            assertNotEquals(task.code,Panel.Directory,opened.panel)
            assertSame(book,opened.ledger)
            assertEquals(before,opened.guideEvidence(book))
            for(locked in listOf(start.copy(panel=null),start.copy(saving=true),start.copy(clockConflict=true),
                start.copy(ledger=book.copy()),start.copy(settingsIndex=true)))
                assertSame(locked,locked.startTask(book,task))
        }
        val transfer=start.startTask(book,StartTask.Transfer)
        assertEquals(Kind.Transfer,transfer.draft?.kind)
        assertNotEquals(transfer.draft!!.from,transfer.draft.to)
        assertEquals(ReportKind.CashFlow,start.startTask(book,StartTask.Flow).report)
        assertEquals(Kind.Income,start.startTask(book,StartTask.Refund).filters.kind)
        val one=book.copy(accounts=listOf(book.manualAccounts().first()),entries=emptyList(),planned=emptyList(),
            catalog=Catalog(),bills=emptyList(),refunds=emptyList(),deleted=emptyList())
        val single=start.copy(ledger=one)
        assertEquals(Panel.AccountCreate,single.startTask(one,StartTask.Transfer).panel)
        assertFalse(StartTask.Transfer in single.guideEvidence(one))
        assertFalse(StartTask.Entry in single.guideEvidence(one))
    }

    @Test fun bothLayoutRedirectsFollowTheSamePolicyAsTheirDeclaredChild(){
        for((parent,child) in listOf("/app" to "/dashboard","/auth" to "/sign-in")){
            for(profile in RouteProfile.entries){
                val from=session
                val a=RouteReview(from,resolveCompatibilityPath(parent)).select(profile).hold()
                val b=RouteReview(from,resolveCompatibilityPath(child)).select(profile).hold()
                val left=a.deliver(from,a)
                val right=b.deliver(from,b)
                assertEquals(profile.name,right.tab,left.tab)
                assertEquals(right.panel,left.panel)
                assertEquals(right.identityLab?.page,left.identityLab?.page)
                assertSame(book,left.ledger)
                assertSame(from,a.deliver(from,b))
                assertEquals(from.ledger!!.entries,left.ledger!!.entries)
            }
        }
    }
}

internal class RouteBooks {
    val sample by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    val book by lazy {
        val l=sample.changeLoan(LoanChange.Save("loan","Pinjaman uji",LoanKind.Personal,12_000_000,10_000_000,12.0,24,
            sample.asOf.minusMonths(2),900_000,1_000_000,31,"Pemberi uji","123",true))
            .changeVehicle(VehicleChange.Save("vehicle","Kendaraan uji","Honda","Scooter","",2024,"AB 1234 CD",12000,
                100_000_000,sample.asOf.minusYears(1),VehicleMethod(VehicleType.Scooter,VehiclePreset.Default),true))
            .savePortfolio(Portfolio("portfolio","Saham"))
            .saveVentureDeal(VentureDeal("deal","Uji venture",sample.asOf.minusDays(10),principal=100_000L))
        l.copy(catalog=l.catalog.copy(automations=listOf(AutoRule("rule","Test"))))
    }
    val inventory by lazy {
        val fixture=File(requireNotNull(System.getProperty("lajur.transferContract"))).canonicalFile
        val path=generateSequence(fixture.parentFile){it.parentFile}
            .map{it.resolve("docs/lab/native/route-reconstruction.json")}.first{it.isFile}
        Regex(""""path":\s*"([^"]+)"""").findAll(path.readText()).map{it.groupValues[1]}.toList()
    }
    fun concrete(path:String):String {
        val id=when(path){
            "/account/:id"->book.manualAccounts().first().id
            "/accounts/vehicles/:id"->"vehicle"
            "/accounts/integrations/:connectionId"->"sample-bank"
            "/loans/:id"->"loan"
            "/portfolios/:portfolioId","/portfolios/:portfolioId/import-transactions"->"portfolio"
            "/venture/deals/:dealId"->"deal"
            "/budget/:planId"->book.catalog.budget!!.id
            "/planned/subscriptions/:id","/planned/recurring-payments/:id"->book.bills.first().id
            "/planned/trackers/:id"->book.catalog.trackers.last().id
            "/goals/:goalId"->book.catalog.goals.last().id
            "/transactions/automations/:id"->"rule"
            "/settings/payees/:id"->book.catalog.payees.last().id
            "RESET_PASSWORD_PATH"->return "/reset-password"
            "/:pathMatch(.*)*"->return "/not-registered"
            else->return path
        }
        return path.replace(Regex(":[A-Za-z]+"),id)
    }
}
