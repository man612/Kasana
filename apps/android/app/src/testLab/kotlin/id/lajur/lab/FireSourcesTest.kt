package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test
class FireSourcesTest{
    private val l by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    @Test fun manualPortfolioAndVentureRequireCompleteMarksAndExplicitChoice(){
        val baseline=l.fireSources()
        var next=l.savePortfolio(Portfolio("p","Portfolio uji"))
            .savePortfolioEvent("p",PortfolioEvent("dep",PortfolioEventKind.Deposit,l.asOf,100000))
            .savePortfolioEvent("p",PortfolioEvent("buy",PortfolioEventKind.Buy,l.asOf,symbol="TEST",units=10,price=5000))
        assertNull(next.fireSources().portfolios)
        assertNull(next.fireSources().assumptions(setOf(FireSource.Portfolio)))
        assertEquals(baseline.assumptions(emptySet()),next.fireSources().assumptions(emptySet()))
        next=next.savePortfolioEvent("p",PortfolioEvent("mark",PortfolioEventKind.Price,l.asOf,symbol="TEST",price=6000))
            .saveVentureDeal(VentureDeal("v","Venture uji",l.asOf,principal=250000))
            .addVentureEvent("v",VentureEvent("initial",VentureEventKind.Initial,l.asOf))
        val snapshot=next.fireSources()
        assertEquals(110000L,snapshot.portfolios)
        assertEquals(250000L,snapshot.ventures)
        assertEquals((baseline.cashAssets+360000L) to baseline.cashDebt,snapshot.assumptions(setOf(FireSource.Portfolio,FireSource.Venture)))
        assertEquals(l.balances,next.balances)
        next=next.addVentureEvent("v",VentureEvent("distribution",VentureEventKind.Distribution,l.asOf,gross=10000))
        assertNull(next.fireSources().assumptions(setOf(FireSource.Venture)))
    }
    @Test fun loanIsFixedLiabilityAndUnknownOrOutOfBoundsValueBlocksApply(){
        val s=FireSourceSnapshot(100,20,null,50,80,40)
        assertEquals(180L to 60L,s.assumptions(setOf(FireSource.Vehicle,FireSource.Loan)))
        assertNull(s.assumptions(setOf(FireSource.Portfolio)))
        assertNull(s.copy(cashAssets=ACCOUNT_INPUT_LIMIT).assumptions(setOf(FireSource.Vehicle)))
    }
}
