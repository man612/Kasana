package id.lajur.lab

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application=RenderBookApplication::class,sdk=[35],qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
class RouteInteractionTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val model get()=ui.activity.model
    private val state get()=model.state.value
    private fun recreateScreen(){
        ui.waitForIdle()
        val old=ui.activity
        val previous=model
        val before=state
        ui.activityRule.scenario.recreate()
        ui.waitForIdle()
        assertNotSame(old,ui.activity)
        assertSame(previous,model)
        assertSame(before.ledger,book)
        assertEquals(before.panel,state.panel)
        assertEquals(before.tab,state.tab)
        assertEquals(before.filters,state.filters)
        assertEquals(before.autoDraft,state.autoDraft)
        assertEquals(before.selectedEntityId,state.selectedEntityId)
    }
    private val book get()=requireNotNull(state.ledger)
    private fun start(){
        ui.waitUntil(20000){state.firstRun || state.failed}
        ui.runOnIdle{model.exploreSample(includeExamples=false)}
        ui.waitUntil(20000){state.ledger!=null}
        ui.runOnIdle{model.update{copy(english=false)}}
        ui.waitForIdle()
    }
    private fun change(block:Session.()->Session){
        ui.runOnIdle{model.update(block)}
        ui.waitForIdle()
    }
    private fun node(tag:String):SemanticsNodeInteraction{
        ui.waitUntil(15000){ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        return ui.onNodeWithTag(tag)
    }
    private fun traceAction(tag:String){
        System.getenv("LAJUR_AUDIT_DIR")?.let { path ->
            java.io.File(path,"supplement.tsv").appendText(tag+"\n")
        }
    }
    private fun hit(tag:String){
        node(tag).performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        ui.waitForIdle()
        traceAction(tag)
    }
    private fun fixedButton(tag:String){
        node(tag).assertIsDisplayed().assertIsEnabled().performClick()
        ui.waitForIdle()
        traceAction(tag)
    }
    private fun enter(tag:String,text:String){
        node(tag).performScrollTo().performTextReplacement(text)
        ui.waitForIdle()
        traceAction(tag)
    }
    private fun report(kind:ReportKind){
        change{copy(panel=Panel.Report,report=kind,offset=0)}
        hit("range-open")
    }
    @Test fun savedPivotRestoresFiltersAndOpensOnlyTheSelectedGridCell(){
        start()
        val original=book
        report(ReportKind.Pivot)
        hit("grid-settings")
        hit("grid-by-Leaf")
        hit("grid-period-Quarter")
        recreateScreen()
        node("grid-period-Quarter").assertIsSelected()
        hit("pivot-bookmarks")
        enter("pivot-name","Quarter")
        hit("pivot-save")
        val saved=state.pivotBookmarks.single()
        assertEquals(GridBy.Leaf,saved.grid.by)
        hit("grid-reset")
        node("grid-by-Parent").assertIsSelected()
        hit("pivot-view-0")
        node("grid-by-Leaf").assertIsSelected()
        node("grid-period-Quarter").assertIsSelected()
        hit("grid-open")
        val grid=book.periodGrid(parseReportSpan(saved.from,saved.to,null,book)!!,saved.grid)!!
        val top=grid.rows.maxBy{it.total}
        hit("grid-row-0")
        assertEquals(Tab.Journal,state.tab)
        assertEquals(JournalSource.Grid(GridBy.Leaf,top.key),state.filters.source)
        assertEquals(top.total,book.journalResult(state.journalQuery(book)).expense.toBigInteger())
        assertSame(original,book)
    }
    private fun explorePeriod(kind:ReportKind){
        start()
        val original=book
        report(kind)
        hit("range-run")
        val tag="series-"+kind.name
        hit(tag)
        hit(tag+"-Week")
        recreateScreen()
        node(tag+"-Week").assertIsSelected()
        val m=book.months.first()
        val bounds=ReportSpan(m.month.atDay(1),m.points.last().date).columns(GridPeriod.Week)!!.last()
        hit(tag+"-open-0")
        assertEquals(Tab.Journal,state.tab)
        assertEquals(bounds.from,state.filters.from)
        assertEquals(bounds.through,state.filters.until)
        assertEquals(kind!=ReportKind.NetWorth,state.filters.cashOnly)
        assertSame(original,book)
    }
    @Test fun weeklyTrendsClipJournalToSelectedWindow()=explorePeriod(ReportKind.Trends)
    @Test fun movingAverageLinksOnlyToCurrentCashWindow()=explorePeriod(ReportKind.CashFlow)
    @Test fun netWorthIncludesTransfersInWindowHistory()=explorePeriod(ReportKind.NetWorth)
    @Test fun cumulativeDriversKeepJournalInPeriod()=explorePeriod(ReportKind.Drivers)

    private fun inspectCapital(panel:Panel,tag:String){
        start()
        val funded=book.savePortfolio(Portfolio("active","Sample",events=listOf(
            PortfolioEvent("before",PortfolioEventKind.Deposit,book.asOf.minusDays(1),100),
            PortfolioEvent("now",PortfolioEventKind.Deposit,book.asOf,75))))
        change{copy(ledger=funded,panel=panel,portfolioId="active",report=ReportKind.Contributions)}
        hit(tag)
        hit(tag+"-Week")
        enter(tag+"-from",funded.asOf.toString())
        recreateScreen()
        node(tag+"-Week").assertIsSelected()
        node(tag+"-sum").assertTextEquals("Setoran bersih Rp75")
        assertEquals(175L,book.portfolio("active")!!.balance(book.asOf).cash)
        assertSame(funded,book)
    }
    @Test fun allInvestmentsComputeFromExactDate()=inspectCapital(Panel.Investments,"all-capital")
    @Test fun portfolioHistoryRespectsOpeningCutoff()=inspectCapital(Panel.PortfolioDetail,"book-capital")
    @Test fun contributionSummaryRecomputesAfterCustomDate()=inspectCapital(Panel.Report,"selected-capital")

    private fun settle(){
        ui.waitUntil(20000){!state.saving}
        ui.waitForIdle()
    }
    @Test fun createFromUnassignedActivityThenInspectActualBudgetJournal(){
        start()
        val old=book
        val plan=initialBudget(java.time.YearMonth.from(old.asOf))
        val current=old.copy(catalog=old.catalog.copy(budget=plan,budgetHistory=emptyList()))
        val category=current.unassigned(plan).first{!it.first.protected}.first
        change{copy(ledger=current,panel=Panel.Budget)}
        hit("budget-create")
        hit("suggest-allocation")
        hit("suggest-"+category.id)
        recreateScreen()
        node("budget-line-name").assertTextContains(category.name)
        assertSame(current,book)
        fixedButton("budget-line-save")
        settle()
        val line=book.catalog.budget!!.lines.single()
        assertEquals(setOf(category.id),line.categoryIds)
        hit("budget-journal")
        assertEquals(JournalSource.Budget(line.id),state.filters.source)
        assertEquals(book.budgetNet(line,book.catalog.budget!!),book.journalResult(state.journalQuery(book)).net)
        assertEquals(old.balances,book.balances)
    }

    @Test fun accountScopedBudgetLineOpensOnlyAllocatedEntries(){
        start()
        val plan=book.catalog.budget!!
        val group=book.accountBudget(plan).entries.first()
        val part=group.value.entries.first()
        change{copy(panel=Panel.Budget)}
        hit("budget-account")
        hit("alloc-account-"+group.key.id)
        recreateScreen()
        hit("alloc-line-"+part.key.id)
        assertEquals(group.key.id,state.filters.accountId)
        assertEquals(JournalSource.Budget(part.key.id),state.filters.source)
        assertEquals(part.value,book.journalResult(state.journalQuery(book)).net.toBigInteger())
    }

    private fun scheduled(l:Ledger)=Bill("test","Internet",l.asOf,200,BillType.Bill,BillFrequency.Monthly,Kind.Expense,
        true,l.asOf.minusMonths(1),null,l.asOf.dayOfMonth,l.activeManual().first().id,l.defaultCategory.id)
    @Test fun billDirectoryAppliesBothBoundariesAndResetsBeforeOpening(){
        start()
        val bill=scheduled(book)
        val sample=book.copy(bills=listOf(bill,bill.copy(id="later",due=book.asOf.plusDays(30)),bill.copy(id="last",due=book.asOf.plusDays(29))))
        change{copy(panel=Panel.Bills,ledger=sample)}
        hit("bill-window")
        hit("bill-sort-Amount")
        hit("bill-next-30")
        recreateScreen()
        node("bill-sort-Amount").assertIsSelected()
        node("bill-row-test").assertExists()
        node("bill-row-last").assertExists()
        ui.onNodeWithTag("bill-row-later").assertDoesNotExist()
        enter("bill-through",sample.asOf.minusDays(1).toString())
        ui.onNodeWithTag("bill-row-test").assertDoesNotExist()
        hit("bill-any")
        hit("bill-row-later")
        assertEquals("later",state.selectedBillId)
        assertSame(sample,book)
    }
    @Test fun billPaymentReviewOpensTheSourceReceiptAndLeavesPostedBalancesIntact(){
        start()
        val original=book
        val row=original.entries.first{it.isCashFlow && it.signed<0}
        val bill=scheduled(original).copy(periods=listOf(BillPeriod(row.date,BillPeriodStatus.Paid,row.id)))
        change{copy(panel=Panel.BillDetail,ledger=original.copy(bills=listOf(bill)),selectedBillId=bill.id)}
        hit("bill-tab-1")
        recreateScreen()
        hit("bill-paid-"+row.id)
        assertEquals(Panel.Receipt,state.panel)
        assertEquals(row,state.receipt)
        assertEquals(Panel.BillDetail,state.receiptOrigin)
        assertEquals(original.balances,book.balances)
    }
    private fun tracked(l:Ledger):Ledger{
        val item=l.entries.first{it.isCashFlow && it.signed < -100 && !l.refundIndex.linked(it.id)}
        val risk=Tracker("risk-item","Trip",null,null,50,emptySet(),"#112233",rulesEnabled=false,manualLinks=setOf(item.id))
        return l.copy(catalog=l.catalog.copy(trackers=listOf(risk,risk.copy(id="ok",limit=null))))
    }
    @Test fun trackerRiskFilterExcludesUnlimitedPlansAndStillOpensTheSelectedTracker(){
        start()
        val l=tracked(book)
        change{copy(ledger=l,panel=Panel.Trackers)}
        hit("tracker-filters")
        hit("tracker-risk")
        recreateScreen()
        ui.onNodeWithTag("tracker-ok").assertDoesNotExist()
        hit("tracker-risk-item")
        assertEquals(Panel.TrackerDetail,state.panel)
        assertEquals("risk-item",state.selectedEntityId)
    }
    @Test fun trackerDailyLinkIsLimitedToThePostedDayAndTracker(){
        start()
        val l=tracked(book)
        val tracker=l.catalog.trackers.first()
        val row=l.trackerRows(tracker).single()
        change{copy(ledger=l,panel=Panel.TrackerDetail,selectedEntityId=tracker.id)}
        hit("tracker-tab-1")
        hit("tracker-timeline")
        recreateScreen()
        hit("tracker-day-"+row.date)
        assertEquals(row.date,state.filters.from)
        assertEquals(row.date,state.filters.until)
        assertEquals(setOf(row.id),l.journalResult(state.journalQuery(l)).contributions.keys)
    }
    private fun withGoals(l:Ledger):Ledger{
        val g=Goal("late","Trip",500000,l.asOf.minusDays(1),"#112233",0,emptyList())
        return l.copy(catalog=l.catalog.copy(goals=listOf(g,g.copy(id="future",name="Future",due=l.asOf.plusMonths(6)))))
    }
    @Test fun overdueGoalsKeepFutureTargetsOutOfTheSelectedView(){
        start()
        val l=withGoals(book)
        change{copy(ledger=l,panel=Panel.Goals)}
        hit("goal-status")
        hit("goal-status-3")
        recreateScreen()
        node("goal-status-3").assertIsSelected()
        ui.onNodeWithTag("goal-future").assertDoesNotExist()
        hit("goal-late")
        assertEquals("late",state.selectedEntityId)
        assertSame(l,book)
    }
    @Test fun changingMonthlyGoalRequiresReviewAndDoesNotPostMoney(){
        start()
        val l=withGoals(book)
        change{copy(ledger=l,panel=Panel.GoalDetail,selectedEntityId="future")}
        hit("goal-scenario")
        enter("scenario-amount","40000")
        recreateScreen()
        hit("goal-adopt")
        assertSame(l,book)
        hit("goal-adopt-save")
        settle()
        assertEquals(40000L,book.catalog.goals.last().plannedMonthly)
        assertEquals(l.balances,book.balances)
        assertEquals(l.entries,book.entries)
    }


    private fun projected(l:Ledger):Ledger{
        val account=l.activeManual().first()
        val n=l.balances.getValue(account).coerceAtLeast(0L)
        val plan=Entry("scheduled",l.asOf.plusDays(2),account,l.defaultCategory,"Scheduled",-n-300,"cash",null,isPlanned=true)
        return l.copy(planned=listOf(plan))
    }
    private fun workspaceItem(tag:String){
        val list=ui.onNodeWithTag("workspace")
        list.performScrollToNode(hasTestTag(tag))
        ui.waitForIdle()
        // A row can be in the viewport but under the floating bottom dock.
        val offset=node(tag).fetchSemanticsNode().boundsInRoot.center.y -
            list.fetchSemanticsNode().boundsInRoot.center.y
        list.performSemanticsAction(SemanticsActions.ScrollBy){it(0f,offset)}
        ui.waitForIdle()
        fixedButton(tag)
    }
    @Test fun upcomingDashboardEntryOpensPlannedReceiptWithoutPosting(){
        start()
        val l=projected(book)
        change{copy(ledger=l,tab=Tab.Dashboard)}
        workspaceItem("week-ahead")
        recreateScreen()
        workspaceItem("week-item-scheduled")
        assertEquals(l.planned.single(),state.receipt)
        assertEquals(Panel.Receipt,state.panel)
        assertSame(l,book)
    }
    @Test fun negativeForecastOpensOnlyTheAffectedAccount(){
        start()
        val l=projected(book)
        change{copy(ledger=l,tab=Tab.Accounts)}
        workspaceItem("account-risk")
        workspaceItem("risk-window-7")
        recreateScreen()
        node("risk-window-7").assertIsSelected()
        val account=l.planned.single().account
        workspaceItem("risk-account-"+account.id)
        assertEquals(account.id,state.selectedAccountId)
        assertEquals(Panel.AccountDetail,state.panel)
        assertSame(l,book)
    }
    @Test fun accountProjectionOpensPlanAndBackReturnsToTheSameAccount(){
        start()
        val l=projected(book)
        val account=l.planned.single().account
        change{copy(ledger=l,panel=Panel.AccountDetail,selectedAccountId=account.id)}
        hit("account-forecast")
        hit("forecast-window-7")
        recreateScreen()
        node("forecast-window-7").assertIsSelected()
        hit("forecast-plan-scheduled")
        assertEquals(l.planned.single(),state.receipt)
        change{back()}
        assertEquals(Panel.AccountDetail,state.panel)
        assertEquals(account.id,state.selectedAccountId)
        assertSame(l,book)
    }
    private fun car(l:Ledger)=l.changeVehicle(VehicleChange.Save("car","Test","Sample","Sedan","",2024,
        "AB 1234 CD",12000,100000000,l.asOf.minusYears(1),VehicleMethod(VehicleType.Sedan,VehiclePreset.Default),true))
    @Test fun inventoryDeltaOpensVehicleAndKeepsAcquisitionHistory(){
        start()
        val l=car(book)
        change{copy(ledger=l,panel=Panel.Inventory)}
        hit("vehicle-cost")
        recreateScreen()
        hit("vehicle-cost-car")
        assertEquals(Panel.VehicleDetail,state.panel)
        assertEquals("car",state.selectedVehicleId)
        assertSame(l,book)
    }
    @Test fun vehicleDateRejectsPrepurchaseAndUsesHistoricalAnchor(){
        start()
        val l=car(book)
        val profile=l.vehicle("car")!!
        change{copy(ledger=l,panel=Panel.VehicleDetail,selectedVehicleId="car")}
        hit("vehicle-estimates")
        enter("vehicle-cutoff",profile.purchaseDate.minusDays(1).toString())
        ui.onNodeWithTag("vehicle-at").assertDoesNotExist()
        enter("vehicle-cutoff",profile.purchaseDate.toString())
        recreateScreen()
        node("vehicle-at").assertTextEquals(Style(true,false).money(profile.purchasePrice))
        assertSame(l,book)
    }
    private fun loan(l:Ledger)=l.changeLoan(LoanChange.Save("loan","Example",LoanKind.Personal,
        12000000,10000000,12.0,24,l.asOf.minusMonths(2),900000,1000000,31,"Example","123",true))
    @Test fun instalmentsOpenTheirOwnDebtAndReconcileEachMonth(){
        start()
        val l=loan(book)
        val plan=l.loanCalendar()
        for((month,amount) in plan.months){
            assertEquals(amount,plan.details.getValue(month).sumOf{it.second.principal.toBigInteger()+it.second.interest.toBigInteger()})
        }
        change{copy(ledger=l,panel=Panel.Loans)}
        hit("loan-calendar")
        hit("instalment-"+plan.months.keys.first())
        recreateScreen()
        hit("instalment-loan-loan")
        assertEquals("loan",state.selectedLoanId)
        assertEquals(Panel.LoanDetail,state.panel)
    }
    @Test fun principalSimulationSeedsPaymentReviewAndBackDiscardsIt(){
        start()
        val l=loan(book)
        change{copy(ledger=l,panel=Panel.LoanDetail,selectedLoanId="loan")}
        hit("extra-principal")
        enter("loan-extra","2000000")
        recreateScreen()
        hit("extra-review")
        node("loan-amount").assertTextContains("2000000")
        assertEquals(Panel.LoanPay,state.panel)
        change{back()}
        assertNull(state.principalDraft)
        assertEquals(10000000L,book.outstanding("loan"))
        assertSame(l,book)
    }
    private fun invested(l:Ledger):Ledger{
        val deal=VentureDeal("sample","Test",l.asOf.minusDays(8),"example",principal=100000,expectedExit=l.asOf.plusDays(1),
            events=listOf(VentureEvent("first",VentureEventKind.Initial,l.asOf.minusDays(8)),
                VentureEvent("cash",VentureEventKind.Distribution,l.asOf.minusDays(2),20000,3000)))
        return l.copy(catalog=l.catalog.copy(ventureDeals=listOf(deal),venturePlatforms=listOf(VenturePlatform("example","Example"))))
    }
    @Test fun ventureExitScheduleOpensMatchingDeal(){
        start()
        val l=invested(book)
        change{copy(ledger=l,panel=Panel.Venture)}
        hit("venture-exits")
        recreateScreen()
        hit("venture-date-sample")
        assertEquals("sample",state.ventureDealId)
        assertEquals(Panel.VentureDealDetail,state.panel)
    }
    @Test fun platformFundingDrilldownReturnsToPlatforms(){
        start()
        val l=invested(book)
        change{copy(ledger=l,panel=Panel.VenturePlatforms)}
        hit("platform-review-example")
        recreateScreen()
        hit("platform-deal-sample")
        assertEquals("sample",state.ventureDealId)
        change{back()}
        assertEquals(Panel.VenturePlatforms,state.panel)
        assertSame(l,book)
    }
    @Test fun dealCutoffExcludesLaterDistributionsAndRejectsFutureDates(){
        start()
        val l=invested(book)
        change{copy(ledger=l,panel=Panel.VentureDealDetail,ventureDealId="sample")}
        hit("venture-cutoff")
        node("venture-events-at").assertTextEquals("Peristiwa tercatat 2")
        enter("venture-date-review",l.asOf.minusDays(3).toString())
        recreateScreen()
        node("venture-events-at").assertTextEquals("Peristiwa tercatat 1")
        enter("venture-date-review",l.asOf.plusDays(1).toString())
        ui.onNodeWithTag("venture-events-at").assertDoesNotExist()
        assertSame(l,book)
    }


    @Test fun retirementAssumptionsOpenOnlyCompleteSourceMonths(){
        start()
        val l=book
        val m=l.months[1]
        change{copy(panel=Panel.Report,report=ReportKind.Fire)}
        hit("fire-configure")
        hit("fire-history-details")
        recreateScreen()
        hit("fire-month-"+m.month)
        assertEquals(Tab.Journal,state.tab)
        val entries=l.journalResult(state.journalQuery(l))
        assertEquals(m.income,entries.income)
        assertEquals(m.expense,entries.expense)
        assertEquals(m.month.atEndOfMonth(),state.filters.until)
    }
    @Test fun calculatorTransfersOnlyReviewedAssumptionsAndKeepsCurrentAssets(){
        start()
        val l=book
        val prior=l.fireDraft().copy(assets="950000")
        change{copy(panel=Panel.Report,report=ReportKind.InvestmentCalculator,fireDraft=prior)}
        hit("projection-configure")
        enter("projection-contribution","60000")
        hit("projection-step-2")
        hit("projection-to-plan")
        recreateScreen()
        assertEquals(prior,state.fireDraft)
        hit("projection-send")
        assertEquals(ReportKind.Fire,state.report)
        val applied=state.fireDraft!!
        assertEquals("60000",applied.contribution)
        assertEquals(prior.assets,applied.assets)
        assertEquals(prior.annual,applied.annual)
        assertSame(l,book)
    }

    @Test fun journalWeeklyGroupingPreservesSearchAndAccountScope(){
        start()
        val l=book
        val e=l.entries.first{it.isCashFlow && it.note.isNotBlank()}
        change{copy(tab=Tab.Journal,filter=e.note,filters=JournalFilter(accountId=e.account.id))}
        val row=l.journalResult(state.journalQuery(l)).periods(GridPeriod.Week).first()
        workspaceItem("journal-periods")
        hit("journal-bucket-Week")
        recreateScreen()
        node("journal-bucket-Week").assertIsSelected()
        hit("journal-bucket-row-0")
        assertEquals(e.note,state.filter)
        assertEquals(e.account.id,state.filters.accountId)
        assertEquals(row.day,state.filters.from)
        assertEquals(row.total,l.journalResult(state.journalQuery(l)).net.toBigInteger())
    }
    @Test fun restorePreviewLeavesBinUntouchedUntilRestoreThenRecoversBalances(){
        start()
        val original=book
        val row=original.entries.first{original.optimizationEligible(it)}
        val l=original.applyJournalChange(JournalChange(setOf(row.id),BatchKind.Trash))
        change{copy(ledger=l,panel=Panel.Trash)}
        hit("trash-row-"+row.id)
        hit("trash-impact")
        recreateScreen()
        node("trash-impact").assertExists()
        assertSame(l,book)
        hit("trash-restore")
        settle()
        assertEquals(original.balances,book.balances)
        assertTrue(book.entries.contains(row))
        assertFalse(book.deleted.any{it.key==row.id})
    }
    private fun simple(l:Ledger):Ledger{
        val a=l.activeManual().first()
        val b=l.activeManual().last()
        val out=Entry("out",l.asOf,a,l.defaultCategory,"Coffee",-200,"cash",null,importedForAutomation=true)
        return l.copy(entries=listOf(out,out.copy(id="in",signed=200,account=b)),planned=emptyList(),
            catalog=l.catalog.copy(groups=emptyList(),automations=emptyList(),trackers=emptyList()))
    }
    @Test fun groupSymbolEditPersistsMembersAndPostedBalances(){
        start()
        val l=simple(book).changeGroup(GroupChange.Create("duo","Duo","",null,setOf("out","in")))
        change{copy(ledger=l,panel=Panel.Groups)}
        hit("group-row-duo")
        hit("group-manage")
        hit("group-edit")
        hit("group-symbol")
        hit("group-symbol-Trip")
        recreateScreen()
        node("group-symbol-Trip").assertIsSelected()
        fixedButton("group-save")
        settle()
        assertEquals(GroupSymbol.Trip,book.catalog.groups.single().symbol)
        assertEquals(setOf("out","in"),book.catalog.groups.single().transactionIds)
        assertEquals(l.balances,book.balances)
    }
    @Test fun transferReviewHonorsDatesAllowsSkippingAndLinksBothSidesOnlyAfterConfirmation(){
        start()
        val l=simple(book)
        change{copy(ledger=l,panel=Panel.TransferScan)}
        hit("transfer-scope")
        enter("scan-until",l.asOf.minusDays(1).toString())
        hit("transfer-scan")
        settle()
        assertTrue(state.optimizeScan!!.candidates.isEmpty())
        enter("scan-until",l.asOf.toString())
        hit("transfer-scan")
        settle()
        recreateScreen()
        node("scan-until").assertTextContains(l.asOf.toString())
        assertEquals(1,state.optimizeScan!!.candidates.size)
        hit("transfer-scope")
        hit("scan-skip-0")
        ui.onNodeWithTag("transfer-pair-0").assertDoesNotExist()
        hit("scan-reset-skipped")
        hit("transfer-pair-0")
        assertSame(l,book)
        fixedButton("transfer-confirm")
        settle()
        assertTrue(book.entries.all{it.isTransfer})
        assertEquals(l.balances,book.balances)
    }
    @Test fun duplicateReviewKeepsChosenRowAndMatchesPreviewedBalance(){
        start()
        val original=simple(book)
        val first=original.entries.first()
        val l=original.copy(entries=original.entries+first.copy(id="duplicate"))
        change{copy(ledger=l,panel=Panel.Reconciliation)}
        hit("reconcile-group-0")
        hit("reconcile-keep-out")
        recreateScreen()
        assertSame(l,book)
        fixedButton("reconcile-confirm")
        settle()
        assertEquals(original.balances,book.balances)
        assertEquals(original.entries,book.entries)
        assertTrue(book.deleted.any{it.key=="duplicate"})
    }
    private fun automated(l:Ledger):Ledger{
        val rule=AutoRule("a","Coffee",conditions=listOf(AutoCondition(text="coffee")),
            actions=listOf(AutoAction(AutoActionKind.Note,note="Morning")))
        return simple(l).saveRule(rule).saveRule(rule.copy(id="b",name="Disabled",enabled=false))
    }
    @Test fun ruleFiltersHideOtherStatusesAndKeepUnfilteredPriority(){
        start()
        val l=automated(book)
        change{copy(ledger=l,panel=Panel.Automations)}
        hit("auto-filter")
        hit("auto-filter-2")
        recreateScreen()
        ui.onNodeWithTag("auto-rule-a").assertDoesNotExist()
        hit("auto-rule-b")
        assertEquals("b",state.autoDraft!!.id)
        assertSame(l,book)
    }
    @Test fun importedRuleDraftBindsAccountAndSavesWithoutRunningHistory(){
        start()
        val l=simple(book)
        change{copy(ledger=l,panel=Panel.Automations)}
        hit("auto-create")
        hit("rule-from-entry")
        hit("rule-seed-0")
        recreateScreen()
        val draft=state.autoDraft!!
        assertEquals(l.entries.first().account.id,draft.conditions.last().ids.single())
        assertSame(l,book)
        fixedButton("auto-save")
        assertEquals(draft,book.catalog.automations.single())
        assertEquals(l.entries,book.entries)
    }
    @Test fun editedRuleReplaysThenSavesWithoutRewritingRecords(){
        start()
        val l=automated(book)
        change{copy(ledger=l,panel=Panel.Automations)}
        hit("auto-rule-a")
        enter("auto-a-0-note","Evening")
        hit("rule-impact")
        recreateScreen()
        node("rule-revised").assertTextEquals("Hasil berubah 2")
        assertSame(l,book)
        fixedButton("auto-save")
        assertEquals("Evening",book.rule("a")!!.actions.single().note)
        assertEquals(l.entries,book.entries)
    }


    @Test fun categoryOrderCannotMoveTheFirstSiblingAboveItsParent(){
        start()
        val original=book
        val siblings=book.orderedCategories().filter{it.parentId==null}
        change{copy(panel=Panel.Categories)}
        hit("category-move")
        hit("move-select-"+siblings[1].id)
        recreateScreen()
        hit("move-category--1")
        node("move-category--1").assertIsNotEnabled()
        assertEquals(siblings[1].id,book.orderedCategories().first().id)
        assertEquals(original.entries,book.entries)
    }
    @Test fun calendarOpensTheMatchingTagAndPausingRemovesItFromUpcoming(){
        start()
        val id=book.catalog.tags.first().id
        change{copy(panel=Panel.TagDirectory,tagAlerts=listOf(TagAlert(id,TagCadence.Immediate)))}
        hit("tag-calendar")
        recreateScreen()
        hit("reminder-0")
        assertEquals(id,state.selectedEntityId)
        assertEquals(Panel.TagDetail,state.panel)
        hit("tag-alerts")
        hit("tag-alert-toggle-0")
        assertFalse(state.tagAlerts.single().enabled)
        change{back()}
        hit("tag-calendar")
        ui.onNodeWithTag("reminder-0").assertDoesNotExist()
    }
    @Test fun payeeSelectionNeedsConfirmationAndDoesNotAffectOtherRecipients(){
        start()
        val original=book
        val first=original.catalog.payees.first()
        change{copy(panel=Panel.PayeeDirectory)}
        hit("payee-batch")
        hit("payee-batch-mode-Off")
        hit("batch-payee-"+first.id)
        recreateScreen()
        hit("payee-batch-review")
        assertSame(original,book)
        hit("payee-batch-apply")
        assertEquals(PayeeCategoryMode.Off,book.catalog.payees.first().categoryMode)
        assertEquals(original.catalog.payees.drop(1),book.catalog.payees.drop(1))
        assertEquals(original.entries,book.entries)
    }
    @Test fun pastPayeeTagsAreAdditiveReviewedAndUndoable(){
        start()
        val original=simple(book)
        val tag=original.catalog.tags.first().id
        val p=original.catalog.payees.first().copy(defaultTags=setOf(tag))
        val out=original.entries.first().copy(payeeId=p.id)
        val l=original.copy(entries=listOf(out,original.entries.last()),
            catalog=original.catalog.copy(payees=listOf(p)+original.catalog.payees.drop(1)))
        change{copy(ledger=l,panel=Panel.PayeeDetail,selectedEntityId=p.id)}
        hit("existing-payee-tags")
        recreateScreen()
        hit("existing-review")
        assertSame(l,book)
        hit("existing-cancel")
        assertSame(l,book)
        hit("existing-review")
        hit("existing-confirm")
        assertEquals(out.copy(tagIds=setOf(tag)),book.entries.first())
        assertEquals(l.entries.last(),book.entries.last())
        assertEquals(l.balances,book.balances)
        ui.runOnIdle{model.undo()}
        assertEquals(l,book)
    }


    @Test fun reversePaymentShowsBalanceAndRequiresExplicitConfirmation(){
        start()
        val bill=scheduled(book)
        val original=book.copy(bills=listOf(bill))
        val paid=original.changeBill(BillChange.Pay(bill.id,original.asOf,true,"from-bill"))
        change{copy(panel=Panel.BillDetail,ledger=paid,selectedBillId=bill.id)}
        hit("bill-tab-1")
        hit("payment-history-actions")
        hit("payment-reverse")
        node("payment-balance").assertExists()
        recreateScreen()
        ui.onNodeWithTag("payment-commit").assertDoesNotExist()
        assertSame(paid,book)
        hit("payment-reverse")
        hit("payment-cancel")
        assertSame(paid,book)
        hit("payment-reverse")
        hit("payment-commit")
        settle()
        assertEquals(original.balances,book.balances)
        assertEquals(original.deleted,book.deleted)
        assertFalse(book.entries.any{it.id=="from-bill"})
        assertEquals(original.asOf,book.bills.single().due)
    }

    @Test fun matchTwoExistingPaymentsWithReviewCancellationAndOneCommit(){
        start()
        val first=scheduled(book)
        val second=first.copy(id="water",name="Water",expectedAmount=300L)
        val row=simple(book).entries.first()
        val before=book.copy(entries=listOf(row,row.copy(id="tap",signed=-300)),
            planned=emptyList(),bills=listOf(first,second),refunds=emptyList())
        change{copy(panel=Panel.Bills,ledger=before)}
        hit("match-review")
        hit("suggested-bill-test")
        hit("suggested-bill-water")
        hit("suggestions-review")
        hit("suggestions-cancel")
        assertSame(before,book)
        hit("suggestions-review")
        hit("suggestions-apply")
        settle()
        assertEquals(setOf("out","tap"),book.bills.map{it.periods.single().transactionId}.toSet())
        assertEquals(before.balances,book.balances)
        assertEquals(before.entries,book.entries)
        assertTrue(book.billSuggestions().isEmpty())
    }

    @Test fun reviewingBudgetShortfallAndCancellingKeepsCashAndAssignments(){
        start()
        val cat=book.categories.filter{!it.protected && it.parentId==null}
        val plan=initialBudget(java.time.YearMonth.from(book.asOf)).copy(lines=listOf(
            BudgetLine("food","Food",setOf(cat[0].id),50),
            BudgetLine("bus","Bus",setOf(cat[1].id),100),
            BudgetLine("fuel","Fuel",setOf(cat[2].id),80)))
        val row=simple(book).entries.first().copy(category=cat[0])
        val before=book.copy(entries=listOf(row),planned=emptyList(),refunds=emptyList(),
            catalog=book.catalog.copy(budget=plan,budgetHistory=emptyList()))
        change{copy(ledger=before,panel=Panel.Budget)}
        hit("budget-cover")
        hit("cover-gap-food")
        hit("cover-review")
        hit("cover-cancel")
        assertSame(before,book)
        hit("cover-review")
        hit("cover-apply")
        settle()
        assertEquals(listOf(200L,0L,30L),book.catalog.budget!!.lines.map{it.assigned})
        assertEquals(before.entries,book.entries)
        assertEquals(before.balances,book.balances)
        ui.onNodeWithTag("budget-cover").assertDoesNotExist()
    }
}
