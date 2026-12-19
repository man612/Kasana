package id.lajur.lab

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
    private val book get()=requireNotNull(state.ledger)
    private fun start(){
        ui.waitUntil(20000){state.firstRun || state.failed}
        ui.runOnIdle{model.exploreSample()}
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
    private fun hit(tag:String){
        node(tag).performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        ui.waitForIdle()
    }
    private fun enter(tag:String,text:String){
        node(tag).performScrollTo().performTextReplacement(text)
        ui.waitForIdle()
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
        node(tag+"-sum").assertTextEquals("Setoran bersih Rp75")
        assertEquals(175L,book.portfolio("active")!!.balance(book.asOf).cash)
        assertSame(funded,book)
    }
    @Test fun allInvestmentsComputeFromExactDate()=inspectCapital(Panel.Investments,"all-capital")
    @Test fun portfolioHistoryRespectsOpeningCutoff()=inspectCapital(Panel.PortfolioDetail,"book-capital")
    @Test fun contributionSummaryRecomputesAfterCustomDate()=inspectCapital(Panel.Report,"selected-capital")
}
