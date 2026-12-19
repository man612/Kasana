package id.lajur.lab

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class InvestmentReturnsTest{
    private val start=LocalDate.of(2025,1,1)
    private val last=start.plusDays(365)
    private val deposit=PortfolioEvent("d",PortfolioEventKind.Deposit,start,1000)
    private val buy=PortfolioEvent("b",PortfolioEventKind.Buy,start,symbol="A",price=100,units=10)
    private val price=PortfolioEvent("p",PortfolioEventKind.Price,start,symbol="A",price=100)
    private val later=price.copy(id="end",date=last,price=120)
    private val book=Portfolio("portfolio","Coffee",events=listOf(deposit,buy,price,later))
    private val venture=VentureDeal("deal","Plant",start,principal=1000,entryFee=50,
        events=listOf(VentureEvent("initial",VentureEventKind.Initial,start)))
    @Test fun twoYearsOfPriceGrowthAndCutoffs(){
        val end=start.plusDays(730)
        val rows=book.copy(events=book.events+later.copy(id="year2",date=end,price=144))
        val first=rows.performance(last)
        assertEquals(1200L,first.value)
        assertEquals(0.20,first.annual!!,1e-10)
        assertEquals(0.44,rows.performance(end).cumulative!!,1e-10)
        assertEquals(0.20,rows.performance(end).annual!!,1e-10)
        assertNull(rows.performance(start).annual)
        assertNull(rows.performance(start.minusDays(1)).cumulative)
    }
    @Test fun quietDaysStillCountWhenAnnualizingAnOpenHolding(){
        val r=book.performance(start.plusDays(730))
        assertEquals(0.20,r.cumulative!!,1e-10)
        assertEquals(kotlin.math.sqrt(1.2)-1,r.annual!!,1e-10)
        assertEquals(last,r.oldestPrice)
    }
    @Test fun noBackfillFromLaterQuoteEvenIfFinalValueIsKnown(){
        val r=book.copy(events=book.events-price).performance(last)
        assertEquals(start,r.gap)
        assertEquals(1200L,r.value)
        assertNull(r.cumulative)
    }
    @Test fun cashFlowsNeverCreateArtificialGrowth(){
        val rows=listOf(deposit,deposit.copy(id="d2",date=last),
            PortfolioEvent("div",PortfolioEventKind.Dividend,last,120),
            PortfolioEvent("fee",PortfolioEventKind.Fee,last,20),
            PortfolioEvent("out",PortfolioEventKind.Withdraw,last,1500))
        val r=book.copy(events=rows).performance(last)
        assertEquals(600L,r.value)
        assertEquals(0.05,r.cumulative!!,1e-12)
    }
    @Test fun exactDayFundingSeparatesFlowsFromTradesAndExcludesDisabled(){
        val withdrawal=PortfolioEvent("out",PortfolioEventKind.Withdraw,last,20)
        val p=book.copy(events=book.events+deposit.copy(id="d2",date=last)+withdrawal)
        val list=listOf(p,p.copy(id="off",enabled=false))
        assertEquals(listOf(1000L,-20L),list.fundingRows(last,last).map{it.amount})
        assertTrue(runCatching{list.fundingRows(last,start)}.isFailure)
    }
    @Test fun microsoftIrregularCashFlowExample(){
        val days=listOf("2008-01-01","2008-03-01","2008-10-30","2009-02-15","2009-04-01")
        val amounts=listOf(-10000L,2750L,4250L,3250L,2750L)
        val flows=days.indices.map{CapitalFlow(LocalDate.parse(days[it]),amounts[it])}
        assertEquals(0.373362535,datedYield(flows.reversed())!!,1e-8)
    }
    @Test fun ambiguousNoTimeAndAllLossCasesStayUnavailable(){
        val paid=CapitalFlow(start,-100)
        assertNull(datedYield(listOf(paid,CapitalFlow(start,120))))
        assertNull(datedYield(listOf(paid)))
        assertNull(datedYield(listOf(paid,CapitalFlow(start.plusDays(1),100),CapitalFlow(start.plusDays(2),-80),CapitalFlow(last,100))))
        assertEquals(-0.5,datedYield(listOf(paid,CapitalFlow(last,50)))!!,1e-10)
    }
    @Test fun carryFeesAndFinalExitAreCountedOnce(){
        val deal=venture.copy(events=venture.events+VentureEvent("fee",VentureEventKind.FeePayment,start,50)+
            VentureEvent("exit",VentureEventKind.Exit,last,1400,80,0))
        val r=listOf(deal).ventureReturn(last.plusYears(1))
        assertEquals(0L,r.marked)
        assertEquals(0.20,r.annual!!,1e-10)
        assertNull(listOf(deal).ventureReturn(last.minusDays(1)).annual)
    }
    @Test fun requireSameDayResidualMarkForEveryOpenDeal(){
        val marked=venture.copy(events=venture.events+VentureEvent("mark",VentureEventKind.NavUpdate,last,nav=1155))
        assertEquals(0.10,listOf(marked).ventureReturn(last).annual!!,1e-10)
        assertNull(listOf(marked).ventureReturn(last.plusDays(1)).marked)
        assertNull(listOf(marked,venture.copy(id="new")).ventureReturn(last).annual)
    }
}
