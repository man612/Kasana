package id.lajur.lab

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.math.BigInteger

class ReportToolsTest {
    private val book by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun reopen(session:Session):Session{
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        return BookCodec.open(BookCodec.seal(session.committedBook()!!,key),key).session()
    }

    private val span get()=ReportSpan(book.asOf.minusMonths(10).withDayOfMonth(5),book.asOf.minusDays(1))

    @Test fun trendsClipQuarterAndYearTotalsToSelectedPeriod(){
        val r=book.rangeReport(span,PivotAxis.Category)
        for(width in listOf(1,3,12)){
            val groups=r.trendGroups(width)
            assertEquals(r.net,groups.sumOf{it.second.net})
            assertTrue(groups.isNotEmpty())
            for((period,line) in groups){
                assertTrue(period.from>=span.from && period.through<=span.through)
                val local=book.rangeReport(period,r.axis)
                assertEquals(local.expense,line.expense)
                assertEquals(local.income,line.income)
            }
        }
    }
    @Test fun cashFlowReconcilesEachSideWithoutCancellingOpposingPayments(){
        for(axis in PivotAxis.entries){
            val r=book.rangeReport(span,axis)
            for(incoming in listOf(true,false)){
                val pieces=r.flowParts(incoming)
                assertEquals(if(incoming)r.income else r.expense,pieces.sumOf{if(incoming)it.first.income else it.first.expense})
                assertTrue(pieces.all{it.second in BigInteger.ZERO..100.toBigInteger()})
            }
        }
    }
    @Test fun netWorthReplaysEveryActiveCloseEvenInAShortMonth(){
        for(account in book.accounts){
            val r=book.rangeReport(span.copy(account=account.id),PivotAxis.Account)
            val history=book.balanceTrail(r)
            assertEquals(span.through,history.ends.last().first)
            for((date,total) in history.ends)assertEquals(book.rangeReport(r.span.copy(through=date),r.axis).closing,total)
        }
    }
    @Test fun driversReconcileAcrossOpeningCorrectionsAndBothTransferSides(){
        val r=book.rangeReport(span,PivotAxis.Category)
        val data=book.balanceTrail(r)
        assertEquals(r.change,data.accounts.sumOf{it.second})
        for((a,value) in data.accounts)assertEquals(book.rangeReport(span.copy(account=a.id),r.axis).change,value)
        assertTrue(data.accounts.zipWithNext().all{it.first.second.abs()>=it.second.second.abs()})
    }
    @Test fun pivotViewPersistsAndCannotBeOverwrittenOrAppliedToAnotherBook(){
        val s=Session(ledger=book,panel=Panel.Report,report=ReportKind.Pivot)
        val view=PivotBookmark("Year",span.from.toString(),span.through.toString(),book.accounts.first().id,"Payee")
        val saved=s.editBookmark(book,view,false)
        assertEquals(listOf(view),reopen(saved).pivotBookmarks)
        assertSame(saved,saved.editBookmark(book,view.copy(name="YEAR"),false))
        assertSame(s,s.editBookmark(book.copy(),view,false))
        assertSame(s,s.editBookmark(book,view.copy(account="missing"),false))
        assertSame(s,s.editBookmark(book,view.copy(dimension="missing"),false))
        assertEquals(s,saved.editBookmark(book,view,true))
    }
    @Test fun fireUsesOnlyRequestedCompletedMonths(){
        for(period in listOf(3,6,12)){
            val seed=book.fireSeed(period)
            val recent=book.months.drop(1).take(period).take(seed.months)
            assertTrue(seed.months<=period)
            if(seed.annual!=null)assertEquals(Math.round(recent.map{it.expense.toDouble()}.average()*12),seed.annual!!)
        }
        assertTrue(runCatching{book.fireSeed(0)}.isFailure)
    }
    @Test fun contributionCustomMonthCountsIncludeOnlySelectedDeposits(){
        val event=PortfolioEvent("now",PortfolioEventKind.Deposit,book.asOf,100)
        val saved=book.savePortfolio(Portfolio("new","Test",events=listOf(event.copy(id="prior",date=book.asOf.minusMonths(4)),event)))
        for(n in 1..12){
            val review=saved.capitalReport(setOf("new"),n,false)
            assertEquals(n,review.periods.size)
            assertEquals(if(n>4)200L else 100L,review.net)
            assertEquals(review.net,saved.capitalReport(setOf("new"),n,true).net)
        }
    }
    @Test fun calculatorFindsSmallestWholeIdrContributionOrNoSolution(){
        val params=id.lajur.mobile.InvestmentProjectionParams(0.0,0.0,1,0.0,10.0)
        assertEquals(101L,params.requiredMonthly(1201,false))
        assertEquals(111L,params.requiredMonthly(1201,true))
        assertNull(params.copy(years=0).requiredMonthly(1,true))
        assertEquals(0L,params.copy(initialBalance=2000.0).requiredMonthly(1000,true))
    }

}
