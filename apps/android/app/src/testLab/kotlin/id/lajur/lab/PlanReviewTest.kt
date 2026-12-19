package id.lajur.lab

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.math.BigInteger

class PlanReviewTest {
    private val book by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun reopen(session:Session):Session{
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        return BookCodec.open(BookCodec.seal(session.committedBook()!!,key),key).session()
    }

    private val a get()=book.manualAccounts().first()
    private val c get()=book.categories.first{!it.protected}
    private val day get()=book.asOf
    private fun entry(id:String,n:Long)=Entry(id,day,a,c,"Coffee",n,"cash",null)
    private val due get()=Bill("due","Coffee",day,100,BillType.Bill,BillFrequency.Monthly,Kind.Expense,
        true,day.minusMonths(1),null,day.dayOfMonth,a.id,c.id)
    private val plan get()=BudgetPlan("Plan",day,day.plusDays(1),listOf(BudgetLine("item","Item",setOf(c.id),200)))
    private val tracker get()=Tracker("focus","Focus",null,null,100,emptySet(),"#112233",rulesEnabled=false,manualLinks=setOf("one","two"))

    @Test fun unallocatedSpendExcludesOtherPeriodsAndAssignedCategories(){
        val l=book.copy(entries=listOf(entry("one",-100),entry("past",-8).copy(date=day.minusDays(1))))
        assertEquals(listOf(c to (-100).toBigInteger()),l.unassigned(plan.copy(lines=emptyList())))
        assertTrue(l.unassigned(plan).isEmpty())
    }
    @Test fun activeAndArchivedPlanAccountDetailsSumToAllocationActivity(){
        val other=book.manualAccounts().last()
        val l=book.copy(entries=listOf(entry("one",-100),entry("two",-70).copy(account=other)))
        val parts=l.accountBudget(plan)
        assertEquals(l.budgetNet(plan.lines.single(),plan).toBigInteger(),parts.values.sumOf{it.values.sumOf{n->n}})
        assertTrue(l.accountBudget(plan.copy(start=day.minusDays(1),end=day)).isEmpty())
    }
    @Test fun suggestionsExcludeAmbiguityOnEitherSide(){
        val l=book.copy(bills=listOf(due),entries=listOf(entry("one",-100)))
        assertEquals("one",l.billSuggestions().getValue(due.id).id)
        assertTrue(l.copy(bills=listOf(due,due.copy(id="other"))).billSuggestions().isEmpty())
        assertTrue(l.copy(entries=l.entries+entry("two",-100)).billSuggestions().isEmpty())
        val paid=l.changeBill(BillChange.Match(due.id,day,"one"))
        assertTrue(paid.billSuggestions().isEmpty())
        assertEquals(l.balances,paid.balances)
    }
    @Test fun timelineDoesNotAssumeUnlinkedPaymentsWereOnTime(){
        val l=book.copy(entries=listOf(entry("one",-100)))
        val b=due.copy(periods=listOf(BillPeriod(day.minusDays(2),BillPeriodStatus.Paid,"one"),
            BillPeriod(day,BillPeriodStatus.Paid)))
        assertEquals(listOf(null,2L),l.paymentTimeline(b).map{it.offset})
    }
    @Test fun activeLimitHighlightsExcludeEndedAndPausedTrackers(){
        val l=book.copy(entries=listOf(entry("one",-101)))
        assertTrue(l.trackerAttention(tracker))
        assertFalse(l.trackerAttention(tracker.copy(end=day.minusDays(1))))
        assertFalse(l.trackerAttention(tracker.copy(status=TrackerStatus.Archived)))
        assertFalse(l.trackerAttention(tracker.copy(limit=101)))
    }
    @Test fun timelineCumulativeIncludesOnlyLinkedNetActivity(){
        val l=book.copy(entries=listOf(entry("one",-100).copy(date=day.minusDays(1)),entry("two",20),entry("other",-50)))
        assertEquals(listOf(100,80),l.trackerTimeline(tracker).map{it.second.toInt()})
        assertEquals(l.trackerValue(tracker).toBigInteger(),l.trackerTimeline(tracker).last().second)
    }
    @Test fun deadlinesPrioritizeUnmetGoalsAndKeepOtherViewsStable(){
        val g=Goal("g","Trip",100,day.plusDays(1),"#112233",0,emptyList())
        val rows=listOf(g.copy(id="later",due=null),g.copy(id="paused",status=GoalStatus.Paused),g)
        val l=book.copy(catalog=book.catalog.copy(goals=rows))
        assertEquals(rows,l.goalOrder("",false,false))
        assertEquals(listOf("g","later","paused"),l.goalOrder("TRIP",false,true).map{it.id})
    }
    @Test fun targetHoldingResetsOnADipAndDoesNotInventPreOpeningBalances(){
        val account=a.copy(opening=150,openingDate=day.minusDays(2))
        val g=Goal("g","Trip",100,null,"#112233",0,listOf(GoalShare(account.id,100)),holdDays=10)
        val l=book.copy(accounts=book.accounts.map{if(it==a)account else it},entries=emptyList(),
            catalog=book.catalog.copy(accounts=book.catalog.accounts+(a.id to AccountInfo("cash",0)),goals=listOf(g)))
        assertEquals(3,l.heldDays(g))
        val changed=l.copy(entries=listOf(entry("one",-100).copy(account=account,date=day.minusDays(1)),entry("two",100).copy(account=account)))
        assertEquals(1,changed.heldDays(g))
        assertEquals(150L,changed.goalValue(g))
    }


    @Test fun outsideAllocationJournalUsesTheCreditPeriodAndNeverWidensAfterReassignment(){
        val p=plan.copy(lines=emptyList())
        val purchase=entry("buy",-500).copy(date=day.minusDays(1))
        val credit=entry("credit",150)
        val rows=listOf(purchase,credit,entry("misc",-25))
        val l=book.copy(entries=rows,catalog=book.catalog.copy(budget=p,budgetHistory=emptyList()))
            .changeRefund(RefundShare(credit.id,purchase.id,150L),false)
        val source=JournalSource.OutsideBudget(p.id,c.id)
        val query=JournalQuery("",JournalFilter(cashOnly=true,source=source),YearMonth.from(day))
        val result=l.journalResult(query)
        assertEquals(mapOf("credit" to 150L,"misc" to -25L),result.contributions)
        assertEquals(l.unassigned(p).single().second,result.net.toBigInteger())
        assertTrue(l.copy(catalog=l.catalog.copy(budget=plan)).journalResult(query).contributions.isEmpty())
        assertTrue(l.outsideBudgetRows(source.copy(plan="absent")).isEmpty())
    }

}
