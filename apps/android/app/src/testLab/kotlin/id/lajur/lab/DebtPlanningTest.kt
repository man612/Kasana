package id.lajur.lab

import java.io.File
import java.time.LocalDate
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test

class DebtPlanningTest{
    private val book by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private val jan=LocalDate.of(2024,1,30)
    private fun create(id:String="debt")=LoanChange.Save(id,"Debt $id",LoanKind.Other,12000,10000,12.0,24,
        book.asOf.minusMonths(2),100,1000,31,"","",true)
    private fun fresh()=book.changeLoan(create())
    private fun pay(id:String,amount:Long)=LoanChange.Pay("debt",book.manualAccounts().first().id,amount,id)
    private fun reopen(l:Ledger):Ledger{
        val key=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val snapshot=requireNotNull(Session(ledger=l).committedBook())
        return BookCodec.open(BookCodec.seal(snapshot,key),key).session().ledger!!
    }
    @Test fun aggregateExcludesPaidAndArchivedAndUsesOutstandingWeights(){
        val l=fresh().changeLoan(create("b").copy(original=30000,outstanding=30000,annualRate=4.0,plannedPayment=null,paymentDay=null))
            .changeLoan(create("c").copy(outstanding=0)).changeLoan(create("d")).changeLoan(LoanChange.Archive("d",true))
        val result=l.debtOverview()
        assertEquals(listOf("debt","b"),result.items.map{it.loan.id})
        assertEquals(6.0,result.apr!!,1e-9)
        assertEquals(2000.0/42000,result.repaid!!,1e-9)
        assertEquals(1,result.unplanned)
        assertEquals(1000.toBigInteger(),result.planned)
        assertEquals(result.items.first().interest!!.toBigInteger(),result.remainingInterest)
        assertNull(book.debtOverview().apr)
        assertNull(book.debtOverview().repaid)
    }
    @Test fun keepsEndOfMonthAnchorAndRoundsOnlyTheDisplayedCumulativeAmounts(){
        val loan=fresh().loan("debt")!!.copy(start=jan,anchor=jan)
        val steps=loan.schedule(10000,jan,1000)
        assertEquals(listOf("2024-01-31","2024-02-29","2024-03-31"),steps.take(3).map{it.date.toString()})
        val next=loan.schedule(10000,jan.plusYears(1),1000)
        assertEquals(listOf("2025-01-31","2025-02-28","2025-03-31"),next.take(3).map{it.date.toString()})
        assertEquals(loan.start.withDayOfMonth(31),loan.schedule(10000,jan.minusYears(1),1000).first().date)
        assertEquals(100L,steps.first().interest)
        assertEquals(900L,steps.first().principal)
        assertEquals(10000L,steps.sumOf{it.principal})
        assertEquals(0L,steps.last().balance)
        assertTrue(steps.last().principal+steps.last().interest<1000L)
        assertNull(loan.copy(paymentDay=null).schedule(10000,jan,1000).first().date)
        assertTrue(loan.schedule(10000,jan,100).isEmpty())
    }
    @Test fun deadlineSolverFindsMinimumWholePaymentForEveryTerm(){
        val loan=fresh().loan("debt")!!.copy(minPayment=null)
        for(rate in listOf(0.0,1.75,12.0,55.5,99.9999))for(term in listOf(1,2,12,120,600,1200)){
            val p=loan.copy(annualRate=rate)
            val payment=p.paymentBy(10000,term)!!
            assertTrue(p.schedule(10000,jan,payment).size in 1..term)
            assertFalse(p.schedule(10000,jan,payment-1).size in 1..term)
        }
        assertNull(loan.paymentBy(10000,0))
        assertNull(loan.paymentBy(10000,1201))
        assertNull(loan.paymentBy(ACCOUNT_INPUT_LIMIT,1))
        assertEquals(2000L,loan.copy(minPayment=2000).paymentBy(10000,24))
    }
    @Test fun approvedPlanUpdatesTimelineOnceAndNeverPosts(){
        val l=fresh()
        val next=reopen(l.changeLoan(LoanChange.Plan("debt",1500)))
        assertEquals(l.balances,next.balances)
        assertEquals(l.entries,next.entries)
        assertEquals(1500L,next.loan("debt")!!.plannedPayment)
        assertEquals(LoanEvent(LoanEventKind.PlannedPayment,l.asOf,"1000","1500"),next.loan("debt")!!.events.single())
        for(n in listOf(0L,90L,100L,1500L))assertTrue(runCatching{next.changeLoan(LoanChange.Plan("debt",n))}.isFailure)
        val locked=next.changeLoan(LoanChange.Archive("debt",true))
        assertTrue(runCatching{locked.changeLoan(LoanChange.Plan("debt",2000))}.isFailure)
    }
    @Test fun principalHistorySeparatesCorrectionFromPaymentAndTracksSettlement(){
        val l=fresh().changeLoan(pay("p-1",1000)).changeLoan(LoanChange.Correct("debt",8200,"debt-correct"))
        val journey=l.principalJourney(l.loan("debt")!!)
        assertEquals(PrincipalDay(book.asOf,1000,-800,8200),journey.days.single())
        assertNull(journey.closed)
        val settled=l.changeLoan(pay("p-2",8200))
        val end=settled.principalJourney(settled.loan("debt")!!)
        assertEquals(book.asOf,end.closed)
        assertEquals(2L,end.duration)
        assertEquals(22L,end.early)
        assertTrue(settled.debtOverview().items.isEmpty())
    }
    @Test fun existingBillPaymentIsNeverOfferedOrConvertedIntoDebt(){
        val l=fresh()
        val a=l.manualAccounts().first()
        val c=book.categories.first{!it.protected}
        val b=Bill("service","Service",l.asOf,1000,BillType.Bill,BillFrequency.Monthly,
            Kind.Expense,true,l.asOf,null,1,a.id,c.id)
        val row=Entry("paid-once",l.asOf,a,c,"Service",-1000,"cash",null)
        val start=l.copy(entries=listOf(row),bills=listOf(b))
        assertEquals(listOf(row),start.loanLinkCandidates("debt"))
        val linked=start.changeBill(BillChange.Match(b.id,l.asOf,row.id))
        assertTrue(linked.loanLinkCandidates("debt").isEmpty())
        assertTrue(runCatching{linked.changeLoan(LoanChange.Link("debt",setOf(row.id)))}.isFailure)
    }
}
