package id.lajur.lab

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.math.BigInteger

class AssetReviewTest {
    private val book by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun reopen(session:Session):Session{
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        return BookCodec.open(BookCodec.seal(session.committedBook()!!,key),key).session()
    }

    private val day get()=book.asOf
    private val a get()=book.activeManual().first()
    private fun plan(id:String,offset:Long,value:Long)=Entry(id,day.plusDays(offset),a,book.defaultCategory,
        "Plan",value,"cash",null,isPlanned=true)
    private val loan by lazy{book.changeLoan(LoanChange.Save("loan","Example",LoanKind.Personal,
        12000000,10000000,12.0,24,day.minusMonths(2),900000,1000000,31,"Example","123",true))}
    private val vehicle by lazy{book.changeVehicle(VehicleChange.Save("car","Test","Sample","Sedan","",2024,
        "AB 1234 CD",12000,100000000,day.minusYears(1),VehicleMethod(VehicleType.Sedan,VehiclePreset.Default),true))}
    private val deal get()=VentureDeal("venture","Test",day.minusDays(8),"example",principal=100000,expectedExit=day.plusDays(1),
        events=listOf(VentureEvent("first",VentureEventKind.Initial,day.minusDays(8)),
            VentureEvent("cash",VentureEventKind.Distribution,day.minusDays(2),20000,3000)))

    @Test fun dashboardIncludesTodayThroughSixDaysAndExcludesTransfers(){
        val l=book.copy(planned=listOf(plan("future",7,10),plan("last",6,-20),plan("today",0,50),
            plan("transfer",2,100).copy(transfer="linked")))
        assertEquals(listOf("today","last"),l.weekAhead().map{it.id})
        assertEquals(book.balances,l.balances)
    }
    @Test fun accountsDetectFirstNegativeDailyCloseNotIntradayDips(){
        val n=book.balances.getValue(a)
        val l=book.copy(planned=listOf(plan("out",1,-n-100),plan("in",1,200),plan("later",2,-120)))
        val risk=l.forwardBalances(30).shortfalls().single()
        assertEquals(a,risk.first)
        assertEquals(day.plusDays(2),risk.second.date)
        assertEquals((-20).toBigInteger(),risk.second.closing)
    }
    @Test fun detailRangeStopsAtCutoffAndCarriesTransfersToTheRightDay(){
        val l=book.copy(planned=listOf(plan("debit",7,-400).copy(transfer="pair"),plan("in",8,500)))
        val days=l.forwardBalances(7).getValue(a)
        assertEquals(400.toBigInteger(),days.single().expense)
        assertEquals((book.balances.getValue(a)+100).toBigInteger(),l.forwardBalances(30).getValue(a).last().closing)
        assertEquals(book.entries,l.entries)
    }
    @Test fun inventoryShowsActualValueDifferenceNotNewSpending(){
        val pair=vehicle.vehicleChanges().single()
        assertEquals(vehicle.vehicleBalance(pair.first.id).toBigInteger()-100000000.toBigInteger(),pair.second)
        assertEquals(book.entries.filter{it.isCashFlow},vehicle.entries.filter{it.isCashFlow})
    }
    @Test fun vehicleOutlookKeepsRecordedAnchorUnchanged(){
        val v=vehicle.catalog.vehicles.single()
        val future=v.annualValues(day)
        assertEquals(5,future.size)
        assertEquals(day.plusYears(5),future.last().first)
        assertTrue(future.zipWithNext().all{it.first.second>=it.second.second})
        assertEquals(vehicleValue(v.anchor,day.plusYears(1)),future.first().second)
    }
    @Test fun loanCalendarMonthlyAmountsMatchInterestAndPrincipal(){
        val plan=loan.loanCalendar()
        assertEquals(0,plan.missing)
        val rows=loan.loan("loan")!!.schedule(10000000,day,1000000)
        assertEquals(rows.filter{YearMonth.from(it.date!!)<YearMonth.from(day).plusMonths(12)}
            .sumOf{it.interest+it.principal}.toBigInteger(),plan.months.values.sumOf{it})
        assertTrue(plan.months.size in 1..12)
    }
    @Test fun loanPrepaymentDoesNotMutateOutstandingPrincipal(){
        val p=loan.loan("loan")!!
        val delta=p.prepayment(10000000,2000000)!!
        assertTrue(delta.first>0 && delta.second>0)
        assertNull(p.prepayment(10000000,10000001))
        assertEquals(10000000L,loan.outstanding("loan"))
    }
    @Test fun holdingsAcrossPortfoliosKeepMissingMarketValuesUnknown(){
        fun holding(price:Long?)=PortfolioBalance(0,listOf(HoldingPosition("ABC",3,120,price)),0,0,0,0)
        val row=listOf(holding(50),holding(null)).exposures().single()
        assertEquals(6.toBigInteger(),row.units)
        assertNull(row.amount)
        assertEquals(270.toBigInteger(),listOf(holding(50),holding(40)).exposures().single().amount)
    }
    @Test fun portfolioIncomeCombinesTradeAndStandaloneFeesOnlyOnce(){
        val p=Portfolio("p","Test",events=listOf(PortfolioEvent("d",PortfolioEventKind.Dividend,day,500),
            PortfolioEvent("fee",PortfolioEventKind.Fee,day,20),PortfolioEvent("buy",PortfolioEventKind.Buy,day,
                symbol="ABC",units=1,price=100,fee=4),PortfolioEvent("fund",PortfolioEventKind.Deposit,day,200)))
        assertEquals(500.toBigInteger() to 24.toBigInteger(),p.incomeCalendar().getValue(YearMonth.from(day)))
    }
    @Test fun ventureExpectedExitsExcludeUnfundedAndUndatedDeals(){
        val l=book.copy(catalog=book.catalog.copy(ventureDeals=listOf(deal,deal.copy(id="none",expectedExit=null),
            deal.copy(id="unfunded",events=emptyList()))))
        assertEquals(listOf(deal),l.ventureExits())
    }
    @Test fun platformSeparatesNetDistributionsFromIncompleteValuations(){
        val l=book.copy(catalog=book.catalog.copy(ventureDeals=listOf(deal,deal.copy(id="other",platformId=null))))
        val result=l.platformReview("example")
        assertEquals(1,result.funded)
        assertEquals(17000.toBigInteger(),result.proceeds)
        assertNull(result.valuation)
    }
    @Test fun dealHistoryNeverReadsFutureDistributions(){
        assertNull(deal.historyAt(day.minusDays(9)))
        assertEquals(100000L,deal.historyAt(day.minusDays(3))!!.nav)
        assertEquals(0L,deal.historyAt(day.minusDays(3))!!.distributions)
        assertEquals(deal.metrics(day),deal.historyAt(day))
    }

}
