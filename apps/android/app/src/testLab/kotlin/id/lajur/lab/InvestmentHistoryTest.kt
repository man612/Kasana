package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

internal fun Ledger.withTestInvestments(): Ledger {
    val start=months[1].points.first().date
    val p=Portfolio("lab","Dana hari tua",events=listOf(
        PortfolioEvent("dep",PortfolioEventKind.Deposit,start,500000),
        PortfolioEvent("buy",PortfolioEventKind.Buy,start,symbol="LAB",units=10,price=30000),
        PortfolioEvent("quote",PortfolioEventKind.Price,asOf,symbol="LAB",price=34000)))
    val d=VentureDeal("lab","Usaha kopi",start,principal=1000000,events=listOf(
        VentureEvent("start",VentureEventKind.Initial,start),
        VentureEvent("call",VentureEventKind.CapitalCall,asOf.minusDays(1),gross=50000),
        VentureEvent("nav",VentureEventKind.NavUpdate,asOf,nav=1200000)))
    return copy(catalog=catalog.copy(portfolios=listOf(p,p.copy(id="disabled",enabled=false)),ventureDeals=listOf(d)))
}

class InvestmentHistoryTest {
    private val initial by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }

    @Test fun futurePricesAndCapitalCallsDoNotLeakAcrossPeriods() {
        val l=initial.withTestInvestments()
        val keys=setOf("p:lab","v:lab")
        assertTrue(l.investmentMarks(l.months[2].points.last().date).isEmpty())
        val before=l.investmentMarks(l.months[1].points.last().date)
        assertEquals(2,before.size)
        assertEquals(listOf("LAB"),before.first().missing)
        assertNull(before.includedValue(keys))
        assertEquals(1000000L,before.includedValue(setOf("v:lab")))
        assertNull(l.investmentMarks(l.asOf.minusDays(1)).last().value)
        val now=l.investmentMarks(l.asOf)
        assertEquals(1740000L,now.includedValue(keys))
        assertEquals(40000L,now.first().gain)
        assertEquals(150000L,now.last().gain)
        assertEquals(540000L,l.fireSources().portfolios)
        assertEquals(1200000L,l.fireSources().ventures)
        assertEquals(5L,now.includedValue(emptySet(),5L))
        assertNull(now.includedValue(setOf("missing")))
        assertNull(now.includedValue(keys,Long.MAX_VALUE))
        assertEquals(initial.balances,l.balances)
        assertTrue(runCatching { l.investmentMarks(l.asOf.plusDays(1)) }.isFailure)
    }

    @Test fun comparableBudgetsMatchIndividualLinesAndClampShortMonths() {
        val ledger=initial.copy(asOf=java.time.LocalDate.of(2027,3,31))
        val plan=ledger.catalog.budget!!
        for (gap in 1..11) {
            val (a,b)=ledger.compareBudget(plan,gap)
            assertEquals(a.plan.end.toEpochDay()-a.plan.start.toEpochDay(),b.plan.end.toEpochDay()-b.plan.start.toEpochDay())
            if(gap==1) assertEquals(28,a.plan.end.minusDays(1).dayOfMonth)
            for (window in listOf(a,b)) {
                val expected=plan.lines.associate { it.id to ledger.budgetNet(it,window.plan) }
                assertEquals(expected,window.activity)
                assertEquals(plan.lines.sumOf { it.assigned } + expected.values.sum(),window.available)
            }
        }
        assertSame(plan,ledger.catalog.budget)
    }

    @Test fun everyPivotBreakdownReconcilesToDisplayedNetAndCount() {
        for(month in initial.months) for(axis in PivotAxis.entries) {
            val lines=mutableMapOf<String?,MutableMap<String,Long>>()
            val totals=initial.pivot(month,axis) { key,entry,amount ->
                assertNull(lines.getOrPut(key){mutableMapOf()}.put(entry.id,amount))
            }
            totals.forEach { row ->
                assertEquals(row.count,lines.getValue(row.key).size)
                assertEquals(row.net,lines.getValue(row.key).values.sum())
            }
        }
    }
}
