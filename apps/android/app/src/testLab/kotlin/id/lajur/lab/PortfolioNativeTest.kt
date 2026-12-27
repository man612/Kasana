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

    @Test fun contributionWindowsMatchCashEventsEvenAtCalendarBoundaries(){
        val prior=date.minusMonths(3)
        val first=p.copy(events=listOf(deposit("earlier",100).copy(date=prior),
            deposit("in",300),PortfolioEvent("out",PortfolioEventKind.Withdraw,date,50)))
        val second=Portfolio("second","Other",events=listOf(deposit("two",900)))
        val inactive=Portfolio("off","Disabled",enabled=false,events=listOf(deposit("ignored",1000)))
        val base=ledger.savePortfolio(first).savePortfolio(second).savePortfolio(inactive)
        for(span in listOf(3,6,12)) {
            val monthly=base.capitalReport(emptySet(),span,false)
            val quarterly=base.capitalReport(emptySet(),span,true)
            assertEquals(monthly.net,quarterly.net)
            assertEquals(base.portfolioContributions(emptySet(),span),monthly.periods.map{it.from to it.net})
            assertEquals(setOf("second",p.id),monthly.periods.first().amounts.keys)
            assertTrue(quarterly.periods.all{it.from.year==it.through.year && (it.from.monthValue-1)/3==(it.through.monthValue-1)/3})
            assertEquals(ledger.months.take(span).sumOf{it.income-it.expense}.toBigInteger(),monthly.savings)
        }
        val report=base.capitalReport(setOf(p.id),3,false)
        assertEquals(250L,report.net)
        assertEquals(100L,report.previous)
        assertEquals(150.toBigInteger(),report.change)
        assertEquals(prior,report.previousEnd)
        assertEquals(ledger.balances,base.balances)
    }
    @Test fun percentageHasNoZeroBaselineAndNeverOverflowsOrRoundsNegativeTiesAway(){
        fun percent(a:Long,b:Long)=contributionPercent(a.toBigInteger(),b.toBigInteger())
        assertNull(percent(1,0))
        assertNull(percent(1,-1))
        assertEquals(13.toBigInteger(),percent(1,8))
        assertEquals((-12).toBigInteger(),percent(-1,8))
        assertEquals((-17).toBigInteger(),percent(-1,6))
        assertEquals(Long.MAX_VALUE.toBigInteger()*100.toBigInteger(),percent(Long.MAX_VALUE,1))
    }

    @Test fun cp43SellingEverythingDiscardsQuotesBeforeSameDayReentry(){
        val mark=PortfolioEvent("quote",PortfolioEventKind.Price,date,symbol="TEST",price=6500)
        val old=p.copy(events=listOf(deposit(),buy(),mark,sell(10)))
        val reopened=old.withEvent(buy("again",2))
        assertEquals(listOf("again"),reopened.positionHistory("TEST",date).map{it.id})
        val unpriced=reopened.balance(date)
        assertNull(unpriced.total)
        assertNull(unpriced.holdings.single().priceDate)
        val book=ledger.savePortfolio(reopened)
        val key="p:"+p.id
        val first=book.investmentMarks(date).single{it.key==key}
        assertNull(first.value)
        assertNull(first.markDate)
        assertEquals(listOf("TEST"),first.missing)
        assertNull(book.fireSources().assumptions(setOf(FireSource.Portfolio)))
        val newer=mark.copy(id="latest",price=5500)
        val priced=book.savePortfolioEvent(p.id,newer)
        val simulated=reopened.withEvent(newer).balance(date)
        assertEquals(simulated,priced.portfolio(p.id)!!.balance(date))
        assertEquals(11000L,simulated.holdings.single().market)
        assertEquals(date,simulated.holdings.single().priceDate)
        assertEquals(simulated.cash+11000L,priced.investmentMarks(date).single{it.key==key}.value)
        assertEquals(ledger.entries,priced.entries)
        assertEquals(ledger.balances,priced.balances)
    }

    @Test fun cp43CashAndUnitsMatchPreviewForPartialSaleEditAndWrongOrder(){
        val base=p.copy(events=listOf(deposit(),buy(),sell()))
        val book=ledger.savePortfolio(base)
        for(q in 1L..10L){
            val sale=sell(q)
            val preview=base.withEvent(sale).balance(date)
            val actual=book.savePortfolioEvent(p.id,sale).portfolio(p.id)!!
            assertEquals(3,actual.events.size)
            assertEquals(preview,actual.balance(date))
            assertEquals(49000L+q*6000-500,preview.cash)
            assertEquals(10L-q,preview.holdings.sumOf{it.units})
            assertEquals(5100L*(10L-q),preview.basis)
            assertEquals(q*900L-500L,preview.realized)
        }
        val early=sell(3).copy(date=date.minusDays(1))
        for(e in listOf(early,sell(11),sell(1).copy(fee=6001),buy("excess",100))){
            assertTrue(runCatching{base.withEvent(e).balance(date)}.isFailure)
            assertTrue(runCatching{book.savePortfolioEvent(p.id,e)}.isFailure)
            assertEquals(base,book.portfolio(p.id))
        }
    }

    @Test fun cp43ImportNeverSilentlyAddsEmptyUnpricedOrRepeatedTrades(){
        val book=ledger.savePortfolio(p.copy(events=listOf(deposit(),buy())))
        val header="date,symbol,side,quantity,price,fee"
        for(raw in listOf("",header,header+"\n"))assertTrue(runCatching{parseCsv(raw)}.isFailure)
        val table=parseCsv(header+"\n$date,TEST,buy,10,5000,1000\n$date,TEST,buy,10,,0")
        val map=defaultPortfolioImportMap(table)
        val staged=book.previewPortfolioImport(p.id,table,map)
        assertEquals(listOf(PortfolioImportIssue.Duplicate,PortfolioImportIssue.Price),staged.rows.map{it.issue})
        assertTrue(staged.recommended.isEmpty())
        for(rows in listOf(emptySet(),setOf(1),setOf(2))){
            assertTrue(runCatching{book.importPortfolioTrades(p.id,table,map,rows,"reject")}.isFailure)
        }
        assertEquals(ledger.balances,book.balances)
    }

    @Test fun cp43LivingCostsUseSelectedFactorsAndRespectAllBoundaries(){
        val draft=FireDraft("120000000","0","48000000","5000000","3","3")
        fun estimate(d:FireDraft)=d.params()?.let{id.lajur.mobile.estimateFire(it)}
        val plan=estimate(draft)!!
        for(level in id.lajur.mobile.FireTarget.entries){
            val selected=estimate(draft.copy(target=level))!!
            assertEquals(selected.eta,plan.targetMonths[level])
            assertEquals(selected.target,plan.targets.getValue(level),0.0)
            assertEquals(selected.target,plan.monthlyCost(level)*300.0,0.01)
        }
        assertEquals(listOf(3000000L,4000000L,6000000L),id.lajur.mobile.FireTarget.entries.map(plan::monthlyCost))
        assertEquals(listOf(156,216,336),id.lajur.mobile.FireTarget.entries.map{plan.targetMonths[it]})
        assertEquals(0,estimate(draft.copy(assets="1200000000"))!!.eta)
        assertNull(estimate(draft.copy(contribution="0"))!!.eta)
        assertEquals(25,estimate(draft.copy(contribution="-5000000"))!!.series.size)
        assertEquals(1000000L,estimate(draft.copy(lean="0,25"))!!.monthlyCost(id.lajur.mobile.FireTarget.Lean))
        assertNull(estimate(draft.copy(annual="0")))
        assertNull(estimate(draft.copy(withdrawal="0")))
        assertNull(estimate(draft.copy(assets="1000000000000")))
        assertNotNull(estimate(draft.copy(annual="999999999999",returnPct="-10",inflation="15")))
    }
}
