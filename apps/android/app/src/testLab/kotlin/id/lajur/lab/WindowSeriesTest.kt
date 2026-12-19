package id.lajur.lab

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.math.BigInteger

class WindowSeriesTest {
    private val book by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun reopen(session:Session):Session{
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        return BookCodec.open(BookCodec.seal(session.committedBook()!!,key),key).session()
    }

    private val span get()=ReportSpan(book.asOf.minusMonths(6).withDayOfMonth(4),book.asOf)

    @Test fun everyCashWindowIncludesQuietIntervalsAndMatchesJournalAndClosingBalances(){
        for(period in GridPeriod.entries){
            val rows=book.windowSeries(span,period,emptyList())!!
            assertEquals(span.from,rows.first().span.from)
            assertEquals(span.through,rows.last().span.through)
            for((i,r) in rows.withIndex()){
                val report=book.rangeReport(r.span,PivotAxis.Account)
                assertEquals(report.net.toBigInteger(),r.net)
                assertEquals(report.closing,r.assets-r.liabilities)
                val recent=rows.take(i+1).takeLast(3)
                val mean=recent.sumOf{it.net}.toBigDecimal().divide(recent.size.toBigDecimal(),0,java.math.RoundingMode.HALF_UP)
                assertEquals(mean.toBigInteger(),r.average)
            }
            assertEquals(book.rangeReport(span,PivotAxis.Account).net.toBigInteger(),rows.last().saved)
        }
        assertNull(ReportSpan(span.through.minusYears(20),span.through).columns(GridPeriod.Week))
    }

    @Test fun splitCreditAndOverlappingTagsReconcileToJournalForEveryGridGrouping(){
        val purchase=book.entries.first{it.refundable() && it.signed < -2000}
        val c=book.categories.first{it!=purchase.category && !it.protected}
        val credit=book.entries.first{it.refundable() && it.signed>2000}
        val raw=purchase.copy(date=book.asOf.minusDays(15),splits=listOf(SplitAllocation(c,1800)),tagIds=setOf("t1","t2"))
        val l=book.copy(entries=listOf(raw,credit.copy(date=book.asOf)))
            .changeRefund(RefundShare(credit.id,purchase.id,600,c.id),false)
        for(by in GridBy.entries)for(freq in GridPeriod.entries)for(income in listOf(true,false)){
            val grid=l.periodGrid(span,GridOptions(by,freq,income))!!
            assertEquals((if(income)credit.signed-600 else -purchase.signed-600).toBigInteger(),grid.unique)
            if(by==GridBy.Tag && !income)assertEquals(grid.unique*2.toBigInteger(),grid.rows.sumOf{it.total})
            for(row in grid.rows)for((i,column) in grid.columns.withIndex()){
                val filter=column.filter().copy(kind=if(income)Kind.Income else Kind.Expense,source=JournalSource.Grid(by,row.key))
                val journal=l.journalResult(JournalQuery("",filter,YearMonth.from(book.asOf)))
                assertEquals(row.value(i),journal.net.toBigInteger().abs())
            }
        }
    }

    @Test fun marksDoNotTravelBackwardsAndGrowthExcludesExternalCapital(){
        val today=book.asOf
        val first=today.minusDays(3)
        val portfolio=Portfolio("span","Span",events=listOf(
            PortfolioEvent("cash",PortfolioEventKind.Deposit,first,1000),
            PortfolioEvent("buy",PortfolioEventKind.Buy,first.plusDays(1),symbol="A",price=300,units=2),
            PortfolioEvent("price",PortfolioEventKind.Price,first.plusDays(2),symbol="A",price=400),
            PortfolioEvent("div",PortfolioEventKind.Dividend,today,40),
            PortfolioEvent("withdraw",PortfolioEventKind.Withdraw,today,200)))
        val series=listOf(portfolio).capitalSeries(List(4){val d=first.plusDays(it.toLong());ReportSpan(d,d)})
        assertEquals(listOf(1000,null,1200,1040),series.map{it.close?.toInt()})
        assertEquals(listOf(0,null,null,40),series.map{it.gain?.toInt()})
        assertEquals(listOf(0,null,200,240),series.map{it.growth?.toInt()})
        assertEquals(800.toBigInteger(),series.sumOf{it.flow})
    }

    @Test fun savedGridConfigurationRoundTripsThroughCommittedBook(){
        val settings=GridOptions(GridBy.Tag,GridPeriod.Week,true,true,false,false)
        val v=PivotBookmark("Custom",span.from.toString(),span.through.toString(),null,"Category",settings)
        assertEquals(v,reopen(Session(ledger=book,pivotBookmarks=listOf(v))).pivotBookmarks.single())
    }

}
