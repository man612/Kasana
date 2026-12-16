package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class PortfolioNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private val date get()=ledger.asOf
    private val p=Portfolio("portfolio","Portofolio sintetis")
    private fun deposit(id:String="deposit",amount:Long=100_000L)=PortfolioEvent(id,PortfolioEventKind.Deposit,date,amount)
    private fun buy(id:String="buy",units:Long=10,price:Long=5000,fee:Long=1000)=PortfolioEvent(id,PortfolioEventKind.Buy,date,symbol="TEST",units=units,price=price,fee=fee)
    private fun sell(units:Long=4)=PortfolioEvent("sell",PortfolioEventKind.Sell,date,symbol="TEST",units=units,price=6000,fee=500)
    @Test fun cashCostBasisAndUnpricedPositionsAreExact(){
        var l=ledger.savePortfolio(p)
        l=l.savePortfolioEvent(p.id,deposit()).savePortfolioEvent(p.id,buy())
        var b=l.portfolio(p.id)!!.balance(date)
        assertEquals(49_000L,b.cash)
        assertEquals(51_000L,b.basis)
        assertEquals(1,b.missingPrices)
        assertNull(b.total)
        l=l.savePortfolioEvent(p.id,sell()).savePortfolioEvent(p.id,PortfolioEvent("price",PortfolioEventKind.Price,date,symbol="TEST",price=7000))
        b=l.portfolio(p.id)!!.balance(date)
        assertEquals(72_500L,b.cash)
        assertEquals(30_600L,b.basis)
        assertEquals(6L,b.holdings.single().units)
        assertEquals(3100L,b.realized)
        assertEquals(11_400L,b.unrealized)
        assertEquals(114_500L,b.total)
        assertEquals(100_000L,b.contributions)
        assertEquals(ledger.balances,l.balances)
        assertEquals(ledger.entries,l.entries)
    }
    @Test fun rejectsInsufficientCashUnitsInvalidReplayAndBadDeletion(){
        val base=ledger.savePortfolio(p)
        fun reject(action:()->Unit){assertTrue(runCatching(action).isFailure)}
        reject{base.savePortfolioEvent(p.id,buy())}
        val l=base.savePortfolioEvent(p.id,deposit()).savePortfolioEvent(p.id,buy())
        reject{l.savePortfolioEvent(p.id,sell(11))}
        reject{l.removePortfolioEvent(p.id,"deposit")}
        reject{l.savePortfolioEvent(p.id,deposit(amount=1000))}
        reject{l.savePortfolioEvent(p.id,buy("bad",0))}
        assertEquals(49_000L,l.portfolio(p.id)!!.balance(date).cash)
    }
    @Test fun onlyExternalDepositsAndWithdrawalsCountAsContributions(){
        val l=ledger.savePortfolio(p).savePortfolioEvent(p.id,deposit()).savePortfolioEvent(p.id,buy())
            .savePortfolioEvent(p.id,PortfolioEvent("dividend",PortfolioEventKind.Dividend,date,5000))
            .savePortfolioEvent(p.id,PortfolioEvent("withdraw",PortfolioEventKind.Withdraw,date,10_000))
        assertEquals(90_000L,l.portfolioContributions(setOf(p.id),3).sumOf{it.second})
        assertEquals(5000L,l.portfolio(p.id)!!.balance(date).dividends)
        val deleted=l.deletePortfolio(p.id)
        assertEquals(ledger.balances,deleted.balances)
        assertTrue(deleted.catalog.portfolios.isEmpty())
    }
}
